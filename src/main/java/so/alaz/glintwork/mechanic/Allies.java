package so.alaz.glintwork.mechanic;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The allies the effect {@code summon} called and that are still in the world, the player each one fights for, the
 * foes of each of those players, and the two counts that cap the allies.
 *
 * <p>A summon reserves one slot for each ally before it spawns any, and gives back the slots it made no ally for. An
 * ally holds its slot until it is dropped. A slot counts for the player and for the chunk the summon was called from,
 * wherever the ally stands afterwards. No reservation lets a player hold more slots than the cap per player, nor a
 * square of 3 by 3 chunks hold more slots called from its chunks than the cap per chunk. Every change of the counts
 * takes one lock, so both caps hold whichever threads reserve at once. The lookups and the foe checks take no lock.
 *
 * <p>A player has a party from its first slot until its last one is given back, and foes only while it has a party.
 * Nothing is kept across a restart. Safe to use from any thread.
 */
public final class Allies {

    /** The most foes kept for one player. One more takes the place of the foe recorded longest ago. */
    public static final int FOES = 8;

    /** How long an entity stays the foe of a player after it was last recorded as one. */
    public static final Duration FOE_TIME = Duration.ofSeconds(30);

    /** A chunk: its world and its chunk coordinates. */
    public record ChunkKey(UUID world, int x, int z) {
    }

    /** The cap that left a reservation with fewer slots than it wanted. */
    public enum Limit {
        /** Neither: every slot wanted was reserved. */
        NONE,
        /** The cap per player. */
        PLAYER,
        /** The cap per chunk. */
        CHUNK
    }

    /**
     * What a reservation got.
     *
     * @param granted the slots reserved, from 0 to the number wanted
     * @param limit the cap that left fewer than wanted; the cap per player when both did
     */
    public record Grant(int granted, Limit limit) {
    }

    /** Why an ally left the registry. */
    public enum Removal {
        /** Its lifetime ended. */
        LIFETIME("lifetime"),
        /** Its owner left the server. */
        QUIT("quit"),
        /** Its owner died. */
        DEATH("death"),
        /** Its owner went to another world. */
        WORLD("world change"),
        /** Its owner went into creative or spectator mode. */
        GAME_MODE("game mode"),
        /** It is a bee that stung. */
        STUNG("stung"),
        /** The plugin went into standby. */
        STANDBY("standby"),
        /** A reload dropped its enchantment. */
        RELOAD("reload"),
        /** The plugin was disabled. */
        DISABLE("disable"),
        /** Its owner was not on the server when it chose a target or hit. */
        OWNER_GONE("owner gone"),
        /** It was killed. */
        KILLED("killed"),
        /** It left the world another way, as when its chunk unloaded. */
        OTHER("other");

        private final String label;

        Removal(String label) {
            this.label = label;
        }

        /** The name diagnostics use. */
        public String label() {
            return label;
        }
    }

    /**
     * An ally in the world.
     *
     * @param id the id of its entity
     * @param owner the player it fights for
     * @param from the chunk its summon was called from
     * @param enchantment the enchantment that called it
     * @param profile its kind
     * @param entity its entity, which only the thread that owns it may touch
     */
    public record Ally(UUID id, UUID owner, ChunkKey from, String enchantment, AllyProfile profile,
                       LivingEntity entity) {
    }

    /**
     * The two counts as they stood together.
     *
     * @param held the slots of each player that has one, for the allies alive and the allies reserved
     * @param called the slots called from each chunk that has one
     */
    record Counts(Map<UUID, Integer> held, Map<ChunkKey, Integer> called) {
    }

    /** The allies and the foes of one player. */
    private static final class Party {

        private final Set<UUID> members = ConcurrentHashMap.newKeySet();
        private final Map<UUID, Long> foes = new ConcurrentHashMap<>();

        /** Records {@code foe} at {@code now}. Past {@link #FOES}, the other foe recorded longest ago goes. */
        private synchronized void remember(UUID foe, long now) {
            foes.put(foe, now);
            if (foes.size() <= FOES) {
                return;
            }
            UUID oldest = null;
            long age = Long.MIN_VALUE;
            for (Map.Entry<UUID, Long> kept : foes.entrySet()) {
                if (!kept.getKey().equals(foe) && now - kept.getValue() > age) {
                    oldest = kept.getKey();
                    age = now - kept.getValue();
                }
            }
            foes.remove(Objects.requireNonNull(oldest));
        }
    }

