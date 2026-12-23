package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.TinkererFile;

/**
 * What the import does with each key CrazyEnchantments 2.9.0 reads or ships in {@code config.yml},
 * {@code Tinker.yml}, {@code BlockList.yml} and {@code HeadMap.yml}. A key is a dotted path, and {@code *} in a
 * pattern stands for one key of any name.
 */
final class CeKeys {

    /** The settings file of CrazyEnchantments. */
    static final String CONFIG = "config.yml";
    /** The file of CrazyEnchantments with what its tinkerer pays. */
    static final String TINKER = "Tinker.yml";
    /** The file of CrazyEnchantments with the blocks Blast breaks. */
    static final String BLOCKS = "BlockList.yml";
    /** The file of CrazyEnchantments with the odds of mob heads. */
    static final String HEADS = "HeadMap.yml";
    /** What a note holds in place of the id of the category the key belongs to. */
    static final String ID = "<id>";

    private static final String SETTINGS = "Settings.";
    private static final String OPTIONS = SETTINGS + "EnchantmentOptions.";
    private static final String CATEGORY = "Categories.*.";
    private static final String LANG = "the lang file";
    private static final String SHOP = "menus/shop.yml";
    private static final String NONE = "Glintwork has no such setting.";
    private static final String FIXED = "The item is fixed in Glintwork.";
    private static final String MODEL = "Glintwork has no item model setting.";
    private static final String GLOW = "Glintwork has no glow setting for it.";
    private static final String SKULL = "Glintwork has no skull owner setting.";
    private static final String BOOK = "A book of Glintwork is always a glowing BOOK.";
    private static final String KITS = "Glintwork has no kits.";
    private static final String POINTER = "The scrambler menu of Glintwork has no pointer.";
    private static final String SHOP_TEXT = "Glintwork writes the shop text and the price of this item itself.";
    private static final String BUTTON = "Glintwork has no such setting for a shop button.";
    private static final String LOST = "Glintwork lists lost books on their own page and shows the item itself.";
    private static final String LOST_EFFECT = "Glintwork has one firework and one sound for lost books.";

    private static final Map<String, Table> TABLES = Map.of(CONFIG, config(), TINKER, tinker(), BLOCKS, blocks(),
        HEADS, heads());

    private CeKeys() {
    }

    /** What the import does with a key. */
    enum Kind {
        /** An importer class reads the key. */
        IMPORTED,
        /** The key is not imported, and an edited value gets a skipped line with the note of the rule. */
        NOTED,
        /** CrazyEnchantments 2.9.0 ships the key and does not read it. */
        UNREAD
    }

    /** How the value of a key is compared with its default. */
    enum Shape {
        /** One scalar, compared as text without regard to letter case. */
        VALUE,
        /** A text or a list of texts, compared by the hash of its lines without colour codes. */
        TEXT,
        /** A list of names, compared as a set without regard to letter case. */
        IDS
    }

    /**
     * The rule of the keys that match a pattern.
     *
     * @param pattern the dotted path of the key, where {@code *} stands for one key
     * @param kind what the import does with the key
     * @param shape how its value is compared with its default
     * @param absent the value CrazyEnchantments uses when the key is missing, as text, or {@code null} when a
     *     missing key never counts as edited
     * @param note the sentence a skipped line ends with, where {@link #ID} stands for the id of the category, or
     *     {@code null} for a key that gets no such line
     */
    record Rule(String pattern, Kind kind, Shape shape, @Nullable String absent, @Nullable String note) {
    }

    /** The rules of one file: those without a star by their pattern, and the others in order. */
    private static final class Table {

        private final List<Rule> all = new ArrayList<>();
        private final Map<String, Rule> exact = new HashMap<>();
        private final List<Rule> starred = new ArrayList<>();

        private void add(Kind kind, Shape shape, @Nullable String absent, @Nullable String note,
                         String... patterns) {
            for (String pattern : patterns) {
                Rule rule = new Rule(pattern, kind, shape, absent, note);
                all.add(rule);
                if (!pattern.contains("*")) {
                    exact.put(pattern, rule);
                } else {
                    starred.add(rule);
                }
            }
        }

