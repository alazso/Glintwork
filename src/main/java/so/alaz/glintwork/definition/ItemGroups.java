package so.alaz.glintwork.definition;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Ids;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigReader;

/**
 * The groups of {@code groups.yml}: the item groups under {@code groups}, each a named set of item types that
 * enchantment definitions refer to, the block groups under {@code block-groups}, each a named set of block types
 * the mining effects break, and the entity groups under {@code entity-groups}, each a named set of entity types the
 * conditions of mob enchantments count. Immutable.
 *
 * <p>An item group lists item types under {@code materials}, item tags under {@code tags} and other item groups
 * under {@code include}, and takes item types out again under {@code exclude}. A block group does the same with
 * block types, block tags and other block groups. An entity group lists entity types under {@code types}, entity
 * type tags under {@code tags} and other entity groups under {@code include}, and takes entity types out again under
 * {@code exclude}.
 */
public final class ItemGroups {

    /** The key that holds the layout version of {@code groups.yml}. */
    public static final String VERSION_KEY = "config-version";
    /** The key that holds the block groups. */
    public static final String BLOCK_GROUPS = "block-groups";
    /** The key that holds the entity groups. */
    public static final String ENTITY_GROUPS = "entity-groups";
    /** No group at all. */
    public static final ItemGroups EMPTY = new ItemGroups(Map.of(), Map.of(), Map.of(), Set.of(), Map.of(), Set.of());

    private static final String ITEM_GROUPS = "groups";
    private static final List<String> SECTIONS = List.of(ITEM_GROUPS, BLOCK_GROUPS, ENTITY_GROUPS, VERSION_KEY);

    private final Map<String, Set<String>> groups;
    private final Map<String, Set<String>> included;
    private final Map<String, Set<String>> blockGroups;
    private final Set<String> defaulted;
    private final Map<String, Set<String>> entityGroups;
    private final Set<String> defaultedEntities;

    private ItemGroups(Map<String, Set<String>> groups, Map<String, Set<String>> included,
                       Map<String, Set<String>> blockGroups, Set<String> defaulted,
                       Map<String, Set<String>> entityGroups, Set<String> defaultedEntities) {
        this.groups = Collections.unmodifiableMap(groups);
        this.included = Collections.unmodifiableMap(included);
        this.blockGroups = Collections.unmodifiableMap(blockGroups);
        this.defaulted = Collections.unmodifiableSet(defaulted);
        this.entityGroups = Collections.unmodifiableMap(entityGroups);
        this.defaultedEntities = Collections.unmodifiableSet(defaultedEntities);
    }

    /**
     * Reads the groups of a parsed {@code groups.yml} without defaults.
     *
     * @param fileName the name of the file, for the problems
     * @param source the item, block and entity types and tags of the server
     * @throws ConfigLoadException when the file has an error, with every error as a problem that names its path
     */
    public static ItemGroups read(YamlConfiguration yaml, String fileName, MaterialSource source)
        throws ConfigLoadException {
        return read(yaml, fileName, source, null);
    }

    /**
     * Reads the groups of a parsed {@code groups.yml}. Each block group and each entity group of {@code defaults}
     * that the file does not define is read as if the file held it, and listed by {@link #defaulted()} or
     * {@link #defaultedEntities()}. The file on disk is not changed; {@code yaml} is.
     *
     * @param fileName the name of the file, for the problems
     * @param source the item, block and entity types and tags of the server
     * @param defaults the {@code groups.yml} of the plugin jar, or {@code null} for no defaults
     * @throws ConfigLoadException when the file has an error, with every error as a problem that names its path
     */
    public static ItemGroups read(YamlConfiguration yaml, String fileName, MaterialSource source,
                                  @Nullable YamlConfiguration defaults) throws ConfigLoadException {
        Set<String> defaulted = defaults == null ? Set.of() : fill(yaml, defaults, BLOCK_GROUPS);
        Set<String> defaultedEntities = defaults == null ? Set.of() : fill(yaml, defaults, ENTITY_GROUPS);
        ConfigReader reader = new ConfigReader(yaml, fileName, line -> { });
        reader.value(VERSION_KEY);
        Set<String> names = reader.children(ITEM_GROUPS);
        if (names.isEmpty()) {
            reader.error(ITEM_GROUPS, "holds no group", "add at least one group with its materials");
        }
        Map<String, Entry> entries = entries(reader, Kind.ITEM, names, source);
        Map<String, Set<String>> resolved = resolveAll(reader, Kind.ITEM, entries);

        Map<String, Set<String>> blocks = section(reader, Kind.BLOCK, source);
        Map<String, Set<String>> entities = section(reader, Kind.ENTITY, source);

        Strict.rejectUnreadKeys(reader, ItemGroups::keys);
        empty(reader, Kind.ITEM, resolved);
        empty(reader, Kind.BLOCK, blocks);
        empty(reader, Kind.ENTITY, entities);
        fromDefaults(reader, Kind.BLOCK, defaulted, fileName);
        fromDefaults(reader, Kind.ENTITY, defaultedEntities, fileName);
        Strict.requireClean(reader);
        Map<String, Set<String>> included = new LinkedHashMap<>();
        for (String name : resolved.keySet()) {
            Set<String> reached = new LinkedHashSet<>();
            reach(name, entries, reached);
            included.put(name, Collections.unmodifiableSet(reached));
        }
        return new ItemGroups(resolved, included, blocks, defaulted, entities, defaultedEntities);
    }

