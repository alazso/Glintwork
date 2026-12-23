package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.ImportReport;

class CeConfigImportTest {

    private static final String SOURCE = "config.yml of CrazyEnchantments: ";

    private final YamlConfiguration source = CeConfigFixture.source();
    private final MemoryFile categories = CeConfigFixture.categories();
    private final MemoryFile config = CeConfigFixture.config();
    private final MemoryFile lang = CeConfigFixture.lang();

    private ImportReport run(boolean dryRun) {
        return CeConfigFixture.run(source, categories, config, lang, dryRun);
    }

    private void untouched(YamlConfiguration defaults, int read) {
        String categoriesBefore = categories.text;
        String configBefore = config.text;

        ImportReport preview = CeConfigFixture.run(defaults, categories, config, lang, true);
        ImportReport applied = CeConfigFixture.run(defaults, categories, config, lang, false);

        assertThat(applied.read()).isEqualTo(read);
        assertThat(applied.imported()).isEmpty();
        assertThat(applied.skipped()).isEmpty();
        assertThat(applied.warnings()).containsExactly(CeConfigFixture.UNSOLD, CeConfigFixture.LIMITS,
            CeConfigFixture.UNSOLD_ITEMS, CeConfigFixture.PRICES, CeConfigFixture.FIREWORK, CeConfigFixture.SOUND);
        assertThat(preview).isEqualTo(applied);
        assertThat(categories.writes + config.writes + lang.writes).isZero();
        assertThat(lang.reads).isZero();
        assertThat(categories.text).isEqualTo(categoriesBefore);
        assertThat(config.text).isEqualTo(configBefore);
    }

    @Test
    void theDefaultFileGivesNoSkippedLineAndChangesNothing() {
        int texts = (int) CeConfigFixture.DEFAULTS.paths(CeConfigFixture.FILE).stream().filter(path ->
            List.of(CeKeys.Shape.TEXT, CeKeys.Shape.SPACED)
                .contains(CeKeys.rule(CeConfigFixture.FILE, path).orElseThrow().shape())).count();

        assertThat(texts).isEqualTo(83);
        untouched(source, 364 - texts);
    }

    @Test
    void theDefaultFileOfThisMachineGivesNoSkippedLineAndChangesNothing() throws Exception {
        String folder = System.getenv(CeSettingsDefaultsTest.SOURCE);
        assumeTrue(folder != null && !folder.isBlank(), CeSettingsDefaultsTest.SOURCE + " names no folder");
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.loadFromString(Files.readString(Path.of(folder, CeConfigFixture.FILE)));

        untouched(defaults, 364);
    }

    @Test
    void aPreviewReportsWhatARealRunDoesAndWritesNothing() {
        source.set("Categories.Common.Cost", 35);
        source.set("Settings.EnchantmentOptions.Limit.Default-Limit", 5);
        source.set("Settings.GUISize", 45);
        String categoriesBefore = categories.text;
        String configBefore = config.text;

        ImportReport preview = run(true);

        assertThat(categories.writes + config.writes).isZero();
        assertThat(categories.text).isEqualTo(categoriesBefore);
        assertThat(config.text).isEqualTo(configBefore);
        ImportReport applied = run(false);
        assertThat(preview).isEqualTo(applied);
        assertThat(applied.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35 xp_levels",
            "config.yml: enchanting.limit 10 to 5",
            "config.yml: enchanting.base-limit 8 to 5, so that enchanting.limit 5 holds");
        assertThat(categories.writes).isEqualTo(1);
        assertThat(config.writes).isEqualTo(1);
    }

