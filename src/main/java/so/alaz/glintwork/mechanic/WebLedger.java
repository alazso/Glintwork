package so.alaz.glintwork.mechanic;

import java.time.Duration;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.block.Block;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.ProjectileStats.WebDrop;
import so.alaz.glintwork.engine.ProjectileStats.WebRemoval;

/**
 * The webs of Sticky-Shot that wait to be removed. Each web is held in memory and recorded in the persistent data of
 * the chunk that holds it, which the server saves with its blocks, so a web outlives a restart or a crash only
 * together with its record. A web is removed at its time, at the next load of its chunk after that time, or at
 * shutdown; a removal changes the block only while it is still a cobweb and its chunk still records that same web.
 * The memory is safe to use from any thread; everything that reads or writes a chunk or a block runs on the thread
 * that owns it.
 */
public final class WebLedger {

    /** The most webs that may wait in memory before a new one is refused. */
    public static final int MOST = 512;
    /** The longest a web waits, also for a record whose time lies further ahead after the clock moved back. */
    public static final Duration LONGEST = Duration.ofSeconds(60);
    /** The id of the type of a web. */
    public static final String COBWEB = "cobweb";
    /** How long a removal found at a chunk load waits: one tick. */
    static final Duration NEXT_TICK = Duration.ofMillis(50);

    /** The longs of one record: the packed position, the time and the code of the replaced block. */
    private static final int RECORD = 3;

    /** What a web replaced, which comes back when it goes. The code of each is its position in this list. */
    public enum Replaced {
        /** Air. */
        AIR("air"),
        /** The air of caves. */
        CAVE_AIR("cave_air"),
        /** Short grass. */
        SHORT_GRASS("short_grass"),
        /** A fern. */
        FERN("fern"),
        /** Short dry grass. */
        SHORT_DRY_GRASS("short_dry_grass"),
        /** One layer of snow. */
        SNOW("snow");

        private final String type;

        Replaced(String type) {
            this.type = type;
        }

        /** The id of the type of the block. */
        public String type() {
            return type;
        }

        /** Whether the block is a kind of air, which stands anywhere. */
        public boolean air() {
            return this == AIR || this == CAVE_AIR;
        }

        /**
         * What a web replaces at a block of {@code type} that holds {@code layers} layers of snow, {@code null} for a
         * block a web never replaces.
         */
        public static @Nullable Replaced of(String type, int layers) {
            for (Replaced replaced : values()) {
                if (replaced.type.equals(type)) {
                    return replaced != SNOW || layers == 1 ? replaced : null;
                }
            }
            return null;
        }

        /** The block of {@code code}, air for a code no block has. */
        static Replaced code(long code) {
            return code >= 0 && code < values().length ? values()[(int) code] : AIR;
        }
    }

    /**
     * The position of a block in a world.
     *
     * @param world the id of the world
     */
    public record Spot(UUID world, int x, int y, int z) {

        /** Checks that the world is set. */
        public Spot {
            Objects.requireNonNull(world, "world");
        }

        /** The spot of {@code block}. */
        public static Spot of(Block block) {
            return new Spot(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }

        /** The x coordinate of the chunk. */
        public int chunkX() {
            return x >> 4;
        }

        /** The z coordinate of the chunk. */
        public int chunkZ() {
            return z >> 4;
        }

        /** Whether {@code other} lies in the same chunk. */
        boolean sameChunk(Spot other) {
            return world.equals(other.world) && chunkX() == other.chunkX() && chunkZ() == other.chunkZ();
        }
    }

    /**
     * A web.
     *
     * @param spot where it stands
     * @param until when it goes, in milliseconds since the epoch
     * @param replaced what it replaced
     */
    public record Web(Spot spot, long until, Replaced replaced) {

        /** Checks that every part is set. */
        public Web {
            Objects.requireNonNull(spot, "spot");
            Objects.requireNonNull(replaced, "replaced");
        }
    }

    private final Map<Spot, Web> webs = new ConcurrentHashMap<>();
    private final WebStore store;
    private final InstantSource clock;
    private final ProjectileStats stats;

    /**
     * @param store reads and writes the records of chunks and the blocks of webs, and runs the removals
     * @param clock gives the time a record holds, which a restart keeps
     * @param stats counts the webs placed, refused, removed and kept from dropping; it reads the webs waiting here
     */
    public WebLedger(WebStore store, InstantSource clock, ProjectileStats stats) {
        this.store = store;
        this.clock = clock;
        this.stats = stats;
        stats.websWaiting(this::waiting);
    }

