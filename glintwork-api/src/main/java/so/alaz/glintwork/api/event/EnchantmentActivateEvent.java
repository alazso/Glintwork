package so.alaz.glintwork.api.event;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.EquipmentSlot;
import org.jspecify.annotations.Nullable;

/**
 * An enchantment is about to act for a trigger, such as a hit or a mined block: its conditions held, its cooldown had
 * run out and its chance roll passed, and none of its effects has run. A cancel keeps every effect from running,
 * starts no cooldown and gives back the turn of a projectile; {@code /glintwork explain} shows the attempt as
 * cancelled by a plugin. Fires on the thread of the trigger's event, which on Folia is the thread that owns the
 * actor. Effects that act while an item is worn, such as a potion effect, and flight do not fire it.
 *
 * <p>What a listener sets off, such as damage it deals, counts as caused by the enchantment: an enchantment answers
 * it only when its trigger has {@code on-generated: true}, as for the damage of an effect.
 */
public final class EnchantmentActivateEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity actor;
    private final String enchantment;
    private final int level;
    private final String trigger;
    private final @Nullable EquipmentSlot slot;
    private final @Nullable Event cause;
    private final boolean generated;
    private boolean cancelled;

    /**
     * For Glintwork, which fires it; an event another plugin fires changes nothing.
     *
     * @param actor the entity whose item holds the enchantment, or who shot the projectile that carries it
     * @param enchantment the id of the enchantment
     * @param level the level it acts at
     * @param trigger the trigger as definition files name it
     * @param slot the slot of the item that holds it, or {@code null} for a projectile
     * @param cause the server event the trigger answers, or {@code null} for a trigger without one
     * @param generated whether an event another enchantment caused set it off
     */
    public EnchantmentActivateEvent(LivingEntity actor, String enchantment, int level, String trigger,
                                    @Nullable EquipmentSlot slot, @Nullable Event cause, boolean generated) {
        this.actor = actor;
        this.enchantment = enchantment;
        this.level = level;
        this.trigger = trigger;
        this.slot = slot;
        this.cause = cause;
        this.generated = generated;
    }

    /** The entity whose item holds the enchantment, or who shot the projectile that carries it. */
    public LivingEntity getActor() {
        return actor;
    }

    /** The id of the enchantment, such as {@code lifesteal}. */
    public String getEnchantment() {
        return enchantment;
    }

    /**
     * The level it acts at: the highest the actor's items hold, or, for the enchantments a projectile carries, the
     * level the projectile carries from its launch.
     */
    public int getLevel() {
        return level;
    }

    /** The trigger as definition files name it, such as {@code melee_hit}, {@code block_mined} or {@code interval}. */
    public String getTrigger() {
        return trigger;
    }

    /**
     * The slot of the item that holds it, or {@code null} for the enchantments a projectile carries when it hits or
     * reaches a friend.
     */
    public @Nullable EquipmentSlot getSlot() {
        return slot;
    }

    /**
     * The server event the trigger answers, such as the {@code EntityDamageByEntityEvent} of {@code melee_hit}, or
     * {@code null} for a trigger without one, such as {@code interval}.
     */
    public @Nullable Event getCause() {
        return cause;
    }

    /** Whether an event another enchantment caused set it off, such as the damage of an aura. */
    public boolean isGenerated() {
        return generated;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    /** The listeners of this event. */
    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
