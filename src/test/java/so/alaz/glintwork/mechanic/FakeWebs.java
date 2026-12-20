package so.alaz.glintwork.mechanic;

import static org.mockito.Mockito.mock;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.mechanic.WebLedger.Replaced;
import so.alaz.glintwork.mechanic.WebLedger.Spot;

/**
 * One world of blocks for the webs of Sticky-Shot, held in maps, for tests without a server: the blocks, the records
 * of each chunk, the chunks that are not loaded or that another thread owns, the removal tasks waiting and a clock.
 * Every position the map does not hold is air. It is also the protection that places a web, which a test may refuse
 * at a position or have a listener leave another block.
 */
public final class FakeWebs implements WebStore {

    /** The id of the world. */
    public static final UUID WORLD = UUID.nameUUIDFromBytes("world".getBytes(StandardCharsets.UTF_8));
    /** The lowest y inside the world. */
    public static final int MIN_Y = -64;
    /** The first y above the world. */
    public static final int MAX_Y = 320;

    /** The blocks a plant may stand on. */
    private static final Set<String> SOIL = Set.of("grass_block", "dirt", "podzol", "coarse_dirt", "moss_block",
        "farmland", "sand", "red_sand");
    /** The blocks a snow layer may not stand on. */
    private static final Set<String> NO_SNOW = Set.of("air", "cave_air", "void_air", "water", "lava", "ice",
        "packed_ice", "barrier", "short_grass", "fern", "cobweb");

    /**
     * A removal task waiting.
     *
     * @param spot where it runs
     * @param at when it runs, in milliseconds since the epoch
     * @param task what it runs
     */
    public record Task(Spot spot, long at, Runnable task) {
    }

    /**
     * A place asked for.
     *
     * @param pos where
     * @param type the id of the type of the block asked for
     * @param use what the place event names
     */
    public record Place(Pos pos, String type, Protection.@Nullable Use use) {
    }

    /** The world all the blocks are in. */
    public final World world = (World) Proxy.newProxyInstance(FakeWebs.class.getClassLoader(),
        new Class<?>[] {World.class}, new Worlds());
    /** The clock of the ledger. */
    public final InstantSource clock = () -> Instant.ofEpochMilli(this.now);
    /** The item the place event of a web names. */
    public final ItemStack item = mock(ItemStack.class);

    final Map<Pos, WebView.Cell> cells = new HashMap<>();
    final Set<Long> unloaded = new HashSet<>();
    final Set<Long> unowned = new HashSet<>();
    final Map<Long, long[]> chunks = new HashMap<>();
    final List<Task> tasks = new ArrayList<>();
    /** The blocks set by a removal, as {@code x y z type}, with {@code without updates} when it sent none. */
    final List<String> changes = new ArrayList<>();
    final List<Place> places = new ArrayList<>();
    final Map<Pos, String> refusals = new HashMap<>();
    final Map<Pos, String> leaves = new HashMap<>();
    long now = 1_000_000;

    /** A ledger over this world and its clock that counts in {@code stats}. */
    public WebLedger ledger(ProjectileStats stats) {
        return new WebLedger(this, clock, stats);
    }

    /** Sets the type at {@code pos}. */
    public FakeWebs set(Pos pos, String type) {
        cells.put(pos, WebView.Cell.of(type));
        return this;
    }

    /** Sets the type at every position from {@code from} to {@code to}, both included. */
    public FakeWebs fill(Pos from, Pos to, String type) {
        for (int x = Math.min(from.x(), to.x()); x <= Math.max(from.x(), to.x()); x++) {
            for (int y = Math.min(from.y(), to.y()); y <= Math.max(from.y(), to.y()); y++) {
                for (int z = Math.min(from.z(), to.z()); z <= Math.max(from.z(), to.z()); z++) {
                    set(new Pos(x, y, z), type);
                }
            }
        }
        return this;
    }

    /** Sets {@code layers} layers of snow at {@code pos}. */
    public FakeWebs snow(Pos pos, int layers) {
        cells.put(pos, new WebView.Cell(true, "snow", layers, null));
        return this;
    }

    /** Sets a block of {@code type} that faces {@code facing} at {@code pos}. */
    public FakeWebs facing(Pos pos, String type, BlockFace facing) {
        cells.put(pos, new WebView.Cell(true, type, 0, facing));
        return this;
    }

    /** The id of the type at {@code pos}. */
    public String type(Pos pos) {
        return cells.getOrDefault(pos, WebView.Cell.of("air")).type();
    }

