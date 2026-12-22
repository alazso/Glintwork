package so.alaz.glintwork.ce;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * The values each enchantment has in the default {@code Enchantments.yml} of CrazyEnchantments 2.8.1 and 2.9.0, which
 * are the same file. The importer reads them to tell a value a server edited from a default. Keys are matched without
 * regard to letter case. Immutable.
 */
public final class CeDefaults {

    /** The sound of every enchantment in the default file. */
    public static final String SOUND = "ENTITY_PLAYER_LEVELUP";

    private static final String RESOURCE = "/ce-defaults.properties";

    private final Map<String, Entry> entries;

    private CeDefaults(Map<String, Entry> entries) {
        this.entries = Collections.unmodifiableMap(entries);
    }

    /**
     * The default values of one key.
     *
     * @param maxPower its {@code MaxPower}
     * @param type its {@code Enchantment-Type}
     * @param categories its {@code Categories}
     * @param base the {@code Base} of its {@code Chance-System}, or {@code null} when the file holds none
     * @param increase the {@code Increase} of its {@code Chance-System}, or {@code null} when the file holds none
     * @param conflicts its {@code Conflicts}, empty when the file holds none
     */
    public record Entry(int maxPower, String type, List<String> categories, @Nullable Integer base,
                        @Nullable Integer increase, List<String> conflicts) {
    }

    /**
     * Reads the table shipped inside the plugin jar.
     *
     * @throws IllegalStateException when the jar holds no table or a line of it has another form
     * @throws UncheckedIOException when the table cannot be read
     */
    public static CeDefaults load() {
        Properties table = new Properties();
        try (InputStream stream = CeDefaults.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("the jar holds no " + RESOURCE);
            }
            table.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        Map<String, Entry> entries = new TreeMap<>();
        table.forEach((key, value) -> {
            String[] parts = value.toString().split(";", -1);
            if (parts.length != 5) {
                throw new IllegalStateException(RESOURCE + ": " + key + " has " + parts.length + " parts, not 5");
            }
            String[] chance = parts[3].isEmpty() ? new String[0] : parts[3].split("/");
            entries.put(key.toString().toLowerCase(Locale.ROOT), new Entry(Integer.parseInt(parts[0]), parts[1],
                list(parts[2]), chance.length == 0 ? null : Integer.valueOf(chance[0]),
                chance.length == 0 ? null : Integer.valueOf(chance[1]), list(parts[4])));
        });
        return new CeDefaults(entries);
    }

    private static List<String> list(String text) {
        return text.isEmpty() ? List.of() : List.copyOf(Arrays.asList(text.split(",")));
    }

    /** The default values of the CrazyEnchantments key {@code key}, or empty for a key the default file lacks. */
    public Optional<Entry> of(String key) {
        return Optional.ofNullable(entries.get(key.toLowerCase(Locale.ROOT)));
    }

    /** The number of keys in the table. */
    public int size() {
        return entries.size();
    }
}
