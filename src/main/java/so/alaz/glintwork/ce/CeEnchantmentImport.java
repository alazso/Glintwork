package so.alaz.glintwork.ce;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries the values a server edited in the {@code Enchantments.yml} of CrazyEnchantments over to the definition
 * files of Glintwork. A value equal to the default of CrazyEnchantments is left alone, so the definition keeps what
 * it has, and a value the definition already holds is not written again. It reads {@code Enabled}, {@code MaxPower},
 * {@code Enchantment-Type}, {@code Categories}, {@code Conflicts} and {@code Chance-System}, the last as written.
 */
public final class CeEnchantmentImport {

    private static final String MAX_POWER = "MaxPower";
    /** The most levels a definition has. */
    private static final int MOST_LEVELS = 255;

    private final CeAliases aliases;
    private final CeDefaults defaults;
    private final Supplier<Set<String>> groups;
    private final Supplier<Set<String>> categories;

    /**
     * @param aliases gives the Glintwork id of a CrazyEnchantments key
     * @param defaults the default values of CrazyEnchantments
     * @param groups the item groups in effect
     * @param categories the categories in effect
     */
    public CeEnchantmentImport(CeAliases aliases, CeDefaults defaults, Supplier<Set<String>> groups,
                               Supplier<Set<String>> categories) {
        this.aliases = Objects.requireNonNull(aliases, "aliases");
        this.defaults = Objects.requireNonNull(defaults, "defaults");
        this.groups = Objects.requireNonNull(groups, "groups");
        this.categories = Objects.requireNonNull(categories, "categories");
    }

    /** The definition files the import reads and changes. */
    public interface Store {

        /** The text of the definition file of {@code id}, or {@code null} when there is none. */
        @Nullable String read(String id) throws IOException;

        /**
         * Replaces the text {@code before} of the definition file of {@code id} with {@code after}.
         *
         * @return {@code false} when the file no longer holds {@code before}, and nothing was written
         */
        boolean write(String id, String before, String after) throws IOException;
    }

    /** One value to set in a definition file. */
    private record Edit(String label, String to, Function<String, Optional<String>> apply,
                        Function<YamlConfiguration, String> read) {
    }

    /**
     * Imports every key of {@code enchantments}, the {@code Enchantments} section of the file.
     *
     * @param store the definition files
     * @param dryRun whether nothing is written
     * @param report receives one read for each key, one imported line for each value set or to set, and a skipped
     *     line or a warning for each value that is not carried over
     */
    public void run(ConfigurationSection enchantments, Store store, boolean dryRun, ImportReport.Builder report) {
        run(enchantments, store, Set.of(), dryRun, report);
    }

    /**
     * Imports every key of {@code enchantments}, the {@code Enchantments} section of the file.
     *
     * @param store the definition files
     * @param onDisk the ids of the categories {@code categories.yml} holds, besides those in effect
     * @param dryRun whether nothing is written
     * @param report receives one read for each key, one imported line for each value set or to set, and a skipped
     *     line or a warning for each value that is not carried over
     */
    public void run(ConfigurationSection enchantments, Store store, Set<String> onDisk, boolean dryRun,
                    ImportReport.Builder report) {
        List<String> stale = new ArrayList<>();
        for (String key : enchantments.getKeys(false)) {
            report.read(1);
            ConfigurationSection entry = enchantments.getConfigurationSection(key);
            Optional<String> id = aliases.id(key);
            if (entry == null || id.isEmpty()) {
                report.skipped(key + ": Glintwork has no enchantment for this key.");
                continue;
            }
            if (entry.contains("Color") || entry.contains("BookColor")) {
                stale.add(key);
            }
            String sound = entry.getString("Sound");
            if (sound != null && !sound.isEmpty() && !sound.equalsIgnoreCase(CeDefaults.SOUND)) {
                report.warning(key + ": Sound " + sound + " is not imported. Glintwork plays one sound for every"
                    + " book.");
            }
            try {
                one(key, id.get(), entry, store, onDisk, dryRun, report);
            } catch (IOException failure) {
                report.skipped(key + ": enchantments/" + id.get() + ".yml could not be read or written: "
                    + failure.getMessage());
            }
        }
        if (!stale.isEmpty()) {
            report.warning("Color and BookColor are not imported. CrazyEnchantments 2.9.0 does not read them. Found"
                + " on: " + String.join(", ", stale) + ".");
        }
    }

