package so.alaz.glintwork.definition;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Ids;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigReader;

/**
 * The item groups of {@code groups.yml}: each a named set of item types that enchantment definitions refer to.
 * Immutable.
 *
 * <p>A group lists item types under {@code materials}, item tags under {@code tags} and other groups under
 * {@code include}, and takes item types out again under {@code exclude}.
 */
public final class ItemGroups {

    /** The key that holds the layout version of {@code groups.yml}. */
    public static final String VERSION_KEY = "config-version";
    /** No group at all. */
    public static final ItemGroups EMPTY = new ItemGroups(Map.of(), Map.of());

    private static final List<String> KEYS = List.of("materials", "tags", "include", "exclude");

    private final Map<String, Set<String>> groups;
    private final Map<String, Set<String>> included;

    private ItemGroups(Map<String, Set<String>> groups, Map<String, Set<String>> included) {
        this.groups = Collections.unmodifiableMap(groups);
        this.included = Collections.unmodifiableMap(included);
    }

    /**
     * Reads the groups of a parsed {@code groups.yml}.
     *
     * @param fileName the name of the file, for the problems
     * @param source the item types and tags of the server
     * @throws ConfigLoadException when the file has an error, with every error as a problem that names its path
     */
    public static ItemGroups read(YamlConfiguration yaml, String fileName, MaterialSource source)
        throws ConfigLoadException {
        ConfigReader reader = new ConfigReader(yaml, fileName, line -> { });
        reader.value(VERSION_KEY);
        Set<String> names = reader.children("groups");
        if (names.isEmpty()) {
            reader.error("groups", "holds no group", "add at least one group with its materials");
        }
        Map<String, Entry> entries = new LinkedHashMap<>();
        for (String name : names) {
            String path = "groups." + name;
            if (!Ids.valid(name)) {
                reader.error(path, "is not a group id", "rename it to " + Ids.EXPECTED);
                continue;
            }
            if (!reader.isSection(path)) {
                reader.error(path, "is " + ConfigReader.describe(reader.value(path)) + ", which is not a group of keys",
                    "put materials, tags, include or exclude beneath it");
                continue;
            }
            entries.put(name, new Entry(
                items(reader, path + ".materials", source),
                tags(reader, path + ".tags", source),
                includes(reader, path + ".include", name, names),
                items(reader, path + ".exclude", source)));
        }
        Map<String, Set<String>> resolved = new LinkedHashMap<>();
        Set<String> looped = new HashSet<>();
        for (String name : entries.keySet()) {
            Set<String> materials = resolve(name, entries, new ArrayList<>(), looped, reader);
            if (materials != null) {
                resolved.put(name, Collections.unmodifiableSet(materials));
            }
        }
        List<String> known = new ArrayList<>(KEYS);
        known.add("groups");
        known.add(VERSION_KEY);
        Strict.rejectUnreadKeys(reader, known);
        resolved.forEach((name, materials) -> {
            String path = "groups." + name;
            boolean failed = reader.problems().stream().map(ConfigProblem::path)
                .anyMatch(problem -> problem != null && problem.startsWith(path + "."));
            if (materials.isEmpty() && !failed) {
                reader.error(path, "holds no item", "add materials, tags or include, or remove the group");
            }
        });
        Strict.requireClean(reader);
        Map<String, Set<String>> included = new LinkedHashMap<>();
        for (String name : resolved.keySet()) {
            Set<String> reached = new LinkedHashSet<>();
            reach(name, entries, reached);
            included.put(name, Collections.unmodifiableSet(reached));
        }
        return new ItemGroups(resolved, included);
    }

    /** The ids of the groups, in file order. */
    public Set<String> ids() {
        return groups.keySet();
    }

    /** The item types of the group {@code group}, or an empty set for an id that is not a group. */
    public Set<String> materials(String group) {
        return groups.getOrDefault(group, Set.of());
    }

    /** Whether the group {@code group} holds the item type {@code material}, given as {@link MaterialSource} writes it. */
    public boolean contains(String group, String material) {
        return materials(group).contains(material);
    }

    /**
     * The groups {@code group} includes, directly or through the groups it includes, each once, depth first in the
     * order the {@code include} lists name them. Empty for a group that includes none and for an id that is not a
     * group.
     */
    public Set<String> included(String group) {
        return included.getOrDefault(group, Set.of());
    }

    /** Whether any of {@code groups} holds the item type {@code material}. */
    public boolean matches(Collection<String> groups, String material) {
        return groups.stream().anyMatch(group -> contains(group, material));
    }

