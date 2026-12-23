package so.alaz.glintwork.ce;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.taffy.platform.ImportReport;

/** The default {@code config.yml} of CrazyEnchantments as the table of the jar describes it, and runs on it. */
final class CeConfigFixture {

    static final String FILE = "config.yml";
    static final CeSettingsDefaults DEFAULTS = CeSettingsDefaults.load();
    static final String UNSOLD = "CrazyEnchantments did not sell the lost books of common, rare, legendary, mythical."
        + " Glintwork does. To match, add lost-book: {enabled: false} to them in categories.yml.";
    static final String LIMITS = "CrazyEnchantments allowed 3 enchantments on an item and gave it 0 places before"
        + " permissions and slot crystals. Glintwork keeps enchanting.limit 10 and enchanting.base-limit 8 of"
        + " config.yml.";
    static final String UNSOLD_ITEMS = "CrazyEnchantments did not sell mystery-dust, transmog-scroll, slot-crystal,"
        + " protection-crystal, scrambler in its shop. Glintwork does. To match, set enabled: false for them under"
        + " shop.items in config.yml.";
    static final String PRICES = "CrazyEnchantments sold success-dust for 500 money, destroy-dust for 500 money,"
        + " white-scroll for 2000 money, black-scroll for 1000 money. Glintwork keeps its own prices for them under"
        + " shop.items in config.yml.";
    static final String FIREWORK = "Opening a lost book set off a firework in CrazyEnchantments (common, rare,"
        + " legendary, mythical). Glintwork has lost-books.firework false in config.yml.";
    static final String SOUND = "Opening a lost book played no sound in CrazyEnchantments (common, rare, legendary,"
        + " mythical). Glintwork has lost-books.sound true in config.yml.";

    static final String MONEY_WARNING = CeConfigImport.MONEY;
    static final String SHOP = "menus/shop.yml";
    static final String LANG = "lang/en.yml";
    private static final Set<String> ITEMS = new TestMaterials().items();
    /** Whether a name is that of a material of the test classpath, in any case. */
    static final Predicate<String> MATERIAL = name -> ITEMS.contains(name.toLowerCase(Locale.ROOT));

    private CeConfigFixture() {
    }

    /** The text of the file {@code name} of the plugin jar, such as {@code /config.yml}. */
    static String shipped(String name) {
        try (InputStream stream = CeConfigFixture.class.getResourceAsStream(name)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    static YamlConfiguration parse(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException failure) {
            throw new AssertionError(text, failure);
        }
        return yaml;
    }

    /**
     * The default file with every scalar and every list of names of the table. A text, which the table holds as a
     * hash, is left out.
     */
    static YamlConfiguration source() {
        return source(FILE);
    }

    /**
     * The default file {@code file} of CrazyEnchantments with every scalar and every list of names of the table. A
     * text, which the table holds as a hash, is left out.
     */
    static YamlConfiguration source(String file) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (String path : DEFAULTS.paths(file)) {
            String stored = DEFAULTS.of(file, path).orElseThrow();
            switch (CeKeys.rule(file, path).orElseThrow().shape()) {
                case VALUE -> yaml.set(path, typed(stored));
                case IDS -> yaml.set(path, List.of(stored.split(",")));
                case TEXT, SPACED -> { }
            }
        }
        return yaml;
    }

    private static Object typed(String stored) {
        if (stored.equals("true") || stored.equals("false")) {
            return Boolean.valueOf(stored);
        }
        if (stored.matches("-?[0-9]+")) {
            return Integer.valueOf(stored);
        }
        return stored.matches("-?[0-9]+\\.[0-9]+") ? (Object) Double.valueOf(stored) : stored;
    }

    /** The number of values of {@code yaml} that are no section. */
    static int leaves(ConfigurationSection yaml) {
        return (int) yaml.getValues(true).values().stream().filter(value -> !(value instanceof ConfigurationSection))
            .count();
    }

    /** The line of the table for every value of {@code yaml}, the default file {@code file}, in its order. */
    static List<String> table(String file, YamlConfiguration yaml) {
        List<String> lines = new ArrayList<>();
        yaml.getValues(true).forEach((path, value) -> {
            if (!(value instanceof ConfigurationSection)) {
                lines.add(file + "/" + path + "=" + CeSettingsDefaults.stored(
                    CeKeys.rule(file, path).orElseThrow(() -> new AssertionError(path + " has no rule")).shape(),
                    value));
            }
        });
        return lines;
    }

    static MemoryFile categories() {
        return new MemoryFile("categories.yml", shipped("/categories.yml"));
    }

    static MemoryFile config() {
        return new MemoryFile(FILE, shipped("/config.yml"));
    }

    static MemoryFile shop() {
        return new MemoryFile(SHOP, shipped("/" + SHOP));
    }

    /** The language file of the plugin jar as the file of the default locale. */
    static MemoryFile lang() {
        return new MemoryFile(LANG, shipped("/" + LANG));
    }

    /** Runs the import of {@code source} on the two files, without a shop file and on a language file of its own. */
    static ImportReport run(YamlConfiguration source, MemoryFile categories, MemoryFile config, boolean dryRun) {
        return run(source, categories, config, new MemoryFile(SHOP, null), lang(), dryRun);
    }

    /** Runs the import of {@code source} on the two files and {@code lang}, without a shop file. */
    static ImportReport run(YamlConfiguration source, MemoryFile categories, MemoryFile config, MemoryFile lang,
                            boolean dryRun) {
        return run(source, categories, config, new MemoryFile(SHOP, null), lang, dryRun);
    }

    /** Runs the import of {@code source} on the four files, with the lines of the texts in the one report. */
    static ImportReport run(YamlConfiguration source, MemoryFile categories, MemoryFile config, MemoryFile shop,
                            MemoryFile lang, boolean dryRun) {
        ImportReport.Builder report = ImportReport.builder();
        try {
            new CeConfigImport(DEFAULTS, MATERIAL).run(source, false,
                new CeConfigImport.Targets(categories, config, shop), new CeLangImport.Lang(lang, false, report),
                dryRun, report);
        } catch (IOException failure) {
            throw new AssertionError(failure);
        }
        return report.build();
    }
}
