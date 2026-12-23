package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Originals;
import so.alaz.glintwork.definition.Strict;
import so.alaz.glintwork.engine.OptionType;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigReader;

/**
 * The layout of the shop as {@code menus/shop.yml} gives it. The file places buttons and names materials. It holds
 * no name, lore or title.
 *
 * @param rows the number of rows, 1 to 6
 * @param filler the material of every slot without a button
 * @param unavailable the material of the button of a category that sells nothing
 * @param buttons the buttons the menu can show, each on its own slot
 * @param warnings one line for each entry that was left out and each category the file does not place, apart
 *     from the category {@link Originals#CATEGORY}, which a file may leave out
 */
public record ShopFile(int rows, String filler, String unavailable, List<Button> buttons, List<String> warnings) {

    /** The name of the file in the data folder and in the plugin jar. */
    public static final String NAME = "menus/shop.yml";
    /** The key that holds the layout version of the file. */
    public static final String VERSION_KEY = "config-version";
    /** The layout version this build reads. */
    public static final int VERSION = 1;

    private static final List<String> KEYS =
        List.of(VERSION_KEY, "rows", "filler", "unavailable", "categories", "buttons", "slot", "material");
    private static final int MAX_ROWS = 6;
    private static final int ROW = 9;

    /**
     * One button.
     *
     * @param action the action of the menu the button has
     * @param slot the slot, counted from 0
     * @param material the name of the material
     */
    public record Button(String action, int slot, String material) {
    }

    /** Copies the lists. */
    public ShopFile {
        buttons = List.copyOf(buttons);
        warnings = List.copyOf(warnings);
    }

    /** Whether the file places a button that sells the category {@code id}. */
    public boolean sells(String id) {
        String action = ShopKind.action(id);
        return buttons.stream().anyMatch(button -> button.action().equals(action));
    }

    /**
     * Reads a parsed {@code menus/shop.yml}. An entry of a category that {@code current} or {@code registered}
     * lacks is checked, left out and named in a warning.
     *
     * @param fileName the name of the file, for the problems
     * @param registered the ids of the categories the menu has an action for
     * @param current the ids of the categories in effect
     * @param material whether a name is that of a material a menu can show
     * @throws ConfigLoadException when the file has an error, with a message that starts with {@code fileName} and
     *     every error as a problem that names its path
     */
    public static ShopFile read(YamlConfiguration yaml, String fileName, Set<String> registered, Set<String> current,
                                Predicate<String> material) throws ConfigLoadException {
        ConfigReader reader = new ConfigReader(yaml, fileName, line -> { });
        reader.value(VERSION_KEY);
        Integer rows = required(reader, "rows", OptionTypes.integer(1, MAX_ROWS));
        String filler = material(reader, "filler", material);
        String unavailable = material(reader, "unavailable", material);
        int size = (rows == null ? MAX_ROWS : rows) * ROW;
        Map<Integer, String> taken = new HashMap<>();
        List<Button> buttons = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Set<String> placed = reader.children("categories");
        for (String id : placed) {
            String path = "categories." + id;
            Button button = button(reader, path, ShopKind.action(id), size, taken, material);
            if (!current.contains(id)) {
                warnings.add(path + " names a category that categories.yml does not have, so its button is left out.");
            } else if (!registered.contains(id)) {
                warnings.add(path + " names a category that is new since the server started; restart the server to"
                    + " show its button.");
            } else if (button != null) {
                buttons.add(button);
            }
        }
        for (String id : current) {
            if (!placed.contains(id) && !id.equals(Originals.CATEGORY)) {
                warnings.add("categories." + id + " is missing, so the shop does not sell the category " + id + ".");
            }
        }
        for (String name : reader.children("buttons")) {
            String path = "buttons." + name;
            if (!ShopKind.FEATURES.contains(name)) {
                String closest = Suggest.closest(name, ShopKind.FEATURES);
                reader.error(path, "is not a button this file has",
                    closest == null ? "remove it" : "rename it to " + closest + ", or remove it");
                continue;
            }
            Button button = button(reader, path, name, size, taken, material);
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
        return new ShopFile(rows, filler, unavailable, buttons, warnings);
    }

    private static @Nullable Button button(ConfigReader reader, String path, String action, int size,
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
                reader.error(path + ".slot", "is " + slot + ", the slot of " + other, "give each button its own slot");
                return null;
            }
        }
        return slot == null || item == null ? null : new Button(action, slot, item);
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
}
