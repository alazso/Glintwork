package so.alaz.glintwork.api.event;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A book failed, and is about to cost the item: destroy it, take off it the enchantment the book was to raise, take
 * one place of its enchantment limit, or use up the white scroll that protects it from the first two. Fires for
 * {@link ChangeCause#BOOK} only. A failed book that costs the item nothing fires nothing. A cancel keeps the item,
 * its enchantments, its places and its white scroll; the book is still used up, as a plain failure, and the player
 * reads that the book failed.
 */
public final class EnchantmentDestroyEvent extends EnchantmentItemEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int level;
    private final DestroyLoss loss;
    private final @Nullable DestroyLoss protectedLoss;

    /**
     * For Glintwork; see {@link EnchantmentItemEvent}.
     *
     * @param level the level of the book
     * @param loss what the failure is about to cost
     * @param protectedLoss for {@link DestroyLoss#WHITE_SCROLL}, the loss the scroll stands in for, else
     *     {@code null}
     */
    public EnchantmentDestroyEvent(ChangeCause cause, @Nullable Player player, CommandSender applicant,
                                   ItemStack item, String enchantment, int level, DestroyLoss loss,
                                   @Nullable DestroyLoss protectedLoss) {
        super(cause, player, applicant, null, item, enchantment, false);
        this.level = level;
        this.loss = loss;
        this.protectedLoss = protectedLoss;
    }

    /** What the failure is about to cost. */
    public DestroyLoss getLoss() {
        return loss;
    }

    /**
     * For {@link DestroyLoss#WHITE_SCROLL}, what the scroll protects the item from: {@link DestroyLoss#ITEM} or
     * {@link DestroyLoss#ENCHANTMENT}. {@code null} for every other loss.
     */
    public @Nullable DestroyLoss getProtectedLoss() {
        return protectedLoss;
    }

    /** The level of the book. */
    public int getLevel() {
        return level;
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
