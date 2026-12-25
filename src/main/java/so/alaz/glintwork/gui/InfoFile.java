package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Strict;
import so.alaz.glintwork.engine.OptionType;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.glintwork.info.HeldMark;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigReader;

/**
 * The layout of the enchantment info menu as {@code menus/info.yml} gives it. The file places the list and the
 * buttons and names materials. It holds no name, lore or title.
 *
 * @param rows the number of rows, 1 to 6
 * @param filler the material of every slot nothing else fills
 * @param enchantment the material of the item of an enchantment
 * @param group the material of the item of an item group that {@code groups} does not name and that holds no item
 * @param groups the material of the item of an item group, by the id of the group
 * @param list the slots of the list, in the order it fills them
 * @param emptySlot the slot that says the list is empty, one of {@code list}, or {@code null} for none
 * @param emptyItem the material of that slot
 * @param entries the materials of the entries of the list of the held item
 * @param buttons the buttons, each on its own slot outside the list
 * @param warnings one line for each entry of {@code groups} that names no item group in effect
 */
public record InfoFile(int rows, String filler, String enchantment, String group, Map<String, String> groups,
                       List<Integer> list, @Nullable Integer emptySlot, String emptyItem, Entries entries,
                       List<ShopFile.Button> buttons, List<String> warnings) {

    /** The name of the file in the data folder and in the plugin jar. */
    public static final String NAME = "menus/info.yml";
    /** The key that holds the layout version of the file. */
    public static final String VERSION_KEY = "config-version";
    /** The layout version this build reads. */
    public static final int VERSION = 1;

    private static final List<String> KEYS = List.of(VERSION_KEY, "rows", "filler", "enchantment", "group", "groups",
        "list", "slots", "empty-slot", "empty-item", "entries", "on-item", "inactive", "fits", "conflicts", "no-fit",
        "buttons", "slot", "material");
    private static final int MAX_ROWS = 6;
    private static final int ROW = 9;

    /** Copies the collections. */
    public InfoFile {
        groups = Map.copyOf(groups);
        list = List.copyOf(list);
        buttons = List.copyOf(buttons);
        warnings = List.copyOf(warnings);
    }

    /**
     * Reads a parsed {@code menus/info.yml}.
     *
     * @param fileName the name of the file, for the problems
     * @param current the ids of the item groups in effect
     * @param material whether a name is that of a material a menu can show
     * @throws ConfigLoadException when the file has an error, with a message that starts with {@code fileName} and
     *     every error as a problem that names its path
     */
    public static InfoFile read(YamlConfiguration yaml, String fileName, Set<String> current,
                                Predicate<String> material) throws ConfigLoadException {
        ConfigReader reader = new ConfigReader(yaml, fileName, line -> { });
        reader.value(VERSION_KEY);
        Integer rows = required(reader, "rows", OptionTypes.integer(1, MAX_ROWS));
        String filler = material(reader, "filler", material);
        String enchantment = material(reader, "enchantment", material);
        String group = material(reader, "group", material);
        int size = (rows == null ? MAX_ROWS : rows) * ROW;
        Map<String, String> groups = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        for (String id : reader.children("groups")) {
            String path = "groups." + id;
            String item = material(reader, path, material);
            if (item != null) {
                groups.put(id, item);
            }
            if (!current.contains(id)) {
                warnings.add(path + " names an item group that groups.yml does not have, so it is not used.");
            }
        }
        Map<Integer, String> taken = new HashMap<>();
        List<Integer> list = slots(reader, size, taken);
        Integer emptySlot = null;
        if (reader.value("list.empty-slot") != null) {
            emptySlot = OptionTypes.integer(0, size - 1).read(reader, "list.empty-slot");
            if (emptySlot != null && !list.contains(emptySlot)) {
                reader.error("list.empty-slot", "is " + emptySlot + ", which is not a slot of list.slots",
                    "use one of the slots of list.slots");
                emptySlot = null;
            }
        }
        String emptyItem = reader.value("list.empty-item") == null ? "PAPER"
            : material(reader, "list.empty-item", material);
        Entries entries = entries(reader, enchantment == null ? Entries.ENCHANTED : enchantment, material);
        List<ShopFile.Button> buttons = new ArrayList<>();
        for (String name : reader.children("buttons")) {
            String path = "buttons." + name;
            if (!InfoKind.BUTTONS.contains(name)) {
                String closest = Suggest.closest(name, InfoKind.BUTTONS);
                reader.error(path, "is not a button this file has",
                    closest == null ? "remove it" : "rename it to " + closest + ", or remove it");
                continue;
            }
            ShopFile.Button button = button(reader, path, name, size, taken, material);
            if (button != null) {
                buttons.add(button);
            }
        }
        Strict.rejectUnreadKeys(reader, KEYS);
        try {
            Strict.requireClean(reader);
        } catch (ConfigLoadException failure) {
            throw ConfigLoadException.withProblems(fileName + ": " + failure.getMessage(), failure.problems());
        }
        return new InfoFile(rows, filler, enchantment, group, groups, list, emptySlot, emptyItem, entries, buttons,
            warnings);
    }

    /**
     * The material of the item of the item group {@code id}: the one {@link #groups} names, else the first of
     * {@code members} that is an item, else {@link #group}.
     *
     * @param members the item types of the group, as {@code groups.yml} gives them
     * @param material whether a name is that of a material a menu can show
     */
    public String groupMaterial(String id, Collection<String> members, Predicate<String> material) {
        String named = groups.get(id);
        if (named != null) {
            return named;
        }
        return members.stream().map(member -> member.toUpperCase(Locale.ROOT)).filter(material).findFirst()
            .orElse(group);
    }

    private static Entries entries(ConfigReader reader, String enchantment, Predicate<String> material) {
        Entries defaults = Entries.defaults(enchantment);
        if (reader.value("entries") != null && !reader.isSection("entries")) {
            reader.error("entries", "is " + ConfigReader.describe(reader.value("entries"))
                + ", which is not a group of keys", "put on-item, inactive, fits, conflicts and no-fit beneath it");
            return defaults;
        }
        return new Entries(entry(reader, "on-item", defaults.onItem(), material),
            entry(reader, "inactive", defaults.inactive(), material), entry(reader, "fits", defaults.fits(), material),
            entry(reader, "conflicts", defaults.conflicts(), material),
            entry(reader, "no-fit", defaults.noFit(), material));
    }

    private static String entry(ConfigReader reader, String key, String fallback, Predicate<String> material) {
        String path = "entries." + key;
        if (reader.value(path) == null) {
            return fallback;
        }
        String name = material(reader, path, material);
        return name == null ? fallback : name;
    }

    private static List<Integer> slots(ConfigReader reader, int size, Map<Integer, String> taken) {
        List<Integer> slots = new ArrayList<>();
        if (reader.value("list") != null && !reader.isSection("list")) {
            reader.error("list", "is " + ConfigReader.describe(reader.value("list")) + ", which is not a group of keys",
                "put slots, empty-slot and empty-item beneath it");
            return slots;
        }
        Object value = reader.value("list.slots");
        if (!(value instanceof List<?> listed) || listed.isEmpty()) {
            reader.error("list.slots", value == null ? "is missing"
                : "is " + ConfigReader.describe(value) + ", which is not a list of slots",
                "list the slots of the list, such as [10, 11, 12]");
            return slots;
        }
        for (Object entry : listed) {
            if (!(entry instanceof Integer slot) || slot < 0 || slot >= size) {
                reader.error("list.slots", "holds " + ConfigReader.describe(entry) + ", which is not a slot from 0 to "
                    + (size - 1), "use whole numbers from 0 to " + (size - 1));
                continue;
            }
            if (taken.putIfAbsent(slot, "list.slots") != null) {
                reader.error("list.slots", "holds " + slot + " twice", "list each slot once");
                continue;
            }
            slots.add(slot);
        }
        return slots;
    }

    private static ShopFile.@Nullable Button button(ConfigReader reader, String path, String action, int size,
                                                    Map<Integer, String> taken, Predicate<String> material) {
        if (!reader.isSection(path)) {
            reader.error(path, "is " + ConfigReader.describe(reader.value(path)) + ", which is not a group of keys",
                "put slot and material beneath it");
            return null;
        }
        Integer slot = required(reader, path + ".slot", OptionTypes.integer(0, size - 1));
        String item = material(reader, path + ".material", material);
        if (slot != null) {
            String other = taken.putIfAbsent(slot, path);
            if (other != null) {
                reader.error(path + ".slot", "is " + slot + ", a slot of " + other, "give each button its own slot");
                return null;
            }
        }
        return slot == null || item == null ? null : new ShopFile.Button(action, slot, item);
    }

    private static @Nullable String material(ConfigReader reader, String path, Predicate<String> material) {
        String name = required(reader, path, OptionTypes.text());
        if (name != null && !material.test(name)) {
            reader.error(path, "is " + ConfigReader.describe(name) + ", which is not an item",
                "use the name of an item, such as BOOK");
            return null;
        }
        return name;
    }

    private static <T> @Nullable T required(ConfigReader reader, String path, OptionType<T> type) {
        if (reader.value(path) == null) {
            reader.error(path, "is missing", "add " + type.expected());
            return null;
        }
        return type.read(reader, path);
    }

    /**
     * The material of each kind of entry in the list of the held item, as {@code entries} of the file names them.
     *
     * @param onItem the material of an enchantment on the item that does something
     * @param inactive the material of an enchantment on the item that is switched off or that no file has
     * @param fits the material of an enchantment that fits the item, whether or not it can go on now
     * @param conflicts the material of an enchantment that cannot share the item with one on it
     * @param noFit the material of an enchantment that does not fit the item
     */
    public record Entries(String onItem, String inactive, String fits, String conflicts, String noFit) {

        private static final String ENCHANTED = "ENCHANTED_BOOK";

        /** The materials of a file that leaves every key of {@code entries} out, with its enchantment material. */
        static Entries defaults(String enchantment) {
            return new Entries(enchantment, "WRITABLE_BOOK", "BOOK", "RED_DYE", "GRAY_DYE");
        }

        /** The material of an entry with {@code mark}. */
        public String material(HeldMark mark) {
            if (mark.inactive()) {
                return inactive;
            }
            return switch (mark.part()) {
                case ON_ITEM -> onItem;
                case FITS -> fits;
                case CONFLICTS -> conflicts;
                case NO_FIT -> noFit;
            };
        }
    }
}