    /** The layers of snow at {@code pos}. */
    public int layers(Pos pos) {
        return cells.getOrDefault(pos, WebView.Cell.of("air")).layers();
    }

    /** The block at {@code x}, {@code y}, {@code z}. */
    public Block block(int x, int y, int z) {
        return (Block) Proxy.newProxyInstance(FakeWebs.class.getClassLoader(), new Class<?>[] {Block.class},
            new Blocks(new Pos(x, y, z)));
    }

    /** The block at {@code pos}. */
    public Block block(Pos pos) {
        return block(pos.x(), pos.y(), pos.z());
    }

    /** The spot at {@code pos}. */
    public static Spot spot(Pos pos) {
        return new Spot(WORLD, pos.x(), pos.y(), pos.z());
    }

    /** The place in the middle of the bottom of the block at {@code pos}, where an entity standing there is. */
    public Location feet(Pos pos) {
        return new Location(world, pos.x() + 0.5, pos.y(), pos.z() + 0.5);
    }

    /** Marks the chunk at {@code cx}, {@code cz} as not loaded. */
    public void unload(int cx, int cz) {
        unloaded.add(key(cx, cz));
    }

    /** Marks the chunk at {@code cx}, {@code cz} as loaded again. */
    public void load(int cx, int cz) {
        unloaded.remove(key(cx, cz));
    }

    /** The records the chunk of {@code pos} holds. */
    public long[] recordsAt(Pos pos) {
        return chunks.getOrDefault(key(pos.chunkX(), pos.chunkZ()), new long[0]).clone();
    }

    /** Moves the clock on by {@code time} and runs, in order, the tasks that are due by then. */
    public void pass(Duration time) {
        long until = now + time.toMillis();
        while (true) {
            Task next = tasks.stream().filter(task -> task.at() <= until).min(Comparator.comparingLong(Task::at))
                .orElse(null);
            if (next == null) {
                break;
            }
            tasks.remove(next);
            now = Math.max(now, next.at());
            next.task().run();
        }
        now = until;
    }

    /** The places asked for, as {@code place type at x y z against x y z}. */
    public List<String> places() {
        return places.stream().map(place -> "place " + place.type() + " at " + text(place.pos())
            + (place.use() == null ? "" : " against " + text(pos(place.use().against())) + " from "
                + place.use().hand() + (place.use().item() == item ? " with the cobweb" : " with another item")))
            .toList();
    }

