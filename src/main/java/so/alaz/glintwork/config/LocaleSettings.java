package so.alaz.glintwork.config;

/**
 * The language settings. They are read when the plugin starts.
 *
 * @param fallback the language of the console and of players whose language has no file, such as {@code en}
 * @param perPlayer whether a player gets messages in the language of the client when the lang folder has its file
 */
public record LocaleSettings(String fallback, boolean perPlayer) {

    /** The settings of the shipped {@code config.yml}. */
    public static final LocaleSettings DEFAULTS = new LocaleSettings("en", true);
}