    /**
     * Copies each group of the section {@code section} of {@code defaults} that {@code yaml} does not define into
     * {@code yaml}.
     *
     * @return the ids copied, in the order of {@code defaults}
     */
    private static Set<String> fill(YamlConfiguration yaml, YamlConfiguration defaults, String section) {
        ConfigurationSection shipped = defaults.getConfigurationSection(section);
        Object own = yaml.get(section);
        if (shipped == null || (own != null && !(own instanceof ConfigurationSection))) {
            return Set.of();
        }
        Set<String> copied = new LinkedHashSet<>();
        for (String id : shipped.getKeys(false)) {
            ConfigurationSection group = shipped.getConfigurationSection(id);
            String path = section + "." + id;
            if (group != null && !yaml.contains(path)) {
                yaml.createSection(path, group.getValues(false));
                copied.add(id);
            }
        }
        return copied;
    }

    /** The ids of the item groups, in file order. */
    public Set<String> ids() {
        return groups.keySet();
    }

    /** The item types of the item group {@code group}, or an empty set for an id that is not an item group. */
    public Set<String> materials(String group) {
        return groups.getOrDefault(group, Set.of());
    }

    /**
     * Whether the item group {@code group} holds the item type {@code material}, given as {@link MaterialSource}
     * writes it.
     */
    public boolean contains(String group, String material) {
        return materials(group).contains(material);
    }

    /**
     * The item groups {@code group} includes, directly or through the groups it includes, each once, depth first in
     * the order the {@code include} lists name them. Empty for a group that includes none and for an id that is not
     * an item group.
     */
    public Set<String> included(String group) {
        return included.getOrDefault(group, Set.of());
    }

    /** Whether any of the item groups {@code groups} holds the item type {@code material}. */
    public boolean matches(Collection<String> groups, String material) {
        return groups.stream().anyMatch(group -> contains(group, material));
    }

    /** The ids of the block groups: those of the file in file order, then those taken from the defaults. */
    public Set<String> blockIds() {
        return blockGroups.keySet();
    }

    /** The block types of the block group {@code group}, or an empty set for an id that is not a block group. */
    public Set<String> blocks(String group) {
        return blockGroups.getOrDefault(group, Set.of());
    }

    /**
     * Whether the block group {@code group} holds the block type {@code type}, given as {@link MaterialSource}
     * writes it.
     */
    public boolean holdsBlock(String group, String type) {
        return blocks(group).contains(type);
    }

    /** The ids of the block groups the file does not define, which come from the defaults of the plugin jar. */
    public Set<String> defaulted() {
        return defaulted;
    }

    /** The ids of the entity groups: those of the file in file order, then those taken from the defaults. */
    public Set<String> entityIds() {
        return entityGroups.keySet();
    }

    /** The entity types of the entity group {@code group}, or an empty set for an id that is not an entity group. */
    public Set<String> entities(String group) {
        return entityGroups.getOrDefault(group, Set.of());
    }

    /**
     * Whether the entity group {@code group} holds the entity type {@code type}, given as {@link MaterialSource}
     * writes it.
     */
    public boolean holdsEntity(String group, String type) {
        return entities(group).contains(type);
    }

    /** The ids of the entity groups the file does not define, which come from the defaults of the plugin jar. */
    public Set<String> defaultedEntities() {
        return defaultedEntities;
    }

    /** Which section of groups is read. */
    private enum Kind {
        ITEM(ITEM_GROUPS, "item", "an item group", "materials", "types", "an item tag"),
        BLOCK(BLOCK_GROUPS, "block", "a block group", "materials", "types", "a block tag"),
        ENTITY(ENTITY_GROUPS, "entity", "an entity group", "types", "materials", "an entity type tag");

        private final String section;
        private final String noun;
        private final String group;
        private final String list;
        private final String misnamed;
        private final String tag;

