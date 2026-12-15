package so.alaz.glintwork.config;

/**
 * The settings of lost books.
 *
 * @param sound whether opening a lost book plays a sound to the player
 * @param firework whether opening a lost book sets off a firework above the player
 */
public record LostBookSettings(boolean sound, boolean firework) {

    /** The settings of the shipped {@code config.yml}. */
    public static final LostBookSettings DEFAULTS = new LostBookSettings(true, false);
}
