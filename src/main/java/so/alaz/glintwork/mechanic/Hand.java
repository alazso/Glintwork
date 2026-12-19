package so.alaz.glintwork.mechanic;

/** The tool in the main hand of one player, read again before each extra block. */
public interface Hand {

    /**
     * The tool as it is now.
     *
     * @param present whether the hand holds an item
     * @param same whether the main hand holds, in the hotbar slot it had when this hand was made, the item it held
     *     then, its damage aside
     * @param unbreakable whether the item cannot take damage
     * @param remaining the damage the item takes before it breaks, {@link Integer#MAX_VALUE} for one that has no
     *     durability
     * @param perBlock the damage one mined block deals to it, 0 for an item that is not a tool
     * @param level the highest level of the enchantment of the activation on the item, 0 when it has none
     */
    record State(boolean present, boolean same, boolean unbreakable, int remaining, int perBlock, int level) {
    }

    /** Reads the tool. */
    State read();
}
