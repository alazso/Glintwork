package so.alaz.glintwork.api.event;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

/**
 * Glintwork is about to change the level of an enchantment the item stores. A book and the blacksmith raise it;
 * {@code /glintwork add} and {@link so.alaz.glintwork.api.Glintwork#apply} set the level they are given, which may be
 * lower. The enchanting table only adds, so it never fires this event. A cancel does what it does for
 * {@link EnchantmentApplyEvent}.
 */
public final class EnchantmentUpgradeEvent extends EnchantmentItemEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int previousLevel;
    private final int level;

    /**
     * For Glintwork; see {@link EnchantmentItemEvent}.
     *
     * @param previousLevel the level the item stores now
     * @param level the level the enchantment is about to have
     */
    public EnchantmentUpgradeEvent(ChangeCause cause, @Nullable Player player, CommandSender applicant,
                                   @Nullable Plugin plugin, ItemStack item, String enchantment, int previousLevel,
                                   int level, boolean bypassed) {
        super(cause, player, applicant, plugin, item, enchantment, bypassed);
        this.previousLevel = previousLevel;
        this.level = level;
    }

    /** The level the item stores now. */
    public int getPreviousLevel() {
        return previousLevel;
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