    /** A protection that answers only places, through {@link #place}. */
    public Protection placer() {
        return (Protection) Proxy.newProxyInstance(FakeWebs.class.getClassLoader(), new Class<?>[] {Protection.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "placeBlock" -> place((LivingEntity) arguments[0], (Block) arguments[1],
                    (BlockData) arguments[2], arguments.length > 3 ? (Protection.Use) arguments[3] : null);
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == arguments[0];
                case "toString" -> "placer";
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }

    /**
     * Places {@code data} at {@code block} unless a test refused its position, leaving the block a test set in
     * {@link #leaves} instead when it set one.
     */
    public Protection.Decision place(LivingEntity actor, Block block, BlockData data, Protection.@Nullable Use use) {
        Pos pos = pos(block);
        String type = FakeData.of(data).type();
        places.add(new Place(pos, type, use));
        String refusal = refusals.get(pos);
        if (refusal != null) {
            return Protection.Decision.deny(Protection.Action.PLACE_BLOCK, refusal);
        }
        set(pos, leaves.getOrDefault(pos, type));
        return Protection.Decision.allow(Protection.Action.PLACE_BLOCK);
    }

    @Override
    public WebView view(Block spot) {
        Pos pos = pos(spot);
        Map<BlockFace, WebView.Cell> around = new HashMap<>();
        for (BlockFace face : WebView.FACES) {
            around.put(face, cell(pos.offset(face.getModX(), face.getModY(), face.getModZ())));
        }
        return new WebView(cell(pos), around);
    }

    @Override
    public BlockData cobweb() {
        return FakeData.of(WebLedger.COBWEB, 0);
    }

    @Override
    public ItemStack item() {
        return item;
    }

    @Override
    public boolean ready(Spot spot) {
        return spot.world().equals(WORLD) && ready(spot.chunkX(), spot.chunkZ());
    }

    @Override
    public String type(Spot spot) {
        check(spot);
        return type(pos(spot));
    }

    @Override
    public long[] records(Spot spot) {
        check(spot);
        return chunks.getOrDefault(key(spot.chunkX(), spot.chunkZ()), new long[0]).clone();
    }

    @Override
    public void records(Spot spot, long[] records) {
        check(spot);
        if (records.length == 0) {
            chunks.remove(key(spot.chunkX(), spot.chunkZ()));
        } else {
            chunks.put(key(spot.chunkX(), spot.chunkZ()), records.clone());
        }
    }

    @Override
    public boolean supports(Spot spot, Replaced replaced) {
        check(spot);
        String below = type(pos(spot).offset(0, -1, 0));
        return switch (replaced) {
            case AIR, CAVE_AIR -> true;
            case SNOW -> !NO_SNOW.contains(below);
            default -> SOIL.contains(below);
        };
    }

    @Override
    public void set(Spot spot, Replaced replaced) {
        check(spot);
        Pos pos = pos(spot);
        boolean updates = true;
        for (BlockFace face : WebView.SIDES) {
            updates &= ready((pos.x() + face.getModX()) >> 4, (pos.z() + face.getModZ()) >> 4);
        }
        cells.put(pos, new WebView.Cell(true, replaced.type(), replaced == Replaced.SNOW ? 1 : 0, null));
        changes.add(pos.x() + " " + pos.y() + " " + pos.z() + " " + replaced.type()
            + (updates ? "" : " without updates"));
    }

    @Override
    public void later(Spot spot, Duration delay, Runnable task) {
        tasks.add(new Task(spot, now + Math.max(50, delay.toMillis()), task));
    }

    private WebView.Cell cell(Pos pos) {
        if (pos.y() < MIN_Y || pos.y() >= MAX_Y) {
            return WebView.Cell.of("void_air");
        }
        if (!ready(pos.chunkX(), pos.chunkZ())) {
            return WebView.Cell.UNREAD;
        }
        return cells.getOrDefault(pos, WebView.Cell.of("air"));
    }

    private boolean ready(int cx, int cz) {
        long key = key(cx, cz);
        return !unloaded.contains(key) && !unowned.contains(key);
    }

    private void check(Spot spot) {
        if (!ready(spot)) {
            throw new IllegalStateException("the chunk of " + spot + " is not ready");
        }
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    private static Pos pos(Spot spot) {
        return new Pos(spot.x(), spot.y(), spot.z());
    }

    private static Pos pos(Block block) {
        return new Pos(block.getX(), block.getY(), block.getZ());
    }

    private static String text(Pos pos) {
        return pos.x() + " " + pos.y() + " " + pos.z();
    }

    /** Answers the world. */
    private final class Worlds implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] arguments) {
            return switch (method.getName()) {
                case "getUID" -> WORLD;
                case "getName", "toString" -> "world";
                case "getMinHeight" -> MIN_Y;
                case "getMaxHeight" -> MAX_Y;
                case "getBlockAt" -> arguments.length == 1 && arguments[0] instanceof Location location
                    ? block(location.getBlockX(), location.getBlockY(), location.getBlockZ())
                    : block((Integer) arguments[0], (Integer) arguments[1], (Integer) arguments[2]);
                case "hashCode" -> WORLD.hashCode();
                case "equals" -> proxy == arguments[0];
                default -> throw new UnsupportedOperationException(method.getName());
            };
        }
    }

    /** Answers one block. */
    private final class Blocks implements InvocationHandler {

        private final Pos pos;

        Blocks(Pos pos) {
            this.pos = pos;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] arguments) {
            return switch (method.getName()) {
                case "getX" -> pos.x();
                case "getY" -> pos.y();
                case "getZ" -> pos.z();
                case "getWorld" -> world;
                case "getLocation" -> new Location(world, pos.x(), pos.y(), pos.z());
                case "getRelative" -> arguments[0] instanceof BlockFace face
                    ? block(pos.offset(face.getModX(), face.getModY(), face.getModZ()))
                    : block(pos.offset((Integer) arguments[0], (Integer) arguments[1], (Integer) arguments[2]));
                case "hashCode" -> pos.hashCode();
                case "equals" -> arguments[0] instanceof Block other && Proxy.isProxyClass(other.getClass())
                    && Proxy.getInvocationHandler(other) instanceof Blocks blocks && blocks.pos.equals(pos);
                case "toString" -> "block " + text(pos);
                default -> throw new UnsupportedOperationException(method.getName());
            };
        }
    }
}