    private record Entry(
        @Nullable Set<String> materials,
        @Nullable Set<String> tagged,
        @Nullable Set<String> includes,
        @Nullable Set<String> excluded) {

        boolean complete() {
            return materials != null && tagged != null && includes != null && excluded != null;
        }
    }

    /**
     * The item types of the group {@code name}, or {@code null} when it or a group it includes has an error.
     *
     * @param trail the groups whose includes led here, outermost first
     * @param looped the groups already reported as including themselves
     */
    private static @Nullable Set<String> resolve(String name, Map<String, Entry> entries, List<String> trail,
                                                 Set<String> looped, ConfigReader reader) {
        Entry entry = entries.get(name);
        if (entry == null) {
            return null;
        }
        if (trail.contains(name)) {
            List<String> loop = trail.subList(trail.indexOf(name), trail.size());
            if (looped.stream().noneMatch(loop::contains)) {
                reader.error("groups." + name + ".include", "includes itself through " + String.join(", ", loop),
                    "remove one of these includes");
            }
            looped.addAll(loop);
            return null;
        }
        trail.add(name);
        Set<String> materials = new TreeSet<>();
        boolean failed = !entry.complete();
        if (entry.materials() != null) {
            materials.addAll(entry.materials());
        }
        if (entry.tagged() != null) {
            materials.addAll(entry.tagged());
        }
        if (entry.includes() != null) {
            for (String included : entry.includes()) {
                Set<String> inner = resolve(included, entries, trail, looped, reader);
                if (inner == null) {
                    failed = true;
                } else {
                    materials.addAll(inner);
                }
            }
        }
        if (entry.excluded() != null) {
            materials.removeAll(entry.excluded());
        }
        trail.removeLast();
        return failed ? null : materials;
    }

    /** Adds to {@code reached} every group {@code name} includes, directly or through others. */
    private static void reach(String name, Map<String, Entry> entries, Set<String> reached) {
        Entry entry = entries.get(name);
        if (entry == null || entry.includes() == null) {
            return;
        }
        for (String inner : entry.includes()) {
            if (reached.add(inner)) {
                reach(inner, entries, reached);
            }
        }
    }

    private static @Nullable Set<String> items(ConfigReader reader, String path, MaterialSource source) {
        return names(reader, path, "an item of this server", source.items(),
            "use the id of an item, such as diamond_sword");
    }

    private static @Nullable Set<String> tags(ConfigReader reader, String path, MaterialSource source) {
        boolean isList = reader.value(path) instanceof List<?>;
        List<String> texts = OptionTypes.list(reader, path, "a list");
        if (texts == null) {
            return null;
        }
        Set<String> materials = new LinkedHashSet<>();
        boolean failed = false;
        for (int index = 0; index < texts.size(); index++) {
            String name = normal(texts.get(index));
            Set<String> tagged = source.tag(name).orElse(null);
            if (tagged == null) {
                reader.error(isList ? path + "[" + index + "]" : path,
                    "is \"" + texts.get(index) + "\", which is not an item tag of this server",
                    "use the id of an item tag, such as swords");
                failed = true;
            } else {
                materials.addAll(tagged);
            }
        }
        return failed ? null : materials;
    }

    private static @Nullable Set<String> includes(ConfigReader reader, String path, String self, Set<String> names) {
        Set<String> others = new LinkedHashSet<>(names);
        others.remove(self);
        return names(reader, path, "another group of this file", others, null);
    }

    private static @Nullable Set<String> names(ConfigReader reader, String path, String noun, Set<String> known,
                                               @Nullable String fallbackFix) {
        boolean isList = reader.value(path) instanceof List<?>;
        List<String> texts = OptionTypes.list(reader, path, "a list");
        if (texts == null) {
            return null;
        }
        Set<String> names = new LinkedHashSet<>();
        boolean failed = false;
        for (int index = 0; index < texts.size(); index++) {
            String name = normal(texts.get(index));
            if (known.contains(name)) {
                names.add(name);
                continue;
            }
            String closest = Suggest.closest(name, known);
            String fix = closest != null ? "use " + closest : fallbackFix != null ? fallbackFix
                : Suggest.fix(name, known);
            reader.error(isList ? path + "[" + index + "]" : path,
                "is \"" + texts.get(index) + "\", which is not " + noun, fix);
            failed = true;
        }
        return failed ? null : names;
    }

    private static String normal(String id) {
        String lower = id.toLowerCase(Locale.ROOT);
        return lower.startsWith("minecraft:") ? lower.substring("minecraft:".length()) : lower;
    }
}