    @Test
    void anEditedKeyThatIsNotImportedNamesWhatToSetByHand() {
        source.set("Settings.GUISize", 45);
        source.set("Categories.Common.Slot", 5);
        source.set("Settings.Prefix", "&8[&bShop&8] ");
        source.set("Settings.EnchantmentOptions.Wings.Regions", List.of("Spawn"));
        source.set("Settings.Scrambler.Player", "Notch");
        source.set("Settings.BlackSmith.Transaction.Costs.Power-Up", 7);
        source.set("Settings.EnchantmentOptions.Ally-Mobs.Wolf", "&bDog");

        ImportReport report = run(false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactlyInAnyOrder(
            SOURCE + "Settings.GUISize 45 is not imported. Set rows in menus/shop.yml by hand. It is GUISize divided"
                + " by 9.",
            SOURCE + "Categories.Common.Slot 5 is not imported. Set categories.common in menus/shop.yml by hand.",
            SOURCE + "Settings.Prefix is not imported. Glintwork has no prefix.",
            SOURCE + "Settings.EnchantmentOptions.Wings.Regions is not imported. Set regions in"
                + " enchantments/wings.yml by hand.",
            SOURCE + "Settings.Scrambler.Player Notch is not imported. Glintwork has no skull owner setting.",
            SOURCE + "Settings.BlackSmith.Transaction.Costs.Power-Up 7 is not imported. Set blacksmith.cost in"
                + " config.yml by hand. Glintwork charges per level.",
            SOURCE + "Settings.EnchantmentOptions.Ally-Mobs.Wolf is not imported. Glintwork has no such setting.");
        assertThat(report.read()).isEqualTo(CeConfigFixture.leaves(source));
        assertThat(categories.writes + config.writes).isZero();
        assertThat(lang.reads).isZero();
    }

    @Test
    void anEditedTextGoesToTheLanguageFileWithTheOtherEdits() {
        source.set("Categories.Common.Cost", 35);
        source.set("Categories.Common.Name", "&aBasic");
        source.set("Categories.Heroic.Name", "&dHeroic");
        source.set("Settings.InvName", "&4My Shop");
        source.set("Settings.Scrambler.GUI.Pointer.Name", "&cHere");
        source.set("Categories.Common.Lore", List.of("&7Cheap books"));

        ImportReport preview = run(true);
        ImportReport report = run(false);

        assertThat(preview).isEqualTo(report);
        assertThat(report.imported()).containsExactly("lang/en.yml: category.common.name Common to Basic",
            "lang/en.yml: gui.shop.title Enchantment shop to My Shop",
            "categories.yml: common cost 20 xp_levels to 35 xp_levels");
        assertThat(report.skipped()).containsExactly("Categories.Heroic: categories.yml has no category heroic, so"
            + " nothing of it is imported. Add it there, then import again.",
            SOURCE + "Settings.Scrambler.GUI.Pointer.Name is not imported. The scrambler menu of Glintwork has no"
                + " pointer.",
            SOURCE + "Categories.Common.Lore is not imported. Glintwork writes the lore of a category button itself,"
                + " from gui.shop.category in the lang file.");
        assertThat(report.warnings()).contains("The colours of the texts of config.yml are not imported. Each text"
            + " keeps the style its line has in lang/en.yml.");
        assertThat(lang.writes).isEqualTo(1);
        assertThat(CeConfigFixture.parse(String.valueOf(lang.text)).getString("gui.shop.title"))
            .isEqualTo("My Shop");
        assertThat(run(false).imported()).isEmpty();
    }

    @Test
    void withoutALanguageFileToWriteNoTextIsImportedAndTheOtherEditsAre() throws Exception {
        source.set("Categories.Common.Cost", 35);
        source.set("Settings.InvName", "&4My Shop");
        ImportReport.Builder report = ImportReport.builder();

        new CeConfigImport(CeConfigFixture.DEFAULTS).run(source, false, categories, config, null, false, report);

        assertThat(report.build().imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35"
            + " xp_levels");
        assertThat(report.build().skipped()).isEmpty();
    }

    @Test
    void aKeyAtItsDefaultInAnotherSpellingIsSilent() {
        source.set("Settings.GUISize", "54");
        source.set("Settings.Costs.Scrambler.Currency", "VAULT");
        source.set("Settings.EnchantmentOptions.Wings.Regions", List.of("safezone", "free_fly"));
        source.set("Settings.Scrambler.Player", "");
        source.set("Settings.EnchantmentOptions.EXP-Bug", "false");

        ImportReport report = run(false);

        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).hasSize(6);
    }

    @Test
    void aMissingKeyIsReportedWhenCrazyEnchantmentsThenUsesAnotherValue() {
        source.set("Settings.Scrambler.InGUI", null);
        source.set("Settings.Costs.Scrambler.Cost", null);
        source.set("Settings.BlackSmith.InGUI", null);
        source.set("Categories.Common.InGUI", null);
        source.set("Categories.Rare.Glowing", null);
        source.set("Settings.GUISize", null);

        ImportReport report = run(false);

        assertThat(report.skipped()).containsExactlyInAnyOrder(
            SOURCE + "Categories.Rare.Glowing false is not imported. Glintwork has no such setting for a shop"
                + " button.");
        assertThat(report.imported()).containsExactly("config.yml: shop.items.scrambler {enabled: true, cost: 25,"
            + " currency: xp_levels} to {enabled: true, cost: 100, currency: money}");
        assertThat(config.writes).isEqualTo(1);
        assertThat(report.read()).isEqualTo(CeConfigFixture.leaves(source));
    }

