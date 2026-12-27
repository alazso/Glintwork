package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.MaterialSource;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries the items a server added to a type of the {@code Enchantment-Types.yml} of CrazyEnchantments, or took out
 * of one, over to the item group of that type in {@code groups.yml}. A type stands for the group of its name in
 * lower case, with {@code _} for {@code -}. An item the default file lists and the type still lists is left alone,
 * so a group keeps every item CrazyEnchantments never listed. A group that includes a changed group gets a line
 * that keeps its own items as its type lists them. A type the default file lacks only adds items. The import adds
 * to the {@code materials} and {@code exclude} lists of a group and changes nothing else.
 */
public final class CeGroupImport {

    /** The start of the warning that names the groups that include a changed group. */
    static final String FOLLOWING = "These groups include a changed group and follow the change: ";

    private static final String FILE = "groups.yml";
    private static final String MATERIALS = "materials";
    private static final String EXCLUDE = "exclude";

    private final CeDefaults defaults;
    private final MaterialSource source;

    /**
     * @param defaults the default values of CrazyEnchantments
     * @param source the item types of the server
     */
    public CeGroupImport(CeDefaults defaults, MaterialSource source) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
        this.source = Objects.requireNonNull(source, "source");
    }

    /**
     * One type that stands for a group of the file.
     *
     * @param type the type as the file of CrazyEnchantments writes it
     * @param desired the items the group is to hold
     * @param added the items the type lists and its default does not
     * @param removed the items the default of the type lists and the type does not
     */
    private record Typed(String type, Set<String> desired, Set<String> added, Set<String> removed) {
    }

    /** The text of the file while it is edited, with the lines to report once it is written. */
    private static final class Draft {

        private String text;
        private ItemGroups groups;
        private final Set<String> edited = new LinkedHashSet<>();
        private final List<String> lines = new ArrayList<>();

        Draft(String text, ItemGroups groups) {
            this.text = text;
            this.groups = groups;
        }
    }

    /**
     * Imports every type of {@code types}, the {@code Types} section of the file.
     *
     * @param groups the {@code groups.yml} of Glintwork
     * @param dryRun whether nothing is written
     * @param report receives one read for each type, one imported line for each list added to or to add to, and a
     *     skipped line or a warning for each type or item that is not carried over
     * @throws IOException when {@code groups} cannot be read or written
     */
    public void run(ConfigurationSection types, ImportFile groups, boolean dryRun, ImportReport.Builder report)
        throws IOException {
        String before;
        try {
            before = groups.read();
        } catch (CharacterCodingException failure) {
            report.skipped(FILE + " has errors, so no item type is imported. Fix it, then import again.");
            return;
        }
        if (before == null) {
            report.skipped(FILE + " does not exist, so no item type is imported.");
            return;
        }
        ItemGroups loaded = load(before);
        if (loaded == null) {
            report.skipped(FILE + " has errors, so no item type is imported. Fix it, then import again.");
            return;
        }
        Map<String, Typed> typed = typed(types, loaded, report);
        Draft draft = new Draft(before, loaded);
        List<String> order = new ArrayList<>(loaded.ids());
        order.removeIf(group -> !typed.containsKey(group));
        order.sort(Comparator.comparingInt(group -> loaded.included(group).size()));
        for (String group : order) {
            settle(group, typed.get(group), draft, report);
        }
        if (draft.edited.isEmpty()) {
            return;
        }
        List<String> following = loaded.ids().stream().filter(group -> !typed.containsKey(group)
            && loaded.included(group).stream().anyMatch(draft.edited::contains)).toList();
        if (!sound(before, loaded, draft, typed, following)) {
            report.skipped(FILE + " would not load with the imported items, so nothing was written to it.");
            return;
        }
        if (!dryRun && !groups.write(before, draft.text)) {
            report.skipped(FILE + " changed while the import ran, so no item type was written. Import again.");
            return;
        }
        draft.lines.forEach(report::imported);
        if (!following.isEmpty()) {
            report.warning(FOLLOWING + String.join(", ", following) + ".");
        }
    }

    /** The types that stand for a group of {@code loaded}, by the id of the group. */
    private Map<String, Typed> typed(ConfigurationSection types, ItemGroups loaded, ImportReport.Builder report) {
        Map<String, Typed> typed = new LinkedHashMap<>();
        Map<String, String> first = new HashMap<>();
        Set<String> seen = new TreeSet<>();
        for (String type : types.getKeys(false)) {
            report.read(1);
            seen.add(type.toLowerCase(Locale.ROOT));
            String group = group(type);
            String label = "Types." + type + ": ";
            String earlier = first.putIfAbsent(group, type);
            if (earlier != null) {
                report.skipped(label + earlier + " already stands for the group " + group + ".");
                continue;
            }
            if (!types.isList(type + ".Enchantable-Items")) {
                report.skipped(label + "Enchantable-Items is not a list.");
                continue;
            }
            Set<String> listed = new LinkedHashSet<>();
            for (String entry : types.getStringList(type + ".Enchantable-Items")) {
                String id = entry.strip().split("[:#]", 2)[0].strip().toLowerCase(Locale.ROOT).replace(' ', '_');
                if (source.items().contains(id)) {
                    listed.add(id);
                } else {
                    report.skipped(label + entry + " is not an item of this server. CrazyEnchantments reads it as"
                        + " stone.");
                }
            }
            Optional<Set<String>> standard = defaults.typeItems(type);
            boolean exists = loaded.ids().contains(group);
            if (standard.isPresent() && !exists) {
                report.skipped(label + FILE + " has no item group " + group + ".");
            } else if (standard.isPresent()) {
                Set<String> added = minus(listed, standard.get());
                Set<String> removed = minus(standard.get(), listed);
                Set<String> desired = new TreeSet<>(loaded.materials(group));
                desired.addAll(added);
                desired.removeAll(removed);
                if (desired.isEmpty()) {
                    report.skipped(label + "its list would leave the group " + group + " without items, so the"
                        + " group is not changed.");
                    typed.put(group, new Typed(type, new TreeSet<>(loaded.materials(group)), Set.of(), Set.of()));
                } else {
                    typed.put(group, new Typed(type, desired, added, removed));
                }
            } else if (exists) {
                Set<String> desired = new TreeSet<>(loaded.materials(group));
                desired.addAll(listed);
                typed.put(group, new Typed(type, desired, listed, Set.of()));
                report.warning("Types." + type + " is not a CrazyEnchantments default. Its items are added to the"
                    + " group " + group + " and none is taken out.");
            } else {
                report.skipped(label + "this type is not a CrazyEnchantments default and " + FILE + " has no item"
                    + " group " + group + ", so it is not imported. To use it, add to " + FILE + ":  " + group
                    + ": {materials: [" + String.join(", ", listed) + "]}  then import again.");
            }
        }
        for (String type : defaults.typeNames()) {
            if (!seen.contains(type.toLowerCase(Locale.ROOT))) {
                report.warning("Types has no " + type + ". CrazyEnchantments then puts its enchantments on no item."
                    + " Glintwork keeps the group " + group(type) + ".");
            }
        }
        return typed;
    }

    private static String group(String type) {
        return type.toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
    }

    private static Set<String> minus(Set<String> from, Set<String> taken) {
        Set<String> rest = new TreeSet<>(from);
        rest.removeAll(taken);
        return rest;
    }

    /** Brings the group {@code group} of the text of {@code draft} to the items {@code typed} wants. */
    private void settle(String group, Typed typed, Draft draft, ImportReport.Builder report) {
        Set<String> need = minus(typed.desired(), draft.groups.materials(group));
        if (!need.isEmpty()) {
            Set<String> excluded = excluded(draft.text, group);
            excluded.retainAll(need);
            if (!excluded.isEmpty()) {
                report.skipped(FILE + ": " + String.join(", ", excluded) + " are in the exclude list of " + group
                    + ". Take them out by hand to add them.");
                need.removeAll(excluded);
                typed.desired().removeAll(excluded);
            }
            Set<String> expected = new TreeSet<>(draft.groups.materials(group));
            expected.addAll(need);
            if (!need.isEmpty() && !add(group, MATERIALS, need, expected, draft, report)) {
                typed.desired().removeAll(need);
            } else if (!need.isEmpty()) {
                lines(group, MATERIALS, need, typed.added(), ", which " + typed.type() + " still lists", draft);
            }
        }
        Set<String> surplus = minus(draft.groups.materials(group), typed.desired());
        if (surplus.isEmpty()) {
            return;
        }
        if (add(group, EXCLUDE, surplus, typed.desired(), draft, report)) {
            lines(group, EXCLUDE, surplus, typed.removed(), ", which " + typed.type() + " does not list", draft);
        } else {
            typed.desired().clear();
            typed.desired().addAll(draft.groups.materials(group));
        }
    }

    /**
     * Adds {@code ids} to the list {@code key} of {@code group} in the text of {@code draft}, which is kept only
     * when it loads and the group then holds {@code expected}.
     *
     * @return whether the text is changed; a skipped line is reported when it is not
     */
    private boolean add(String group, String key, Set<String> ids, Set<String> expected, Draft draft,
                        ImportReport.Builder report) {
        Optional<String> changed = GroupsEdit.add(draft.text, group, key, List.copyOf(ids));
        ItemGroups check = changed.map(this::load).orElse(null);
        if (check == null || !check.materials(group).equals(expected)) {
            report.skipped(FILE + ": " + group + " " + key + " + " + String.join(", ", ids) + " could not be set,"
                + " because the file writes the list in a form the import does not change. Set it by hand.");
            return false;
        }
        draft.text = changed.get();
        draft.groups = check;
        draft.edited.add(group);
        return true;
    }

    /** Notes the lines for {@code ids}: one for those of {@code own}, and one with {@code reason} for the others. */
    private static void lines(String group, String key, Set<String> ids, Set<String> own, String reason,
                              Draft draft) {
        Set<String> direct = new TreeSet<>(ids);
        direct.retainAll(own);
        Set<String> carried = minus(ids, own);
        String start = FILE + ": " + group + " " + key + " + ";
        if (!direct.isEmpty()) {
            draft.lines.add(start + String.join(", ", direct));
        }
        if (!carried.isEmpty()) {
            draft.lines.add(start + String.join(", ", carried) + reason);
        }
    }

    /** The items the group {@code group} of {@code text} lists under {@code exclude}. */
    private static Set<String> excluded(String text, String group) {
        Set<String> excluded = new TreeSet<>();
        YamlConfiguration yaml = parse(text);
        if (yaml != null) {
            for (String id : yaml.getStringList("groups." + group + "." + EXCLUDE)) {
                String lower = id.toLowerCase(Locale.ROOT);
                excluded.add(lower.startsWith("minecraft:") ? lower.substring("minecraft:".length()) : lower);
            }
        }
        return excluded;
    }

    /**
     * Whether the text of {@code draft} loads, gives every typed group its items, leaves every group that neither is
     * typed nor is in {@code following} as it was, and holds the block groups and entity groups of {@code before}.
     */
    private boolean sound(String before, ItemGroups loaded, Draft draft, Map<String, Typed> typed,
                          List<String> following) {
        ItemGroups check = load(draft.text);
        if (check == null || !check.ids().equals(loaded.ids())) {
            return false;
        }
        for (String group : loaded.ids()) {
            Typed type = typed.get(group);
            if (type != null ? !check.materials(group).equals(type.desired())
                : !following.contains(group) && !check.materials(group).equals(loaded.materials(group))) {
                return false;
            }
        }
        return others(before).equals(others(draft.text));
    }

    /**
     * Every value under {@code block-groups} and {@code entity-groups} of {@code text} that is not a section, by its
     * path.
     */
    private static Map<String, Object> others(String text) {
        Map<String, Object> others = new HashMap<>();
        YamlConfiguration yaml = parse(text);
        for (String key : List.of(ItemGroups.BLOCK_GROUPS, ItemGroups.ENTITY_GROUPS)) {
            ConfigurationSection section = yaml == null ? null : yaml.getConfigurationSection(key);
            if (section != null) {
                section.getValues(true).forEach((path, value) -> {
                    if (!(value instanceof ConfigurationSection)) {
                        others.put(key + "." + path, value);
                    }
                });
            }
        }
        return others;
    }

    /**
     * The item groups of {@code text}, read without its block groups and entity groups, or {@code null} when it has
     * an error.
     */
    private @Nullable ItemGroups load(String text) {
        YamlConfiguration yaml = parse(text);
        if (yaml == null) {
            return null;
        }
        yaml.set(ItemGroups.BLOCK_GROUPS, null);
        yaml.set(ItemGroups.ENTITY_GROUPS, null);
        try {
            return ItemGroups.read(yaml, FILE, source);
        } catch (ConfigLoadException failure) {
            return null;
        }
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