        void imported(String absent, String... patterns) {
            add(Kind.IMPORTED, Shape.VALUE, absent, null, patterns);
        }

        void read(String... patterns) {
            add(Kind.IMPORTED, Shape.VALUE, null, null, patterns);
        }

        void importedIds(String... patterns) {
            add(Kind.IMPORTED, Shape.IDS, null, null, patterns);
        }

        void noted(String note, String... patterns) {
            add(Kind.NOTED, Shape.VALUE, null, note, patterns);
        }

        void absent(String absent, String note, String... patterns) {
            add(Kind.NOTED, Shape.VALUE, absent, note, patterns);
        }

        void text(String note, String... patterns) {
            add(Kind.NOTED, Shape.TEXT, null, note, patterns);
        }

        void ids(String note, String... patterns) {
            add(Kind.NOTED, Shape.IDS, null, note, patterns);
        }

        void unread(String... patterns) {
            add(Kind.UNREAD, Shape.VALUE, null, null, patterns);
        }
    }

    /** The rule of the key {@code path} of the file {@code file}, or empty for a key without one. */
    static Optional<Rule> rule(String file, String path) {
        Table table = TABLES.get(file);
        if (table == null) {
            return Optional.empty();
        }
        Rule exact = table.exact.get(path);
        if (exact != null) {
            return Optional.of(exact);
        }
        String[] keys = path.split("\\.", -1);
        return table.starred.stream().filter(rule -> matches(rule.pattern().split("\\."), keys)).findFirst();
    }

    /** Every rule of the file {@code file}, in the order of its sections, or none for a file without rules. */
    static List<Rule> all(String file) {
        Table table = TABLES.get(file);
        return table == null ? List.of() : List.copyOf(table.all);
    }

    private static boolean matches(String[] pattern, String[] keys) {
        if (pattern.length != keys.length) {
            return false;
        }
        for (int index = 0; index < keys.length; index++) {
            if (!pattern[index].equals("*") && !pattern[index].equals(keys[index])) {
                return false;
            }
        }
        return true;
    }

    private static String hand(String key, String file) {
        return "Set " + key + " in " + file + " by hand.";
    }

    private static Table config() {
        Table table = new Table();
        general(table);
        items(table);
        buttons(table);
        sold(table);
        texts(table);
        mechanics(table);
        options(table);
        categories(table);
        return table;
    }

    private static Table tinker() {
        Table table = new Table();
        table.text(hand("gui.tinkerer.title", LANG), SETTINGS + "GUIName");
        table.read(SETTINGS + "Currency");
        table.text(hand("gui.tinkerer.confirm.name", LANG), SETTINGS + "TradeButton");
        table.text(hand("gui.tinkerer.confirm.lore", LANG), SETTINGS + "TradeButton-Lore");
        table.noted(FIXED, SETTINGS + "TradeButton-Type", SETTINGS + "BottleOptions.Item");
        table.noted(MODEL, SETTINGS + "TradeButton-Model.Namespace", SETTINGS + "TradeButton-Model.Key",
            SETTINGS + "BottleOptions.Model.Namespace", SETTINGS + "BottleOptions.Model.Key");
        table.text(hand("xp-bottle.name", LANG), SETTINGS + "BottleOptions.Name");
        table.text(hand("xp-bottle.lore", LANG) + " <points> stands for %total%.", SETTINGS + "BottleOptions.Lore");
        table.read("Tinker.Vanilla-Enchantments.*", "Tinker.Crazy-Enchantments.*.Items",
            "Tinker.Crazy-Enchantments.*.Book");
        return table;
    }

    private static Table blocks() {
        Table table = new Table();
        table.importedIds("Block-List");
        return table;
    }

    private static Table heads() {
        Table table = new Table();
        table.unread("HeadOdds.*");
        return table;
    }