    /**
     * The max-level {@link #run} sets in the definition of the Glintwork enchantment {@code id}: the
     * {@code MaxPower} of the last key of {@code enchantments} for that id that holds a whole number from 1 to
     * {@value #MOST_LEVELS} other than the default of CrazyEnchantments, or empty when no key does.
     */
    public OptionalInt maxLevel(ConfigurationSection enchantments, String id) {
        OptionalInt level = OptionalInt.empty();
        for (String key : enchantments.getKeys(false)) {
            ConfigurationSection entry = enchantments.getConfigurationSection(key);
            Integer power = entry == null || aliases.id(key).filter(id::equals).isEmpty() ? null : power(entry);
            CeDefaults.Entry standard = defaults.of(key).orElse(null);
            if (power != null && (standard == null || standard.maxPower() != power)) {
                level = OptionalInt.of(power);
            }
        }
        return level;
    }

    /** The {@code MaxPower} of {@code entry} when it is a whole number from 1 to {@value #MOST_LEVELS}, or null. */
    private static @Nullable Integer power(ConfigurationSection entry) {
        Integer power = whole(entry, MAX_POWER);
        return power == null || power < 1 || power > MOST_LEVELS ? null : power;
    }

    private void one(String key, String id, ConfigurationSection entry, Store store, Set<String> onDisk,
                     boolean dryRun, ImportReport.Builder report) throws IOException {
        String file = "enchantments/" + id + ".yml";
        String before = store.read(id);
        if (before == null) {
            report.skipped(key + ": " + file + " does not exist.");
            return;
        }
        YamlConfiguration current = parse(before);
        if (current == null) {
            report.skipped(key + ": " + file + " has errors. Fix it, then import again.");
            return;
        }
        CeDefaults.Entry standard = defaults.of(key).orElse(null);
        List<Edit> edits = new ArrayList<>();
        enabled(entry, current, edits);
        maxPower(key, entry, standard, current, edits, report);
        type(key, entry, standard, current, edits, report);
        categories(key, entry, standard, onDisk, current, edits, report);
        conflicts(key, id, entry, standard, current, edits, report);
        chance(key, entry, standard, current, edits, report);

        String text = before;
        List<String> lines = new ArrayList<>();
        for (Edit edit : edits) {
            String held = edit.read().apply(current);
            if (held.equals(edit.to())) {
                continue;
            }
            Optional<String> changed = edit.apply().apply(text);
            YamlConfiguration check = changed.map(CeEnchantmentImport::parse).orElse(null);
            if (check == null || !edit.read().apply(check).equals(edit.to())) {
                report.skipped(key + ": " + edit.label() + " " + edit.to() + " could not be set in " + file
                    + ", which writes it in a form the import does not change. Set it by hand.");
                continue;
            }
            text = changed.get();
            lines.add(id + ": " + edit.label() + " " + held + " to " + edit.to());
        }
        if (lines.isEmpty()) {
            return;
        }
        if (!dryRun && !store.write(id, before, text)) {
            report.skipped(key + ": " + file + " changed while the import ran. Import again.");
            return;
        }
        lines.forEach(report::imported);
    }

    /**
     * Sets the root key {@code key} to {@code value}. Gives empty when {@code current} holds the key and no line of
     * the text starts with it, as with a quoted key, so that the key is not written a second time.
     */
    private static Function<String, Optional<String>> root(YamlConfiguration current, String key, String value) {
        return text -> current.contains(key) && !text.lines().anyMatch(line -> line.startsWith(key + ":"))
            ? Optional.empty() : DefinitionEdit.root(text, key, value);
    }

