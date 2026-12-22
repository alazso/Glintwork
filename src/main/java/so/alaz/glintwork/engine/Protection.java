package so.alaz.glintwork.engine;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.WorldMatcher;

/**
 * Whether an activation may reach a block, or an entity other than the direct target of its trigger, answered per
 * action. Every method runs on the thread that owns the actor; a block, place or target another thread owns is
 * denied. A decision that is not allowed carries a reason for the explain command.
 *
 * <p>Breaking, placing, changing, damaging, setting on fire and spawning are performed by the check, through the
 * real event of the server, which is the check itself. Applying an effect, moving an entity, the attack of an ally
 * and flight are only answered, and the caller acts on an allowed answer.
 */
public interface Protection {

    /** The reason {@link #breakBlock} gives when the server's break did not break the block. */
    String BREAK_CANCELLED = "a plugin cancelled the break or the block cannot be broken here";
    /** The reason a place or an item use on a block by a player gives when a plugin cancelled the place event. */
    String PLACE_CANCELLED = "a plugin cancelled the place event";
    /** The reason a growth by a player gives when a plugin cancelled the grow event or the fertilize event. */
    String GROWTH_CANCELLED = "a plugin cancelled the growth";
    /** The reason a break, a place or a change of a block under spawn protection gives. */
    String SPAWN_PROTECTED = "the block is under spawn protection";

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
        /**
         * The server applied nothing and no rule, provider or plugin refused it, such as a damage during the hurt
         * cooldown, or one an enchantment cancelled with {@code damage_cancel}.
         */
        NO_EFFECT
    }

    /** The real event a change of a block fires for a player. */
    enum Change {
        /** An item used on the block, such as a hoe tilling: the place event, as the server fires it. */
        ITEM_USE,
        /** Growth, as bone meal causes it: the grow event and then the fertilize event with the player. */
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
     * What the place event of a player names for a place or an item use on a block.
     *
     * @param item the item the event carries as the item in hand
     * @param hand the hand the event names. An item from a hotbar slot that is not selected is named
     *     {@link EquipmentSlot#HAND} with {@code item} that item, so {@code getInventory().getItem(hand)} is then the
     *     item in the main hand, not {@code item}
     * @param against the block the event names as the block placed against
     */
    record Use(ItemStack item, EquipmentSlot hand, Block against) {

        /** Checks that every part is set. */
        public Use {
            Objects.requireNonNull(item, "item");
            Objects.requireNonNull(hand, "hand");
            Objects.requireNonNull(against, "against");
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
     * @param regions the regions, each the id of a region in any world or {@code <world>:<id>} for the region of
     *     that world, compared without regard to case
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
     * Deals {@code amount} as real damage that {@code actor} causes, as {@link #damage(LivingEntity, LivingEntity,
     * double, Location)} with no place.
     *
     * @return allowed only when the server dealt it; {@link Outcome#NO_EFFECT} when the server refused it before
     *     any event or an enchantment cancelled its event with {@code damage_cancel}
     */
    default Decision damage(LivingEntity actor, LivingEntity target, double amount) {
        return damage(actor, target, amount, null);
    }

    /**
     * Deals {@code amount} as real damage that {@code actor} causes. The action is {@link Action#DAMAGE_ENTITY}.
     * Denied without any event when {@code target} is a friend of {@code actor} or the relation check failed.
     *
     * @param from where the damage comes from, so the knockback points away from it; {@code null} for the position
     *     of {@code actor}
     * @return allowed only when the server dealt it; {@link Outcome#NO_EFFECT} when the server refused it before
     *     any event or an enchantment cancelled its event with {@code damage_cancel}, which the reason names
     */
    Decision damage(LivingEntity actor, LivingEntity target, double amount, @Nullable Location from);

    /**
     * Sets {@code target} on fire for at least {@code ticks} through the real combust event. The action is
     * {@link Action#APPLY_EFFECT}.
     *
     * @return allowed only when the event was not cancelled
     */
    Decision ignite(LivingEntity actor, LivingEntity target, int ticks);

    /**
     * Whether {@code actor} may give {@code target} an effect of an aura, which the items of {@code actor} give off
     * on their own, with no hit or event. The action is {@link Action#APPLY_EFFECT}. By default this is
     * {@link #allows} with that action.
     */
    default Decision aura(LivingEntity actor, LivingEntity target) {
        return allows(Action.APPLY_EFFECT, actor, target);
    }

    /**
     * Sets {@code target} on fire for at least {@code ticks} for an aura of {@code actor}, through the real combust
     * event. The action is {@link Action#APPLY_EFFECT}. By default this is {@link #ignite}.
     *
     * @return allowed only when the event was not cancelled
     */
    default Decision burn(LivingEntity actor, LivingEntity target, int ticks) {
        return ignite(actor, target, ticks);
    }

    /**
     * Whether an ally that {@code owner} summoned may attack {@code target}, a player or a mob that is not hostile.
     * The action is {@link Action#DAMAGE_ENTITY}, and a denial is held as long as an aura's.
     */
    Decision allyAttack(LivingEntity owner, LivingEntity target);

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
     * Places {@code data} into the replaceable {@code block}, as {@link #placeBlock(LivingEntity, Block, BlockData,
     * Use)} with no use: the place event of a player names an item of the placed block in the main hand, placed
     * against the block below.
     *
     * @return allowed only when the place stood
     */
    default Decision placeBlock(LivingEntity actor, Block block, BlockData data) {
        return placeBlock(actor, block, data, null);
    }

    /**
     * Places {@code data} into the replaceable {@code block}, through the place event for a player and the change
     * event of the entity for any other actor. The place event goes in unbuildable for a block under spawn
     * protection, as the server's does, so a plugin may still allow it. An allowed block is the block the listeners
     * left.
     *
     * @param use what the place event of a player names; {@code null} for an item of the placed block in the main
     *     hand, placed against the block below. Another actor's event names no item
     * @return allowed only when the place stood; denied with {@link #SPAWN_PROTECTED} when the place event came out
     *     unbuildable as it went in and no plugin cancelled it, and with {@link #PLACE_CANCELLED} when a plugin
     *     cancelled it or made it unbuildable
     */
    Decision placeBlock(LivingEntity actor, Block block, BlockData data, @Nullable Use use);

    /**
     * Changes {@code block} to {@code data}, as {@link #modifyBlock(LivingEntity, Block, BlockData, Change, Use)}
     * with no use.
     *
     * @return allowed only when the change stood
     */
    default Decision modifyBlock(LivingEntity actor, Block block, BlockData data, Change change) {
        return modifyBlock(actor, block, data, change, null);
    }

    /**
     * Changes {@code block} to {@code data}, firing the event of {@code change} for a player, or the change event of
     * the entity for any other actor. An item use follows {@link #placeBlock(LivingEntity, Block, BlockData, Use)},
     * its reasons included. A growth fires the grow event and then the fertilize event with one state, so a grow
     * listener's change reaches the fertilize event, and applies the states the fertilize event leaves; a cancel of
     * either is denied with {@link #GROWTH_CANCELLED}, and a block under spawn protection is denied with
     * {@link #SPAWN_PROTECTED} before any event.
     *
     * @param use what the place event of an item use by a player names; {@code null} for an item of the new block in
     *     the main hand, placed against the block below. A growth and another actor's event name no item
     * @return allowed only when the change stood; for a growth the block then holds what the fertilize event left,
     *     which may be the block as it was
     */
    Decision modifyBlock(LivingEntity actor, Block block, BlockData data, Change change, @Nullable Use use);

    /**
     * Spawns an entity of {@code type} at {@code place}, without the random traits the server gives a mob it spawns:
     * it is no baby, wears and holds nothing, rides nothing and has the plain attributes of its kind.
     *
     * @param setup runs on the entity before it is in the world and before the spawn event
     * @return the decision, and the entity when it was allowed
     */
    <T extends LivingEntity> Spawned<T> spawn(LivingEntity actor, Location place, Class<T> type,
                                              Consumer<? super T> setup);

    /**
     * Whether {@code actor} may fly at {@code place}: the world is one of the area, or a region at the place is one of
     * the area. Only a player flies.
     */
    Decision allowsFlight(LivingEntity actor, Location place, FlightArea area);
}