    private static void general(Table table) {
        table.text("Glintwork has no prefix.", SETTINGS + "Prefix");
        table.imported("false", SETTINGS + "Toggle-Metrics");
        table.unread(SETTINGS + "Player-Info-Backup-Message");
        table.noted(NONE, SETTINGS + "Reset-Players-Max-Health", SETTINGS + "Refresh-Potion-Effects-On-World-Change");
        table.text(hand("gui.shop.title", LANG), SETTINGS + "InvName");
        table.text(hand("book.lore", LANG), SETTINGS + "EnchantmentBookLore");
        table.noted(BOOK, SETTINGS + "Enchantment-Book-Item", SETTINGS + "Enchantment-Book-Glowing");
        table.noted(hand("rows", SHOP) + " It is GUISize divided by 9.", SETTINGS + "GUISize");
        table.text("Glintwork fills empty slots with filler in menus/shop.yml.", SETTINGS + "GUICustomization");
        table.noted(override("success"), SETTINGS + "CESuccessOverride");
        table.noted(override("destroy"), SETTINGS + "CEFailureOverride");
        for (String key : List.of("InGUI", "Enabled", "Slot", "Item", "Glowing")) {
            table.noted(KITS, SETTINGS + "GKitz." + key);
        }
        table.text(KITS, SETTINGS + "GKitz.Name", SETTINGS + "GKitz.Lore");
    }

    private static String override(String key) {
        return "Glintwork has no override. For new books, set " + key + " of each category in categories.yml to this"
            + " number.";
    }

    private static void items(Table table) {
        for (String item : List.of("LostBook", "Slot_Crystal", "ProtectionCrystal", "Dust.MysteryDust",
            "Dust.SuccessDust", "Dust.DestroyDust", "Dust.FailedDust", "BlackScroll", "WhiteScroll",
            "TransmogScroll")) {
            table.noted(FIXED, SETTINGS + item + ".Item");
            table.noted(MODEL, SETTINGS + item + ".Model.Namespace", SETTINGS + item + ".Model.Key");
        }
        table.noted(FIXED, SETTINGS + "Scrambler.GUI.Pointer.Item", SETTINGS + "BlackSmith.Results.Item.Type");
        table.noted(MODEL, SETTINGS + "BlackSmith.Results.Item.Model.Namespace",
            SETTINGS + "BlackSmith.Results.Item.Model.Key");
        for (String item : List.of("Scrambler", "Slot_Crystal", "ProtectionCrystal", "BlackSmith", "Tinker", "Info",
            "BlackScroll", "WhiteScroll", "TransmogScroll")) {
            table.noted(GLOW, SETTINGS + item + ".Glowing");
        }
        for (String item : List.of("Scrambler", "Slot_Crystal", "GKitz", "ProtectionCrystal", "BlackSmith", "Tinker",
            "Info", "Dust.SuccessDust", "Dust.DestroyDust", "BlackScroll", "WhiteScroll", "TransmogScroll")) {
            table.noted(SKULL, SETTINGS + item + ".Player");
        }
        for (String item : List.of("Scrambler", "Scrambler.GUI.Pointer", "BlackSmith", "Tinker", "Info")) {
            table.unread(SETTINGS + item + ".Model.Namespace", SETTINGS + item + ".Model.Key");
        }
    }

    private static void buttons(Table table) {
        Map<String, String> buttons = Map.of("Scrambler", "scrambler", "BlackSmith", "blacksmith", "Tinker",
            "tinkerer", "Info", "info");
        for (String item : List.of("Scrambler", "BlackSmith", "Tinker", "Info")) {
            String button = "buttons." + buttons.get(item);
            table.noted(hand(button + ".material", SHOP), SETTINGS + item + ".Item");
            table.noted(hand(button + ".slot", SHOP) + " CrazyEnchantments counts slots from 1, Glintwork from 0.",
                SETTINGS + item + ".Slot");
            if (!item.equals("Scrambler")) {
                table.absent("true", "To hide the button, remove " + button + " from menus/shop.yml.",
                    SETTINGS + item + ".InGUI");
            }
        }
        Map<String, String> pages = Map.of("Slot_Crystal", "crystals", "ProtectionCrystal", "crystals",
            "Dust.SuccessDust", "dust", "Dust.DestroyDust", "dust", "BlackScroll", "scrolls", "WhiteScroll",
            "scrolls", "TransmogScroll", "scrolls");
        for (String item : List.of("Slot_Crystal", "ProtectionCrystal", "Dust.SuccessDust", "Dust.DestroyDust",
            "BlackScroll", "WhiteScroll", "TransmogScroll")) {
            table.noted("Glintwork sells it on a page behind buttons." + pages.get(item) + " in menus/shop.yml.",
                SETTINGS + item + ".Slot");
        }
    }

