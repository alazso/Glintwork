package so.alaz.glintwork.api.event;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

/**
 * Glintwork is about to change an enchantment on an item. It fires on the thread that owns the item, after the rules
 * allowed the change and after any chance roll, before anything changes; a listener that cancels it keeps the item as
 * it is, and each subclass says what else a cancel does. Listen to a subclass: this class has no handler list.
 */
public abstract class EnchantmentItemEvent extends Event implements Cancellable {

    private final ChangeCause cause;
    private final @Nullable Player player;
    private final CommandSender applicant;
    private final @Nullable Plugin plugin;
    private final ItemStack item;
    private final String enchantment;
    private final boolean bypassed;
    private boolean cancelled;

    /**
     * For Glintwork, which fires the subclasses; an event another plugin fires changes nothing.
     *
     * @param cause what changes the item
     * @param player the player whose item changes, or {@code null}
     * @param applicant whose permissions the rules read
     * @param plugin the plugin that asks, for {@link ChangeCause#PLUGIN}, else {@code null}
     * @param item the item as it is now; the event keeps a copy
     * @param enchantment the id of the enchantment
     * @param bypassed whether the change passes a rule only by {@code glintwork.bypass.policy}
     */
    protected EnchantmentItemEvent(ChangeCause cause, @Nullable Player player, CommandSender applicant,
                                   @Nullable Plugin plugin, ItemStack item, String enchantment, boolean bypassed) {
        this.cause = cause;
        this.player = player;
        this.applicant = applicant;
        this.plugin = plugin;
        this.item = item.clone();
        this.enchantment = enchantment;
        this.bypassed = bypassed;
    }

    /** What changes the item. */
    public final ChangeCause getCause() {
        return cause;
    }

    /**
     * The player whose item changes: the one who uses the book, the blacksmith or the enchanting table, or whose held
     * item {@code /glintwork add} changes. For {@link ChangeCause#PLUGIN}, the applicant when it is a player, else
     * {@code null}.
     */
    public final @Nullable Player getPlayer() {
        return player;
    }

    /** Whose permissions the rules read: that player, the sender of the command, or the applicant of the plugin. */
    public final CommandSender getApplicant() {
        return applicant;
    }

    /** The plugin that asks, for {@link ChangeCause#PLUGIN}; {@code null} for every other cause. */
    public final @Nullable Plugin getPlugin() {
        return plugin;
    }

    /** A copy of the item before the change; changing the copy changes nothing. */
    public final ItemStack getItem() {
        return item.clone();
    }

    /** The id of the enchantment, such as {@code lifesteal}. */
    public final String getEnchantment() {
        return enchantment;
    }

    /** Whether the change passes a rule only because the applicant holds {@code glintwork.bypass.policy}. */
    public final boolean isBypassed() {
        return bypassed;
    }

    @Override
    public final boolean isCancelled() {
        return cancelled;
    }

    @Override
    public final void setCancelled(boolean cancel) {
        cancelled = cancel;
    }
}
