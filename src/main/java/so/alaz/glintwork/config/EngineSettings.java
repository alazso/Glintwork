package so.alaz.glintwork.config;

/**
 * The limits of the engine.
 *
 * @param targets the entities one activation may act on
 * @param blocks the blocks one activation may change
 * @param mobs whether entities other than players use the enchantments on what they wear and hold
 */
public record EngineSettings(int targets, int blocks, boolean mobs) {

    /** The settings of the shipped {@code config.yml}. */
    public static final EngineSettings DEFAULTS = new EngineSettings(16, 64, true);
}
