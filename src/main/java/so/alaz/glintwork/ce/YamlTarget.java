package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.ImportReport;

/**
 * One YAML file of Glintwork while the import edits it. A group of changes is kept only when every change could be
 * made on the line of its key, no other key changed, and the file still loads. The same holds for a key that is
 * removed.
 */
final class YamlTarget {

    private final ImportFile file;
    private final Function<YamlConfiguration, Optional<String>> loader;
    private final String before;
    private final YamlConfiguration original;
    private String text;
    private YamlConfiguration yaml;

    private YamlTarget(ImportFile file, Function<YamlConfiguration, Optional<String>> loader, String before,
                       YamlConfiguration yaml) {
        this.file = file;
        this.loader = loader;
        this.before = before;
        this.original = yaml;
        this.text = before;
        this.yaml = yaml;
    }

    /**
     * One change.
     *
     * @param path the dotted path of the key
     * @param value its new value as YAML writes it on one line
     */
    record Change(String path, String value) {
    }

    /** What became of a group of changes. */
    sealed interface Outcome permits Done, Form, Rejected {
    }

    /** The changes are made. */
    record Done() implements Outcome {
    }

    /** The file writes a key in a form the import does not change, and no change is made. */
    record Form() implements Outcome {
    }

    /**
     * The file does not load with the changes, and no change is made.
     *
     * @param problem what the loader of the file says
     */
    record Rejected(String problem) implements Outcome {
    }

    /**
     * Opens {@code file} for editing.
     *
     * @param loader gives the problem of a parsed text the file must not hold, or empty for a text that loads
     * @param nothing what is not imported without the file, such as {@code no category}
     * @param report receives one skipped line when the file cannot be edited
     * @return the file, or {@code null} when it is missing, is not UTF-8, is not YAML or does not load
     * @throws IOException when the file cannot be read
     */
    static @Nullable YamlTarget open(ImportFile file, Function<YamlConfiguration, Optional<String>> loader,
                                     String nothing, ImportReport.Builder report) throws IOException {
        String broken = file.name() + " has errors or is not UTF-8, so " + nothing + " is imported. Fix it, then"
            + " import again.";
        String text;
        try {
            text = file.read();
        } catch (CharacterCodingException failure) {
            report.skipped(broken);
            return null;
        }
        if (text == null) {
            report.skipped(file.name() + " does not exist, so " + nothing + " is imported.");
            return null;
        }
        YamlConfiguration yaml = parse(text);
        if (yaml == null || loader.apply(yaml).isPresent()) {
            report.skipped(broken);
            return null;
        }
        return new YamlTarget(file, loader, text, yaml);
    }

    /** The name of the file as a report shows it. */
    String name() {
        return file.name();
    }

    /** The file as it was opened, parsed. */
    YamlConfiguration original() {
        return original;
    }

    /** The file with the changes made so far, parsed. */
    YamlConfiguration yaml() {
        return yaml;
    }

    /** Makes every change of {@code changes}, or none of them. */
    Outcome apply(List<Change> changes) {
        String edited = text;
        Map<String, Object> expected = leaves(yaml);
        for (Change change : changes) {
            Optional<String> next = YamlEdit.set(edited, Arrays.asList(change.path().split("\\.")), change.value());
            YamlConfiguration value = parse("v: " + change.value());
            if (next.isEmpty() || value == null) {
                return new Form();
            }
            edited = next.get();
            expected.keySet().removeIf(path -> path.equals(change.path()) || path.startsWith(change.path() + "."));
            ConfigurationSection section = value.getConfigurationSection("v");
            if (section == null) {
                expected.put(change.path(), value.get("v"));
            } else {
                leaves(section).forEach((path, leaf) -> expected.put(change.path() + "." + path, leaf));
            }
        }
        YamlConfiguration parsed = parse(edited);
        if (parsed == null || !leaves(parsed).equals(expected)) {
            return new Form();
        }
        Optional<String> problem = loader.apply(parsed);
        if (problem.isPresent()) {
            return new Rejected(problem.get());
        }
        text = edited;
        yaml = parsed;
        return new Done();
    }

    /** Removes the key {@code path} with everything beneath it, or changes nothing. A key the file lacks is done. */
    Outcome remove(String path) {
        if (!yaml.contains(path)) {
            return new Done();
        }
        Optional<String> edited = YamlEdit.remove(text, Arrays.asList(path.split("\\.")));
        if (edited.isEmpty()) {
            return new Form();
        }
        Map<String, Object> expected = leaves(yaml);
        expected.keySet().removeIf(leaf -> leaf.equals(path) || leaf.startsWith(path + "."));
        YamlConfiguration parsed = parse(edited.get());
        if (parsed == null || !leaves(parsed).equals(expected)) {
            return new Form();
        }
        Optional<String> problem = loader.apply(parsed);
        if (problem.isPresent()) {
            return new Rejected(problem.get());
        }
        text = edited.get();
        yaml = parsed;
        return new Done();
    }

    /** Whether a change was made. */
    boolean changed() {
        return !text.equals(before);
    }

    /**
     * Writes the changes to the file.
     *
     * @param dryRun whether nothing is written
     * @return {@code false} when the file changed since it was opened, and nothing was written
     * @throws IOException when the file cannot be written
     */
    boolean write(boolean dryRun) throws IOException {
        return dryRun || !changed() || file.write(before, text);
    }

    /** Every value beneath {@code section} that is not a section, by its path. */
    private static Map<String, Object> leaves(ConfigurationSection section) {
        Map<String, Object> leaves = new LinkedHashMap<>();
        section.getValues(true).forEach((path, value) -> {
            if (!(value instanceof ConfigurationSection)) {
                leaves.put(path, value);
            }
        });
        return leaves;
    }

    private static @Nullable YamlConfiguration parse(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
            return yaml;
        } catch (InvalidConfigurationException failure) {
            return null;
        }
    }
}