    private static void sold(Table table) {
        Map<String, String> ids = Map.of("Scrambler", "scrambler", "Slot_Crystal", "slot-crystal",
            "ProtectionCrystal", "protection-crystal", "Dust.SuccessDust", "success-dust", "Dust.DestroyDust",
            "destroy-dust", "BlackScroll", "black-scroll", "WhiteScroll", "white-scroll", "TransmogScroll",
            "transmog-scroll");
        for (String item : List.of("Scrambler", "Slot_Crystal", "ProtectionCrystal", "Dust.SuccessDust",
            "Dust.DestroyDust", "BlackScroll", "WhiteScroll", "TransmogScroll")) {
            String id = ids.get(item);
            String costs = SETTINGS + "Costs." + item.substring(item.indexOf('.') + 1);
            table.absent("true", hand(sold(id, "enabled"), CONFIG), SETTINGS + item + ".InGUI");
            table.absent("100", hand(sold(id, "cost"), CONFIG), costs + ".Cost");
            table.absent("XP_LEVEL", hand(sold(id, "currency"), CONFIG), costs + ".Currency");
            table.text(SHOP_TEXT, SETTINGS + item + ".GUIName",
                SETTINGS + item + (item.endsWith("Scroll") ? ".Lore" : ".GUILore"));
        }
    }

    /** The key {@code key} of the shop item {@code id} in the {@code config.yml} of Glintwork. */
    private static String sold(String id, String key) {
        return String.join(".", "shop", "items", id, key);
    }

    private static void texts(Table table) {
        lang(table, "LostBook.Name", "lost-book.name");
        lang(table, "LostBook.Lore", "lost-book.lore");
        lang(table, "Scrambler.Name", "scrambler.name");
        lang(table, "Scrambler.Lore", "scrambler.lore");
        lang(table, "Scrambler.GUI.Name", "gui.scrambler.title");
        lang(table, "Slot_Crystal.Name", "slot-crystal.name");
        lang(table, "Slot_Crystal.Lore", "slot-crystal.lore");
        lang(table, "ProtectionCrystal.Name", "protection-crystal.name");
        lang(table, "ProtectionCrystal.Lore", "protection-crystal.lore");
        lang(table, "ProtectionCrystal.Protected", "lore.protection-crystal");
        for (String kind : List.of("Success", "Destroy", "Mystery", "Failed")) {
            String key = "dust." + kind.toLowerCase(Locale.ROOT);
            lang(table, "Dust." + kind + "Dust.Name", key + ".name");
            lang(table, "Dust." + kind + "Dust.Lore", key + ".lore");
        }
        for (String kind : List.of("Black", "White", "Transmog")) {
            String key = "scroll." + kind.toLowerCase(Locale.ROOT);
            lang(table, kind + "Scroll.Name", key + ".name");
            lang(table, kind + "Scroll.Item-Lore", key + ".lore");
        }
        lang(table, "WhiteScroll.ProtectedName", "lore.white-scroll");
        lang(table, "TransmogScroll.Amount-of-Enchantments", "lore.count");
        lang(table, "BlackSmith.Name", "gui.shop.blacksmith.name");
        lang(table, "BlackSmith.Lore", "gui.shop.blacksmith.lore");
        lang(table, "Tinker.Name", "gui.shop.tinkerer.name");
        lang(table, "Tinker.Lore", "gui.shop.tinkerer.lore");
        lang(table, "Info.Name", "gui.shop.info.name");
        lang(table, "Info.Lore", "gui.shop.info.lore");
        lang(table, "BlackSmith.GUIName", "gui.blacksmith.title");
        lang(table, "BlackSmith.Results.Found", "gui.blacksmith.line.total");
        table.text(POINTER, SETTINGS + "Scrambler.GUI.Pointer.Name", SETTINGS + "Scrambler.GUI.Pointer.Lore");
        table.text("Glintwork words this state itself.", SETTINGS + "BlackSmith.Results.None",
            SETTINGS + "BlackSmith.Results.Not-Found-Lore");
    }

