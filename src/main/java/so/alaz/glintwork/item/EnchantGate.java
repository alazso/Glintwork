package so.alaz.glintwork.item;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

/**
 * Asks the plugins on the server whether an item may change. Each method answers {@code true} when the change may go
 * ahead, and runs on the thread that owns the item. {@link #OPEN} lets every change go ahead.
 */
public interface EnchantGate {

    /** Lets every change go ahead. */
    EnchantGate OPEN = new EnchantGate() {
        @Override
        public boolean apply(Origin origin, Applicant applicant, ItemStack item, String enchantment, int level,
                             boolean bypassed) {
            return true;
        }

        @Override
        public boolean upgrade(Origin origin, Applicant applicant, ItemStack item, String enchantment, int from,
                               int to, boolean bypassed) {
            return true;
        }

        @Override
        public boolean destroy(Origin origin, Applicant applicant, ItemStack item, String enchantment, int level,
                               Loss loss, @Nullable Loss shielded) {
            return true;
        }
    };

    /**
     * Whether {@code enchantment}, which {@code item} does not hold, may go on it at {@code level}.
     *
     * @param bypassed whether the change passes a rule only by the bypass permission
     */
    boolean apply(Origin origin, Applicant applicant, ItemStack item, String enchantment, int level,
                  boolean bypassed);

    /**
     * Whether {@code enchantment} on {@code item} may change from level {@code from} to {@code to}.
     *
     * @param bypassed whether the change passes a rule only by the bypass permission
     */
    boolean upgrade(Origin origin, Applicant applicant, ItemStack item, String enchantment, int from, int to,
                    boolean bypassed);

    /**
     * Whether a failed book of {@code enchantment} at {@code level} may cost {@code item} what {@code loss} says.
     *
     * @param shielded for {@link Loss#WHITE_SCROLL}, the loss the scroll stands in for, {@link Loss#ITEM} or
     *     {@link Loss#ENCHANTMENT}; else {@code null}
     */
    boolean destroy(Origin origin, Applicant applicant, ItemStack item, String enchantment, int level, Loss loss,
                    @Nullable Loss shielded);

    /** What changes an item. */
    enum Route {
        /** A book clicked onto the item. */
        BOOK,
        /** Two items combined at the blacksmith. */
        BLACKSMITH,
        /** The enchanting table, beside its vanilla enchantments. */
        ENCHANTING_TABLE,
        /** {@code /glintwork add}. */
        COMMAND,
        /** A plugin through the API. */
        PLUGIN
    }

    /** What a failed book costs. */
    enum Loss {
        /** The item. */
        ITEM,
        /** The enchantment the book was to raise. */
        ENCHANTMENT,
        /** One place of the enchantment limit. */
        SLOT,
        /** The white scroll that protects the item. */
        WHITE_SCROLL
    }

    /**
     * Where a change comes from.
     *
     * @param route what changes the item
     * @param holder the player whose item changes, or {@code null}
     * @param plugin the plugin that asks, for {@link Route#PLUGIN}, else {@code null}
     */
    record Origin(Route route, @Nullable Player holder, @Nullable Plugin plugin) {

        /** {@code route} for the item of {@code applicant}'s own sender when it is a player. */
        public static Origin of(Route route, Applicant applicant) {
            return new Origin(route, applicant.sender() instanceof Player player ? player : null, null);
        }
    }
}
