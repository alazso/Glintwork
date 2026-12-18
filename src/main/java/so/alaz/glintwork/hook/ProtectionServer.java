package so.alaz.glintwork.hook;

import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.Protection;

/**
 * What the protection check reads from the server and does to it. Every method that touches an entity, a block or a
 * place runs on the thread that owns it.
 */
public interface ProtectionServer {

    /** What became of a damage. */
    enum Dealt {
        /** The server dealt it. */
        DEALT,
        /** A plugin cancelled its event. */
        CANCELLED,
        /** The server refused it before any event. */
        REFUSED
    }

    /**
     * What the check reads about a block before it changes it.
     *
     * @param sameWorld whether the block is in the world of the player; true without a player
     * @param insideBorder whether the block is inside the world border
     * @param spawnProtected whether spawn protection covers the block for the player; false without one
     * @param replaceable whether the server places a block into it
     * @param blockEntity whether the block holds a block entity, such as a chest
     * @param mayBuild whether the game mode of the player lets it place and change blocks, which adventure and
     *     spectator mode do not; true without a player
     * @param mobGriefing whether the mob griefing game rule of the world of the block is on; true with a player
     * @param air whether there is no block, only air
     * @param unbreakable whether the block type has a hardness below 0, as bedrock has
     */
    record BlockFacts(boolean sameWorld, boolean insideBorder, boolean spawnProtected, boolean replaceable,
                      boolean blockEntity, boolean mayBuild, boolean mobGriefing, boolean air, boolean unbreakable) {
    }

    /** Whether the calling thread owns {@code entity}. Callable from any thread. */
    boolean owned(Entity entity);

    /** Whether the calling thread owns {@code block}. Callable from any thread. */
    boolean owned(Block block);

    /** Whether the calling thread owns {@code place}. Callable from any thread. */
    boolean owned(Location place);

    /**
     * Whether the chunk of {@code block} is loaded and, when the block lies on the edge of its chunk, the chunk across
     * each such edge is owned by the calling thread and loaded, since a break updates the blocks around it. Loads
     * nothing. Runs on the thread that owns the block.
     */
    boolean loaded(Block block);

    /** Whether {@code entity} is dead or no longer valid. */
    boolean gone(LivingEntity entity);

    /** What the vanilla rules read about {@code actor} affecting {@code target}. */
    VanillaRules.Facts facts(LivingEntity actor, LivingEntity target);

    /** Fires the probe of {@code actor} on {@code target}; {@code true} when no plugin cancelled it. */
    boolean probe(LivingEntity actor, LivingEntity target);

    /** Deals {@code amount} as real damage from {@code actor}. */
    Dealt damage(LivingEntity actor, LivingEntity target, double amount);

    /** Sets {@code target} on fire through the combust event of {@code actor}; {@code false} when cancelled. */
    boolean ignite(LivingEntity actor, LivingEntity target, int ticks);

    /** What the check reads about {@code block}, for {@code player} or for no player. */
    BlockFacts block(Block block, @Nullable Player player);

    /** Breaks {@code block} as {@code player} breaks it; {@code false} when it did not break. */
    boolean breakBlock(Player player, Block block);

    /**
     * Places {@code data} into {@code block} through the place event for a player, or the change event of the entity
     * for another actor; {@code false} when it was cancelled.
     *
     * @param canBuild what the server would pass into the place event
     */
    boolean placeBlock(LivingEntity actor, Block block, BlockData data, boolean canBuild);

    /**
     * Changes {@code block} to {@code data} through the event of {@code change} for a player, or the change event of
     * the entity for another actor; {@code false} when it was cancelled.
     *
     * @param canBuild what the server would pass into the place event
     */
    boolean modifyBlock(LivingEntity actor, Block block, BlockData data, Protection.Change change, boolean canBuild);

    /** Spawns an entity of {@code type}; {@code null} when the spawn was cancelled. */
    <T extends LivingEntity> @Nullable T spawn(Location place, Class<T> type, Consumer<? super T> setup);

    /** The name of the world of {@code place}, empty when it has none. */
    String worldName(Location place);

    /** The name of the plugin of each handler of the damage event at HIGH priority, in the order they run. */
    List<String> damageListenersAtHigh();
}
