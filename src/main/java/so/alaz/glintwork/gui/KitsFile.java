package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Strict;
import so.alaz.glintwork.engine.OptionType;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.taffy.config.ConfigHolder;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigReader;

/**
 * The layout of the list of kits and of the preview of one kit, as {@code menus/kits.yml} gives it. The file places
 * the lists and the buttons and names materials. It holds no name, lore or title.
 *
 * @param list the layout of the list of kits
 * @param preview the layout of the preview of one kit
 */
public record KitsFile(Part list, Part preview) {

    /** The name of the file in the data folder and in the plugin jar. */
    public static final String NAME = "menus/kits.yml";
    /** The key that holds the layout version of the file. */
    public static final String VERSION_KEY = "config-version";
    /** The layout version this build reads. */
    public static final int VERSION = 1;

    private static final String PREVIEW = "preview";
    private static final List<String> KEYS = List.of(VERSION_KEY, "rows", "filler", "list", "slots", "empty-slot",
        "empty-item", "buttons", "slot", "material", PREVIEW);
    private static final int MAX_ROWS = 6;
    private static final int ROW = 9;

    /**
     * The layout of one of the two menus.
     *
     * @param rows the number of rows, 1 to 6
     * @param filler the material of every slot nothing else fills
     * @param slots the slots of the list, in the order it fills them
     * @param emptySlot the slot that says the list is empty, one of {@code slots}, or {@code null} for none
     * @param emptyItem the material of that slot
     * @param buttons the buttons, each on its own slot outside the list
     */
    public record Part(int rows, String filler, List<Integer> slots, @Nullable Integer emptySlot, String emptyItem,
                       List<ShopFile.Button> buttons) {

        /** Copies the lists. */
        public Part {
            slots = List.copyOf(slots);
            buttons = List.copyOf(buttons);
        }
    }

    /** The layout in effect and whether the kit menu may open. Safe for use by several threads. */
    public static final class Loaded {

        private final ConfigHolder<KitsFile> holder;
        private final AtomicBoolean open;

        private Loaded(ConfigHolder<KitsFile> holder, AtomicBoolean open) {
            this.holder = holder;
            this.open = open;
        }

        /**
         * The layout in effect: the file, or the layout of the jar while the file had a mistake at the start and no
         * reload has read it since.
         */
        public ConfigHolder<KitsFile> holder() {
            return holder;
        }

        /** Whether the kit menu may open: once the file read without a mistake, at the start or at a reload. */
        public BooleanSupplier open() {
            return open::get;
        }

        /**
         * Reads the file again and puts it in effect, and lets the menu open when it read without a mistake. A file
         * with a mistake leaves the layout in effect and whether the menu may open as they were.
         *
         * @return whether the file read without a mistake
         */
        public boolean reload() {
            boolean read = holder.reload();
            if (read) {
                open.set(true);
            }
            return read;
        }
    }

