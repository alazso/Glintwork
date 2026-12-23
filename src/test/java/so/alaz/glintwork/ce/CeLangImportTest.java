package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.ImportReport;

class CeLangImportTest {

    private static final String FILE = CeKeys.CONFIG;
    private static final String SHIPPED = CeConfigFixture.shipped("/lang/en.yml");
    private static final String SOURCE = "config.yml of CrazyEnchantments: ";
    private static final String TINKER = "Tinker.yml of CrazyEnchantments: ";
    private static final String LANG = "lang/en.yml";
    private static final String OLD_ITEMS = "Items made before the import keep the name and lore they have, and do"
        + " not stack with new ones.";
    private static final String COLOURS = "The colours of the texts of config.yml are not imported. Each text keeps"
        + " the style its line has in lang/en.yml.";
    private static final String CATEGORY_COLOUR = "A category name takes the color of its category in"
        + " categories.yml.";

    private final YamlConfiguration source = CeConfigFixture.source();
    private final YamlConfiguration tinker = CeConfigFixture.source(CeKeys.TINKER);
    private MemoryFile lang = CeConfigFixture.lang();
    private CeSettingsDefaults defaults = CeConfigFixture.DEFAULTS;
    private boolean others;
    private boolean latin1;
    private Set<String> whole = Set.of();

    private ImportReport config(boolean dryRun) {
        ImportReport.Builder report = ImportReport.builder();
        new CeLangImport(defaults).config(source, whole, latin1, new CeLangImport.Lang(lang, others, report), dryRun,
            report);
        return report.build();
    }

    private ImportReport config() {
        return config(false);
    }

    private ImportReport tinker() {
        ImportReport.Builder report = ImportReport.builder();
        new CeLangImport(defaults).tinker(tinker, latin1, new CeLangImport.Lang(lang, others, report), false, report);
        return report.build();
    }

    private YamlConfiguration written() {
        return CeConfigFixture.parse(String.valueOf(lang.text));
    }

    private static String hand(String key) {
        return " Set " + key + " in " + LANG + " by hand.";
    }

    private static void quiet(ImportReport report) {
        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
    }

    @Test
    void aFileAtItsDefaultsGivesNoLineAndTheLanguageFileIsNotRead() {
        defaults = defaults.with(FILE, "Settings.InvName", CeSettingsDefaults.stored(CeKeys.Shape.TEXT,
            "&4&lThe Shop")).with(CeKeys.TINKER, "Settings.BottleOptions.Lore",
            CeSettingsDefaults.stored(CeKeys.Shape.TEXT, List.of("&a%Total% XP")));
        source.set("Settings.InvName", "&a The  Shop ");
        tinker.set("Settings.BottleOptions.Lore", List.of("&6&l%Total% XP"));
        tinker.set("Settings.TradeButton-Lore", List.of());

        quiet(config());
        quiet(tinker());

        assertThat(lang.reads).isZero();
        assertThat(lang.writes).isZero();
    }

