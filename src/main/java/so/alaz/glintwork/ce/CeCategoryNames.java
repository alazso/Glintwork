package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.ImportReport;

/**
 * Gives the categories a server added to the {@code config.yml} of CrazyEnchantments their name in a language file
 * of Glintwork, as {@code category.<id>.name}. The name is the {@code Name} of the category as plain text on one
 * line, without the colour codes of CrazyEnchantments, or the key of the category when {@code Name} is missing or
 * cannot be written so. A name the language file already holds keeps the style tags it starts with and is changed
 * only when {@code Name} gives another text.
 */
final class CeCategoryNames {

    private static final String PREFIX = "{prefix}";
    private static final String FORM = "the file writes it in a form the import does not change";

    private CeCategoryNames() {
    }

    /**
     * Sets the name of every category of {@code categories}.
     *
     * @param categories the section of each category in the file of CrazyEnchantments by its name, in file order
     * @param latin1 whether the file was read as Latin-1, so that a letter outside ASCII may be wrong
     * @param lang the language file of the default locale
     * @param dryRun whether nothing is written
     * @param report receives one imported line for each name set or to set, and a skipped line for each name that
     *     is not set or not taken from {@code Name}, also when the language file holds a name already
     * @throws IOException when {@code lang} cannot be read or written
     */
    static void run(Map<String, ConfigurationSection> categories, boolean latin1, ImportFile lang, boolean dryRun,
                    ImportReport.Builder report) throws IOException {
        if (categories.isEmpty()) {
            return;
        }
        Map<String, String> wanted = new LinkedHashMap<>();
        List<String> unusable = new ArrayList<>();
        categories.forEach((name, section) -> {
            Optional<String> text = text(section, latin1);
            if (text.isEmpty() && section.contains("Name")) {
                unusable.add(name);
            }
            wanted.put(name, text.or(() -> CeText.escaped(name)).orElse(name));
        });
        String before = null;
        String reason;
        try {
            before = lang.read();
            reason = "the file does not exist";
        } catch (CeTextImport.TwoFiles failure) {
            reason = "lang has two files for the language " + failure.getMessage();
        } catch (CharacterCodingException failure) {
            reason = "the file has errors or is not UTF-8";
        }
        YamlConfiguration current = before == null ? null : parse(before);
        if (before != null && current == null) {
            reason = "the file has errors or is not UTF-8";
        }
        if (before == null || current == null) {
            for (Map.Entry<String, String> entry : wanted.entrySet()) {
                report.skipped(failed(lang, entry.getKey(), entry.getValue(), reason));
            }
            return;
        }
        String text = before;
        Map<String, String> accepted = new LinkedHashMap<>();
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> entry : wanted.entrySet()) {
            String name = entry.getKey();
            String key = key(name);
            String held = current.isString(key) ? current.getString(key) : null;
            String value = entry.getValue();
            if (held != null) {
                if (unusable.contains(name)) {
                    report.skipped(CeConfigImport.SOURCE + "Categories." + name + ".Name is not imported as written."
                        + " Set " + key + " in " + lang.name() + " by hand.");
                    continue;
                }
                value = CeLangText.style(held) + value;
                if (!categories.get(name).contains("Name") || value.equals(held)) {
                    continue;
                }
            } else if (unusable.contains(name)) {
                report.skipped(CeConfigImport.SOURCE + "Categories." + name + ".Name is not imported as written. The"
                    + " category is named " + name + ", its key. Set " + key + " in " + lang.name() + " by hand.");
            }
            Map<String, Object> expected = leaves(current);
            expected.put(key, value);
            Optional<String> changed = LangEdit.set(text, key, value);
            YamlConfiguration check = changed.map(CeCategoryNames::parse).orElse(null);
            if (check == null || !expected.equals(leaves(check))) {
                report.skipped(failed(lang, name, value, FORM));
                continue;
            }
            text = changed.get();
            current = check;
            accepted.put(name, value);
            lines.add(lang.name() + ": " + key + " " + (held == null ? "none" : held) + " to " + value);
        }
        if (accepted.isEmpty()) {
            return;
        }
        if (!dryRun && !lang.write(before, text)) {
            accepted.forEach((name, value) -> report.skipped(failed(lang, name, value,
                "the file changed while the import ran")));
            return;
        }
        lines.forEach(report::imported);
    }

    private static String key(String name) {
        return "category." + name.toLowerCase(Locale.ROOT) + ".name";
    }

    private static String failed(ImportFile lang, String name, String text, String reason) {
        return lang.name() + ": " + key(name) + " could not be set to " + text + ": " + reason + ". Set it by hand.";
    }

    /**
     * The {@code Name} of the category {@code section} as a text of a language file, or empty when it is missing, is
     * not one line of text, has no text without its colour codes, holds {@code {prefix}} or a control character,
     * or holds a letter outside ASCII while {@code latin1}.
     */
    private static Optional<String> text(ConfigurationSection section, boolean latin1) {
        String raw = section.isString("Name") ? section.getString("Name") : null;
        if (raw == null) {
            return Optional.empty();
        }
        String plain = CeText.plain(raw, false).text();
        if (plain.isEmpty() || plain.toLowerCase(Locale.ROOT).contains(PREFIX)
            || plain.chars().anyMatch(Character::isISOControl)
            || latin1 && plain.chars().anyMatch(character -> character > 0x7E)) {
            return Optional.empty();
        }
        return CeText.escaped(plain);
    }

    /** Every value of {@code yaml} that is not a section, by its path. */
    private static Map<String, Object> leaves(YamlConfiguration yaml) {
        Map<String, Object> leaves = new HashMap<>();
        yaml.getValues(true).forEach((path, value) -> {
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
