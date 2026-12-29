package so.alaz.glintwork.editor;

/** A root key of a definition file that the editor sets. */
public enum DefinitionKey {

    /** {@code max-level}, a whole number from 1 to 255. */
    MAX_LEVEL("max-level"),

    /** {@code groups}, the item groups the enchantment goes on. */
    GROUPS("groups"),

    /** {@code categories}, the categories the enchantment belongs to. */
    CATEGORIES("categories");

    private final String key;

    DefinitionKey(String key) {
        this.key = key;
    }

    /** The key as the file writes it. */
    public String key() {
        return key;
    }

    /** Whether a problem at {@code path} concerns this key, its entries or its children. */
    public boolean covers(String path) {
        return path.equals(key) || path.startsWith(key + "[") || path.startsWith(key + ".");
    }
}
