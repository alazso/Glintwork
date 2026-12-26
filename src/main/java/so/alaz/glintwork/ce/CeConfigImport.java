package so.alaz.glintwork.ce;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.ImportReport;

/**
 * Imports the {@code config.yml} of CrazyEnchantments. The values a server edited under {@code Categories} go to
 * {@code categories.yml}, the edited settings that mean the same in Glintwork go to its {@code config.yml}, the
 * edited layout of the shop goes to {@code menus/shop.yml}, and the edited options of Rage, Wings, Blast, VeinMiner
 * and TreeFeller go to their definition files in a step of their own. The edited texts that Glintwork shows in the
 * same place go to a language file, and so does the name of a category the server added. Every other key
 * CrazyEnchantments 2.9.0 reads has a rule: an edited one gets a skipped line that names what to set by hand. A key
 * CrazyEnchantments does not read is listed in one warning. Each file of Glintwork is written once, and its
 * imported lines are reported only when it was written or the run is a dry run.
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
    private final CeLayoutImport layoutImport;
    private final CeOptionImport optionImport;

    /**
     * @param defaults the default values of CrazyEnchantments
     * @param material whether a name is that of a material a menu can show
     */
    public CeConfigImport(CeSettingsDefaults defaults, Predicate<String> material) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
        this.categoryImport = new CeCategoryImport(defaults);
        this.settingsImport = new CeSettingsImport(defaults);
        this.ratesImport = new CeRatesImport(defaults);
        this.langImport = new CeLangImport(defaults);
        this.layoutImport = new CeLayoutImport(defaults, material);
        this.optionImport = new CeOptionImport(defaults);
    }

    /**
     * Imports the options under {@code Settings.EnchantmentOptions} of the parsed file {@code source} that go to the
     * definition files of Glintwork, as {@link CeOptionImport} describes. A file without a {@code Settings} section
     * changes nothing.
     *
     * @param maxLevel gives the max-level the import of {@code Enchantments.yml} sets in the definition of an id, or
     *     empty when it sets none
     * @param store the definition files
     * @param dryRun whether nothing is written
     * @param report receives one imported line for each key of a definition file set or to set, a skipped line for
     *     each edited value that is not carried over, and a warning for what holds once a file is written
     */
    void definitions(YamlConfiguration source, Function<String, OptionalInt> maxLevel,
                     CeEnchantmentImport.Store store, boolean dryRun, ImportReport.Builder report) {
        ConfigurationSection settings = source.getConfigurationSection(SETTINGS);
        if (settings != null) {
            optionImport.run(settings, maxLevel, store, dryRun, report);
        }
    }

    /**
     * The files of Glintwork one run may change, besides the language file.
     *
     * @param categories {@code categories.yml}
     * @param config {@code config.yml}
     * @param shop {@code menus/shop.yml}
     */
    public record Targets(ImportFile categories, ImportFile config, ImportFile shop) {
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
     * Imports the parsed file {@code source}. {@code menus/shop.yml} is read only when a key of the layout is edited,
     * and the language file only when a text is edited or the file has a category that the default file of
     * CrazyEnchantments lacks.
     *
     * @param latin1 whether the file was read as Latin-1, so that a letter outside ASCII may be wrong
     * @param targets the files of Glintwork
     * @param lang where the texts and the names of the added categories go, or {@code null} when none is imported
     * @param dryRun whether nothing is written
     * @param report receives one read for each value of the file, one imported line for each value or group of
     *     values set or to set, and a skipped line or a warning for what is not carried over. The imported lines
     *     about the language file go to the report of {@code lang}
     * @return the ids of the categories {@code categories.yml} holds once the run is over: those of the file with its
     *     changes when it was written or the run is a dry run, those of the file as it was opened when it was not
     *     written, and none when it could not be opened or the source has no {@code Categories} section
     * @throws IOException when a file of Glintwork cannot be read or written
     */
    public Set<String> run(YamlConfiguration source, boolean latin1, Targets targets,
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
            : YamlTarget.open(targets.categories(), CeCategoryImport::problem, "no category", report);
        YamlTarget configTarget = settings == null && listed == null ? null
            : YamlTarget.open(targets.config(), CeSettingsImport::problem, "no setting", report);
        Set<String> whole = listed == null ? Set.of() : categoryImport.run(listed, categoryTarget, notes, report);
        if (settings != null && configTarget != null) {
            settingsImport.run(settings, configTarget, notes, report);
            ratesImport.run(settings, configTarget, notes, report);
        }
        if (listed != null && configTarget != null) {
            categoryImport.switches(listed, whole, CeSettingsImport.settings(configTarget.yaml()).lostBooks(), notes);
        }
        Map<String, ConfigurationSection> added = new LinkedHashMap<>();
        if (listed != null) {
            for (String name : listed.getKeys(false)) {
                ConfigurationSection category = listed.getConfigurationSection(name);
                if (category != null && !whole.contains(name) && !defaults.category(FILE, name)) {
                    added.put(name, category);
                }
            }
        }
        if (lang != null) {
            Set<String> unnamed = new LinkedHashSet<>(whole);
            unnamed.addAll(added.keySet());
            langImport.config(source, unnamed, latin1, lang, dryRun, report);
        }
        List<String> unread = walk(source, whole, report);
        missing(source, settings != null, listed, whole, report);
        Set<String> warnings = new LinkedHashSet<>();
        Set<String> ids = Set.of();
        Set<String> before = Set.of();
        if (categoryTarget != null) {
            boolean written = flush(categoryTarget, false, notes, dryRun, warnings, report);
            before = CeCategoryImport.ids(categoryTarget.original());
            ids = written ? CeCategoryImport.ids(categoryTarget.yaml()) : before;
        }
        if (configTarget != null) {
            flush(configTarget, true, notes, dryRun, warnings, report);
        }
        Set<String> kept = new LinkedHashSet<>();
        Set<String> fresh = new LinkedHashSet<>();
        if (listed != null) {
            for (String name : listed.getKeys(false)) {
                String id = name.toLowerCase(Locale.ROOT);
                if (!whole.contains(name) && ids.contains(id)) {
                    kept.add(name);
                    if (!before.contains(id)) {
                        fresh.add(name);
                    }
                }
            }
        }
        if (layoutImport.wanted(settings, listed, kept)) {
            YamlTarget shop = YamlTarget.open(targets.shop(), layoutImport::problem, "no shop button", report);
            if (shop != null) {
                layoutImport.run(settings, listed, kept, fresh, shop, notes, report);
                flush(shop, false, notes, dryRun, warnings, report);
            }
        }
        added.keySet().retainAll(kept);
        if (lang != null) {
            CeCategoryNames.run(added, latin1, lang.file(), dryRun, lang.report());
        }
        warnings.addAll(notes.warnings);
        if (!unread.isEmpty()) {
            warnings.add("CrazyEnchantments 2.9.0 does not read these keys of " + FILE + ": "
                + String.join(", ", unread) + ".");
        }
        warnings.forEach(report::warning);
        return ids;
    }

    /**
     * Writes the changes of {@code target} unless the run is a dry run, and reports its imported lines when it was
     * written or the run is a dry run. A file that changed since it was opened gets a skipped line.
     *
     * @param settings whether {@code target} is the {@code config.yml} of Glintwork, whose loader warns
     * @param warnings receives the warnings that hold once the file is written
     * @return {@code false} when the file changed since it was opened, and nothing was written
     */
    private static boolean flush(YamlTarget target, boolean settings, Notes notes, boolean dryRun,
                                 Set<String> warnings, ImportReport.Builder report) throws IOException {
        if (!target.changed()) {
            return true;
        }
        if (!target.write(dryRun)) {
            report.skipped(target.name() + " changed while the import ran, so nothing was written to it. Import"
                + " again.");
            return false;
        }
        notes.imported.getOrDefault(target.name(), List.of()).forEach(report::imported);
        warnings.addAll(notes.written.getOrDefault(target.name(), Set.of()));
        if (settings) {
            List<String> before = new ArrayList<>();
            CeSettingsImport.settings(target.original(), before::add);
            CeSettingsImport.settings(target.yaml(), line -> {
                if (!before.contains(line)) {
                    warnings.add(target.name() + ": " + line);
                }
            });
        }
        return true;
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
     * What an imported line ends with when the cost brought the currency {@code currency} of CrazyEnchantments
     * along.
     */
    static String carried(String currency) {
        return ". The cost comes with " + currency + ", the currency CrazyEnchantments charged it in.";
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
        if (outcome instanceof YamlTarget.Done) {
            return true;
        }
        report.skipped(failed(target, changes, outcome));
        return false;
    }

    /**
     * The skipped line for {@code changes}, which {@code target} did not take.
     *
     * @param outcome what became of the changes, which is not {@link YamlTarget.Done}
     */
    static String failed(YamlTarget target, List<YamlTarget.Change> changes, YamlTarget.Outcome outcome) {
        YamlTarget.Change first = changes.getFirst();
        if (changes.size() == 1) {
            return outcome instanceof YamlTarget.Rejected rejected
                ? target.name() + ": " + first.path() + " " + first.value() + " is not imported. The file would not"
                    + " load with it: " + rejected.problem()
                : target.name() + ": " + first.path() + " could not be set to " + first.value() + ". The file writes"
                    + " it in a form the import does not change. Set it by hand.";
        }
        if (outcome instanceof YamlTarget.Rejected rejected) {
            return target.name() + ": " + joined(changes.stream().map(change -> change.path() + " " + change.value())
                .toList()) + " are not imported. The file would not load with them: " + rejected.problem();
        }
        List<String> parts = new ArrayList<>();
        parts.add(first.path() + " could not be set to " + first.value());
        changes.subList(1, changes.size()).forEach(change -> parts.add(change.path() + " to " + change.value()));
        return target.name() + ": " + joined(parts) + ". The file writes them in a form the import does not change."
            + " Set them by hand.";
    }

    /** {@code parts} with a comma between each two of them and {@code and} before the last. */
    private static String joined(List<String> parts) {
        if (parts.size() < 2) {
            return String.join("", parts);
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
    }
}
