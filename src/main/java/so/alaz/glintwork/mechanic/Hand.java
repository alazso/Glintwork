package so.alaz.glintwork.mechanic;

/** The tool in the main hand of one player, read again before each extra block. */
public interface Hand {

    /**
     * The tool as it is now.
     *
     * @param type the id of the item type
     * @param present whether the hand holds an item
     * @param unbreakable whether the item cannot take damage
     * @param remaining the damage the item takes before it breaks, {@link Integer#MAX_VALUE} for one that has no
     *     durability
     * @param perBlock the damage one mined block deals to it, 0 for an item that is not a tool
     * @param level the highest level of the enchantment of the activation on the item, 0 when it has none
     */
    record State(String type, boolean present, boolean unbreakable, int remaining, int perBlock, int level) {
    }

    /** Reads the tool. */
    State read();
}