    /**
     * Reads the file at the start without ever failing: a file with a mistake leaves the layout of the jar in
     * effect, keeps the kit menu closed until a reload reads the file without one, and is named to {@code log}.
     *
     * @param file reads the file in the data folder, now and at each reload
     * @param shipped reads the file of the jar
     * @param log takes the line of a mistake at the start and the line of each failed reload
     * @throws IllegalStateException when the file of the jar has a mistake as well
     */
    public static Loaded load(ConfigHolder.Loader<KitsFile> file, ConfigHolder.Loader<KitsFile> shipped,
                              Consumer<String> log) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(shipped, "shipped");
        AtomicBoolean open = new AtomicBoolean(true);
        try {
            return new Loaded(ConfigHolder.load(file, log), open);
        } catch (ConfigLoadException failure) {
            log.accept(NAME + " has a mistake, so the kit menu is off until it is fixed and /glintwork reload is"
                + " run: " + failure.getMessage());
        }
        open.set(false);
        AtomicBoolean first = new AtomicBoolean(true);
        try {
            return new Loaded(ConfigHolder.load(() -> first.getAndSet(false) ? shipped.load() : file.load(), log),
                open);
        } catch (ConfigLoadException failure) {
            throw new IllegalStateException("the " + NAME + " of the jar has a mistake: " + failure.getMessage(),
                failure);
        }
    }

    /**
     * Reads a parsed {@code menus/kits.yml}.
     *
     * @param fileName the name of the file, for the problems
     * @param material whether a name is that of a material a menu can show
     * @throws ConfigLoadException when the file has an error, with a message that starts with {@code fileName} and
     *     every error as a problem that names its path
     */
    public static KitsFile read(YamlConfiguration yaml, String fileName, Predicate<String> material)
        throws ConfigLoadException {
        ConfigReader reader = new ConfigReader(yaml, fileName, line -> { });
        reader.value(VERSION_KEY);
        Part list = part(reader, "", KitsKind.BUTTONS, material);
        Part preview = null;
        if (reader.value(PREVIEW) == null) {
            reader.error(PREVIEW, "is missing", "add the layout of the preview of a kit beneath it");
        } else if (!reader.isSection(PREVIEW)) {
            reader.error(PREVIEW, "is " + ConfigReader.describe(reader.value(PREVIEW))
                + ", which is not a group of keys", "put rows, filler, list and buttons beneath it");
        } else {
            preview = part(reader, PREVIEW + ".", KitPreviewKind.BUTTONS, material);
        }
        Strict.rejectUnreadKeys(reader, KEYS);
        try {
            Strict.requireClean(reader);
        } catch (ConfigLoadException failure) {
            throw ConfigLoadException.withProblems(fileName + ": " + failure.getMessage(), failure.problems());
        }
        return new KitsFile(list, Objects.requireNonNull(preview, PREVIEW));
    }

    /** The menu under {@code prefix}, which is empty or ends in a dot; with an error, a part that is not used. */
    private static Part part(ConfigReader reader, String prefix, List<String> actions, Predicate<String> material) {
        Integer rows = required(reader, prefix + "rows", OptionTypes.integer(1, MAX_ROWS));
        String filler = material(reader, prefix + "filler", material);
        int size = (rows == null ? MAX_ROWS : rows) * ROW;
        Map<Integer, String> taken = new HashMap<>();
        List<Integer> slots = slots(reader, prefix + "list", size, taken);
        Integer emptySlot = null;
        String empty = prefix + "list.empty-slot";
        if (reader.value(empty) != null) {
            emptySlot = OptionTypes.integer(0, size - 1).read(reader, empty);
            if (emptySlot != null && !slots.contains(emptySlot)) {
                reader.error(empty, "is " + emptySlot + ", which is not a slot of " + prefix + "list.slots",
                    "use one of the slots of " + prefix + "list.slots");
                emptySlot = null;
            }
        }
        String emptyItem = reader.value(prefix + "list.empty-item") == null ? "PAPER"
            : material(reader, prefix + "list.empty-item", material);
        List<ShopFile.Button> buttons = new ArrayList<>();
        for (String name : reader.children(prefix + "buttons")) {
            String path = prefix + "buttons." + name;
            if (!actions.contains(name)) {
                String closest = Suggest.closest(name, actions);
                reader.error(path, "is not a button this menu has",
                    closest == null ? "remove it" : "rename it to " + closest + ", or remove it");
                continue;
            }
            ShopFile.Button button = button(reader, path, name, size, taken, material);
            if (button != null) {
                buttons.add(button);
            }
        }
        return new Part(rows == null ? 1 : rows, filler == null ? "" : filler, slots, emptySlot,
            emptyItem == null ? "" : emptyItem, buttons);
    }

    private static List<Integer> slots(ConfigReader reader, String list, int size, Map<Integer, String> taken) {
        List<Integer> slots = new ArrayList<>();
        if (reader.value(list) != null && !reader.isSection(list)) {
            reader.error(list, "is " + ConfigReader.describe(reader.value(list)) + ", which is not a group of keys",
                "put slots, empty-slot and empty-item beneath it");
            return slots;
        }
        String path = list + ".slots";
        Object value = reader.value(path);
        if (!(value instanceof List<?> listed) || listed.isEmpty()) {
            reader.error(path, value == null ? "is missing"
                : "is " + ConfigReader.describe(value) + ", which is not a list of slots",
                "list the slots of the list, such as [10, 11, 12]");
            return slots;
        }
        for (Object entry : listed) {
            if (!(entry instanceof Integer slot) || slot < 0 || slot >= size) {
                reader.error(path, "holds " + ConfigReader.describe(entry) + ", which is not a slot from 0 to "
                    + (size - 1), "use whole numbers from 0 to " + (size - 1));
                continue;
            }
            if (taken.putIfAbsent(slot, path) != null) {
                reader.error(path, "holds " + slot + " twice", "list each slot once");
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
                "use the name of an item, such as PAPER");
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
}