    /** The whole number at {@code key}, also when it is written as text, or {@code null} for another value. */
    private static @Nullable Integer whole(ConfigurationSection section, String key) {
        if (section.isInt(key)) {
            return section.getInt(key);
        }
        try {
            return section.isString(key) ? Integer.valueOf(String.valueOf(section.getString(key)).strip()) : null;
        } catch (NumberFormatException failure) {
            return null;
        }
    }

    private static void enabled(ConfigurationSection entry, YamlConfiguration current, List<Edit> edits) {
        if ("false".equalsIgnoreCase(String.valueOf(entry.get("Enabled")).strip())) {
            edits.add(new Edit("enabled", "false", root(current, "enabled", "false"),
                yaml -> Boolean.toString(yaml.getBoolean("enabled", true))));
        }
    }

    private static void maxPower(String key, ConfigurationSection entry, CeDefaults.@Nullable Entry standard,
                                 YamlConfiguration current, List<Edit> edits, ImportReport.Builder report) {
        if (!entry.contains(MAX_POWER)) {
            return;
        }
        Integer power = power(entry);
        if (power == null) {
            report.skipped(key + ": MaxPower " + entry.get(MAX_POWER) + " is not a whole number from 1 to "
                + MOST_LEVELS + ".");
            return;
        }
        if (standard != null && standard.maxPower() == power) {
            return;
        }
        String value = Integer.toString(power);
        edits.add(new Edit("max-level", value, root(current, "max-level", value),
            yaml -> Integer.toString(yaml.getInt("max-level"))));
    }

    private void type(String key, ConfigurationSection entry, CeDefaults.@Nullable Entry standard,
                      YamlConfiguration current, List<Edit> edits, ImportReport.Builder report) {
        String type = entry.getString("Enchantment-Type");
        if (type == null || (standard != null && standard.type().equalsIgnoreCase(type))) {
            return;
        }
        String group = type.toLowerCase(Locale.ROOT).replace('-', '_');
        if (!groups.get().contains(group)) {
            report.skipped(key + ": Enchantment-Type " + type + " has no item group " + group + " in groups.yml.");
            return;
        }
        String value = "[" + group + "]";
        edits.add(new Edit("groups", value, root(current, "groups", value),
            yaml -> flow(strings(yaml, "groups"))));
    }

    private void categories(String key, ConfigurationSection entry, CeDefaults.@Nullable Entry standard,
                            Set<String> onDisk, YamlConfiguration current, List<Edit> edits,
                            ImportReport.Builder report) {
        if (!entry.isList("Categories")) {
            return;
        }
        Set<String> wanted = new TreeSet<>();
        entry.getStringList("Categories").forEach(category -> wanted.add(category.toLowerCase(Locale.ROOT)));
        if (standard != null && wanted.equals(lower(standard.categories()))) {
            return;
        }
        Set<String> known = categories.get();
        List<String> unknown = wanted.stream()
            .filter(category -> !known.contains(category) && !onDisk.contains(category)).toList();
        if (!unknown.isEmpty()) {
            report.skipped(key + ": Categories names " + String.join(", ", unknown) + ", which categories.yml does"
                + " not have. Add it there, then import again.");
            return;
        }
        String value = flow(wanted);
        edits.add(new Edit("categories", value, root(current, "categories", value),
            yaml -> flow(strings(yaml, "categories"))));
    }

    private void conflicts(String key, String own, ConfigurationSection entry, CeDefaults.@Nullable Entry standard,
                           YamlConfiguration current, List<Edit> edits, ImportReport.Builder report) {
        if (!entry.isList("Conflicts")) {
            return;
        }
        List<String> written = entry.getStringList("Conflicts");
        if (standard != null && lower(written).equals(lower(standard.conflicts()))) {
            return;
        }
        Set<String> wanted = new TreeSet<>();
        for (String other : written) {
            Optional<String> id = aliases.id(other);
            if (id.isPresent() && id.get().equals(own)) {
                report.warning(key + ": the conflict with itself is not imported.");
            } else if (id.isPresent()) {
                wanted.add(id.get());
            } else {
                report.warning(key + ": the conflict with " + other + " is not imported. Glintwork has no"
                    + " enchantment for that key.");
            }
        }
        String value = flow(wanted);
        edits.add(new Edit("conflicts", value, root(current, "conflicts", value),
            yaml -> flow(strings(yaml, "conflicts"))));
    }

