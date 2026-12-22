package so.alaz.glintwork.ce;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * Two tables of the default files of CrazyEnchantments 2.8.1 and 2.9.0, which are the same files: the values each
 * enchantment has in {@code Enchantments.yml}, and the items each type lists in {@code Enchantment-Types.yml}. The
 * importer reads them to tell a value a server edited from a default. Keys and types are matched without regard to
 * letter case. Immutable.
 */
public final class CeDefaults {

    /** The sound of every enchantment in the default file. */
    public static final String SOUND = "ENTITY_PLAYER_LEVELUP";

    private static final String RESOURCE = "/ce-defaults.properties";
    private static final String TYPES = "/ce-type-defaults.properties";

    private final Map<String, Entry> entries;
    private final Map<String, Set<String>> types;
    private final List<String> typeNames;

    private CeDefaults(Map<String, Entry> entries, Map<String, Set<String>> types, List<String> typeNames) {
        this.entries = Collections.unmodifiableMap(entries);
        this.types = Collections.unmodifiableMap(types);
        this.typeNames = List.copyOf(typeNames);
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
     * @param description the first 16 hex digits, in lower case, of the SHA-256 of the body of its
     *     {@code Info.Description}: the lines before the first that is empty or starts with {@code Found in} or
     *     {@code Enchantable Items}, each without colour codes, joined by one space
     */
    public record Entry(int maxPower, String type, List<String> categories, @Nullable Integer base,
                        @Nullable Integer increase, List<String> conflicts, String description) {
    }

    /**
     * Reads the tables shipped inside the plugin jar.
     *
     * @throws IllegalStateException when the jar lacks a table or a line of one has another form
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
            if (parts.length != 6) {
                throw new IllegalStateException(RESOURCE + ": " + key + " has " + parts.length + " parts, not 6");
            }
            String[] chance = parts[3].isEmpty() ? new String[0] : parts[3].split("/");
            entries.put(key.toString().toLowerCase(Locale.ROOT), new Entry(Integer.parseInt(parts[0]), parts[1],
                list(parts[2]), chance.length == 0 ? null : Integer.valueOf(chance[0]),
                chance.length == 0 ? null : Integer.valueOf(chance[1]), list(parts[4]), parts[5]));
        });
        Map<String, Set<String>> types = new LinkedHashMap<>();
        List<String> typeNames = new ArrayList<>();
        try (InputStream stream = CeDefaults.class.getResourceAsStream(TYPES)) {
            if (stream == null) {
                throw new IllegalStateException("the jar holds no " + TYPES);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                int equals = line.indexOf('=');
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                if (equals < 1) {
                    throw new IllegalStateException(TYPES + ": the line " + line + " has no type");
                }
                String type = line.substring(0, equals).strip();
                typeNames.add(type);
                types.put(type.toLowerCase(Locale.ROOT), Collections.unmodifiableSet(
                    new LinkedHashSet<>(list(line.substring(equals + 1).strip()))));
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        return new CeDefaults(entries, types, typeNames);
    }

    private static List<String> list(String text) {
        return text.isEmpty() ? List.of() : List.copyOf(Arrays.asList(text.split(",")));
    }

    /** The default values of the CrazyEnchantments key {@code key}, or empty for a key the default file lacks. */
    public Optional<Entry> of(String key) {
        return Optional.ofNullable(entries.get(key.toLowerCase(Locale.ROOT)));
    }

    /** A copy of these tables with the default values of the key {@code key} set to {@code entry}. */
    CeDefaults with(String key, Entry entry) {
        Map<String, Entry> changed = new TreeMap<>(entries);
        changed.put(key.toLowerCase(Locale.ROOT), entry);
        return new CeDefaults(changed, types, typeNames);
    }

    /**
     * The items the type {@code type} lists in the default file, as item ids in lower case in the order of the file,
     * or empty for a type the default file lacks.
     */
    public Optional<Set<String>> typeItems(String type) {
        return Optional.ofNullable(types.get(type.toLowerCase(Locale.ROOT)));
    }

    /** The types of the default file as it writes them, in its order. */
    public List<String> typeNames() {
        return typeNames;
    }

    /** The number of keys in the table of enchantments. */
    public int size() {
        return entries.size();
    }
}
