package so.alaz.glintwork.editor;

import java.util.regex.Pattern;

/** A key of a definition file that the editor sets. */
public enum DefinitionKey {

    /** {@code max-level}, a whole number from 1 to 255. */
    MAX_LEVEL("max-level"),

    /** {@code groups}, the item groups the enchantment goes on. */
    GROUPS("groups"),

    /** {@code categories}, the categories the enchantment belongs to. */
    CATEGORIES("categories"),
    /** {@code chance}, the chance of each entry of {@code triggers}, at {@code triggers[n].chance}. */
    CHANCE("chance");

    private static final Pattern CHANCE_PATH = Pattern.compile("triggers\\[\\d+]\\.chance(\\..*)?");

    private final String key;

    DefinitionKey(String key) {
        this.key = key;
    }

    /** The key as the file writes it. */
    public String key() {
        return key;
    }

    /**
     * Whether a problem at {@code path} concerns this key, its entries or its children; for {@link #CHANCE}, the
     * chance of any entry of {@code triggers}.
     */
    public boolean covers(String path) {
        if (this == CHANCE) {
            return CHANCE_PATH.matcher(path).matches();
        }
        return path.equals(key) || path.startsWith(key + "[") || path.startsWith(key + ".");
    }

    /** The path of the chance of the entry {@code index} of {@code triggers}, as a load names its problems. */
    public static String chancePath(int index) {
        return "triggers[" + index + "].chance";
    }
}