    /** How many webs wait in memory. */
    public int waiting() {
        return webs.size();
    }

    /** Whether {@link #MOST} webs wait in memory, so a new one is refused. */
    public boolean full() {
        return webs.size() >= MOST;
    }

    /** Whether a web at {@code spot} waits in memory. */
    public boolean recorded(Spot spot) {
        return webs.containsKey(spot);
    }

    /**
     * Records the web just placed at {@code spot} in memory and in its chunk, and has it removed after
     * {@code duration}. Runs on the thread that owns the spot.
     *
     * @param replaced what the web replaced
     */
    public void placed(Spot spot, Duration duration, Replaced replaced) {
        Web web = new Web(spot, clock.millis() + duration.toMillis(), replaced);
        webs.put(spot, web);
        store.records(spot, with(store.records(spot), web));
        store.later(spot, duration, () -> remove(web, WebRemoval.ON_TIME));
        stats.webPlaced();
    }

    /**
     * Puts back in memory the webs {@code records}, read from a chunk of the world {@code world} that loaded. A web
     * whose time passed is removed on the next tick, any other at its time, {@link #LONGEST} from now at most. Every
     * record is put back, also beyond {@link #MOST}. Runs on the thread that owns the chunk.
     */
    public void loaded(UUID world, long[] records) {
        long now = clock.millis();
        for (Web web : read(world, records)) {
            if (web.equals(webs.put(web.spot(), web))) {
                continue;
            }
            long left = web.until() - now;
            if (left <= 0) {
                store.later(web.spot(), NEXT_TICK, () -> remove(web, WebRemoval.LOADED));
            } else {
                store.later(web.spot(), Duration.ofMillis(Math.max(NEXT_TICK.toMillis(),
                    Math.min(left, LONGEST.toMillis()))), () -> remove(web, WebRemoval.ON_TIME));
            }
        }
    }

    /**
     * Lets go of the webs in memory that stand in the chunk at {@code chunkX}, {@code chunkZ} of {@code world}, which
     * unloads. Their records stay in the chunk for its next load.
     */
    public void unloaded(UUID world, int chunkX, int chunkZ) {
        Spot chunk = new Spot(world, chunkX << 4, 0, chunkZ << 4);
        for (Web web : List.copyOf(webs.values())) {
            if (web.spot().sameChunk(chunk) && webs.remove(web.spot(), web)) {
                stats.webRemoved(WebRemoval.LEFT);
            }
        }
    }

    /**
     * Answers a place at {@code spot} that stood, where the block {@code replaced} was before. A web cannot be
     * replaced, so a place of anything over another block than a cobweb means the recorded web there is gone: its
     * record goes from memory and from the chunk. A place over a cobweb keeps the record. Runs on the thread that
     * owns the spot.
     *
     * @param replaced the id of the type of the block the place replaced
     */
    public void placedOver(Spot spot, String replaced) {
        if (!COBWEB.equals(replaced) && recorded(spot)) {
            forget(spot);
        }
    }

    /**
     * Whether a break by a player of the block {@code type} at {@code spot} that stood was of a recorded web, which
     * dropped nothing; counts it when it was. The record stays, since a plugin may fire a break only to test a player.
     */
    public boolean broken(Spot spot, String type) {
        boolean web = COBWEB.equals(type) && recorded(spot);
        if (web) {
            stats.webDropStopped(WebDrop.PLAYER);
        }
        return web;
    }

    /**
     * Whether the items the block {@code type} at {@code spot} drops when it is broken or destroyed come from a
     * recorded web, so they must be cleared.
     */
    public boolean dropped(Spot spot, String type) {
        return COBWEB.equals(type) && recorded(spot);
    }

    /**
     * Whether a piston, a fluid or the server, as for a wither or a command, destroys a recorded web, the block
     * {@code type} at {@code spot}, so its drops must be cleared; counts it when it does. The record of the spot goes
     * from memory and from the chunk whatever the block is, since the block goes. Runs on the thread that owns the
     * spot.
     */
    public boolean destroyed(Spot spot, String type) {
        if (!recorded(spot)) {
            return false;
        }
        forget(spot);
        if (!COBWEB.equals(type)) {
            return false;
        }
        stats.webDropStopped(WebDrop.FORCED);
        return true;
    }

    /** Whether a blast that reaches the block {@code type} at {@code spot} must leave it: a recorded web. */
    public boolean blasted(Spot spot, String type) {
        boolean web = COBWEB.equals(type) && recorded(spot);
        if (web) {
            stats.webDropStopped(WebDrop.BLAST);
        }
        return web;
    }