        /**
         * @param group what a group of the section is called
         * @param list the key of the list of types a group of the section holds
         * @param misnamed the key of the list of types of the other sections, which a group of the section does not
         *     have
         * @param tag what a tag of the section is called
         */
        Kind(String section, String noun, String group, String list, String misnamed, String tag) {
            this.section = section;
            this.noun = noun;
            this.group = group;
            this.list = list;
            this.misnamed = misnamed;
            this.tag = tag;
        }

        /** The keys a group of the section has. */
        List<String> keys() {
            return List.of(list, "tags", "include", "exclude");
        }
    }

    /** The key names the group of keys at {@code path} has, for the fix of a key the file does not have. */
    private static Collection<String> keys(String path) {
        if (path.isEmpty()) {
            return SECTIONS;
        }
        int dot = path.indexOf('.');
        String section = dot < 0 ? path : path.substring(0, dot);
        return Arrays.stream(Kind.values()).filter(kind -> kind.section.equals(section)).findFirst()
            .map(Kind::keys).orElse(List.of());
    }

    /**
     * The groups of the section of {@code kind}, resolved; empty when the file has no such section or when the
     * section is not a group of keys.
     */
    private static Map<String, Set<String>> section(ConfigReader reader, Kind kind, MaterialSource source) {
        Object section = reader.value(kind.section);
        if (section == null) {
            return Map.of();
        }
        if (!(section instanceof ConfigurationSection)) {
            reader.error(kind.section, "is " + ConfigReader.describe(section) + ", which is not a group of keys",
                "put " + kind.noun + " groups beneath it");
            return Map.of();
        }
        return resolveAll(reader, kind, entries(reader, kind, reader.children(kind.section), source));
    }

