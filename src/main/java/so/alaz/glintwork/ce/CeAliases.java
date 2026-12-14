package so.alaz.glintwork.ce;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeMap;

/**
 * Maps each enchantment key of CrazyEnchantments 2.9.0 to the id of the Glintwork enchantment that stands for it.
 * Keys are matched without regard to letter case. Immutable.
 */
public final class CeAliases {

    private static final String RESOURCE = "/ce-aliases.properties";

    private final Map<String, String> ids;

    private CeAliases(Map<String, String> ids) {
        this.ids = Collections.unmodifiableMap(ids);
    }

    /**
     * Reads the table shipped inside the plugin jar.
     *
     * @throws IllegalStateException when the jar holds no table
     * @throws UncheckedIOException when the table cannot be read
     */
    public static CeAliases load() {
        Properties table = new Properties();
        try (InputStream stream = CeAliases.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("the jar holds no " + RESOURCE);
            }
            table.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        Map<String, String> ids = new TreeMap<>();
        table.forEach((key, id) -> ids.put(key.toString().toLowerCase(Locale.ROOT), id.toString()));
        return new CeAliases(ids);
    }

    /** The Glintwork id for the CrazyEnchantments key {@code key}, or empty for a key the table does not hold. */
    public Optional<String> id(String key) {
        return Optional.ofNullable(ids.get(key.toLowerCase(Locale.ROOT)));
    }

    /** The table, with every key in lower case. */
    public Map<String, String> all() {
        return ids;
    }
}
