package so.alaz.glintwork.api.event;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

/**
 * Glintwork is about to put an enchantment the item does not store on it. A cancel, by cause: for
 * {@link ChangeCause#BOOK} the item does not change, the book is not used up, and Glintwork says nothing; for
 * {@link ChangeCause#BLACKSMITH} the combination takes nothing and the player is told; for
 * {@link ChangeCause#ENCHANTING_TABLE} the vanilla enchant goes ahead without it and no book is given in its place;
 * for {@link ChangeCause#COMMAND} the sender is told; for {@link ChangeCause#PLUGIN} the change ends
 * {@link so.alaz.glintwork.api.ChangeStatus#CANCELLED}.
 */
public final class EnchantmentApplyEvent extends EnchantmentItemEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int level;

    /**
     * For Glintwork; see {@link EnchantmentItemEvent}.
     *
     * @param level the level the enchantment is about to have
     */
    public EnchantmentApplyEvent(ChangeCause cause, @Nullable Player player, CommandSender applicant,
                                 @Nullable Plugin plugin, ItemStack item, String enchantment, int level,
                                 boolean bypassed) {
        super(cause, player, applicant, plugin, item, enchantment, bypassed);
        this.level = level;
    }

    /** The level the enchantment is about to have. */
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
