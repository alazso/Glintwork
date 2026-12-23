package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries the names and descriptions a server edited in the {@code Enchantments.yml} of CrazyEnchantments over to a
 * language file of Glintwork, as {@code enchant.<id>.name} and {@code enchant.<id>.description}. Each text is written
 * as plain text on one line, without the colour codes of CrazyEnchantments. A {@code Name} whose text equals the
 * default of CrazyEnchantments and a description whose body equals the default are left alone, and a text the
 * language file already holds is not written again. {@code Info.Name} is never written.
 */
public final class CeTextImport {

    /** The most characters of a description that fit the tooltip of a book. */
    static final int WIDTH = 105;
    /** The warning of a run that writes a name. */
    static final String REMEMBERED = "Glintwork recognises the lore of items CrazyEnchantments enchanted by the names"
        + " of plugins/CrazyEnchantments/Enchantments.yml, which it remembers at each start. Keep the file until"
        + " Glintwork has started with it once.";

    private static final String PREFIX = "{prefix}";

    private final CeAliases aliases;
    private final CeDefaults defaults;

    /**
     * @param aliases gives the Glintwork id of a CrazyEnchantments key
     * @param defaults the default values of CrazyEnchantments
     */
    public CeTextImport(CeAliases aliases, CeDefaults defaults) {
        this.aliases = Objects.requireNonNull(aliases, "aliases");
        this.defaults = Objects.requireNonNull(defaults, "defaults");
    }

    /** Thrown by the language file of a language that two files of the folder stand for. */
    static final class TwoFiles extends IOException {

        private static final long serialVersionUID = 1L;

        /** @param code the code of the language */
        TwoFiles(String code) {
            super(code);
        }
    }

    /** One text to set in the language file, with the warnings that hold once it is set. */
    private record Edit(String key, String id, String leaf, String wanted, List<String> notes) {

        String path() {
            return "enchant." + id + "." + leaf;
        }
    }

    /**
     * Imports the texts of every key of {@code enchantments}, the {@code Enchantments} section of the file.
     *
     * @param latin1 whether the file was read as Latin-1, so that a letter outside ASCII may be wrong
     * @param lang the language file of the default locale
     * @param otherLanguages whether the folder of {@code lang} holds another language file
     * @param dryRun whether nothing is written
     * @param report receives one imported line for each text set or to set, and a skipped line or a warning for each
     *     text that is not carried over. The warning about colours leaves out an edited text that the language
     *     file does not come to hold
     * @throws IOException when {@code lang} cannot be read or written
     */
    public void run(ConfigurationSection enchantments, boolean latin1, ImportFile lang, boolean otherLanguages,
                    boolean dryRun, ImportReport.Builder report) throws IOException {
        Map<String, Edit> edits = new LinkedHashMap<>();
        Map<String, Optional<Edit>> colouredNames = new LinkedHashMap<>();
        Map<String, Optional<Edit>> colouredDescriptions = new LinkedHashMap<>();
        for (String key : enchantments.getKeys(false)) {
            ConfigurationSection entry = enchantments.getConfigurationSection(key);
            Optional<String> id = aliases.id(key);
            if (entry == null || id.isEmpty()) {
                continue;
            }
            String shown = name(key, id.get(), entry, latin1, lang, edits, colouredNames, report);
            infoName(key, id.get(), entry, shown, lang, report);
            description(key, id.get(), entry, latin1, lang, edits, colouredDescriptions, report);
        }
        List<Edit> held = new ArrayList<>();
        List<Edit> accepted = edits.isEmpty() ? List.of() : write(edits.values(), lang, dryRun, held, report);
        held.addAll(accepted);
        List<String> names = shown(colouredNames, held);
        if (!names.isEmpty()) {
            report.warning("The colours of these names are not imported. Glintwork colours a name by its category: "
                + String.join(", ", names) + ".");
        }
        List<String> descriptions = shown(colouredDescriptions, held);
        if (!descriptions.isEmpty()) {
            report.warning("The colours of these descriptions are not imported: "
                + String.join(", ", descriptions) + ".");
        }
        if (!accepted.isEmpty() && otherLanguages) {
            report.warning("Names and descriptions are written to " + lang.name() + ". The other files in lang keep"
                + " their own texts for these enchantments.");
        }
        if (accepted.stream().anyMatch(edit -> edit.leaf().equals("name"))) {
            report.warning(REMEMBERED);
        }
    }

