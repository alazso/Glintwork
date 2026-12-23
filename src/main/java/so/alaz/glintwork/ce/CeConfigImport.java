package so.alaz.glintwork.ce;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.ImportReport;

/**
 * Imports the {@code config.yml} of CrazyEnchantments. The values a server edited under {@code Categories} go to
 * {@code categories.yml}, the edited settings that mean the same in Glintwork go to its {@code config.yml}, and
 * the edited texts that Glintwork shows in the same place go to a language file. Every other key CrazyEnchantments
 * 2.9.0 reads has a rule: an edited one gets a skipped line that names what to set by hand. A key CrazyEnchantments
 * does not read is listed in one warning. {@code categories.yml} and {@code config.yml} are written once each, and
 * their imported lines are reported only when the file was written or the run is a dry run.
 */
public final class CeConfigImport {

    /** How a skipped line about a key of the file starts. */
    static final String SOURCE = "config.yml of CrazyEnchantments: ";
    /** The warning for a price in money. */
    static final String MONEY = "A price in money needs an economy plugin. See economy.provider in config.yml.";

    private static final String FILE = CeKeys.CONFIG;
    private static final String SETTINGS = "Settings";
    private static final String CATEGORIES = "Categories";

    private final CeSettingsDefaults defaults;
    private final CeCategoryImport categoryImport;
    private final CeSettingsImport settingsImport;
    private final CeRatesImport ratesImport;
    private final CeLangImport langImport;

