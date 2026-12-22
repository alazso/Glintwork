package so.alaz.glintwork.mechanic;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;

/**
 * The server of a summon, for tests without a server. Every player is in survival mode but those {@link #idle} names,
 * stands in the chunk {@link #from}, in a world that is on Peaceful difficulty when {@link #peaceful} says so, and
 * has the spots of {@link #free} around it: 8 until a test changes them, 2 blocks from a player at 0, 64, 0. Each mob
 * prepared is kept in {@link #prepared} with what it was prepared for in {@link #preparing}, and each ally sent to
 * fight is written down in the calls, such as {@code fight wolf attacker 30s}: its kind, the name of its foe and its
 * lifetime in seconds.
 */
public final class FakeAllyServer implements AllyServer {

    /** The chunk every summon is called from until a test sets another. */
    public static final Allies.ChunkKey HOME = new Allies.ChunkKey(
        UUID.nameUUIDFromBytes("world".getBytes(StandardCharsets.UTF_8)), 0, 0);

    /** The names of the players in creative or spectator mode. */
    public final Set<String> idle = new HashSet<>();
    /** Whether the world is on Peaceful difficulty. */
    public boolean peaceful;
    /** The chunk every player stands in. */
    public Allies.ChunkKey from = HOME;
    /** The free spots near every player, in the order the server gives them. */
    public final List<Location> free = new ArrayList<>();
    /** The mobs prepared, in order, also those whose spawn did not happen. */
    public final List<Mob> prepared = new ArrayList<>();
    /** What each mob was prepared for, in order, such as {@code wolf for Steve 30s}. */
    public final List<String> preparing = new ArrayList<>();
    /** The allies sent to fight, in order. */
    public final List<Mob> fighting = new ArrayList<>();
    private final List<String> calls;

    /** A server that writes its calls down in a list of its own. */
    public FakeAllyServer() {
        this(new ArrayList<>());
    }

    /** A server that writes its calls down in {@code calls}. */
    public FakeAllyServer(List<String> calls) {
        this.calls = calls;
        for (int[] column : new int[][] {{2, 0}, {2, 2}, {0, 2}, {-2, 2}, {-2, 0}, {-2, -2}, {0, -2}, {2, -2}}) {
            free.add(new Location(null, column[0] + 0.5, 64, column[1] + 0.5));
        }
    }

    /** The calls, in order. */
    public List<String> calls() {
        return calls;
    }

    /** The kind of {@code mob}, as definition files name it. */
    public static String kind(Mob mob) {
        for (AllyProfile profile : AllyProfile.values()) {
            if (profile.type().isInstance(mob)) {
                return profile.id();
            }
        }
        throw new IllegalArgumentException(mob + " is no kind of ally");
    }

    @Override
    public boolean fighting(Player owner) {
        return !idle.contains(owner.getName());
    }

    @Override
    public boolean peaceful(Player owner) {
        return peaceful;
    }

    @Override
    public Allies.ChunkKey chunk(Player owner) {
        return from;
    }

    @Override
    public List<Location> spots(Player owner, AllyProfile profile) {
        return new ArrayList<>(free);
    }

    @Override
    public void prepare(Mob mob, Player owner, Duration lifetime) {
        prepared.add(mob);
        preparing.add(kind(mob) + " for " + owner.getName() + " " + lifetime.toSeconds() + "s");
    }

    @Override
    public void fight(Mob ally, LivingEntity foe, Duration lifetime) {
        fighting.add(ally);
        calls.add("fight " + kind(ally) + " " + foe.getName() + " " + lifetime.toSeconds() + "s");
    }
}
