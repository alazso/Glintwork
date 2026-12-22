package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Protection;

/**
 * A protection that places and changes the blocks of a {@link FakeWorld}, firing a stand-in for the server's event
 * that runs {@link #listener}. A test may refuse a position before any event, cancel its event, or leave its place
 * event unbuildable, as spawn protection does. A growth applies the age {@link #fertilize} leaves, none when it
 * gives a negative age. Only places and changes of blocks are answered.
 */
final class FakePlacer implements Protection {

    /**
     * One place or change asked for.
     *
     * @param pos where
     * @param type the id of the type of the block asked for
     * @param age its age
     * @param change the event of a change, {@code null} for a place
     * @param use what the place event names, {@code null} for none
     */
    record Call(Pos pos, String type, int age, @Nullable Change change, @Nullable Use use) {
    }

    private static final Map<String, Integer> MAXIMUM = Map.of("wheat", 7, "carrots", 7, "potatoes", 7, "beetroots",
        3, "nether_wart", 3, "melon_stem", 7, "pumpkin_stem", 7, "sweet_berry_bush", 3, "torchflower_crop", 1,
        "pitcher_crop", 4);

    final FakeWorld world;
    final List<Call> calls = new ArrayList<>();
    final Map<Pos, String> refusals = new HashMap<>();
    final Set<Pos> cancels = new HashSet<>();
    final Set<Pos> unbuildable = new HashSet<>();
    Consumer<Pos> listener = pos -> { };
    IntUnaryOperator fertilize = age -> age;

    FakePlacer(FakeWorld world) {
        this.world = world;
    }

    @Override
    public Decision placeBlock(LivingEntity actor, Block block, BlockData data, @Nullable Use use) {
        return change(Action.PLACE_BLOCK, block, data, null, use);
    }

    @Override
    public Decision modifyBlock(LivingEntity actor, Block block, BlockData data, Change change, @Nullable Use use) {
        return change(Action.MODIFY_BLOCK, block, data, change, use);
    }

    private Decision change(Action action, Block block, BlockData data, @Nullable Change change, @Nullable Use use) {
        Pos pos = FakeWorld.pos(block);
        FakeData asked = FakeData.of(data);
        calls.add(new Call(pos, asked.type(), asked.age(), change, use));
        String refusal = refusals.get(pos);
        if (refusal != null) {
            return Decision.deny(action, refusal);
        }
        listener.accept(pos);
        if (cancels.contains(pos)) {
            return Decision.deny(action, change == Change.GROWTH ? GROWTH_CANCELLED : PLACE_CANCELLED);
        }
        if (unbuildable.contains(pos)) {
            return Decision.deny(action, SPAWN_PROTECTED);
        }
        if (change == Change.GROWTH) {
            int age = fertilize.applyAsInt(asked.age());
            Crops.Crop crop = world.crop(pos);
            if (age >= 0 && crop != null) {
                world.crop(pos, crop.type(), age, crop.maximum());
            }
        } else if (MAXIMUM.containsKey(asked.type())) {
            world.crop(pos, asked.type(), asked.age(), MAXIMUM.get(asked.type()));
        } else {
            world.set(pos, asked.type());
        }
        return Decision.allow(action);
    }

    @Override
    public Decision breakBlock(LivingEntity actor, Block block) {
        throw new UnsupportedOperationException("breakBlock");
    }

    @Override
    public Decision allows(Action action, LivingEntity actor, LivingEntity target) {
        throw new UnsupportedOperationException("allows");
    }

    @Override
    public Decision damage(LivingEntity actor, LivingEntity target, double amount, @Nullable Location from) {
        throw new UnsupportedOperationException("damage");
    }

    @Override
    public Decision ignite(LivingEntity actor, LivingEntity target, int ticks) {
        throw new UnsupportedOperationException("ignite");
    }

    @Override
    public Decision allyAttack(LivingEntity owner, LivingEntity target) {
        throw new UnsupportedOperationException("allyAttack");
    }

    @Override
    public <T extends LivingEntity> Spawned<T> spawn(LivingEntity actor, Location place, Class<T> type,
                                                     Consumer<? super T> setup) {
        throw new UnsupportedOperationException("spawn");
    }

    @Override
    public Decision allowsFlight(LivingEntity actor, Location place, FlightArea area) {
        throw new UnsupportedOperationException("allowsFlight");
    }
}
