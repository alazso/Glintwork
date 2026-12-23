package so.alaz.glintwork.config;

/**
 * The switches the import from another plugin sets.
 *
 * @param ceAliases whether the command names of CrazyEnchantments run Glintwork commands
 */
public record ImportSettings(boolean ceAliases) {

    /** The shipped settings. */
    public static final ImportSettings DEFAULTS = new ImportSettings(false);
}
