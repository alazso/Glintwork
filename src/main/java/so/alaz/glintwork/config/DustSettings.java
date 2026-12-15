package so.alaz.glintwork.config;

/**
 * The settings of dust. The three shares decide what an opened mystery dust becomes: each outcome has its share
 * of their sum.
 *
 * @param success the share of mystery dusts that become a success dust, 0 or more
 * @param destroy the share of mystery dusts that become a destroy dust, 0 or more
 * @param failed the share of mystery dusts that become a failed dust, 0 or more
 * @param lowest the lowest percent of the dust a mystery dust becomes, 1 to 100. A mystery dust with a lower
 *     percent becomes a dust of its own percent
 */
public record DustSettings(int success, int destroy, int failed, int lowest) {

    /** The settings of the shipped {@code config.yml}. */
    public static final DustSettings DEFAULTS = new DustSettings(40, 40, 20, 1);

    /**
     * Checks the shares and the lowest percent.
     *
     * @throws IllegalArgumentException when a share is under 0, every share is 0 or the lowest percent is outside
     *     1 to 100
     */
    public DustSettings {
        if (success < 0 || destroy < 0 || failed < 0 || (long) success + destroy + failed < 1
            || (long) success + destroy + failed > Integer.MAX_VALUE || lowest < 1 || lowest > 100) {
            throw new IllegalArgumentException("The shares are 0 or more with one above 0, and the lowest percent is"
                + " from 1 to 100.");
        }
    }
}
