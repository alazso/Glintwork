package so.alaz.glintwork.mechanic;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/**
 * A world of block types held in a map, for tests without a server. Every position the map does not hold is air.
 * It is also the mining server of the effects, with one hand for every player. A crop holds the age a test gave
 * it while its type stays, and a block hangs on a side of another as {@link Faces#attached} decides from the
 * facing, faces and occlusion a test gave it.
 */
public final class FakeWorld implements BlockView, MiningServer {

    /** The lowest y inside the world. */
    public static final int MIN_Y = -64;
    /** The first y above the world. */
    public static final int MAX_Y = 320;
    /** The block types without collision. */
    static final Set<String> PASSABLE = Set.of("air", "vine", "torch");
    /** The block types of hardness 0. */
    static final Set<String> INSTANT = Set.of("wheat", "carrots", "potatoes", "beetroots", "nether_wart",
        "melon_stem", "pumpkin_stem", "sweet_berry_bush", "torchflower_crop", "pitcher_crop", "torch", "wall_torch");

    final Map<Pos, String> types = new HashMap<>();
    final Set<Pos> entities = new HashSet<>();
    final Set<Pos> unbreakable = new HashSet<>();
    final Set<Pos> wrongTool = new HashSet<>();
    final Set<Pos> placed = new HashSet<>();
    final Set<Pos> hanging = new HashSet<>();
    final Set<Long> unloaded = new HashSet<>();
    final Set<Long> unowned = new HashSet<>();
    final Map<Pos, Crops.Crop> crops = new HashMap<>();
    final Map<Pos, BlockFace> facing = new HashMap<>();
    final Map<Pos, Set<BlockFace>> faces = new HashMap<>();
    final Set<Pos> occluding = new HashSet<>();
    final List<Pos> read = new ArrayList<>();
    /**
     * Whether a position on the edge of its chunk is read only when the chunk across that edge may be read too, as a
     * server's view reads it. Off, only the chunk of the position counts.
     */
    boolean edges;
    FakeHand hand = new FakeHand();

    /** Sets the type at {@code pos}. */
    public FakeWorld set(Pos pos, String type) {
        types.put(pos, type);
        return this;
    }

    /** Sets the type at every position from {@code from} to {@code to}, both included. */
    public FakeWorld fill(Pos from, Pos to, String type) {
        for (int x = Math.min(from.x(), to.x()); x <= Math.max(from.x(), to.x()); x++) {
            for (int y = Math.min(from.y(), to.y()); y <= Math.max(from.y(), to.y()); y++) {
                for (int z = Math.min(from.z(), to.z()); z <= Math.max(from.z(), to.z()); z++) {
                    types.put(new Pos(x, y, z), type);
                }
            }
        }
        return this;
    }

    /** Sets a crop of {@code type} at {@code pos}, of {@code age} out of {@code maximum}, as a lower half. */
    public FakeWorld crop(Pos pos, String type, int age, int maximum) {
        return crop(pos, type, age, maximum, false);
    }

    /** Sets a crop of {@code type} at {@code pos}, of {@code age} out of {@code maximum}. */
    public FakeWorld crop(Pos pos, String type, int age, int maximum, boolean upper) {
        types.put(pos, type);
        crops.put(pos, new Crops.Crop(type, age, maximum, upper));
        return this;
    }

    /** Sets a block of {@code type} at {@code pos} that faces {@code direction}. */
    public FakeWorld facing(Pos pos, String type, BlockFace direction) {
        types.put(pos, type);
        facing.put(pos, direction);
        return this;
    }

    /** Sets a block of {@code type} at {@code pos} that grows on {@code on}. */
    public FakeWorld faces(Pos pos, String type, BlockFace... on) {
        types.put(pos, type);
        faces.put(pos, Set.of(on));
        return this;
    }

    /** The type at {@code pos}. */
    public String type(Pos pos) {
        return types.getOrDefault(pos, "air");
    }