    private static void lang(Table table, String key, String target) {
        table.text(hand(target, LANG), SETTINGS + key);
    }

    private static void mechanics(Table table) {
        table.imported("true", SETTINGS + "Scrambler.GUI.Toggle",
            SETTINGS + "ProtectionCrystal.Lose-Protection-On-Death");
        table.imported("XP_LEVEL", SETTINGS + "BlackSmith.Transaction.Currency");
        table.noted(hand("protection-crystals.success", CONFIG) + " Glintwork rolls it once when the crystal is"
            + " applied.", SETTINGS + "ProtectionCrystal.Chance.Toggle",
            SETTINGS + "ProtectionCrystal.Chance.Success-Chance");
        for (String cost : List.of("Power-Up", "Add-Enchantment", "Book-Upgrade")) {
            table.noted(hand("blacksmith.cost", CONFIG) + " Glintwork charges per level.",
                SETTINGS + "BlackSmith.Transaction.Costs." + cost);
        }
        String mystery = SETTINGS + "Dust.MysteryDust.";
        table.noted("Glintwork has no firework for dust.", mystery + "Firework.Toggle", mystery + "Firework.Colors");
        for (String kind : List.of("Success", "Destroy", "Failed")) {
            table.noted(hand("dust.mystery." + kind.toLowerCase(Locale.ROOT), CONFIG)
                + " 0 switches the dust off.", mystery + "Dust-Toggle." + kind);
        }
        table.noted(hand("mystery-dust-percent", TinkererFile.NAME), mystery + "PercentRange.Max",
            mystery + "PercentRange.Min");
        for (String kind : List.of("Success", "Destroy")) {
            String range = SETTINGS + "Dust." + kind + "Dust.PercentRange.";
            table.noted(hand(sold(kind.toLowerCase(Locale.ROOT) + "-dust", "percent"), CONFIG),
                range + "Max", range + "Min");
        }
        String black = SETTINGS + "BlackScroll.";
        table.noted("A black scroll of Glintwork always works.", black + "Chance-Toggle", black + "Chance");
        table.noted(hand("scrolls.black.success", CONFIG), black + "SuccessChance.Max", black + "SuccessChance.Min");
        table.noted(hand("scrolls.black.destroy", CONFIG), black + "DestroyChance.Max", black + "DestroyChance.Min");
        String transmog = SETTINGS + "TransmogScroll.";
        table.noted(NONE, transmog + "Amount-Toggle", transmog + "Count-Vanilla-Enchantments",
            transmog + "Add-Blank-Lines");
        table.text(NONE, transmog + "Lore-Order");
    }