    /** Reports each group of {@code defaulted} that has an error as one that comes from the defaults. */
    private static void fromDefaults(ConfigReader reader, Kind kind, Set<String> defaulted, String fileName) {
        for (String id : defaulted) {
            String path = kind.section + "." + id;
            if (failed(reader, path)) {
                reader.error(path, "comes from the plugin's defaults because " + fileName + " does not define it",
                    "add " + path + " to " + fileName + " and set it yourself");
            }
        }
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

    private static Map<String, Entry> entries(ConfigReader reader, Kind kind, Set<String> names,
                                              MaterialSource source) {
        Map<String, Entry> entries = new LinkedHashMap<>();
        for (String name : names) {
            String path = kind.section + "." + name;
            if (!Ids.valid(name)) {
                reader.error(path, "is not a group id", "rename it to " + Ids.EXPECTED);
                continue;
            }
            if (!reader.isSection(path)) {
                reader.error(path, "is " + ConfigReader.describe(reader.value(path)) + ", which is not a group of keys",
                    "put " + kind.list + ", tags, include or exclude beneath it");
                continue;
            }
            String misnamed = path + "." + kind.misnamed;
            if (reader.value(misnamed) != null) {
                reader.error(misnamed, "is not a key of " + kind.group, "rename it to " + kind.list);
            }
            entries.put(name, new Entry(
                types(reader, kind, path + "." + kind.list, source),
                tags(reader, kind, path + ".tags", source),
                includes(reader, kind, path + ".include", name, names),
                types(reader, kind, path + ".exclude", source)));
        }
        return entries;
    }

    private static Map<String, Set<String>> resolveAll(ConfigReader reader, Kind kind, Map<String, Entry> entries) {
        Map<String, Set<String>> resolved = new LinkedHashMap<>();
        Set<String> looped = new HashSet<>();
        for (String name : entries.keySet()) {
            Set<String> types = resolve(kind, name, entries, new ArrayList<>(), looped, reader);
            if (types != null) {
                resolved.put(name, Collections.unmodifiableSet(types));
            }
        }
        return resolved;
    }

    private static void empty(ConfigReader reader, Kind kind, Map<String, Set<String>> resolved) {
        resolved.forEach((name, types) -> {
            String path = kind.section + "." + name;
            if (types.isEmpty() && !failed(reader, path)) {
                reader.error(path, "holds no " + kind.noun,
                    "add " + kind.list + ", tags or include, or remove the group");
            }
        });
    }

    /** Whether {@code reader} holds a problem at {@code path} or beneath it. */
    private static boolean failed(ConfigReader reader, String path) {
        return reader.problems().stream().map(ConfigProblem::path).anyMatch(problem -> problem != null
            && (problem.equals(path) || problem.startsWith(path + ".") || problem.startsWith(path + "[")));
    }

    /**
     * The types of the group {@code name}, or {@code null} when it or a group it includes has an error.
     *
     * @param trail the groups whose includes led here, outermost first
     * @param looped the groups already reported as including themselves
     */
    private static @Nullable Set<String> resolve(Kind kind, String name, Map<String, Entry> entries,
                                                 List<String> trail, Set<String> looped, ConfigReader reader) {
        Entry entry = entries.get(name);
        if (entry == null) {
            return null;
        }
        if (trail.contains(name)) {
            List<String> loop = trail.subList(trail.indexOf(name), trail.size());
            if (looped.stream().noneMatch(loop::contains)) {
                reader.error(kind.section + "." + name + ".include", "includes itself through "
                    + String.join(", ", loop), "remove one of these includes");
            }
            looped.addAll(loop);
            return null;
        }
        trail.add(name);
        Set<String> types = new TreeSet<>();
        boolean failed = !entry.complete();
        if (entry.materials() != null) {
            types.addAll(entry.materials());
        }
        if (entry.tagged() != null) {
            types.addAll(entry.tagged());
        }
        if (entry.includes() != null) {
            for (String included : entry.includes()) {
                Set<String> inner = resolve(kind, included, entries, trail, looped, reader);
                if (inner == null) {
                    failed = true;
                } else {
                    types.addAll(inner);
                }
            }
        }
        if (entry.excluded() != null) {
            types.removeAll(entry.excluded());
        }
        trail.removeLast();
        return failed ? null : types;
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

    private static @Nullable Set<String> types(ConfigReader reader, Kind kind, String path, MaterialSource source) {
        return switch (kind) {
            case ITEM -> names(reader, path, "an item of this server", source.items(), name -> null,
                "use the id of an item, such as diamond_sword");
            case BLOCK -> names(reader, path, "a block of this server", source.blocks(),
                name -> source.items().contains(name) ? name + " is an item; use the id of a block, such as stone"
                    : null,
                "use the id of a block, such as stone");
            case ENTITY -> names(reader, path, "an entity type of this server", source.entities(),
                name -> source.items().contains(name)
                    ? name + " is an item; use the id of an entity type, such as blaze" : null,
                "use the id of an entity type, such as blaze");
        };
    }

    private static @Nullable Set<String> tags(ConfigReader reader, Kind kind, String path, MaterialSource source) {
        boolean isList = reader.value(path) instanceof List<?>;
        List<String> texts = OptionTypes.list(reader, path, "a list");
        if (texts == null) {
            return null;
        }
        Set<String> types = new LinkedHashSet<>();
        boolean failed = false;
        for (int index = 0; index < texts.size(); index++) {
            String name = normal(texts.get(index));
            Optional<Set<String>> tagged = switch (kind) {
                case ITEM -> source.tag(name);
                case BLOCK -> source.blockTag(name);
                case ENTITY -> source.entityTag(name);
            };
            if (tagged.isEmpty()) {
                reader.error(isList ? path + "[" + index + "]" : path,
                    "is \"" + texts.get(index) + "\", which is not " + kind.tag + " of this server",
                    tagFix(kind, name, source));
                failed = true;
            } else {
                types.addAll(tagged.get());
            }
        }
        return failed ? null : types;
    }

    /** The fix for {@code name}, which is no tag of the section of {@code kind}. */
    private static String tagFix(Kind kind, String name, MaterialSource source) {
        return switch (kind) {
            case ITEM -> "use the id of an item tag, such as swords";
            case BLOCK -> source.tag(name).isPresent() ? name + " is an item tag; use a block tag, such as logs"
                : "use the id of a block tag, such as logs";
            case ENTITY -> source.tag(name).isPresent()
                ? name + " is an item tag; use an entity type tag, such as skeletons"
                : source.blockTag(name).isPresent()
                ? name + " is a block tag; use an entity type tag, such as skeletons"
                : "use the id of an entity type tag, such as skeletons";
        };
    }

    private static @Nullable Set<String> includes(ConfigReader reader, Kind kind, String path, String self,
                                                  Set<String> names) {
        Set<String> others = new LinkedHashSet<>(names);
        others.remove(self);
        return names(reader, path, "another " + kind.noun + " group of this file", others, name -> null, null);
    }

    /**
     * The names at {@code path}, each checked against {@code known}. The fix for an unknown name is the one
     * {@code mistaken} gives, else the closest known name, else {@code fallbackFix}, else the known names.
     */
    private static @Nullable Set<String> names(ConfigReader reader, String path, String noun, Set<String> known,
                                               Function<String, @Nullable String> mistaken,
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
            String fix = mistaken.apply(name);
            if (fix == null) {
                fix = closest != null ? "use " + closest : fallbackFix != null ? fallbackFix : Suggest.fix(name, known);
            }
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
