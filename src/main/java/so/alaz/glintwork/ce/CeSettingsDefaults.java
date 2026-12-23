package so.alaz.glintwork.ce;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.bukkit.configuration.ConfigurationSection;
import org.jspecify.annotations.Nullable;

/**
 * The value of every key in the default {@code config.yml}, {@code Tinker.yml}, {@code BlockList.yml} and
 * {@code HeadMap.yml} of CrazyEnchantments 2.9.0, by file and dotted path. The importer reads it to tell a value a
 * server edited from a default. A scalar is held as its text, a text or a list of texts as {@code #} and the hash
 * of its lines, a text that keeps its spaces as {@code #} and the hash of its one line, and a list of names as its
 * items joined by commas. A key under {@code Categories} is found under
 * the default category whose name equals its category without regard to letter case. Immutable.
 */
public final class CeSettingsDefaults {

    private static final String RESOURCE = "/ce-settings-defaults.properties";
    private static final String CATEGORIES = "Categories.";

    private final Map<String, Map<String, String>> files;

    private CeSettingsDefaults(Map<String, Map<String, String>> files) {
        this.files = files;
    }

    /**
     * Reads the table shipped inside the plugin jar.
     *
     * @throws IllegalStateException when the jar lacks the table or a line of it has another form
     * @throws UncheckedIOException when the table cannot be read
     */
    public static CeSettingsDefaults load() {
        Map<String, Map<String, String>> files = new LinkedHashMap<>();
        try (InputStream stream = CeSettingsDefaults.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("the jar holds no " + RESOURCE);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                int equals = line.indexOf('=');
                int slash = line.indexOf('/');
                if (slash < 1 || equals < slash + 2) {
                    throw new IllegalStateException(RESOURCE + ": the line " + line + " has no file and key");
                }
                files.computeIfAbsent(line.substring(0, slash), file -> new LinkedHashMap<>())
                    .put(line.substring(slash + 1, equals), line.substring(equals + 1));
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        return new CeSettingsDefaults(files);
    }

    /** What the table holds for the key {@code path} of {@code file}, or empty for a key the default file lacks. */
    Optional<String> of(String file, String path) {
        Map<String, String> keys = files.getOrDefault(file, Map.of());
        String exact = keys.get(path);
        if (exact != null || !path.startsWith(CATEGORIES)) {
            return Optional.ofNullable(exact);
        }
        int end = path.indexOf('.', CATEGORIES.length());
        if (end < 0) {
            return Optional.empty();
        }
        String start = path.substring(0, end + 1);
        return keys.entrySet().stream()
            .filter(entry -> entry.getKey().regionMatches(true, 0, start, 0, start.length())
                && entry.getKey().substring(start.length()).equals(path.substring(start.length())))
            .map(Map.Entry::getValue).findFirst();
    }

    /** Whether the default file {@code file} has the category {@code name}, without regard to letter case. */
    boolean category(String file, String name) {
        String start = CATEGORIES + name + ".";
        return files.getOrDefault(file, Map.of()).keySet().stream()
            .anyMatch(key -> key.regionMatches(true, 0, start, 0, start.length()));
    }

    /**
     * Whether a server changed the key {@code path} of {@code file}. A missing key has the value CrazyEnchantments
     * uses for it, and is unchanged when {@code rule} names none. A key the default file lacks is changed when it
     * is there and not empty.
     *
     * @param value the value of the key as the parsed file gives it, or {@code null} when the key is missing
     */
    boolean edited(CeKeys.Rule rule, String file, String path, @Nullable Object value) {
        return edited(rule, file, path, value, false);
    }

    /**
     * Whether a server changed the key {@code path} of {@code file}, as {@link #edited(CeKeys.Rule, String, String,
     * Object)} tells it.
     *
     * @param value the value of the key as the parsed file gives it, or {@code null} when the key is missing
     * @param bareHex whether {@code #} and six hex digits without a lead is a colour code in a text or a list of
     *     texts, so that a text which differs from its default by such codes alone is unchanged
     */
    boolean edited(CeKeys.Rule rule, String file, String path, @Nullable Object value, boolean bareHex) {
        Object effective = value != null ? value : rule.absent();
        if (effective == null) {
            return false;
        }
        Optional<String> stored = of(file, path);
        if (stored.isEmpty()) {
            return value != null && !(value instanceof List<?> list ? list.isEmpty() : value.toString().isEmpty());
        }
        String now = stored(rule.shape(), effective);
        return switch (rule.shape()) {
            case VALUE -> !now.equalsIgnoreCase(stored.get());
            case TEXT -> !now.equals(stored.get())
                && !(bareHex && ("#" + hash(effective, true)).equals(stored.get()));
            case SPACED -> !now.equals(stored.get());
            case IDS -> !names(now).equals(names(stored.get()));
        };
    }

    /**
     * A key of a file of CrazyEnchantments as the import reads it.
     *
     * @param path the dotted path of the key
     * @param value its value, or the value CrazyEnchantments uses when the key is missing, or {@code null} when
     *     it is missing and CrazyEnchantments has none
     * @param edited whether a server changed it
     */
    record Read(String path, @Nullable Object value, boolean edited) {
    }

    /** Reads the key {@code key} beneath {@code section}, a section of the parsed {@code file}. */
    Read read(String file, ConfigurationSection section, String key) {
        String path = section.getCurrentPath() + "." + key;
        Object value = section.get(key);
        Optional<CeKeys.Rule> rule = CeKeys.rule(file, path);
        return new Read(path, value != null ? value : rule.map(CeKeys.Rule::absent).orElse(null),
            rule.isPresent() && edited(rule.get(), file, path, value));
    }

    private static Set<String> names(String joined) {
        Set<String> names = new TreeSet<>();
        for (String name : joined.split(",")) {
            if (!name.isBlank()) {
                names.add(name.strip().toLowerCase(Locale.ROOT));
            }
        }
        return names;
    }

    /** What the table holds for a key of the shape {@code shape} with the value {@code value}. */
    static String stored(CeKeys.Shape shape, Object value) {
        return switch (shape) {
            case VALUE -> String.valueOf(value).strip();
            case TEXT -> "#" + hash(value);
            case SPACED -> "#" + CeText.hash(CeText.bare(String.valueOf(value), false).text());
            case IDS -> String.join(",", lines(value));
        };
    }

    /**
     * The hash of a text or a list of texts: {@link CeText#hash} of its lines, each without colour codes and with
     * each run of whitespace as one space, joined by line feeds.
     */
    static String hash(Object value) {
        return hash(value, false);
    }

    private static String hash(Object value, boolean bareHex) {
        List<String> plain = new ArrayList<>();
        for (String line : lines(value)) {
            plain.add(CeText.plain(line, bareHex).text());
        }
        return CeText.hash(String.join("\n", plain));
    }

    private static List<String> lines(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of(String.valueOf(value).split("\\R", -1));
    }

    /** The keys of {@code file} the table holds, in the order of the file. */
    Set<String> paths(String file) {
        return Collections.unmodifiableSet(files.getOrDefault(file, Map.of()).keySet());
    }

    /** A copy of this table that holds {@code value} for the key {@code path} of {@code file}. */
    CeSettingsDefaults with(String file, String path, String value) {
        Map<String, Map<String, String>> changed = new LinkedHashMap<>();
        files.forEach((name, keys) -> changed.put(name, new LinkedHashMap<>(keys)));
        changed.computeIfAbsent(file, name -> new LinkedHashMap<>()).put(path, value);
        return new CeSettingsDefaults(changed);
    }
}
