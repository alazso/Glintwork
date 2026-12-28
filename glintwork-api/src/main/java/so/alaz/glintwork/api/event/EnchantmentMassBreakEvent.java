package so.alaz.glintwork.api.event;

import java.util.List;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * An enchantment is about to break more blocks around one a player mined: the effects {@code area_break},
 * {@code vein_break}, {@code tree_break} and {@code crop_break}, which the shipped Blast, VeinMiner, TreeFeller and
 * Harvester use. A cancel breaks none of them: the mined block breaks as the server decided, the tool does not wear
 * for the others, and when no other effect of the activation changed anything its cooldown is given back. Each block
 * that does break fires the server's {@code BlockBreakEvent} as any break does, and a cancel of one ends the run at
 * that block. Fires on the thread that owns the mined block.
 */
public final class EnchantmentMassBreakEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final Block block;
    private final String enchantment;
    private final int level;
    private final String effect;
    private final List<Block> blocks;
    private boolean cancelled;

    /**
     * For Glintwork, which fires it; an event another plugin fires changes nothing.
     *
     * @param player the player who mined the block
     * @param block the block the player mined
     * @param enchantment the id of the enchantment
     * @param level the level it acts at
     * @param effect the effect as definition files name it
     * @param blocks the blocks it is about to break, in order, without the mined block; the event keeps a copy
     */
    public EnchantmentMassBreakEvent(Player player, Block block, String enchantment, int level, String effect,
                                     List<Block> blocks) {
        this.player = player;
        this.block = block;
        this.enchantment = enchantment;
        this.level = level;
        this.effect = effect;
        this.blocks = List.copyOf(blocks);
    }

    /** The player who mined the block. */
    public Player getPlayer() {
        return player;
    }

    /** The block the player mined; its own break goes ahead whatever the listener does. */
    public Block getBlock() {
        return block;
    }

    /** The id of the enchantment, such as {@code veinminer}. */
    public String getEnchantment() {
        return enchantment;
    }

    /** The level it acts at. */
    public int getLevel() {
        return level;
    }

    /** The effect as definition files name it, such as {@code vein_break}. */
    public String getEffect() {
        return effect;
    }

    /**
     * The blocks it is about to break, in the order it breaks them, without the mined block. Unmodifiable. A block of
     * the list may still not break: protection may refuse it, it may have changed, the tool may wear out, or the
     * limits of the server may be reached first.
     */
    public List<Block> getBlocks() {
        return blocks;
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
