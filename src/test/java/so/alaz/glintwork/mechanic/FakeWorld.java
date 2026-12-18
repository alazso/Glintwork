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

/**
 * A world of block types held in a map, for tests without a server. Every position the map does not hold is air.
 * It is also the mining server of the effects, with one hand for every player.
 */
public final class FakeWorld implements BlockView, MiningServer {

    /** The lowest y inside the world. */
    public static final int MIN_Y = -64;
    /** The first y above the world. */
    public static final int MAX_Y = 320;
    /** The block types without collision. */
    static final Set<String> PASSABLE = Set.of("air", "vine", "torch");

    final Map<Pos, String> types = new HashMap<>();
    final Set<Pos> entities = new HashSet<>();
    final Set<Pos> unbreakable = new HashSet<>();
    final Set<Pos> wrongTool = new HashSet<>();
    final Set<Pos> placed = new HashSet<>();
    final Set<Pos> hanging = new HashSet<>();
    final Set<Long> unloaded = new HashSet<>();
    final Set<Long> unowned = new HashSet<>();
    final List<Pos> read = new ArrayList<>();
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

    /** The type at {@code pos}. */
    public String type(Pos pos) {
        return types.getOrDefault(pos, "air");
    }

    static long chunk(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    @Override
    public Cell cell(Pos pos, Predicate<String> candidate) {
        read.add(pos);
        if (pos.y() < MIN_Y || pos.y() >= MAX_Y) {
            return Cell.unread(Access.OUTSIDE);
        }
        long chunk = chunk(pos.chunkX(), pos.chunkZ());
        if (unowned.contains(chunk)) {
            return Cell.unread(Access.UNOWNED);
        }
        if (unloaded.contains(chunk)) {
            return Cell.unread(Access.UNLOADED);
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

        State state = new State("diamond_pickaxe", true, false, 1000, 1, 5);
        int reads;

        @Override
        public State read() {
            reads++;
            return state;
        }

        /** Wears the tool by one break. */
        void wear() {
            state = new State(state.type(), state.present(), state.unbreakable(),
                state.unbreakable() ? state.remaining() : state.remaining() - state.perBlock(), state.perBlock(),
                state.level());
        }
    }
}
