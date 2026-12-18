package so.alaz.glintwork.engine;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.WorldMatcher;

/**
 * Whether an activation may reach a block, or an entity other than the direct target of its trigger, answered per
 * action. Every method runs on the thread that owns the actor; a block, place or target another thread owns is
 * denied. A decision that is not allowed carries a reason for the explain command.
 *
 * <p>Breaking, placing, changing, damaging, setting on fire and spawning are performed by the check, through the
 * real event of the server, which is the check itself. Applying an effect, moving an entity and flight are only
 * answered, and the caller acts on an allowed answer.
 */
public interface Protection {

    /** The reason {@link #breakBlock} gives when the server's break did not break the block. */
    String BREAK_CANCELLED = "a plugin cancelled the break or the block cannot be broken here";

    /** What an effect does to a block or to an entity other than the direct target. */
    enum Action {
        /** Breaks a block. */
        BREAK_BLOCK,
        /** Places a block where there was a replaceable one. */
        PLACE_BLOCK,
        /** Changes a block, such as tilling or growing it. */
        MODIFY_BLOCK,
        /** Deals damage. */
        DAMAGE_ENTITY,
        /** Gives a potion effect, removes one, or sets on fire. */
        APPLY_EFFECT,
        /** Pushes, pulls or throws. */
        MOVE_ENTITY,
        /** Spawns an entity. */
        SPAWN_ENTITY,
        /** Lets a player fly. */
        ALLOW_FLIGHT
    }

    /** How an action ended. */
    enum Outcome {
        /** It may happen, or it happened for an action that is performed. */
        ALLOWED,
        /** A rule, a provider or a plugin's cancel stopped it. */
        DENIED,
        /** The server applied nothing without any cancel, such as a damage during the hurt cooldown. */
        NO_EFFECT
    }

    /** The real event a change of a block fires for a player. */
    enum Change {
        /** An item used on the block, such as a hoe tilling: the place event, as the server fires it. */
        ITEM_USE,
        /** Growth, as bone meal causes it: the fertilize event with the player. */
        GROWTH
    }

    /**
     * The answer for one action.
     *
     * @param action what was asked
     * @param outcome how it ended
     * @param reason why it did not happen, as a clause that fits after a colon; empty when allowed
     */
    record Decision(Action action, Outcome outcome, String reason) {

        /** Checks that every part is set. */
        public Decision {
            Objects.requireNonNull(action, "action");
            Objects.requireNonNull(outcome, "outcome");
            Objects.requireNonNull(reason, "reason");
        }

        /** {@code action} may happen, or happened. */
        public static Decision allow(Action action) {
            return new Decision(action, Outcome.ALLOWED, "");
        }

        /** {@code action} was stopped for {@code reason}. */
        public static Decision deny(Action action, String reason) {
            return new Decision(action, Outcome.DENIED, reason);
        }

        /** The server applied nothing of {@code action}, for {@code reason}, and nothing cancelled it. */
        public static Decision noEffect(Action action, String reason) {
            return new Decision(action, Outcome.NO_EFFECT, reason);
        }

        /** Whether the action may happen, or happened. */
        public boolean allowed() {
            return outcome == Outcome.ALLOWED;
        }
    }

    /**
     * A spawn and the entity it made.
     *
     * @param decision the answer for the spawn
     * @param entity the entity, {@code null} unless the spawn was allowed
     * @param <T> the type of the entity
     */
    record Spawned<T extends LivingEntity>(Decision decision, @Nullable T entity) {
    }

    /**
     * Where flight is allowed.
     *
     * @param worlds the worlds, or {@code null} for none
     * @param regions the ids of the regions, compared without regard to case
     */
    record FlightArea(@Nullable WorldMatcher worlds, List<String> regions) {

        /** Copies the regions. */
        public FlightArea {
            regions = List.copyOf(regions);
        }
    }

    /**
     * Whether {@code actor} may apply an effect to {@code target}, or move it.
     *
     * @param action {@link Action#APPLY_EFFECT} or {@link Action#MOVE_ENTITY}
     * @throws IllegalArgumentException when {@code action} is another action
     */
    Decision allows(Action action, LivingEntity actor, LivingEntity target);

    /**
     * Deals {@code amount} as real damage that {@code actor} causes. The action is {@link Action#DAMAGE_ENTITY}.
     * Denied without any event when {@code target} is a friend of {@code actor} or the relation check failed.
     *
     * @return allowed only when the server dealt it; {@link Outcome#NO_EFFECT} when the server refused it before
     *     any event
     */
    Decision damage(LivingEntity actor, LivingEntity target, double amount);

    /**
     * Sets {@code target} on fire for at least {@code ticks} through the real combust event. The action is
     * {@link Action#APPLY_EFFECT}.
     *
     * @return allowed only when the event was not cancelled
     */
    Decision ignite(LivingEntity actor, LivingEntity target, int ticks);

    /**
     * Breaks {@code block} through the break path of the player. Only a player breaks blocks. A block in a chunk
     * that is not loaded, a block on the edge of its chunk next to a chunk that is not loaded or that another thread
     * owns, air, a block that cannot be broken, a block that holds a block entity, a player in
     * adventure or spectator mode, and a place where the region plugin denies building are refused before any
     * event. Every other block is broken through the server's own break, which fires the break and drop events
     * that other plugins can cancel; that refusal has the reason {@link #BREAK_CANCELLED}.
     *
     * @return allowed only when the block broke
     */
    Decision breakBlock(LivingEntity actor, Block block);

    /**
     * Places {@code data} into the replaceable {@code block}.
     *
     * @return allowed only when it stays placed
     */
    Decision placeBlock(LivingEntity actor, Block block, BlockData data);

    /**
     * Changes {@code block} to {@code data}, firing the event of {@code change} for a player, or the change event of
     * the entity for any other actor.
     *
     * @return allowed only when the block changed
     */
    Decision modifyBlock(LivingEntity actor, Block block, BlockData data, Change change);

    /**
     * Spawns an entity of {@code type} at {@code place}.
     *
     * @param setup runs on the entity before the spawn event
     * @return the decision, and the entity when it was allowed
     */
    <T extends LivingEntity> Spawned<T> spawn(LivingEntity actor, Location place, Class<T> type,
                                              Consumer<? super T> setup);

    /** Whether {@code actor} may fly at {@code place}. Only a player flies. */
    Decision allowsFlight(LivingEntity actor, Location place, FlightArea area);
}