    private static void options(Table table) {
        table.imported("true", OPTIONS + "MaxAmountOfEnchantmentsToggle", OPTIONS + "Limit.Change-On-Fail",
            OPTIONS + "Right-Click-Book-Description", OPTIONS + "Armor-Upgrade.Toggle",
            OPTIONS + "Armor-Upgrade.Enchantment-Break");
        table.imported("false", OPTIONS + "IncludeVanillaEnchantments", OPTIONS + "Right-Click-Enchantment-Table");
        table.imported("0", OPTIONS + "Limit.Default-Limit", OPTIONS + "Limit.Default-Base-Limit");
        table.noted("Glintwork has no such switch.", OPTIONS + "Limit.Enable-SlotCrystal");
        table.noted("Glintwork always reads glintwork.limit.<n> and glintwork.base-limit.<n>.",
            OPTIONS + "Limit.Check-Perms");
        String rage = "enchantments/rage.yml";
        table.noted(hand("hits", rage), OPTIONS + "MaxRageLevel");
        table.noted(hand("reset", rage), OPTIONS + "Break-Rage-On-Damage");
        table.noted(hand("display", rage), OPTIONS + "Rage-Boss-Bar");
        table.noted(hand("step", rage), OPTIONS + "Rage-Increase");
        table.noted("Glintwork never takes a level above the highest of an enchantment.",
            OPTIONS + "UnSafe-Enchantments");
        table.noted(hand("durability", "enchantments/blast.yml"), OPTIONS + "Blast-Full-Durability");
        table.noted(hand("durability", "enchantments/veinminer.yml"), OPTIONS + "VeinMiner-Full-Durability");
        table.noted(hand("durability", "enchantments/treefeller.yml"), OPTIONS + "TreeFeller-Full-Durability");
        table.noted(NONE, OPTIONS + "Drop-Blocks-For-Blast", OPTIONS + "Drop-Blocks-For-VeinMiner",
            OPTIONS + "Lightning-Sound-Range", OPTIONS + "Wings.Clouds", OPTIONS + "Wings.Members-Can-Fly",
            OPTIONS + "Wings.Owners-Can-Fly");
        table.text(NONE, OPTIONS + "Ally-Mobs.*");
        String wings = "enchantments/wings.yml";
        table.noted(hand("enemy-radius", wings), OPTIONS + "Wings.Enemy-Toggle", OPTIONS + "Wings.Distance");
        table.ids(hand("regions", wings), OPTIONS + "Wings.Regions");
        table.ids(hand("worlds", wings), OPTIONS + "Wings.Worlds.Limitless-Flight-Worlds",
            OPTIONS + "Wings.Worlds.Whitelisted");
        table.ids(NONE, OPTIONS + "Wings.Worlds.Blacklisted");
        table.unread(OPTIONS + "Enchant-Stacked-Items", OPTIONS + "EXP-Bug");
    }

    private static void categories(Table table) {
        table.text(hand("category." + ID + ".name", LANG), CATEGORY + "Name");
        table.noted(hand("categories." + ID, SHOP), CATEGORY + "Slot", CATEGORY + "Item");
        table.absent("true", "To hide the category, remove categories." + ID + " from menus/shop.yml.",
            CATEGORY + "InGUI");
        table.text("Glintwork writes the lore of a category button itself, from gui.shop.category in the lang file.",
            CATEGORY + "Lore");
        table.absent("false", BUTTON, CATEGORY + "Glowing");
        table.noted(BUTTON, CATEGORY + "Model.Namespace", CATEGORY + "Model.Key", CATEGORY + "Player");
        String lost = CATEGORY + "LostBook.";
        table.noted(LOST, lost + "Slot", lost + "Item", lost + "Model.Namespace", lost + "Model.Key",
            lost + "Player");
        table.absent("true", LOST, lost + "Glowing");
        table.text(LOST, lost + "Name", lost + "Lore");
        table.noted(LOST_EFFECT, lost + "FireworkColors", lost + "Sound");
        table.imported("100", CATEGORY + "Cost", lost + "Cost");
        table.imported("XP_TOTAL", CATEGORY + "Currency", lost + "Currency");
        table.imported("0", CATEGORY + "Rarity");
        table.imported("false", lost + "InGUI", lost + "FireworkToggle", lost + "Sound-Toggle",
            CATEGORY + "EnchOptions.MaxLvlToggle");
        String options = CATEGORY + "EnchOptions.";
        table.imported("-1", options + "SuccessPercent.Max", options + "SuccessPercent.Min",
            options + "DestroyPercent.Max", options + "DestroyPercent.Min", options + "LvlRange.Max",
            options + "LvlRange.Min");
    }
}