    /** The keys of {@code coloured} whose text has no edit or an edit of {@code held}. */
    private static List<String> shown(Map<String, Optional<Edit>> coloured, List<Edit> held) {
        return coloured.entrySet().stream()
            .filter(entry -> entry.getValue().map(held::contains).orElse(true)).map(Map.Entry::getKey).toList();
    }

    /**
     * Queues the name of {@code key} when its text is edited.
     *
     * @param coloured receives the id of a name with colours of its own, with the edit that sets its text or with
     *     none when only its colours are edited
     * @return the name CrazyEnchantments shows for the key, as plain text
     */
    private String name(String key, String id, ConfigurationSection entry, boolean latin1, ImportFile lang,
                        Map<String, Edit> edits, Map<String, Optional<Edit>> coloured,
                        ImportReport.Builder report) {
        if (entry.contains("Name") && !entry.isString("Name")) {
            report.skipped(key + ": Name is not one line of text.");
            return key;
        }
        String raw = entry.getString("Name");
        if (raw == null || CeText.defaultName(key, raw)) {
            return key;
        }
        CeText.Plain plain = CeText.plain(raw, false);
        if (plain.text().isEmpty()) {
            report.skipped(key + ": the name " + raw + " has no text once its colour codes are removed.");
            return key;
        }
        if (plain.text().equals(CeText.plain(CeText.defaultName(key), false).text())) {
            if (plain.coloured()) {
                coloured.putIfAbsent(id, Optional.empty());
            }
            return plain.text();
        }
        Optional<String> wanted = text(key, id, "name", plain.text(), latin1, lang, report);
        if (wanted.isPresent()) {
            Edit edit = new Edit(key, id, "name", wanted.get(), List.of());
            if (queue(edits, edit, report) && plain.coloured()) {
                coloured.putIfAbsent(id, Optional.of(edit));
            }
        }
        return plain.text();
    }

    private static void infoName(String key, String id, ConfigurationSection entry, String shown, ImportFile lang,
                                 ImportReport.Builder report) {
        String written = entry.isString("Info.Name") ? entry.getString("Info.Name") : null;
        if (written == null) {
            return;
        }
        String title = CeText.title(written);
        String reduced = CeText.reduce(title);
        if (!reduced.isEmpty() && !reduced.equals(CeText.reduce(key)) && !reduced.equals(CeText.reduce(shown))) {
            report.skipped(key + ": Info.Name " + title + " is not imported. Glintwork shows one name, the one of"
                + " Name. To use this one, set enchant." + id + ".name in " + lang.name() + " by hand.");
        }
    }

    private void description(String key, String id, ConfigurationSection entry, boolean latin1, ImportFile lang,
                             Map<String, Edit> edits, Map<String, Optional<Edit>> coloured,
                             ImportReport.Builder report) {
        List<String> lines;
        if (entry.isList("Info.Description")) {
            lines = entry.getStringList("Info.Description");
        } else if (entry.isString("Info.Description")) {
            lines = String.valueOf(entry.getString("Info.Description")).lines().toList();
        } else {
            return;
        }
        CeText.Body body = CeText.body(lines);
        CeDefaults.Entry standard = defaults.of(key).orElse(null);
        if (standard == null) {
            report.skipped(key + ": no default text of CrazyEnchantments is on record for this key, so its"
                + " description is not imported.");
            return;
        }
        if (CeText.hash(body.text()).equals(standard.description())) {
            return;
        }
        if (body.text().isEmpty()) {
            report.skipped(key + ": Info.Description has no text above its \"Found in\" lines.");
            return;
        }
        Optional<String> wanted = text(key, id, "description", body.text(), latin1, lang, report);
        if (wanted.isEmpty()) {
            return;
        }
        List<String> notes = new ArrayList<>();
        if (body.extra()) {
            notes.add(key + ": lines below \"Found in\" of Info.Description are not imported.");
        }
        if (body.text().length() > WIDTH) {
            notes.add(key + ": the description has " + body.text().length() + " characters. A book shows it on one"
                + " line, so more than " + WIDTH + " can run off the tooltip.");
        }
        Edit edit = new Edit(key, id, "description", wanted.get(), notes);
        if (queue(edits, edit, report) && body.coloured()) {
            coloured.put(key, Optional.of(edit));
        }
    }

