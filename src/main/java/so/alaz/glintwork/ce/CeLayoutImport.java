package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.gui.ShopFile;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries the shop layout a server edited in the {@code config.yml} of CrazyEnchantments over to
 * {@code menus/shop.yml}: the rows, and the slot and material of the button of each category, of the scrambler, the
 * blacksmith, the tinkerer and the info. A button CrazyEnchantments did not show loses its entry; the button of the
 * scrambler keeps its entry, and its slot and material are carried over only while CrazyEnchantments sold the
 * scrambler in its shop. Each change is kept only when the file still loads with it. The button of a category the
 * file lacks takes the next free slot when its own is held.
 */
final class CeLayoutImport {

    private static final String FILE = ShopFile.NAME;
    private static final String SOURCE = CeConfigImport.SOURCE;
    private static final int ROW = 9;
    private static final int LARGEST = 54;
    private static final String CATEGORIES = "categories.";
    private static final String SIZE = "GUISize";
    private static final String SCRAMBLER = "Scrambler";
    private static final Map<String, String> FEATURES = Map.of(SCRAMBLER, "scrambler", "BlackSmith", "blacksmith",
        "Tinker", "tinkerer", "Info", "info");
    private static final List<String> ORDER = List.of(SCRAMBLER, "BlackSmith", "Tinker", "Info");
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]+");
    private static final String SCRAMBLER_ITEM = "The scrambler itself stays a SUNFLOWER in Glintwork. Only its shop"
        + " button takes the item of Settings.Scrambler.Item.";

    private final CeSettingsDefaults defaults;
    private final Predicate<String> material;

    /**
     * @param defaults the default values of CrazyEnchantments
     * @param material whether a name is that of a material a menu can show
     */
    CeLayoutImport(CeSettingsDefaults defaults, Predicate<String> material) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
        this.material = Objects.requireNonNull(material, "material");
    }

    /**
     * One button of the shop of CrazyEnchantments.
     *
     * @param root the section of the file that holds the section of the button
     * @param name the name of the section of the button beneath {@code root}
     * @param key the key of the button in {@code menus/shop.yml}
     * @param switched whether {@code InGUI} of the button decides if its entry stays
     * @param warning the warning that holds once the entry of the button is added or its material is set, or
     *     {@code null}
     */
    private record Button(ConfigurationSection root, String name, String key, boolean switched,
                          @Nullable String warning) {
    }

    /**
     * Changes that are made together.
     *
     * @param line the imported line once they are made
     * @param warning the warning that holds once they are made, or {@code null}
     * @param added the entry the changes add for a category the file lacks, or {@code null}
     */
    private record Unit(List<YamlTarget.Change> changes, String line, @Nullable String warning,
                        @Nullable Added added) {
    }

    /**
     * An entry of a category the file lacks, which takes another free slot when its slot is held.
     *
     * @param key the key of the entry, such as {@code categories.godly}
     * @param slot the slot of Glintwork it asks for
     * @param material the material it shows
     */
    private record Added(String key, int slot, String material) {
    }

    /** What a run gathers before it changes the file. */
    private static final class Plan {

        private final List<String> removals = new ArrayList<>();
        private final List<Unit> units = new ArrayList<>();
    }

    /** The problem that keeps the parsed {@code menus/shop.yml} {@code yaml} from loading, or empty. */
    Optional<String> problem(YamlConfiguration yaml) {
        try {
            ShopFile.read(yaml, FILE, Set.of(), Set.of(), material);
            return Optional.empty();
        } catch (ConfigLoadException failure) {
            return Optional.of(String.valueOf(failure.getMessage()));
        }
    }

    /**
     * Whether a key of the layout is edited, so that {@code menus/shop.yml} has to be opened.
     *
     * @param settings the {@code Settings} section, or {@code null}
     * @param listed the {@code Categories} section, or {@code null}
     * @param categories the names of the categories of {@code listed} that the layout covers
     */
    boolean wanted(@Nullable ConfigurationSection settings, @Nullable ConfigurationSection listed,
                   Set<String> categories) {
        if (settings != null && defaults.read(CeKeys.CONFIG, settings, SIZE).edited()) {
            return true;
        }
        for (Button button : buttons(settings, listed, categories, Set.of())) {
            boolean item = read(button, "Item").edited();
            boolean placed = read(button, "Slot").edited() || item;
            if (button.switched() ? placed || read(button, "InGUI").edited() : item || placed && sold(button)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Imports the layout.
     *
     * @param settings the {@code Settings} section, or {@code null}
     * @param listed the {@code Categories} section, or {@code null}
     * @param categories the names of the categories of {@code listed} that {@code categories.yml} holds once the run
     *     is over
     * @param fresh the names of {@code categories} that {@code categories.yml} did not hold before the run
     * @param shop {@code menus/shop.yml}
     * @param notes receives the imported lines and the warnings
     * @param report receives a skipped line for each value that is not carried over
     */
    void run(@Nullable ConfigurationSection settings, @Nullable ConfigurationSection listed, Set<String> categories,
             Set<String> fresh, YamlTarget shop, CeConfigImport.Notes notes, ImportReport.Builder report) {
        Plan plan = new Plan();
        int size = LARGEST;
        if (settings != null) {
            CeSettingsDefaults.Read read = defaults.read(CeKeys.CONFIG, settings, SIZE);
            OptionalInt whole = CeValues.whole(read.value());
            boolean valid = whole.isPresent() && whole.getAsInt() >= ROW && whole.getAsInt() <= LARGEST
                && whole.getAsInt() % ROW == 0;
            if (valid) {
                size = whole.getAsInt();
            }
            int rows = shop.yaml().getInt("rows");
            if (read.edited() && !valid) {
                report.skipped(SOURCE + read.path() + " " + read.value() + " is not a multiple of " + ROW + " from "
                    + ROW + " to " + LARGEST + ", so it is not imported. Set rows in " + FILE + " by hand.");
            } else if (read.edited() && size / ROW != rows) {
                plan.units.add(new Unit(List.of(new YamlTarget.Change("rows", Integer.toString(size / ROW))),
                    FILE + ": rows " + rows + " to " + size / ROW, null, null));
            }
        }
        for (Button button : buttons(settings, listed, categories, fresh)) {
            one(button, size, shop, plan, report);
        }
        settle(plan, shop, notes, report);
    }

    /**
     * The buttons of the file: those of the categories of {@code categories} in file order, then the others.
     *
     * @param fresh the names of the categories whose button the shop shows only after a restart
     */
    private static List<Button> buttons(@Nullable ConfigurationSection settings,
                                        @Nullable ConfigurationSection listed, Set<String> categories,
                                        Set<String> fresh) {
        List<Button> buttons = new ArrayList<>();
        if (listed != null) {
            for (String name : listed.getKeys(false)) {
                if (categories.contains(name)) {
                    String id = name.toLowerCase(Locale.ROOT);
                    buttons.add(new Button(listed, name, "categories." + id, true, !fresh.contains(name) ? null
                        : "The category " + id + " is new. The shop shows its button after a restart of the"
                            + " server."));
                }
            }
        }
        if (settings != null) {
            for (String name : ORDER) {
                boolean scrambler = name.equals(SCRAMBLER);
                buttons.add(new Button(settings, name, "buttons." + FEATURES.get(name), !scrambler,
                    scrambler ? SCRAMBLER_ITEM : null));
            }
        }
        return buttons;
    }

    private CeSettingsDefaults.Read read(Button button, String key) {
        return defaults.read(CeKeys.CONFIG, button.root(), button.name() + "." + key);
    }

    /** Whether CrazyEnchantments sold the item of {@code button}, the scrambler, in its shop. */
    private boolean sold(Button button) {
        return CeValues.bool(read(button, "InGUI").value()).orElse(false);
    }

    private void one(Button button, int size, YamlTarget shop, Plan plan, ImportReport.Builder report) {
        String key = button.key();
        CeSettingsDefaults.Read slot = read(button, "Slot");
        CeSettingsDefaults.Read item = read(button, "Item");
        if (!button.switched()) {
            if (!sold(button)) {
                if (item.edited()) {
                    report.skipped(SOURCE + item.path() + " " + item.value() + " is not imported. The scrambler of"
                        + " Glintwork is always a SUNFLOWER, and CrazyEnchantments did not show its shop button.");
                }
                return;
            }
        } else {
            CeSettingsDefaults.Read shown = read(button, "InGUI");
            Optional<Boolean> on = CeValues.bool(shown.value());
            if (on.isEmpty()) {
                report.skipped(CeConfigImport.notSwitch(shown, key, FILE));
                return;
            }
            if (!on.get()) {
                if (shop.yaml().contains(key)) {
                    plan.removals.add(key);
                }
                return;
            }
        }
        OptionalInt place = slot.edited() ? slot(slot, size, key, report) : OptionalInt.empty();
        Optional<String> name = item.edited() ? item(item, key, report) : Optional.empty();
        String warning = button.warning();
        if (shop.yaml().isConfigurationSection(key)) {
            int held = shop.yaml().getInt(key + ".slot");
            if (place.isPresent() && place.getAsInt() != held) {
                plan.units.add(new Unit(List.of(new YamlTarget.Change(key + ".slot",
                    Integer.toString(place.getAsInt()))), FILE + ": " + key + ".slot " + held + " to "
                    + place.getAsInt(), null, null));
            }
            String shown = shop.yaml().getString(key + ".material");
            if (name.isPresent() && !name.get().equalsIgnoreCase(shown)) {
                plan.units.add(new Unit(List.of(new YamlTarget.Change(key + ".material", name.get())),
                    FILE + ": " + key + ".material " + shown + " to " + name.get(), warning, null));
            }
        } else if (place.isPresent() && name.isPresent()) {
            plan.units.add(new Unit(List.of(
                new YamlTarget.Change(key + ".slot", Integer.toString(place.getAsInt())),
                new YamlTarget.Change(key + ".material", name.get())),
                FILE + ": " + key + " added with slot " + place.getAsInt() + " and material " + name.get(),
                warning, key.startsWith(CATEGORIES) ? new Added(key, place.getAsInt(), name.get()) : null));
        } else {
            for (CeSettingsDefaults.Read read : List.of(slot, item)) {
                if (read == slot ? place.isPresent() : name.isPresent()) {
                    report.skipped(FILE + " has no " + key + ", so " + read.path() + " " + read.value()
                        + " is not imported. Add " + key + " there with slot and material by hand.");
                }
            }
        }
    }

    /** The slot of Glintwork for the edited slot {@code read}, or empty with a skipped line. */
    private static OptionalInt slot(CeSettingsDefaults.Read read, int size, String key,
                                    ImportReport.Builder report) {
        OptionalInt whole = CeValues.whole(read.value());
        if (whole.isEmpty() || whole.getAsInt() < 1 || whole.getAsInt() > size) {
            report.skipped(SOURCE + read.path() + " " + read.value() + " is not a slot from 1 to " + size
                + ", so it is not imported. Set " + key + ".slot in " + FILE + " by hand. CrazyEnchantments counts"
                + " slots from 1, Glintwork from 0.");
            return OptionalInt.empty();
        }
        return OptionalInt.of(whole.getAsInt() - 1);
    }

    /** The material of Glintwork for the edited item {@code read}, or empty with a skipped line. */
    private Optional<String> item(CeSettingsDefaults.Read read, String key, ImportReport.Builder report) {
        String hand = "Set " + key + ".material in " + FILE + " by hand.";
        if (!(read.value() instanceof String text) || !NAME.matcher(text.strip()).matches()) {
            report.skipped(SOURCE + read.path() + " " + read.value() + " is not imported. A shop button of Glintwork"
                + " takes the name of an item alone. " + hand);
            return Optional.empty();
        }
        String name = text.strip().toUpperCase(Locale.ROOT);
        if (!material.test(name)) {
            report.skipped(SOURCE + read.path() + " " + read.value() + " is not an item of this server, so it is not"
                + " imported. " + hand);
            return Optional.empty();
        }
        return Optional.of(name);
    }

    /**
     * Makes the changes of {@code plan}: each removal alone, then every unit at once. When the file does not take
     * them together, one unit after the other is tried for as long as one more is taken, and when none is, two of
     * the rest at once, so that two buttons can swap their slots beside a button that cannot move. An entry of a
     * category the file lacks that the file still does not take while another entry holds its slot is then added on
     * another free slot.
     */
    private static void settle(Plan plan, YamlTarget shop, CeConfigImport.Notes notes, ImportReport.Builder report) {
        for (String key : plan.removals) {
            switch (shop.remove(key)) {
                case YamlTarget.Done done -> notes.imported(shop, FILE + ": " + key
                    + " removed. CrazyEnchantments did not show it.");
                case YamlTarget.Form form -> report.skipped(FILE + ": " + key + " could not be removed. The file"
                    + " writes it in a form the import does not change. Remove it by hand.");
                case YamlTarget.Rejected rejected -> report.skipped(FILE + ": " + key + " is not removed. The file"
                    + " would not load without it: " + rejected.problem());
            }
        }
        List<Unit> open = new ArrayList<>(plan.units);
        Map<Unit, YamlTarget.Outcome> last = new HashMap<>();
        if (open.isEmpty() || together(open, shop)) {
            open.clear();
        }
        boolean taken = !open.isEmpty();
        while (taken) {
            taken = false;
            for (Unit unit : List.copyOf(open)) {
                YamlTarget.Outcome outcome = shop.apply(unit.changes());
                last.put(unit, outcome);
                if (outcome instanceof YamlTarget.Done) {
                    open.remove(unit);
                    taken = true;
                }
            }
            taken = taken || pair(open, shop);
        }
        Map<Unit, String> moved = new HashMap<>();
        Set<Unit> reported = new HashSet<>();
        for (Unit unit : List.copyOf(open)) {
            Added added = unit.added();
            if (added != null && last.get(unit) instanceof YamlTarget.Rejected rejected) {
                Optional<String> line = move(unit, added, rejected, shop, report);
                if (line.isPresent()) {
                    open.remove(unit);
                    moved.put(unit, line.get());
                } else {
                    reported.add(unit);
                }
            }
        }
        for (Unit unit : plan.units) {
            if (!open.contains(unit)) {
                notes.imported(shop, moved.getOrDefault(unit, unit.line()));
                if (unit.warning() != null) {
                    notes.warning(shop, unit.warning());
                }
            } else if (!reported.contains(unit)) {
                report.skipped(CeConfigImport.failed(shop, unit.changes(), last.get(unit)));
            }
        }
    }

    /**
     * Adds the entry {@code added}, which the file did not take on its own slot, on the first free slot after it up
     * to the last slot of the shop, and then from slot 0 on. A slot is free when no entry of {@code categories} or
     * {@code buttons} holds it and the file loads with the entry on it.
     *
     * @param unit the changes that add the entry on its own slot
     * @param refused what became of {@code unit}
     * @return the imported line, or empty when the entry is not added, with a skipped line reported
     */
    private static Optional<String> move(Unit unit, Added added, YamlTarget.Outcome refused, YamlTarget shop,
                                         ImportReport.Builder report) {
        String holder = holder(shop.yaml(), added.slot());
        if (holder == null) {
            report.skipped(CeConfigImport.failed(shop, unit.changes(), refused));
            return Optional.empty();
        }
        int last = shop.yaml().getInt("rows") * ROW - 1;
        List<Integer> free = new ArrayList<>();
        for (int slot = added.slot() + 1; slot <= last; slot++) {
            if (holder(shop.yaml(), slot) == null) {
                free.add(slot);
            }
        }
        for (int slot = 0; slot < Math.min(added.slot(), last + 1); slot++) {
            if (holder(shop.yaml(), slot) == null) {
                free.add(slot);
            }
        }
        String id = added.key().substring(CATEGORIES.length());
        if (free.isEmpty()) {
            report.skipped(FILE + ": " + added.key() + " is not added, as slot " + added.slot() + " holds " + holder
                + " and every other slot of the shop holds a button. The shop does not sell the category " + id
                + " until " + added.key() + " has a slot and material in " + FILE + ": add them by hand.");
            return Optional.empty();
        }
        YamlTarget.Outcome outcome = refused;
        for (int slot : free) {
            outcome = shop.apply(List.of(new YamlTarget.Change(added.key() + ".slot", Integer.toString(slot)),
                new YamlTarget.Change(added.key() + ".material", added.material())));
            if (outcome instanceof YamlTarget.Done) {
                return Optional.of(FILE + ": " + added.key() + " added with slot " + slot + " and material "
                    + added.material() + ". Slot " + added.slot() + " (" + (added.slot() + 1) + " in"
                    + " CrazyEnchantments, which counts from 1) holds " + holder + ".");
            }
        }
        report.skipped(CeConfigImport.failed(shop, unit.changes(), outcome));
        return Optional.empty();
    }

    /** The key of the entry of {@code categories} or {@code buttons} of {@code yaml} on {@code slot}, or null. */
    private static @Nullable String holder(YamlConfiguration yaml, int slot) {
        for (String group : List.of("categories", "buttons")) {
            ConfigurationSection section = yaml.getConfigurationSection(group);
            if (section == null) {
                continue;
            }
            for (String name : section.getKeys(false)) {
                if (section.isInt(name + ".slot") && section.getInt(name + ".slot") == slot) {
                    return group + "." + name;
                }
            }
        }
        return null;
    }

    /**
     * Makes the changes of the first two units of {@code open} that the file takes together, takes the two out of
     * {@code open}, and tells whether there were two such units.
     */
    private static boolean pair(List<Unit> open, YamlTarget shop) {
        for (int first = 0; first < open.size(); first++) {
            for (int second = first + 1; second < open.size(); second++) {
                if (together(List.of(open.get(first), open.get(second)), shop)) {
                    open.remove(second);
                    open.remove(first);
                    return true;
                }
            }
        }
        return false;
    }

    /** Makes the changes of every unit of {@code units} at once, and tells whether they are made. */
    private static boolean together(List<Unit> units, YamlTarget shop) {
        return shop.apply(units.stream().flatMap(unit -> unit.changes().stream()).toList())
            instanceof YamlTarget.Done;
    }
}