    /** @param defaults the default values of CrazyEnchantments */
    public CeConfigImport(CeSettingsDefaults defaults) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
        this.categoryImport = new CeCategoryImport(defaults);
        this.settingsImport = new CeSettingsImport(defaults);
        this.ratesImport = new CeRatesImport(defaults);
        this.langImport = new CeLangImport(defaults);
    }

    /** The lines of a run that wait until their file is written, and the warnings of the run. */
    static final class Notes {

        private final Map<String, List<String>> imported = new LinkedHashMap<>();
        private final Map<String, Set<String>> written = new LinkedHashMap<>();
        private final Set<String> warnings = new LinkedHashSet<>();

        /** Notes the imported line {@code line} of a change to {@code target}. */
        void imported(YamlTarget target, String line) {
            imported.computeIfAbsent(target.name(), name -> new ArrayList<>()).add(line);
        }

        /** Notes a warning that is reported once, and only when {@code target} is written. */
        void warning(YamlTarget target, String line) {
            written.computeIfAbsent(target.name(), name -> new LinkedHashSet<>()).add(line);
        }

        /** Notes a warning that is reported once. */
        void warning(String line) {
            warnings.add(line);
        }
    }

    /**
     * Imports the parsed file {@code source}.
     *
     * @param latin1 whether the file was read as Latin-1, so that a letter outside ASCII may be wrong
     * @param categories the {@code categories.yml} of Glintwork
     * @param config the {@code config.yml} of Glintwork
     * @param lang where the texts go, or {@code null} when no text is imported
     * @param dryRun whether nothing is written
     * @param report receives one read for each value of the file, one imported line for each value or group of
     *     values set or to set, and a skipped line or a warning for what is not carried over. The imported lines
     *     of the texts go to the report of {@code lang}
     * @throws IOException when {@code categories} or {@code config} cannot be read or written
     */
    public void run(YamlConfiguration source, boolean latin1, ImportFile categories, ImportFile config,
                    CeLangImport.@Nullable Lang lang, boolean dryRun, ImportReport.Builder report)
        throws IOException {
        ConfigurationSection settings = source.getConfigurationSection(SETTINGS);
        ConfigurationSection listed = source.getConfigurationSection(CATEGORIES);
        if (settings == null) {
            report.warning(FILE + " of CrazyEnchantments has no " + SETTINGS + " section.");
        }
        if (listed == null) {
            report.warning(FILE + " of CrazyEnchantments has no " + CATEGORIES + " section.");
        }
        Notes notes = new Notes();
        YamlTarget categoryTarget = listed == null ? null
            : YamlTarget.open(categories, CeCategoryImport::problem, "no category", report);
        YamlTarget configTarget = settings == null && listed == null ? null
            : YamlTarget.open(config, CeSettingsImport::problem, "no setting", report);
        Set<String> whole = listed == null ? Set.of() : categoryImport.run(listed, categoryTarget, notes, report);
        if (settings != null && configTarget != null) {
            settingsImport.run(settings, configTarget, notes, report);
            ratesImport.run(settings, configTarget, notes, report);
        }
        if (listed != null && configTarget != null) {
            categoryImport.switches(listed, whole, CeSettingsImport.settings(configTarget.yaml()).lostBooks(), notes);
        }
        if (lang != null) {
            langImport.config(source, whole, latin1, lang, dryRun, report);
        }
        List<String> unread = walk(source, whole, report);
        missing(source, settings != null, listed, whole, report);
        Set<String> warnings = new LinkedHashSet<>();
        for (YamlTarget target : new YamlTarget[] {categoryTarget, configTarget}) {
            if (target == null || !target.changed()) {
                continue;
            }
            if (!target.write(dryRun)) {
                report.skipped(target.name() + " changed while the import ran, so nothing was written to it. Import"
                    + " again.");
                continue;
            }
            notes.imported.getOrDefault(target.name(), List.of()).forEach(report::imported);
            warnings.addAll(notes.written.getOrDefault(target.name(), Set.of()));
            if (target == configTarget) {
                List<String> before = new ArrayList<>();
                CeSettingsImport.settings(target.original(), before::add);
                CeSettingsImport.settings(target.yaml(), line -> {
                    if (!before.contains(line)) {
                        warnings.add(target.name() + ": " + line);
                    }
                });
            }
        }
        warnings.addAll(notes.warnings);
        if (!unread.isEmpty()) {
            warnings.add("CrazyEnchantments 2.9.0 does not read these keys of " + FILE + ": "
                + String.join(", ", unread) + ".");
        }
        warnings.forEach(report::warning);
    }

    /**
     * Counts every value of {@code source} as read and reports the edited ones that are not imported.
     *
     * @param whole the names of the categories that are not looked at
     * @return the keys CrazyEnchantments does not read that are edited or have no rule
     */
    private List<String> walk(YamlConfiguration source, Set<String> whole, ImportReport.Builder report) {
        List<String> unread = new ArrayList<>();
        for (Map.Entry<String, Object> entry : source.getValues(true).entrySet()) {
            Object value = entry.getValue();
            if (value instanceof ConfigurationSection) {
                continue;
            }
            report.read(1);
            String path = entry.getKey();
            String[] keys = path.split("\\.");
            if (keys.length > 1 && keys[0].equals(CATEGORIES) && whole.contains(keys[1])) {
                continue;
            }
            CeKeys.Rule rule = CeKeys.rule(FILE, path).orElse(null);
            if (rule == null) {
                unread.add(path);
            } else if (rule.kind() != CeKeys.Kind.IMPORTED && defaults.edited(rule, FILE, path, value)) {
                if (rule.kind() == CeKeys.Kind.UNREAD) {
                    unread.add(path);
                } else {
                    report.skipped(noted(SOURCE, rule, path, value));
                }
            }
        }
        return unread;
    }

    /** Reports the keys {@code source} lacks that are not imported and have another value when they are missing. */
    private void missing(YamlConfiguration source, boolean settings, @Nullable ConfigurationSection listed,
                         Set<String> whole, ImportReport.Builder report) {
        for (CeKeys.Rule rule : CeKeys.all(FILE)) {
            if (rule.kind() != CeKeys.Kind.NOTED || rule.absent() == null) {
                continue;
            }
            List<String> paths = new ArrayList<>();
            if (!rule.pattern().startsWith(CATEGORIES + ".*.")) {
                if (settings) {
                    paths.add(rule.pattern());
                }
            } else if (listed != null) {
                for (String name : listed.getKeys(false)) {
                    if (!whole.contains(name)) {
                        paths.add(rule.pattern().replace("*", name));
                    }
                }
            }
            for (String path : paths) {
                if (source.get(path) == null && defaults.edited(rule, FILE, path, null)) {
                    report.skipped(noted(SOURCE, rule, path, rule.absent()));
                }
            }
        }
    }

    /**
     * The skipped line for the key {@code path}, which {@code rule} does not import.
     *
     * @param source how the line starts, which names the file of CrazyEnchantments
     * @param value the value of the key, which the line shows for a scalar
     */
    static String noted(String source, CeKeys.Rule rule, String path, Object value) {
        String[] keys = path.split("\\.");
        String id = keys.length > 1 ? keys[1].toLowerCase(Locale.ROOT) : "";
        boolean shown = rule.shape() == CeKeys.Shape.VALUE && !(value instanceof List<?>);
        return source + path + (shown ? " " + value : "") + " is not imported. "
            + String.valueOf(rule.note()).replace(CeKeys.ID, id);
    }

    /** The skipped line for the key {@code read}, which holds no whole number from {@code least} to {@code most}. */
    static String notWhole(CeSettingsDefaults.Read read, int least, int most, String key, String file) {
        return SOURCE + read.path() + " " + read.value() + " is not a whole number from " + least + " to " + most
            + ", so it is not imported. Set " + key + " in " + file + " by hand.";
    }

    /** The skipped line for the key {@code read}, which holds no switch. */
    static String notSwitch(CeSettingsDefaults.Read read, String key, String file) {
        return SOURCE + read.path() + " " + read.value() + " is not true or false, so it is not imported. Set " + key
            + " in " + file + " by hand.";
    }

    /** The skipped line for the key {@code read}, which holds no currency. */
    static String noCurrency(CeSettingsDefaults.Read read, String key, String file) {
        return SOURCE + read.path() + " " + read.value() + " is no currency of CrazyEnchantments, which gave it for"
            + " free. Set " + key + " in " + file + " by hand.";
    }

    /**
     * Makes {@code changes} in {@code target}, or {@code parts} when the file writes a key of {@code changes} in a
     * form the import does not change.
     *
     * @param parts the same change as the keys beneath it, or {@code null} when there is no such form
     * @return whether the changes are made; a skipped line is reported when they are not
     */
    static boolean apply(YamlTarget target, List<YamlTarget.Change> changes, @Nullable List<YamlTarget.Change> parts,
                         ImportReport.Builder report) {
        YamlTarget.Outcome outcome = target.apply(changes);
        if (outcome instanceof YamlTarget.Form && parts != null) {
            outcome = target.apply(parts);
        }
        String key = String.join(" and ", changes.stream().map(YamlTarget.Change::path).toList());
        String value = String.join(" and ", changes.stream().map(YamlTarget.Change::value).toList());
        switch (outcome) {
            case YamlTarget.Done done -> {
                return true;
            }
            case YamlTarget.Form form -> report.skipped(target.name() + ": " + key + " could not be set to " + value
                + ". The file writes it in a form the import does not change. Set it by hand.");
            case YamlTarget.Rejected rejected -> report.skipped(target.name() + ": " + key + " " + value
                + " is not imported. The file would not load with it: " + rejected.problem());
        }
        return false;
    }
}
