package so.alaz.glintwork.config;

/**
 * The limits of the engine.
 *
 * @param targets the entities one activation may act on
 * @param blocks the blocks one activation may change
 * @param mobs whether entities other than players use the enchantments on what they wear and hold
 * @param alliesPerPlayer the most allies one player has out, from every enchantment together
 * @param alliesPerChunk the most allies of every player together that were called from one square of 3 by 3 chunks
 */
public record EngineSettings(int targets, int blocks, boolean mobs, int alliesPerPlayer, int alliesPerChunk) {

    /** The settings of the shipped {@code config.yml}. */
    public static final EngineSettings DEFAULTS = new EngineSettings(16, 64, true, 16, 24);
}
