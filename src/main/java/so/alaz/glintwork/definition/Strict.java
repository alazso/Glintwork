package so.alaz.glintwork.definition;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.configuration.ConfigurationSection;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigReader;

/** The checks every strictly read file shares: no key the format lacks, and no warning that is not an error. */
public final class Strict {

    private Strict() {
    }

    /**
     * Reports each key of {@code reader} that no call read as an error, unless it lies beneath a key that already
     * has one.
     *
     * @param known the key names the format has, for the suggested fix
     */
    public static void rejectUnreadKeys(ConfigReader reader, Collection<String> known) {
        rejectUnreadKeys(reader, group -> known);
    }

    /**
     * Reports each key of {@code reader} that no call read as an error, unless it lies beneath a key that already
     * has one.
     *
     * @param known gives the key names the format has in one group of keys, for the suggested fix; it is asked
     *     with the path of the group the unread key stands in, which is empty for a key at the top of the file
     */
    public static void rejectUnreadKeys(ConfigReader reader, Function<String, Collection<String>> known) {
        List<String> failed = reader.problems().stream().map(ConfigProblem::path).filter(Objects::nonNull)
            .map(path -> path + ".").toList();
        for (String unread : reader.unreadKeys()) {
            if (failed.stream().anyMatch(unread::startsWith)) {
                continue;
            }
            int dot = unread.lastIndexOf('.');
            String closest = Suggest.closest(unread.substring(dot + 1),
                known.apply(dot < 0 ? "" : unread.substring(0, dot)));
            reader.error(unread, "is not a key this file has",
                closest == null ? "remove it" : "rename it to " + closest + ", or remove it");
        }
    }

    /**
     * A key of a group of keys in a list that {@link ConfigReader#sections} leaves out of the entry it reads.
     *
     * @param path the path of the key, as a problem names it
     * @param message what is wrong, as it reads after the path
     * @param fix what the owner has to do
     */
    public record LostKey(String path, String message, String fix) {
    }

    /**
     * Reports, as an error, each key in the file of {@code reader} that {@link ConfigReader#sections} leaves out
     * of an entry, as {@link #lostKeys} finds them.
     */
    public static void rejectLostKeys(ConfigReader reader) {
        for (LostKey lost : lostKeys(reader.root(), "")) {
            reader.error(lost.path(), lost.message(), lost.fix());
        }
    }

    /**
     * The keys beneath {@code value} that {@link ConfigReader#sections} leaves out of an entry, so no read of
     * the entry sees them: in each group of keys inside a list, at any depth, a key written {@code ""}, one
     * that ends with a dot, and one that is a list, a group of keys or an array, which YAML builds from a
     * complex key. A group of keys outside every list cannot hold such a key, since the file would not load. A
     * list or a group of keys that an alias repeats is looked through once.
     *
     * @param value a group of keys, a list or a single value, as a file holds it
     * @param path the path of {@code value}, empty for the top of the file
     */
    public static List<LostKey> lostKeys(@Nullable Object value, String path) {
        List<LostKey> lost = new ArrayList<>();
        look(value, path, Collections.newSetFromMap(new IdentityHashMap<>()), lost);
        return lost;
    }

    private static void look(@Nullable Object value, String path, Set<Object> seen, List<LostKey> lost) {
        if (value instanceof ConfigurationSection section) {
            for (Map.Entry<String, Object> entry : section.getValues(false).entrySet()) {
                look(entry.getValue(), path.isEmpty() ? entry.getKey() : path + "." + entry.getKey(), seen, lost);
            }
        } else if (value instanceof List<?> list && seen.add(list)) {
            for (int index = 0; index < list.size(); index++) {
                look(list.get(index), path + "[" + index + "]", seen, lost);
            }
        } else if (value instanceof Map<?, ?> map && seen.add(map)) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Object key = entry.getKey();
                String at = path + "." + keyText(key);
                if (key instanceof Collection<?> || key != null && key.getClass().isArray()) {
                    lost.add(new LostKey(at, "is a key written as a list, which cannot be read",
                        "write the key as plain text"));
                } else if (key instanceof Map<?, ?>) {
                    lost.add(new LostKey(at, "is a key written as a group of keys, which cannot be read",
                        "write the key as plain text"));
                } else if (String.valueOf(key).isEmpty()) {
                    lost.add(new LostKey(at, "is a key written \"\", which cannot be read",
                        "name the key, or remove it"));
                } else if (String.valueOf(key).endsWith(".")) {
                    lost.add(new LostKey(at, "is a key that ends with a dot, which cannot be read",
                        "remove the dot at its end"));
                }
                look(entry.getValue(), at, seen, lost);
            }
        }
    }

    private static String keyText(@Nullable Object key) {
        if (key instanceof Collection<?> || key instanceof Map<?, ?> || key != null && key.getClass().isArray()) {
            return ConfigReader.describe(key);
        }
        String text = String.valueOf(key);
        return text.isEmpty() ? "\"\"" : text;
    }

    /**
     * Throws when {@code reader} holds a warning or an error.
     *
     * @throws ConfigLoadException with every line joined by a space and every problem as an error
     */
    public static void requireClean(ConfigReader reader) throws ConfigLoadException {
        List<ConfigProblem> problems = reader.problems().stream()
            .map(problem -> new ConfigProblem(problem.file(), problem.path(), ConfigProblem.Severity.ERROR,
                problem.message(), problem.fix()))
            .toList();
        if (!problems.isEmpty()) {
            throw ConfigLoadException.withProblems(
                String.join(" ", problems.stream().map(ConfigProblem::message).toList()), problems);
        }
    }

    /**
     * Passes one line for each problem of {@code failure} to {@code sink}, each starting with {@code fileName},
     * or the message of the failure when it holds no problem.
     */
    static void lines(ConfigLoadException failure, String fileName, Consumer<String> sink) {
        if (failure.problems().isEmpty()) {
            String message = failure.getMessage();
            sink.accept(message.contains(fileName) ? message : fileName + ": " + message);
            return;
        }
        failure.problems().forEach(problem -> sink.accept(fileName + ": " + problem.message()));
    }
}