    static long chunk(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    /** The access of the chunk at {@code cx}, {@code cz}. */
    private Access access(int cx, int cz) {
        long chunk = chunk(cx, cz);
        return unowned.contains(chunk) ? Access.UNOWNED : unloaded.contains(chunk) ? Access.UNLOADED : Access.READ;
    }

    /** -1 on the low edge of a chunk, 1 on the high edge, 0 inside. */
    private static int edge(int coordinate) {
        int inner = coordinate & 15;
        return inner == 0 ? -1 : inner == 15 ? 1 : 0;
    }

    @Override
    public Cell cell(Pos pos, Predicate<String> candidate) {
        read.add(pos);
        if (pos.y() < MIN_Y || pos.y() >= MAX_Y) {
            return Cell.unread(Access.OUTSIDE);
        }
        Access access = access(pos.chunkX(), pos.chunkZ());
        if (edges && access == Access.READ && edge(pos.x()) != 0) {
            access = access(pos.chunkX() + edge(pos.x()), pos.chunkZ());
        }
        if (edges && access == Access.READ && edge(pos.z()) != 0) {
            access = access(pos.chunkX(), pos.chunkZ() + edge(pos.z()));
        }
        if (access != Access.READ) {
            return Cell.unread(access);
        }
        String type = type(pos);
        boolean passable = PASSABLE.contains(type);
        if (!candidate.test(type)) {
            return Cell.plain(type, passable);
        }
        boolean supports = false;
        for (BlockFace face : Faces.SIX) {
            supports |= entities.contains(pos.offset(face.getModX(), face.getModY(), face.getModZ()));
        }
        return new Cell(Access.READ, type, entities.contains(pos), supports, unbreakable.contains(pos),
            !wrongTool.contains(pos), placed.contains(pos), hanging.contains(pos), passable);
    }

    @Override
    public @Nullable Crops.Crop crop(Pos pos) {
        Crops.Crop crop = crops.get(pos);
        return crop != null && crop.type().equals(type(pos)) ? crop : null;
    }

    @Override
    public boolean instant(Pos pos) {
        return INSTANT.contains(type(pos));
    }

    @Override
    public boolean unbreakable(Pos pos) {
        return unbreakable.contains(pos);
    }

    @Override
    public boolean harvests(Pos pos) {
        return !wrongTool.contains(pos);
    }

    @Override
    public boolean attached(Pos pos) {
        for (BlockFace side : Faces.SIDES) {
            Pos next = pos.offset(side.getModX(), 0, side.getModZ());
            long chunk = chunk(next.chunkX(), next.chunkZ());
            boolean toward = faces.getOrDefault(next, Set.of()).contains(side.getOppositeFace());
            if (unowned.contains(chunk) || unloaded.contains(chunk)
                || Faces.attached(side, occluding.contains(next), facing.get(next), toward)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Block block(Pos pos) {
        return block(pos.x(), pos.y(), pos.z());
    }

    /** A block that knows its position and nothing else. */
    public static Block block(int x, int y, int z) {
        Pos pos = new Pos(x, y, z);
        return (Block) Proxy.newProxyInstance(FakeWorld.class.getClassLoader(), new Class<?>[] {Block.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "getX" -> x;
                case "getY" -> y;
                case "getZ" -> z;
                case "hashCode" -> pos.hashCode();
                case "equals" -> arguments[0] instanceof Block other && other.getX() == x && other.getY() == y
                    && other.getZ() == z;
                case "toString" -> pos.toString();
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }

    /** The position of {@code block}. */
    public static Pos pos(Block block) {
        return new Pos(block.getX(), block.getY(), block.getZ());
    }

    @Override
    public BlockView view(Player player, Block origin) {
        return this;
    }

    @Override
    public Hand hand(Player player, String enchantment) {
        return hand;
    }

    @Override
    public String type(Block block) {
        return type(pos(block));
    }

    /** A hand whose state a test sets. */
    public static final class FakeHand implements Hand {

        State state = new State(true, true, false, 1000, 1, 5);
        int reads;

        @Override
        public State read() {
            reads++;
            return state;
        }

        /** Wears the tool by one break. */
        void wear() {
            state = new State(state.present(), state.same(), state.unbreakable(),
                state.unbreakable() ? state.remaining() : state.remaining() - state.perBlock(), state.perBlock(),
                state.level());
        }
    }
}