    /**
     * The text to write for the plain text {@code plain}.
     *
     * @return empty, with a skipped line in {@code report}, for a text the language file cannot hold as it is
     */
    private static Optional<String> text(String key, String id, String leaf, String plain, boolean latin1,
                                         ImportFile lang, ImportReport.Builder report) {
        String byHand = " Set enchant." + id + "." + leaf + " in " + lang.name() + " by hand.";
        if (plain.toLowerCase(Locale.ROOT).contains(PREFIX)) {
            report.skipped(key + ": the " + leaf + " holds " + PREFIX + ", which Glintwork would replace with its"
                + " prefix." + byHand);
            return Optional.empty();
        }
        if (latin1 && plain.chars().anyMatch(character -> character > 0x7E)) {
            report.skipped(key + ": the " + leaf + " holds letters outside English and Enchantments.yml is not"
                + " UTF-8. Save it as UTF-8, then import again.");
            return Optional.empty();
        }
        Optional<String> escaped = plain.chars().anyMatch(Character::isISOControl) ? Optional.empty()
            : CeText.escaped(plain);
        if (escaped.isEmpty()) {
            report.skipped(key + ": the " + leaf + " could not be written as plain text." + byHand);
        }
        return escaped;
    }

    /**
     * Queues {@code edit} unless an earlier key set the same text.
     *
     * @return whether the edit is queued
     */
    private static boolean queue(Map<String, Edit> edits, Edit edit, ImportReport.Builder report) {
        Edit first = edits.putIfAbsent(edit.path(), edit);
        if (first != null) {
            report.skipped(edit.key() + ": the " + edit.leaf() + " is not imported. " + first.key()
                + " already gives the text of " + edit.id() + ".");
        }
        return first == null;
    }

    /**
     * Sets the texts of {@code edits} in {@code lang}.
     *
     * @param held receives the edits whose text {@code lang} holds already
     * @return the edits written, or to write in a dry run
     */
    private static List<Edit> write(Iterable<Edit> edits, ImportFile lang, boolean dryRun, List<Edit> held,
                                    ImportReport.Builder report) throws IOException {
        String none = ", so no name or description is imported.";
        String broken = " has errors or is not UTF-8" + none + " Fix it, then import again.";
        String before;
        try {
            before = lang.read();
        } catch (TwoFiles failure) {
            report.skipped("lang has two files for the language " + failure.getMessage() + none
                + " Remove one, then import again.");
            return List.of();
        } catch (CharacterCodingException failure) {
            report.skipped(lang.name() + broken);
            return List.of();
        }
        if (before == null) {
            report.skipped(lang.name() + " does not exist" + none + " Create it, or set locale.default to a language"
                + " that has a file in lang, then import again.");
            return List.of();
        }
        YamlConfiguration current = parse(before);
        if (current == null) {
            report.skipped(lang.name() + broken);
            return List.of();
        }
        String text = before;
        List<Edit> accepted = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        for (Edit edit : edits) {
            String old = current.isString(edit.path()) ? current.getString(edit.path()) : null;
            if (edit.wanted().equals(old)) {
                held.add(edit);
                continue;
            }
            Map<String, Object> expected = leaves(current);
            expected.put(edit.path(), edit.wanted());
            Optional<String> changed = LangEdit.set(text, edit.path(), edit.wanted());
            YamlConfiguration check = changed.map(CeTextImport::parse).orElse(null);
            if (check == null || !expected.equals(leaves(check))) {
                report.skipped(edit.key() + ": " + edit.path() + " could not be set in " + lang.name()
                    + ", which writes it in a form the import does not change. Set it by hand.");
                continue;
            }
            text = changed.get();
            current = check;
            accepted.add(edit);
            lines.add(edit.id() + ": " + (edit.leaf().equals("name") ? "name " + (old == null ? "none" : old)
                : "description") + " to " + edit.wanted());
        }
        if (accepted.isEmpty()) {
            return List.of();
        }
        if (!dryRun && !lang.write(before, text)) {
            report.skipped(lang.name() + " changed while the import ran, so no name or description was written."
                + " Import again.");
            return List.of();
        }
        lines.forEach(report::imported);
        accepted.forEach(edit -> edit.notes().forEach(report::warning));
        return accepted;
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