    private final Map<UUID, Ally> byAlly = new ConcurrentHashMap<>();
    private final Map<UUID, Party> byOwner = new ConcurrentHashMap<>();
    /** Held for every change of {@link #held}, of {@link #called}, of the members of a party and of the parties. */
    private final Object counts = new Object();
    private final Map<UUID, Integer> held = new HashMap<>();
    private final Map<ChunkKey, Integer> called = new HashMap<>();
    private final LongSupplier nanos;
    private final AllyStats stats;

    /**
     * @param nanos the clock, in nanoseconds from any fixed point
     * @param stats counts each ally that is dropped
     */
    public Allies(LongSupplier nanos, AllyStats stats) {
        this.nanos = nanos;
        this.stats = stats;
    }

    /**
     * Reserves slots for the allies {@code owner} calls from {@code from}: as many of {@code wanted} as leave the
     * owner with {@code perPlayer} slots at most, and every square of 3 by 3 chunks that holds {@code from} with
     * {@code perChunk} slots called from its chunks at most. The chunk lies in 9 such squares, the ones centred on it
     * and on its 8 neighbours, so slots called up to 2 chunks away count against it.
     *
     * @param wanted the allies the summon wants, 1 or more
     * @return the slots reserved, which the caller fills with {@link #enlist} or gives back with {@link #release}
     */
    public Grant reserve(UUID owner, ChunkKey from, int wanted, int perPlayer, int perChunk) {
        synchronized (counts) {
            int player = perPlayer - held.getOrDefault(owner, 0);
            int area = perChunk - fullest(from);
            int granted = Math.max(0, Math.min(wanted, Math.min(player, area)));
            if (granted > 0) {
                held.merge(owner, granted, Integer::sum);
                called.merge(from, granted, Integer::sum);
                byOwner.computeIfAbsent(owner, id -> new Party());
            }
            return new Grant(granted, granted >= wanted ? Limit.NONE : player <= area ? Limit.PLAYER : Limit.CHUNK);
        }
    }

    /**
     * Gives back {@code count} slots that {@code owner} reserved from {@code from} and made no ally for. The slot of
     * an ally comes back only through {@link #drop}, so no more slots are given back than the owner has free.
     */
    public void release(UUID owner, ChunkKey from, int count) {
        synchronized (counts) {
            Party party = byOwner.get(owner);
            if (party != null) {
                lower(owner, from, Math.min(count, held.getOrDefault(owner, 0) - party.members.size()));
            }
        }
    }

    /**
     * Records an ally of {@code owner}, which takes one slot the owner reserved from {@code from}. An ally recorded
     * while the owner has no free slot takes a new one from both counts whatever the caps, so the counts never fall
     * below the allies in the world.
     *
     * @param ally the id of {@code entity}
     */
    public void enlist(UUID ally, UUID owner, ChunkKey from, String enchantment, AllyProfile profile,
                       LivingEntity entity) {
        synchronized (counts) {
            Party party = byOwner.computeIfAbsent(owner, id -> new Party());
            party.members.add(ally);
            byAlly.put(ally, new Ally(ally, owner, from, enchantment, profile, entity));
            if (party.members.size() > held.getOrDefault(owner, 0)) {
                held.merge(owner, 1, Integer::sum);
                called.merge(from, 1, Integer::sum);
            }
        }
    }

    /**
     * Forgets an ally whose spawn did not happen. Its slot stays reserved, for the caller to fill again or to give
     * back with {@link #release}.
     *
     * @return false when the ally is not recorded, as when it was dropped already: its slot then went back with the
     *     drop, and the caller has one slot fewer to fill or to give back
     */
    public boolean cancel(UUID ally) {
        Ally gone = byAlly.remove(ally);
        if (gone == null) {
            return false;
        }
        synchronized (counts) {
            leave(gone);
        }
        return true;
    }

    /**
     * Forgets an ally that is gone, gives its slot back in both counts and counts the removal under {@code reason}.
     * Only the first call for an ally does any of it, whichever of the ways an ally goes calls first.
     *
     * @return whether the ally was recorded
     */
    public boolean drop(UUID ally, Removal reason) {
        Ally gone = byAlly.remove(ally);
        if (gone == null) {
            return false;
        }
        synchronized (counts) {
            leave(gone);
            lower(gone.owner(), gone.from(), 1);
        }
        stats.removed(reason);
        return true;
    }