    @Test
    void anEditedCategoryNameIsWrittenAndReportedWithOldAndNew() {
        source.set("Categories.Common.Name", "&a&lBasic");

        ImportReport report = config();

        assertThat(report.imported()).containsExactly(LANG + ": category.common.name Common to Basic");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).containsExactly(COLOURS, CATEGORY_COLOUR);
        assertThat(lang.text).isEqualTo(SHIPPED.replace("    name: \"Common\"", "    name: \"Basic\""));
        assertThat(lang.reads).isEqualTo(1);
        assertThat(lang.writes).isEqualTo(1);
    }

    @Test
    void theNameOfAnOwnCategoryIsAddedAtTheEnd() {
        source.set("Categories.Heroic.Name", "Heroic Tier");
        source.set("Categories.Heroic.Cost", 10);

        ImportReport report = config();

        assertThat(report.imported()).containsExactly(LANG + ": category.heroic.name none to Heroic Tier");
        assertThat(report.warnings()).containsExactly(CATEGORY_COLOUR);
        assertThat(lang.text).isEqualTo(SHIPPED + "category.heroic.name: \"Heroic Tier\"\n");
        assertThat(written().getString("category.heroic.name")).isEqualTo("Heroic Tier");
        assertThat(written().getString("category.common.name")).isEqualTo("Common");
    }

    @Test
    void theNameOfACategoryOfWhichNothingIsImportedIsLeftAlone() {
        source.set("Categories.Heroic.Name", "Heroic Tier");
        source.set("Categories.Common.Name", "Basic");
        whole = Set.of("Heroic", "Common");

        quiet(config());

        assertThat(lang.reads).isZero();
    }

    @Test
    void anEditedLostBookLoreKeepsTheStylesOfItsLinesAndMapsTheCategory() {
        source.set("Settings.LostBook.Name", "&8&l&nA Lost %Category% Tome");
        source.set("Settings.LostBook.Lore", List.of("&7The pages of %category% are torn.", "",
            "&7&l(!) &7Right click to read it."));

        ImportReport report = config();

        assertThat(report.imported()).containsExactly(
            LANG + ": lost-book.name <!italic><yellow>Lost <category> book to <!italic><yellow>A Lost <category> Tome",
            LANG + ": lost-book.lore to <!italic><gray>The pages of <category> are torn. |  |"
                + " <!italic><dark_gray>(!) Right click to read it.");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).containsExactly(COLOURS, OLD_ITEMS);
        assertThat(lang.text).isEqualTo(SHIPPED
            .replace("\"<!italic><yellow>Lost <category> book\"", "\"<!italic><yellow>A Lost <category> Tome\"")
            .replace("    - \"<!italic><gray>Holds one random enchantment of the category <category>.\"\n"
                + "    - \"<!italic><dark_gray>Right click with it in your hand to open it.\"\n",
                "    - \"<!italic><gray>The pages of <category> are torn.\"\n    - \"\"\n"
                + "    - \"<!italic><dark_gray>(!) Right click to read it.\"\n"));
    }

    @Test
    void theBookLoreMapsTheRatesAndTheDescription() {
        source.set("Settings.EnchantmentBookLore", List.of("#00ff00%success_rate%% Success",
            "&c%Destroy_Rate%% Destroy", "&7About: %Description%", "&7Drag onto an item"));

        ImportReport report = config();

        assertThat(report.imported()).containsExactly(LANG + ": book.lore to <!italic><green><success>% Success |"
            + " <!italic><red><destroy>% Destroy | <!italic><gray><description> |"
            + " <!italic><dark_gray>Drag onto an item");
        assertThat(report.warnings()).containsExactly(COLOURS, OLD_ITEMS, SOURCE + "Settings.EnchantmentBookLore:"
            + " CrazyEnchantments showed only the description on the line of %description%. The other words of that"
            + " line are not imported.");
        assertThat(written().getStringList("book.lore")).containsExactly("<!italic><green><success>% Success",
            "<!italic><red><destroy>% Destroy", "<!italic><gray><description>",
            "<!italic><dark_gray>Drag onto an item");
        assertThat(written().getString("book.added")).isEqualTo("<green><enchantment> <level> is on the item.");
    }

    @Test
    void aPlaceholderWithoutAnEqualRefusesItsText() {
        source.set("Settings.Dust.SuccessDust.Name", "&aDust of %percent%%");
        source.set("Settings.Dust.SuccessDust.Lore", List.of("&7Adds %Percent%%", "&7for %player%"));
        source.set("Settings.Dust.FailedDust.Lore", List.of("&7A failed dust of %percent%%"));
        source.set("Settings.Dust.DestroyDust.Lore", List.of("&7Takes %percent%% off"));
        source.set("Settings.BlackSmith.Results.Found", "&cCost: &6%cost% {currency}");
        source.set("Settings.Scrambler.Name", "&e\u00a7");

        ImportReport report = config();

        assertThat(report.skipped()).containsExactly(
            SOURCE + "Settings.Scrambler.Name could not be written as plain text, so it is not imported."
                + hand("scrambler.name"),
            SOURCE + "Settings.Dust.SuccessDust.Name holds %percent%, which dust.success.name has no placeholder"
                + " for, so it is not imported." + hand("dust.success.name"),
            SOURCE + "Settings.Dust.SuccessDust.Lore holds %player%, which dust.success.lore has no placeholder for,"
                + " so it is not imported." + hand("dust.success.lore") + " <percent> stands for %percent%.",
            SOURCE + "Settings.Dust.FailedDust.Lore holds %percent%, which dust.failed.lore has no placeholder for,"
                + " so it is not imported." + hand("dust.failed.lore"),
            SOURCE + "Settings.BlackSmith.Results.Found holds {currency}, which Glintwork would read as a"
                + " placeholder, so it is not imported." + hand("gui.blacksmith.line.total")
                + " <amount> stands for %cost%.");
        assertThat(report.imported()).containsExactly(LANG + ": dust.destroy.lore to"
            + " <!italic><aqua>Takes <percent>% off");
        assertThat(written().getStringList("dust.success.lore")).hasSize(3);
    }

    @Test
    void thePriceLineOfTheBlacksmithMapsTheCost() {
        source.set("Settings.BlackSmith.Results.Found", "&c&lCost: &6&l%cost% XP");
        source.set("Settings.BlackSmith.GUIName", "#112233The Forge");

        ImportReport report = config();

        assertThat(report.imported()).containsExactly(
            LANG + ": gui.blacksmith.title Blacksmith to The Forge",
            LANG + ": gui.blacksmith.line.total <yellow>Price: <white><amount> <currency> to <yellow>Cost: <amount>"
                + " XP");
        assertThat(report.warnings()).containsExactly(COLOURS);
    }

    @Test
    void theCountAfterANameKeepsItsSpaceAndNeedsTextAroundTheNumber() {
        source.set("Settings.TransmogScroll.Amount-of-Enchantments", " &7(%amount% enchants)");

        ImportReport report = config();

        assertThat(report.imported()).containsExactly(LANG + ": lore.count <!italic><gray> [<count>] to"
            + " <!italic><gray> (<count> enchants)");
        assertThat(report.warnings()).isEmpty();
        assertThat(written().getString("lore.count")).isEqualTo("<!italic><gray> (<count> enchants)");

        source.set("Settings.TransmogScroll.Amount-of-Enchantments", " &7%Amount%");
        assertThat(config().skipped()).containsExactly(SOURCE + "Settings.TransmogScroll.Amount-of-Enchantments has"
            + " no text beside %Amount%, so it is not imported. Glintwork finds the count on an item by the text"
            + " around it." + hand("lore.count") + " <count> stands for %amount%.");
        source.set("Settings.TransmogScroll.Amount-of-Enchantments", "&7 ");
        assertThat(config().skipped()).containsExactly(SOURCE + "Settings.TransmogScroll.Amount-of-Enchantments has"
            + " no text once its colour codes are removed, so it is not imported." + hand("lore.count")
            + " <count> stands for %amount%.");
        assertThat(written().getString("lore.count")).isEqualTo("<!italic><gray> (<count> enchants)");
    }

    @Test
    void aChangeOfTheSpacesOfTheCountIsAnEdit() {
        String key = "Settings.TransmogScroll.Amount-of-Enchantments";
        source.set(key, " &7[&6&n%amount%&7]");
        quiet(config());
        source.set(key, " &c[%amount%]");
        quiet(config());
        assertThat(lang.reads).isZero();

        source.set(key, "&7[&6&n%amount%&7]");
        ImportReport report = config();

        assertThat(report.imported()).containsExactly(LANG + ": lore.count <!italic><gray> [<count>] to"
            + " <!italic><gray>[<count>]");
        assertThat(report.skipped()).isEmpty();
        assertThat(written().getString("lore.count")).isEqualTo("<!italic><gray>[<count>]");
        quiet(config());

        source.set(key, " &7[&6&n%amount%&7] ");
        assertThat(config().imported()).containsExactly(LANG + ": lore.count <!italic><gray>[<count>] to"
            + " <!italic><gray> [<count>] ");
    }

    @Test
    void aBareHexColourAloneIsNoEditOfATextThatReadsIt() {
        source.set("Settings.InvName", "#ff0000Crazy Enchanter");
        source.set("Settings.Scrambler.GUI.Name", "#112233Rolling the #abcdefScrambler");
        source.set("Settings.BlackSmith.GUIName", "#ff0000The Black Smith");
        source.set("Settings.WhiteScroll.ProtectedName", "#00ffffPROTECTED");
        source.set("Settings.EnchantmentBookLore", List.of("#aaaaaaDrag book and drop on Item.",
            "&7Right click for more Info.", "", "#123456%description%", "", "#ff0000%destroy_rate%% Destroy Chance",
            "&a%success_rate%% Success Chance"));

        quiet(config());
        assertThat(lang.reads).isZero();

        source.set("Settings.Scrambler.Name", "#ff0000The Grand Scrambler");
        assertThat(config().imported()).containsExactly(LANG + ": scrambler.name <!italic><yellow>Scrambler to"
            + " <!italic><yellow>#ff0000The Grand Scrambler");
    }

    @Test
    void percentSignsAroundNoNameAreText() {
        source.set("Settings.InvName", "Sale 10%-20%");
        source.set("Settings.Scrambler.Lore", List.of("&7Rates 50%/50% every time"));

        ImportReport report = config();

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly(LANG + ": gui.shop.title Enchantment shop to Sale 10%-20%",
            LANG + ": scrambler.lore to <!italic><gray>Rates 50%/50% every time");
        assertThat(written().getString("gui.shop.title")).isEqualTo("Sale 10%-20%");
    }

    @Test
    void aTextRefusedBehindItsStyleNamesWhatItsPlaceholdersStandFor() {
        source.set("Settings.LostBook.Name", "\\%category% z");

        ImportReport report = config();

        assertThat(report.skipped()).containsExactly(SOURCE + "Settings.LostBook.Name could not be written as plain"
            + " text, so it is not imported." + hand("lost-book.name") + " <category> stands for %category%.");
        assertThat(report.imported()).isEmpty();
        assertThat(lang.writes).isZero();
    }

    @Test
    void theBottleLoreMapsTheTotalOnlyWhileBottlesHoldPoints() {
        tinker.set("Settings.BottleOptions.Lore", List.of("&a%Total% XP inside", "&7Drink it"));
        tinker.set("Settings.Currency", "xp_total");

        ImportReport report = tinker();

        assertThat(report.imported()).containsExactly(LANG + ": xp-bottle.lore to <!italic><gold><points> XP inside |"
            + " <!italic><dark_gray>Drink it");
        assertThat(report.warnings()).containsExactly("The colours of the texts of Tinker.yml are not imported. Each"
            + " text keeps the style its line has in lang/en.yml.", OLD_ITEMS);

        for (String currency : new String[] {"XP_Level", "Vault", null}) {
            lang = CeConfigFixture.lang();
            tinker.set("Settings.Currency", currency);

            ImportReport other = tinker();

            assertThat(other.skipped()).as(String.valueOf(currency)).containsExactly(TINKER
                + "Settings.BottleOptions.Lore holds %total%, which is no number of experience points while"
                + " Settings.Currency is " + (currency == null ? "not set" : currency) + ", so it is not imported."
                + hand("xp-bottle.lore"));
            assertThat(other.imported()).isEmpty();
            assertThat(lang.reads).isZero();
        }
        tinker.set("Settings.BottleOptions.Lore", List.of("&aA bottle"));
        assertThat(tinker().imported()).containsExactly(LANG + ": xp-bottle.lore to <!italic><dark_gray>A bottle");
    }

    @Test
    void theTextsOfTheTinkererGoToTheirKeys() {
        tinker.set("Settings.GUIName", "&7&lSell your things");
        tinker.set("Settings.TradeButton", "&eAccept");
        tinker.set("Settings.TradeButton-Lore", List.of("&7Click to", "&7trade", "&7now"));
        tinker.set("Settings.BottleOptions.Name", "&aXP Flask");

        ImportReport report = tinker();

        assertThat(report.imported()).containsExactly(LANG + ": gui.tinkerer.title Tinkerer to Sell your things",
            LANG + ": gui.tinkerer.confirm.name <green>Sell to <green>Accept",
            LANG + ": gui.tinkerer.confirm.lore to Click to | trade | now",
            LANG + ": xp-bottle.name <!italic><green>Bottle of experience to <!italic><green>XP Flask");
        assertThat(report.skipped()).isEmpty();
        assertThat(written().getStringList("gui.tinkerer.confirm.lore")).containsExactly("Click to", "trade", "now");
        assertThat(written().getStringList("gui.tinkerer.total.lore"))
            .isEqualTo(CeConfigFixture.parse(SHIPPED).getStringList("gui.tinkerer.total.lore"));
    }

    @Test
    void aTextReadAsLatin1KeepsOnlyItsEnglishTexts() {
        latin1 = true;
        source.set("Settings.InvName", "Vip\u00e8re");
        source.set("Settings.Scrambler.Name", "Mixer");

        ImportReport report = config();

        assertThat(report.skipped()).containsExactly(SOURCE + "Settings.InvName holds letters outside English and"
            + " config.yml is not UTF-8, so it is not imported. Save config.yml as UTF-8, then import again.");
        assertThat(report.imported()).containsExactly(LANG + ": scrambler.name <!italic><yellow>Scrambler to"
            + " <!italic><yellow>Mixer");
    }

    @Test
    void aTextOfAnotherShapeIsLeftForTheOwner() {
        source.set("Settings.Scrambler.Name", List.of("Mixer"));
        source.set("Settings.Scrambler.Lore", "&7One line");
        source.set("Settings.Slot_Crystal.Lore", List.of("&7a", 5));
        source.set("Settings.InvName", 7);
        source.set("Settings.Info.Name", "&7&l");
        defaults = defaults.with(FILE, "Settings.Info.Lore", CeSettingsDefaults.stored(CeKeys.Shape.TEXT,
            List.of("a")));
        source.set("Settings.Info.Lore", List.of());

        ImportReport report = config();

        assertThat(report.skipped()).containsExactly(
            SOURCE + "Settings.InvName is not one line of text, so it is not imported." + hand("gui.shop.title"),
            SOURCE + "Settings.Scrambler.Name is not one line of text, so it is not imported."
                + hand("scrambler.name"),
            SOURCE + "Settings.Scrambler.Lore is not a list of lines, so it is not imported."
                + hand("scrambler.lore"),
            SOURCE + "Settings.Slot_Crystal.Lore is not a list of lines, so it is not imported."
                + hand("slot-crystal.lore"),
            SOURCE + "Settings.Info.Name has no text once its colour codes are removed, so it is not imported."
                + hand("gui.shop.info.name"),
            SOURCE + "Settings.Info.Lore is not a list of lines, so it is not imported."
                + hand("gui.shop.info.lore"));
        assertThat(report.imported()).isEmpty();
        assertThat(lang.reads).isZero();
    }

    @Test
    void aLanguageFileThatIsAbsentBrokenOrDoubledIsOneLineForEachSourceFile() {
        source.set("Settings.InvName", "My Shop");
        source.set("Settings.Scrambler.Name", "Mixer");
        tinker.set("Settings.GUIName", "Sell");
        String broken = LANG + " has errors or is not UTF-8, so no text of config.yml is imported. Fix it, then"
            + " import again.";

        lang = new MemoryFile(LANG, null);
        assertThat(config().skipped()).containsExactly(LANG + " does not exist, so no text of config.yml is imported."
            + " Create it, or set locale.default to a language that has a file in lang, then import again.");
        assertThat(tinker().skipped()).containsExactly(LANG + " does not exist, so no text of Tinker.yml is imported."
            + " Create it, or set locale.default to a language that has a file in lang, then import again.");
        lang = new MemoryFile(LANG, "gui: [");
        assertThat(config().skipped()).containsExactly(broken);
        lang.failure = new MalformedInputException(1);
        assertThat(config().skipped()).containsExactly(broken);
        lang.failure = new CeTextImport.TwoFiles("pt_br");
        assertThat(config().skipped()).containsExactly("lang has two files for the language pt_br, so no text of"
            + " config.yml is imported. Remove one, then import again.");
        lang.failure = new IOException("locked");
        ImportReport report = config();
        assertThat(report.skipped()).containsExactly(LANG + " could not be read or written: locked");
        assertThat(report.imported()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(lang.writes).isZero();
    }

    @Test
    void aLanguageFileThatChangedMeanwhileKeepsItsLinesBack() {
        source.set("Settings.InvName", "&cMy Shop");
        lang.stale = true;

        ImportReport report = config();

        assertThat(report.skipped()).containsExactly(LANG + " changed while the import ran, so no text of config.yml"
            + " was written. Import again.");
        assertThat(report.imported()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(lang.text).isEqualTo(SHIPPED);
    }

    @Test
    void aKeyTheFileWritesInAnotherFormIsLeftAndTheOtherTextsAreWritten() {
        String tuned = SHIPPED.replace("    title: \"Enchantment shop\"", "    title: >-\n      Enchantment shop")
            .replace("    - \"<!italic><gray>for one enchantment book.\"\n", "    - >-\n      for one book\n");
        assertThat(tuned).contains(">-\n      Enchantment shop").contains(">-\n      for one book");
        lang = new MemoryFile(LANG, tuned);
        source.set("Settings.InvName", "My Shop");
        source.set("Settings.Scrambler.Lore", List.of("Rolls new rates"));
        source.set("Settings.Scrambler.Name", "Mixer");

        ImportReport report = config();

        assertThat(report.skipped()).containsExactly(
            LANG + ": gui.shop.title could not be set. The file writes it in a form the import does not change. Set"
                + " it by hand.",
            LANG + ": scrambler.lore could not be set. The file writes it in a form the import does not change. Set"
                + " it by hand.");
        assertThat(report.imported()).containsExactly(LANG + ": scrambler.name <!italic><yellow>Scrambler to"
            + " <!italic><yellow>Mixer");
        assertThat(lang.text).isEqualTo(tuned.replace("\"<!italic><yellow>Scrambler\"",
            "\"<!italic><yellow>Mixer\""));
    }

    @Test
    void aSparseLanguageFileGetsTheMissingKeysWithTheStylesOfTheShippedFile() {
        lang = new MemoryFile(LANG, "enchant:\n  viper:\n    name: \"Vibora\"\nscrambler:\n  name: \"<red>Old\"\n");
        source.set("Settings.Scrambler.Name", "Mixer");
        source.set("Settings.Scrambler.Lore", List.of("&7Rolls new rates", "&7Click a book"));
        source.set("Settings.LostBook.Name", "Lost %category% tome");
        source.set("Settings.InvName", "My Shop");

        ImportReport report = config();

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly(LANG + ": gui.shop.title none to My Shop",
            LANG + ": lost-book.name none to <!italic><yellow>Lost <category> tome",
            LANG + ": scrambler.name <red>Old to <red>Mixer",
            LANG + ": scrambler.lore to <!italic><gray>Rolls new rates | <!italic><gray>Click a book");
        assertThat(lang.text).isEqualTo("enchant:\n  viper:\n    name: \"Vibora\"\nscrambler:\n"
            + "  name: \"<red>Mixer\"\ngui.shop.title: \"My Shop\"\n"
            + "lost-book.name: \"<!italic><yellow>Lost <category> tome\"\nscrambler.lore:\n"
            + "  - \"<!italic><gray>Rolls new rates\"\n  - \"<!italic><gray>Click a book\"\n");
        assertThat(written().getStringList("scrambler.lore")).containsExactly("<!italic><gray>Rolls new rates",
            "<!italic><gray>Click a book");
        String after = lang.text;
        quiet(config());
        assertThat(lang.text).isEqualTo(after);
    }

    @Test
    void aPreviewEqualsTheApplyAndASecondRunChangesNothing() {
        source.set("Categories.Rare.Name", "&bUncommon");
        source.set("Settings.InvName", "&4My Shop");
        source.set("Settings.WhiteScroll.ProtectedName", "#aabbcc&lSafe once");
        source.set("Settings.ProtectionCrystal.Protected", "&6Stays with you");
        source.set("Settings.BlackScroll.Item-Lore", List.of("&7Pulls one enchantment", "&7off an item"));
        source.set("Settings.Tinker.Lore", List.of("&7Trade here"));

        ImportReport preview = config(true);

        assertThat(lang.writes).isZero();
        assertThat(lang.text).isEqualTo(SHIPPED);
        ImportReport applied = config(false);
        assertThat(preview).isEqualTo(applied);
        assertThat(applied.imported()).containsExactly(LANG + ": category.rare.name Rare to Uncommon",
            LANG + ": gui.shop.title Enchantment shop to My Shop",
            LANG + ": lore.protection-crystal <!italic><aqua>Kept on death to <!italic><aqua>Stays with you",
            LANG + ": scroll.black.lore to <!italic><gray>Pulls one enchantment | <!italic><gray>off an item",
            LANG + ": lore.white-scroll <!italic><white>Protected from one destroy to <!italic><white>Safe once",
            LANG + ": gui.shop.tinkerer.lore to Trade here");
        assertThat(lang.writes).isEqualTo(1);
        assertThat(written().getStringList("scroll.black.lore")).hasSize(2);
        String after = lang.text;
        lang.reads = 0;

        quiet(config(false));

        assertThat(lang.reads).isEqualTo(1);
        assertThat(lang.writes).isEqualTo(1);
        assertThat(lang.text).isEqualTo(after);
    }

    @Test
    void theWarningsComeOnceAndOnlyWithAnImportedLine() {
        others = true;
        source.set("Categories.Common.Name", "&aBasic");
        source.set("Categories.Rare.Name", "&bUncommon");
        source.set("Settings.Scrambler.Name", "&eMixer");
        source.set("Settings.Slot_Crystal.Name", "&bSocket");

        assertThat(config().warnings()).containsExactly(COLOURS, "The texts of config.yml are written to lang/en.yml."
            + " The other files in lang keep their own texts.", OLD_ITEMS, CATEGORY_COLOUR);
        assertThat(config().warnings()).isEmpty();

        lang = CeConfigFixture.lang();
        lang.stale = true;
        assertThat(config().warnings()).isEmpty();
        lang = CeConfigFixture.lang();
        others = false;
        source.set("Categories.Common.Name", null);
        source.set("Categories.Rare.Name", null);
        source.set("Settings.Scrambler.Name", null);
        source.set("Settings.Slot_Crystal.Name", null);
        source.set("Settings.InvName", "My Shop");
        assertThat(config().warnings()).isEmpty();
    }

    @Test
    void everyImportedTextRuleHasExactlyOneEntryAndTheReverse() {
        for (String file : List.of(CeKeys.CONFIG, CeKeys.TINKER)) {
            List<String> rules = CeKeys.all(file).stream().filter(rule -> rule.kind() == CeKeys.Kind.IMPORTED
                && List.of(CeKeys.Shape.TEXT, CeKeys.Shape.SPACED).contains(rule.shape()))
                .map(CeKeys.Rule::pattern).toList();
            List<String> entries = CeLangImport.entries(file).stream().map(CeLangImport.Entry::pattern).toList();

            assertThat(entries).as(file).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(rules);
        }
        assertThat(CeLangImport.entries(CeKeys.CONFIG)).hasSize(37);
        assertThat(CeLangImport.entries(CeKeys.TINKER)).hasSize(5);
        assertThat(CeLangImport.entries(CeKeys.BLOCKS)).isEmpty();
    }

    @Test
    void everyEntryNamesAKeyOfTheShippedLanguageFileWithItsShapeAndPlaceholders() {
        YamlConfiguration shipped = CeConfigFixture.parse(SHIPPED);
        List<String> keys = new ArrayList<>();
        for (String file : List.of(CeKeys.CONFIG, CeKeys.TINKER)) {
            for (CeLangImport.Entry entry : CeLangImport.entries(file)) {
                String key = entry.key().replace(CeKeys.ID, "common");
                keys.add(key);
                boolean list = entry.form() == CeLangImport.Form.LINES;

                assertThat(list ? shipped.isList(key) : shipped.isString(key)).as(key).isTrue();
                String text = list ? String.join("\n", shipped.getStringList(key)) : shipped.getString(key);
                for (String name : entry.names()) {
                    assertThat(text).as(key).contains("<" + name + ">");
                }
                for (String spelling : entry.placeholders().keySet()) {
                    assertThat(Pattern.matches("%[A-Za-z_]+%", spelling)).as(spelling).isTrue();
                }
                assertThat(entry.pattern().contains("*")).as(key).isEqualTo(entry.key().contains(CeKeys.ID));
            }
        }
        assertThat(keys).doesNotHaveDuplicates().hasSize(42);
    }
}