    @Test
    void theKeysCrazyEnchantmentsDoesNotReadAreListedInOneWarning() {
        source.set("Settings.EnchantmentOptions.EXP-Bug", true);
        source.set("Settings.Made-Up", 1);
        source.set("Categories.Common.Made-Up", 1);
        source.set("Other.key", 1);

        ImportReport report = run(false);

        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).hasSize(7).last().isEqualTo("CrazyEnchantments 2.9.0 does not read these keys of"
            + " config.yml: Settings.EnchantmentOptions.EXP-Bug, Settings.Made-Up, Categories.Common.Made-Up,"
            + " Other.key.");
        assertThat(report.read()).isEqualTo(CeConfigFixture.leaves(source));
    }

    @Test
    void aFileWithoutASectionImportsTheOther() {
        source.set("Categories.Common.Cost", 35);
        source.set("Settings", null);

        ImportReport report = run(false);

        assertThat(report.warnings()).startsWith("config.yml of CrazyEnchantments has no Settings section.")
            .doesNotContain(CeConfigFixture.LIMITS).contains(CeConfigFixture.FIREWORK);
        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35 xp_levels");
        assertThat(report.skipped()).isEmpty();

        YamlConfiguration settings = CeConfigFixture.source();
        settings.set("Categories", 5);
        settings.set("Settings.EnchantmentOptions.Limit.Change-On-Fail", false);
        ImportReport other = CeConfigFixture.run(settings, categories, config, false);

        assertThat(other.warnings()).containsExactly("config.yml of CrazyEnchantments has no Categories section.",
            CeConfigFixture.LIMITS, CeConfigFixture.UNSOLD_ITEMS, CeConfigFixture.PRICES,
            "CrazyEnchantments 2.9.0 does not read these keys of config.yml: Categories.");
        assertThat(other.imported()).containsExactly("config.yml: books.fail-takes-slot true to false");
    }

    @Test
    void anEmptyFileOnlyGetsItsTwoWarnings() {
        ImportReport report = CeConfigFixture.run(new YamlConfiguration(), categories, config, false);

        assertThat(report.warnings()).containsExactly("config.yml of CrazyEnchantments has no Settings section.",
            "config.yml of CrazyEnchantments has no Categories section.");
        assertThat(report.read()).isZero();
        assertThat(categories.reads + config.reads).isZero();
    }

    @Test
    void aFileThatChangedWhileTheImportRanKeepsItsLinesBack() {
        source.set("Categories.Common.Cost", 35);
        source.set("Categories.Common.Currency", "Vault");
        source.set("Settings.EnchantmentOptions.Limit.Change-On-Fail", false);
        categories.stale = true;

        ImportReport report = run(false);

        assertThat(report.skipped()).containsExactly("categories.yml changed while the import ran, so nothing was"
            + " written to it. Import again.");
        assertThat(report.imported()).containsExactly("config.yml: books.fail-takes-slot true to false");
        assertThat(report.warnings()).doesNotContain(CeConfigFixture.MONEY_WARNING);
        assertThat(categories.text).isEqualTo(CeConfigFixture.shipped("/categories.yml"));
    }

    @Test
    void aChangeTheFileWouldNotLoadWithGetsALineWithTheProblem() throws Exception {
        ImportReport.Builder report = ImportReport.builder();
        YamlTarget target = YamlTarget.open(categories, yaml -> yaml.getInt("categories.common.cost") > 50
            ? Optional.of("categories.common.cost is above 50") : Optional.empty(), "no category", report);

        assertThat(CeConfigImport.apply(target, List.of(new YamlTarget.Change("categories.common.cost", "60"),
            new YamlTarget.Change("categories.common.rarity", "2")), null, report)).isFalse();
        assertThat(CeConfigImport.apply(target, List.of(new YamlTarget.Change("categories.common.cost", "30")), null,
            report)).isTrue();

        assertThat(report.build().skipped()).containsExactly("categories.yml: categories.common.cost and"
            + " categories.common.rarity 60 and 2 is not imported. The file would not load with it:"
            + " categories.common.cost is above 50");
        assertThat(target.yaml().getInt("categories.common.rarity")).isEqualTo(1);
    }
}
