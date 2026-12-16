package so.alaz.glintwork.config;

/**
 * The settings of protection crystals.
 *
 * @param success the percent chance, 0 to 100, that a crystal protects the item it is used on. A crystal that
 *     fails is used up and leaves the item as it was
 * @param loseOnDeath whether a protected item loses its protection when a death keeps it
 */
public record ProtectionCrystalSettings(int success, boolean loseOnDeath) {

    /** The settings of the shipped {@code config.yml}. */
    public static final ProtectionCrystalSettings DEFAULTS = new ProtectionCrystalSettings(100, true);

    /**
     * Checks the percent.
     *
     * @throws IllegalArgumentException when the success percent is outside 0 to 100
     */
    public ProtectionCrystalSettings {
        if (success < 0 || success > 100) {
            throw new IllegalArgumentException("The success percent of a protection crystal lies within 0 to 100.");
        }
    }
}