    /**
     * Removes the webs in memory whose spot the calling thread owns in a loaded chunk, and lets go of the others,
     * whose records wait in their chunks for the next load. Runs at shutdown.
     */
    public void close() {
        for (Web web : List.copyOf(webs.values())) {
            if (store.ready(web.spot())) {
                remove(web, WebRemoval.SHUTDOWN);
            } else if (webs.remove(web.spot(), web)) {
                stats.webRemoved(WebRemoval.LEFT);
            }
        }
    }

    /**
     * Removes {@code web}, only while memory still holds that same web at its spot. When the chunk of the spot is not
     * ready the web leaves memory and its record waits in the chunk. Otherwise its record goes from the chunk when the
     * chunk records the same time, and then the block becomes what the web replaced, when it is still a cobweb.
     */
    void remove(Web web, WebRemoval why) {
        Spot spot = web.spot();
        if (!store.ready(spot)) {
            if (webs.remove(spot, web)) {
                stats.webRemoved(WebRemoval.LEFT);
            }
            return;
        }
        if (!webs.remove(spot, web)) {
            return;
        }
        long[] records = store.records(spot);
        Web recorded = find(spot, records);
        if (recorded == null || recorded.until() != web.until()) {
            stats.webRemoved(WebRemoval.GONE);
            return;
        }
        store.records(spot, without(records, spot));
        if (!COBWEB.equals(store.type(spot))) {
            stats.webRemoved(WebRemoval.GONE);
            return;
        }
        Replaced back = web.replaced();
        store.set(spot, back.air() || store.supports(spot, back) ? back : Replaced.AIR);
        stats.webRemoved(why);
    }

    /** Drops the web at {@code spot} from memory and its record from the chunk, when the chunk is ready. */
    private void forget(Spot spot) {
        webs.remove(spot);
        if (store.ready(spot)) {
            long[] records = store.records(spot);
            if (find(spot, records) != null) {
                store.records(spot, without(records, spot));
            }
        }
    }

    /**
     * {@code x}, {@code y} and {@code z} in one long, as the server packs a block position: x in the highest 26
     * bits, z in the 26 bits below and y in the lowest 12.
     */
    static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (long) y & 0xFFFL;
    }

    /** The spot of the world {@code world} that {@code packed}, made by {@link #pack}, holds. */
    static Spot unpack(UUID world, long packed) {
        return new Spot(world, (int) (packed >> 38), (int) (packed << 52 >> 52), (int) (packed << 26 >> 38));
    }

    /** The webs {@code records} holds, in order; a trailing part shorter than a record is passed over. */
    static List<Web> read(UUID world, long[] records) {
        List<Web> read = new ArrayList<>(records.length / RECORD);
        for (int index = 0; index + RECORD <= records.length; index += RECORD) {
            read.add(new Web(unpack(world, records[index]), records[index + 1], Replaced.code(records[index + 2])));
        }
        return read;
    }

    /** {@code records} with {@code web} in place of the record of its spot, or added at the end. */
    static long[] with(long[] records, Web web) {
        long[] out = without(records, web.spot());
        long[] grown = new long[out.length + RECORD];
        System.arraycopy(out, 0, grown, 0, out.length);
        grown[out.length] = pack(web.spot().x(), web.spot().y(), web.spot().z());
        grown[out.length + 1] = web.until();
        grown[out.length + 2] = web.replaced().ordinal();
        return grown;
    }

    /** {@code records} without the record of {@code spot}. */
    static long[] without(long[] records, Spot spot) {
        long packed = pack(spot.x(), spot.y(), spot.z());
        long[] out = new long[records.length - records.length % RECORD];
        int size = 0;
        for (int index = 0; index + RECORD <= records.length; index += RECORD) {
            if (records[index] != packed) {
                System.arraycopy(records, index, out, size, RECORD);
                size += RECORD;
            }
        }
        long[] trimmed = new long[size];
        System.arraycopy(out, 0, trimmed, 0, size);
        return trimmed;
    }

    /** The web {@code records} holds at {@code spot}, or {@code null}. */
    private static @Nullable Web find(Spot spot, long[] records) {
        long packed = pack(spot.x(), spot.y(), spot.z());
        for (Web web : read(spot.world(), records)) {
            if (pack(web.spot().x(), web.spot().y(), web.spot().z()) == packed) {
                return web;
            }
        }
        return null;
    }
}
