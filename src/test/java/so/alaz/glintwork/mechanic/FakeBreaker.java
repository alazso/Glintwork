package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.Protection;

/**
 * A protection that breaks the blocks of a {@link FakeWorld}, turning each into air and wearing the hand unless the
 * block breaks at once, unless a test set an answer for its position. Only {@link #breakBlock} is answered.
 */
final class FakeBreaker implements Protection {

    final FakeWorld world;
    final Map<Pos, String> refusals = new HashMap<>();
    final List<Pos> broken = new ArrayList<>();
    final List<Boolean> spared = new ArrayList<>();
    Runnable duringBreak = () -> { };

    FakeBreaker(FakeWorld world) {
        this.world = world;
    }

    @Override
    public Decision breakBlock(LivingEntity actor, Block block) {
        Pos pos = FakeWorld.pos(block);
        String refusal = refusals.get(pos);
        if (refusal != null) {
            return Decision.deny(Action.BREAK_BLOCK, refusal);
        }
        UUID id = actor.getUniqueId();
        boolean covered = Spared.covers(id);
        spared.add(covered);
        duringBreak.run();
        boolean instant = world.instant(pos);
        world.types.remove(pos);
        broken.add(pos);
        if (!covered && !instant) {
            world.hand.wear();
        }
        return Decision.allow(Action.BREAK_BLOCK);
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
    public Decision placeBlock(LivingEntity actor, Block block, BlockData data, @Nullable Use use) {
        throw new UnsupportedOperationException("placeBlock");
    }

    @Override
    public Decision modifyBlock(LivingEntity actor, Block block, BlockData data, Change change, @Nullable Use use) {
        throw new UnsupportedOperationException("modifyBlock");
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