    /** The player {@code entity} fights for, or {@code null} when it is no ally. */
    public @Nullable UUID owner(UUID entity) {
        Ally ally = byAlly.get(entity);
        return ally == null ? null : ally.owner();
    }

    /** Whether {@code entity} is an ally. */
    public boolean known(UUID entity) {
        return byAlly.containsKey(entity);
    }

    /** The allies of {@code owner}. */
    public List<Ally> of(UUID owner) {
        Party party = byOwner.get(owner);
        return party == null ? List.of()
            : party.members.stream().map(byAlly::get).filter(Objects::nonNull).toList();
    }

    /** Every ally. */
    public List<Ally> all() {
        return List.copyOf(byAlly.values());
    }

    /** Whether {@code player} has a party: an ally, or a slot reserved for one. */
    public boolean leads(UUID player) {
        return byOwner.containsKey(player);
    }

    /** The number of allies. */
    public int size() {
        return byAlly.size();
    }

    /** The number of players that have an ally. */
    public int owners() {
        return (int) byOwner.values().stream().filter(party -> !party.members.isEmpty()).count();
    }

    /**
     * Records {@code foe} as a foe of {@code owner} for {@link #FOE_TIME} from now. Nothing is recorded for a player
     * without a party, nor a player as its own foe.
     */
    public void foe(UUID owner, UUID foe) {
        Party party = byOwner.get(owner);
        if (party != null && !owner.equals(foe)) {
            party.remember(foe, nanos.getAsLong());
        }
    }

    /** Whether {@code foe} was recorded as a foe of {@code owner} less than {@link #FOE_TIME} ago. */
    public boolean isFoe(UUID owner, UUID foe) {
        Party party = byOwner.get(owner);
        Long since = party == null ? null : party.foes.get(foe);
        return since != null && nanos.getAsLong() - since < FOE_TIME.toNanos();
    }

    /** Forgets every foe of {@code owner}. */
    public void forgetFoes(UUID owner) {
        Party party = byOwner.get(owner);
        if (party != null) {
            party.foes.clear();
        }
    }

    /** The two counts, read together under the lock that guards them. */
    Counts snapshot() {
        synchronized (counts) {
            return new Counts(Map.copyOf(held), Map.copyOf(called));
        }
    }

    /**
     * The most slots called from the chunks of one of the 9 squares of 3 by 3 chunks that hold {@code from}. The
     * caller holds {@link #counts}.
     */
    private int fullest(ChunkKey from) {
        int[][] near = new int[5][5];
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                near[x + 2][z + 2] = called.getOrDefault(new ChunkKey(from.world(), from.x() + x, from.z() + z), 0);
            }
        }
        int most = 0;
        for (int centreX = 1; centreX <= 3; centreX++) {
            for (int centreZ = 1; centreZ <= 3; centreZ++) {
                int sum = 0;
                for (int x = centreX - 1; x <= centreX + 1; x++) {
                    for (int z = centreZ - 1; z <= centreZ + 1; z++) {
                        sum += near[x][z];
                    }
                }
                most = Math.max(most, sum);
            }
        }
        return most;
    }

    /** Takes {@code ally} out of the party of its owner. The caller holds {@link #counts}. */
    private void leave(Ally ally) {
        Party party = byOwner.get(ally.owner());
        if (party != null) {
            party.members.remove(ally.id());
        }
    }

    /**
     * Takes {@code count} slots off both counts, neither below 0, and drops the party of an owner left with none. The
     * caller holds {@link #counts}.
     */
    private void lower(UUID owner, ChunkKey from, int count) {
        if (count <= 0) {
            return;
        }
        if (held.compute(owner, (id, slots) -> less(slots, count)) == null) {
            byOwner.remove(owner);
        }
        called.compute(from, (chunk, slots) -> less(slots, count));
    }

    /** {@code slots} less {@code count}, or {@code null} when none is left. */
    private static @Nullable Integer less(@Nullable Integer slots, int count) {
        return slots == null || slots <= count ? null : Integer.valueOf(slots - count);
    }
}
