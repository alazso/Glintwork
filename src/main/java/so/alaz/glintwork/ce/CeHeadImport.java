package so.alaz.glintwork.ce;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import so.alaz.taffy.platform.ImportReport;

/**
 * Reports an edited {@code HeadMap.yml} of CrazyEnchantments. Nothing of it is imported: CrazyEnchantments 2.9.0
 * reads every number under {@code HeadOdds} as 0, whatever the file holds.
 */
final class CeHeadImport {

    private static final String SECTION = "HeadOdds";

    private final CeSettingsDefaults defaults;

    /** @param defaults the default values of CrazyEnchantments */
    CeHeadImport(CeSettingsDefaults defaults) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
    }

    /**
     * Reads the parsed {@code HeadMap.yml} {@code source}.
     *
     * @param report receives one read for each value of the file, and one skipped line when the file differs from
     *     the default file
     */
    void run(YamlConfiguration source, ImportReport.Builder report) {
        source.getValues(true).values().stream().filter(value -> !(value instanceof ConfigurationSection))
            .forEach(value -> report.read(1));
        if (edited(source)) {
            report.skipped("HeadMap.yml of CrazyEnchantments is not imported. CrazyEnchantments 2.9.0 reads every"
                + " number under " + SECTION + " as 0, so Headless and Decapitation dropped no mob head. Set odds of"
                + " the entities in heads.yml by hand: 100 drops the head each time the enchantment hits.");
        }
    }

    /** Whether the heads of {@code source} or one of their numbers differ from the default file. */
    private boolean edited(YamlConfiguration source) {
        ConfigurationSection odds = source.getConfigurationSection(SECTION);
        Set<String> paths = new LinkedHashSet<>();
        if (odds != null) {
            odds.getKeys(false).forEach(key -> paths.add(SECTION + "." + key));
        }
        if (!paths.equals(defaults.paths(CeKeys.HEADS))) {
            return true;
        }
        for (String path : paths) {
            if (!(source.get(path) instanceof Number number)
                || number.doubleValue() != Double.parseDouble(defaults.of(CeKeys.HEADS, path).orElseThrow())) {
                return true;
            }
        }
        return false;
    }
}