    private static void chance(String key, ConfigurationSection entry, CeDefaults.@Nullable Entry standard,
                               YamlConfiguration current, List<Edit> edits, ImportReport.Builder report) {
        ConfigurationSection system = entry.getConfigurationSection("Chance-System");
        if (system == null || (!system.contains("Base") && !system.contains("Increase"))) {
            return;
        }
        Integer base = number(system, "Base", standard == null ? null : standard.base());
        Integer increase = number(system, "Increase",
            standard == null || standard.increase() == null ? Integer.valueOf(0) : standard.increase());
        if (base == null || increase == null || base < 0 || base > 100) {
            report.skipped(key + ": Chance-System needs a whole Base from 0 to 100 and a whole Increase.");
            return;
        }
        if (standard != null && base.equals(standard.base()) && increase.equals(standard.increase())) {
            return;
        }
        if (capped(current)) {
            report.skipped(key + ": the chance " + base + "/" + increase + " is not imported. The Glintwork"
                + " enchantment sets a max on its chance. Set it by hand.");
            return;
        }
        if (chances(current).size() != 1) {
            report.skipped(key + ": the chance " + base + "/" + increase + " is not imported. The Glintwork"
                + " enchantment has no single chance to set.");
            return;
        }
        String value = "{base: " + base + ", per-level: " + increase + "}";
        String told = base + "/" + increase;
        edits.add(new Edit("chance", told, text -> DefinitionEdit.chance(text, value), yaml -> {
            List<String> held = chances(yaml);
            return held.size() == 1 ? held.get(0) : "";
        }));
    }

    /** The whole number at {@code key}, {@code fallback} when the key is absent, or {@code null} for another value. */
    private static @Nullable Integer number(ConfigurationSection section, String key, @Nullable Integer fallback) {
        return section.contains(key) ? whole(section, key) : fallback;
    }

    /** Whether a chance of a trigger entry holds a key besides {@code base} and {@code per-level}. */
    private static boolean capped(YamlConfiguration yaml) {
        for (Map<?, ?> trigger : yaml.getMapList("triggers")) {
            if (trigger.get("chance") instanceof Map<?, ?> scaled
                && !Set.of("base", "per-level").containsAll(scaled.keySet())) {
                return true;
            }
        }
        return false;
    }

    /** The chance of each trigger entry that has one, as {@code base/per-level}. */
    private static List<String> chances(YamlConfiguration yaml) {
        List<String> chances = new ArrayList<>();
        for (Map<?, ?> trigger : yaml.getMapList("triggers")) {
            Object chance = trigger.get("chance");
            if (chance instanceof Map<?, ?> scaled) {
                Object perLevel = scaled.get("per-level");
                chances.add(scaled.get("base") + "/" + (perLevel == null ? 0 : perLevel));
            } else if (chance != null) {
                chances.add(chance + "/0");
            }
        }
        return chances;
    }

    /** The texts at {@code key}, which may be one text or a list, sorted. */
    private static Set<String> strings(YamlConfiguration yaml, String key) {
        Set<String> values = new TreeSet<>();
        if (yaml.isList(key)) {
            values.addAll(yaml.getStringList(key));
        } else if (yaml.isString(key)) {
            values.add(Objects.requireNonNull(yaml.getString(key)));
        }
        return values;
    }

    private static Set<String> lower(List<String> values) {
        Set<String> lower = new TreeSet<>();
        values.forEach(value -> lower.add(value.toLowerCase(Locale.ROOT)));
        return lower;
    }

    private static String flow(Set<String> values) {
        return "[" + String.join(", ", values) + "]";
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
