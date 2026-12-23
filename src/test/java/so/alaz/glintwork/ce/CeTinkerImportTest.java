package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.config.TinkererFile.Reward;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.ImportReport;

class CeTinkerImportTest {

    private static final String SHIPPED = CeConfigFixture.shipped("/tinkerer.yml");
    private static final String SOURCE = "Tinker.yml of CrazyEnchantments: ";
    private static final String VANILLA = "Tinker.Vanilla-Enchantments.";
    private static final String CRAZY = "Tinker.Crazy-Enchantments.";
    private static final String ENTRY = "tinkerer.yml: items.enchantments.";
    private static final String BY_HAND = " in tinkerer.yml by hand.";
    private static final String STALE = "tinkerer.yml changed while the import ran, so nothing was written to it."
        + " Import again.";
    private static final Map<String, String> OLD_NAMES = Map.ofEntries(
        Map.entry("PROTECTION_ENVIRONMENTAL", "protection"), Map.entry("PROTECTION_FIRE", "fire_protection"),
        Map.entry("PROTECTION_FALL", "feather_falling"), Map.entry("PROTECTION_EXPLOSIONS", "blast_protection"),
        Map.entry("PROTECTION_PROJECTILE", "projectile_protection"), Map.entry("OXYGEN", "respiration"),
        Map.entry("WATER_WORKER", "aqua_affinity"), Map.entry("DAMAGE_ALL", "sharpness"),
        Map.entry("DAMAGE_UNDEAD", "smite"), Map.entry("DAMAGE_ARTHROPODS", "bane_of_arthropods"),
        Map.entry("LOOT_BONUS_MOBS", "looting"), Map.entry("DIG_SPEED", "efficiency"),
        Map.entry("DURABILITY", "unbreaking"), Map.entry("LOOT_BONUS_BLOCKS", "fortune"),
        Map.entry("ARROW_DAMAGE", "power"), Map.entry("ARROW_KNOCKBACK", "punch"), Map.entry("ARROW_FIRE", "flame"),
        Map.entry("ARROW_INFINITE", "infinity"), Map.entry("LUCK", "luck_of_the_sea"),
        Map.entry("SWEEPING_EDGE", "sweeping_edge"));

    private MemoryFile file = new MemoryFile("tinkerer.yml", SHIPPED);
    private final MemoryFile lang = CeConfigFixture.lang();
    private Set<String> catalog = CeFilesFixture.CATALOG;
    private Set<String> server = CeFilesFixture.SERVER;

    private ImportReport run(boolean dryRun, Consumer<YamlConfiguration> edit) throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source(CeKeys.TINKER);
        edit.accept(yaml);
        ImportReport.Builder report = ImportReport.builder();
        new CeTinkerImport(CeConfigFixture.DEFAULTS, CeAliases.load(), () -> catalog, server)
            .run(yaml, false, file, new CeLangImport.Lang(lang, false, report), dryRun, report);
        return report.build();
    }

    private ImportReport run(Consumer<YamlConfiguration> edit) throws IOException {
        return run(false, edit);
    }

    private TinkererFile rates() throws Exception {
        return TinkererFile.read(StrictYaml.parse(String.valueOf(file.text), TinkererFile.NAME), TinkererFile.NAME);
    }

    private static void quiet(ImportReport report) {
        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
    }

    @Test
    void theDefaultFileChangesNothingAndSaysNothing() throws IOException {
        ImportReport report = run(yaml -> { });

        assertThat(report.read()).isEqualTo(253);
        quiet(report);
        assertThat(file.text).isEqualTo(SHIPPED);
        assertThat(file.writes).isZero();
    }

    @Test
    void theVersionMarkerOfCrazyEnchantments281GivesNoLine() throws IOException {
        for (Object version : List.of(1.1, "1.0")) {
            ImportReport report = run(yaml -> yaml.set("Settings.Tinker-Version", version));

            quiet(report);
            assertThat(report.read()).isEqualTo(254);
        }
        assertThat(file.text).isEqualTo(SHIPPED);
        assertThat(file.writes).isZero();
    }

    @Test
    void theDefaultFileOf281ChangesNothingAndSaysNothing() throws Exception {
        String folder = System.getenv(CeSettingsDefaultsTest.SOURCE_281);
        assumeTrue(folder != null && !folder.isBlank(), CeSettingsDefaultsTest.SOURCE_281 + " names no folder");
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.loadFromString(Files.readString(Path.of(folder, CeKeys.TINKER)));

        ImportReport report = run(yaml -> {
            yaml.getKeys(false).forEach(key -> yaml.set(key, null));
            defaults.getValues(true).forEach((path, value) -> {
                if (!(value instanceof ConfigurationSection)) {
                    yaml.set(path, value);
                }
            });
        });

        quiet(report);
        assertThat(report.read()).isEqualTo(CeConfigFixture.leaves(defaults));
        assertThat(file.text).isEqualTo(SHIPPED);
        assertThat(file.writes + lang.writes).isZero();
    }

    @Test
    void anOldBukkitNameBecomesTheVanillaKey() throws Exception {
        assertThat(OLD_NAMES).hasSize(20);
        for (Map.Entry<String, String> name : OLD_NAMES.entrySet()) {
            file = new MemoryFile("tinkerer.yml", SHIPPED);

            ImportReport report = run(yaml -> yaml.set(VANILLA + name.getKey(), "7, 3"));

            String key = "minecraft:" + name.getValue();
            assertThat(report.imported()).as(name.getKey())
                .containsExactly(ENTRY + key + " none to {base: 7, per-level: 3}");
            assertThat(report.skipped()).isEmpty();
            assertThat(rates().items().baseOf(key)).isEqualTo(7);
            assertThat(rates().items().perLevel(key)).isEqualTo(3);
        }
    }

    @Test
    void aBaseOfZeroIsWrittenAsANumber() throws Exception {
        ImportReport report = run(yaml -> yaml.set(VANILLA + "DAMAGE_ALL", "0, 5"));

        assertThat(report.imported()).containsExactly(ENTRY + "minecraft:sharpness none to 5");
        assertThat(file.text).isEqualTo(SHIPPED + "    minecraft:sharpness: 5\n");
        assertThat(rates().items().perLevel("minecraft:sharpness")).isEqualTo(5);
        assertThat(rates().items().bases()).isEmpty();
    }

    @Test
    void aBaseAboveZeroIsWrittenWithItsAmountPerLevel() throws Exception {
        ImportReport report = run(yaml -> yaml.set(VANILLA + "DAMAGE_ALL", "50, 2"));

        assertThat(report.imported()).containsExactly(ENTRY + "minecraft:sharpness none to {base: 50, per-level: 2}");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(file.text).isEqualTo(SHIPPED + "    minecraft:sharpness: {base: 50, per-level: 2}\n");
        assertThat(rates().items().baseOf("minecraft:sharpness")).isEqualTo(50);
        assertThat(rates().items().perLevel("minecraft:sharpness")).isEqualTo(2);
    }

    @Test
    void anAmountIsReadAsCrazyEnchantmentsReadsIt() {
        CeTinkerImport.Amount fifty = new CeTinkerImport.Amount(50, 0);
        CeTinkerImport.Amount both = new CeTinkerImport.Amount(50, 2);

        assertThat(CeTinkerImport.amount(50)).contains(fifty);
        assertThat(CeTinkerImport.amount(50L)).contains(fifty);
        assertThat(CeTinkerImport.amount("50")).contains(fifty);
        assertThat(CeTinkerImport.amount("50,")).contains(fifty);
        assertThat(CeTinkerImport.amount("50 , 2")).contains(both);
        assertThat(CeTinkerImport.amount(" 50,2,9")).contains(both);
        assertThat(CeTinkerImport.amount("50,2,x")).contains(both);
        assertThat(CeTinkerImport.amount("1000000000, 1000000000"))
            .contains(new CeTinkerImport.Amount(TinkererFile.MOST, TinkererFile.MOST));
        for (Object bad : List.of(",5", "", "a", "5, b", -1, "-1, 2", 1.5, "1.5", List.of(5), true, "1000000001",
            1_000_000_001L, "5, 99999999999")) {
            assertThat(CeTinkerImport.amount(bad)).as(String.valueOf(bad)).isEmpty();
        }
        assertThat(CeTinkerImport.amount(null)).isEmpty();
        assertThat(fifty.yaml()).isEqualTo("{base: 50, per-level: 0}");
        assertThat(new CeTinkerImport.Amount(0, 7).yaml()).isEqualTo("7");
    }

    @Test
    void theDefaultWrittenWithOtherSpacesIsNotEdited() throws IOException {
        ImportReport report = run(yaml -> {
            yaml.set(VANILLA + "PROTECTION_ENVIRONMENTAL", "24,1");
            yaml.set(VANILLA + "MENDING", " 25 , 1 ");
            yaml.set(VANILLA + "DAMAGE_ALL", "20,1,7");
            yaml.set(CRAZY + "Viper.Items", "20,1");
            yaml.set(CRAZY + "Viper.Book", "5,1");
        });

        quiet(report);
        assertThat(file.writes).isZero();
    }

    @Test
    void aBadNegativeOrHugeAmountIsSkippedWithTheKey() throws IOException {
        String bad = " is not one or two whole numbers from 0 to 1000000000, so it is not imported. Set"
            + " items.enchantments.";

        ImportReport report = run(yaml -> {
            yaml.set(VANILLA + "DAMAGE_ALL", "lots");
            yaml.set(VANILLA + "MENDING", "-5, 1");
            yaml.set(CRAZY + "Viper.Items", "2000000000");
        });

        assertThat(report.skipped()).containsExactly(
            SOURCE + VANILLA + "DAMAGE_ALL lots" + bad + "minecraft:sharpness" + BY_HAND,
            SOURCE + VANILLA + "MENDING -5, 1" + bad + "minecraft:mending" + BY_HAND,
            SOURCE + CRAZY + "Viper.Items 2000000000" + bad + "viper" + BY_HAND);
        assertThat(report.imported()).isEmpty();
        assertThat(file.writes).isZero();
    }

    @Test
    void aModernNameALowerCaseNameAndAnUnknownNameAreReported() throws IOException {
        ImportReport report = run(yaml -> {
            yaml.set(VANILLA + "SHARPNESS", "50, 2");
            yaml.set(VANILLA + "mending", "50, 2");
            yaml.set(VANILLA + "MADE_UP", "50, 2");
        });

        assertThat(report.skipped()).containsExactly(
            SOURCE + VANILLA + "SHARPNESS is not imported. CrazyEnchantments reads DAMAGE_ALL for"
                + " minecraft:sharpness, so this key paid nothing. Set items.enchantments.minecraft:sharpness"
                + BY_HAND,
            SOURCE + VANILLA + "mending is not imported. CrazyEnchantments reads MENDING for minecraft:mending, so"
                + " this key paid nothing. Set items.enchantments.minecraft:mending" + BY_HAND,
            SOURCE + VANILLA + "MADE_UP names no enchantment of this server, so it is not imported.");
        assertThat(report.imported()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(file.text).isEqualTo(SHIPPED);
    }

    @Test
    void anEnchantmentOfEveryNamespaceTakesTheAmountAndAKeyWithADotIsSetByHand() throws Exception {
        server = Set.of("minecraft:sharpness", "custom:sharpness", "my.pack:zap");

        ImportReport report = run(yaml -> {
            yaml.set(VANILLA + "DAMAGE_ALL", "50, 2");
            yaml.set(VANILLA + "ZAP", "0, 3");
        });

        assertThat(report.imported()).containsExactly(
            ENTRY + "minecraft:sharpness none to {base: 50, per-level: 2}",
            ENTRY + "custom:sharpness none to {base: 50, per-level: 2}");
        assertThat(report.skipped()).containsExactly("tinkerer.yml: these amounts could not be set, because the file"
            + " writes items.enchantments or one of its keys in a form the import does not change. Set them by"
            + " hand: my.pack:zap: 3.");
        assertThat(rates().items().bases()).containsOnlyKeys("minecraft:sharpness", "custom:sharpness");
    }

    @Test
    void anEnchantmentOfCrazyEnchantmentsGoesByItsAlias() throws Exception {
        ImportReport report = run(yaml -> {
            yaml.set(CRAZY + "Viper.Items", "100, 0");
            yaml.set(CRAZY + "Sticky-Shot.Items", "0, 4");
        });

        assertThat(report.imported()).containsExactly(ENTRY + "viper none to {base: 100, per-level: 0}",
            ENTRY + "sticky_shot none to 4");
        assertThat(report.skipped()).isEmpty();
        assertThat(rates().items().baseOf("viper")).isEqualTo(100);
        assertThat(rates().items().perLevel("viper")).isZero();
        assertThat(rates().items().perLevel("sticky_shot")).isEqualTo(4);
    }

    @Test
    void aNameInAnotherLetterCaseAndAnUnknownNameAreReported() throws IOException {
        ImportReport report = run(yaml -> {
            yaml.set(CRAZY + "viper.Items", "100, 0");
            yaml.set(CRAZY + "Zapper.Items", "1, 1");
            yaml.set(CRAZY + "Zapper.Book", "1, 1");
        });

        assertThat(report.skipped()).containsExactly(
            SOURCE + CRAZY + "viper.Items is not imported. CrazyEnchantments reads Viper for this enchantment, so"
                + " this key paid nothing. Set items.enchantments.viper" + BY_HAND,
            SOURCE + CRAZY + "Zapper is no enchantment of CrazyEnchantments 2.9.0, so it is not imported.");
        assertThat(report.imported()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(file.writes).isZero();
    }

    @Test
    void anEnchantmentTheDefaultFileLacksIsImported() throws Exception {
        assertThat(CeConfigFixture.DEFAULTS.of(CeKeys.TINKER, CRAZY + "Sniper.Items")).isEmpty();

        ImportReport report = run(yaml -> yaml.set(CRAZY + "Sniper.Items", "20, 1"));

        assertThat(report.imported()).containsExactly(ENTRY + "sniper none to {base: 20, per-level: 1}");
        assertThat(report.skipped()).isEmpty();
        assertThat(rates().items().baseOf("sniper")).isEqualTo(20);
    }

    @Test
    void anEnchantmentGlintworkDoesNotHaveIsReported() throws IOException {
        catalog = Set.of("glowing");

        ImportReport report = run(yaml -> yaml.set(CRAZY + "Viper.Items", "100, 0"));

        assertThat(report.skipped()).containsExactly(SOURCE + CRAZY + "Viper.Items is not imported, because Glintwork"
            + " has no enchantment viper.");
        assertThat(report.imported()).isEmpty();
    }

    @Test
    void editedBookAmountsShareOneLineAndWriteNothing() throws IOException {
        String end = " are not imported. CrazyEnchantments paid a book one mystery dust of that percent. Glintwork"
            + " pays a book what books of tinkerer.yml says: set books.reward, books.base, books.per-level and"
            + " mystery-dust-percent by hand.";

        ImportReport two = run(yaml -> {
            yaml.set(CRAZY + "Viper.Book", "10, 2");
            yaml.set(CRAZY + "Glowing.Book", "9, 1");
        });
        ImportReport twelve = run(yaml -> {
            for (String name : List.of("Glowing", "BurnShield", "Piercing", "OverLoad", "SelfDestruct", "Springs",
                "Gears", "Hulk", "Mermaid", "Ninja", "Vampire", "LifeSteal")) {
                yaml.set(CRAZY + name + ".Book", "9");
            }
        });

        assertThat(two.skipped()).containsExactly(SOURCE + "the Book amounts of Glowing, Viper" + end);
        assertThat(twelve.skipped()).containsExactly(SOURCE + "the Book amounts of Glowing, BurnShield, Piercing,"
            + " OverLoad, SelfDestruct, Springs, Gears, Hulk, Mermaid, Ninja and 2 more" + end);
        assertThat(two.imported()).isEmpty();
        assertThat(file.text).isEqualTo(SHIPPED);
        assertThat(file.writes).isZero();
    }

    @Test
    void defaultKeysTheFileLacksAreListedOnce() throws IOException {
        String end = ", so CrazyEnchantments paid nothing for them. Glintwork pays items.per-level 10 of"
            + " tinkerer.yml. To pay nothing, set them to 0 under items.enchantments.";
        Consumer<YamlConfiguration> some = yaml -> {
            yaml.set(VANILLA + "MENDING", null);
            yaml.set(VANILLA + "DAMAGE_ALL", null);
            yaml.set(CRAZY + "Viper.Items", null);
            yaml.set(CRAZY + "Glowing", null);
        };

        ImportReport report = run(some);
        ImportReport vanilla = run(yaml -> yaml.set("Tinker.Vanilla-Enchantments", null));
        ImportReport none = run(yaml -> yaml.set("Tinker", null));

        assertThat(report.warnings()).containsExactly("Tinker.yml of CrazyEnchantments has no amount for"
            + " minecraft:sharpness, glowing, viper" + end);
        assertThat(report.skipped()).isEmpty();
        assertThat(vanilla.warnings()).singleElement().asString().contains(" and 29 more" + end);
        assertThat(none.warnings()).containsExactly("Tinker.yml of CrazyEnchantments has no Tinker section.");
        assertThat(file.writes).isZero();
        file.text = SHIPPED.replace("per-level: 10", "per-level: 0");
        quiet(run(some));
    }

    @Test
    void vaultPaysItemsInMoney() throws Exception {
        ImportReport report = run(yaml -> yaml.set("Settings.Currency", "Vault"));

        assertThat(report.imported()).containsExactly("tinkerer.yml: items.reward xp-bottle to currency");
        assertThat(report.warnings()).containsExactly(CeTinkerImport.MONEY);
        assertThat(report.skipped()).isEmpty();
        assertThat(rates().currency()).isEqualTo("money");
        assertThat(rates().items().reward()).isEqualTo(Reward.CURRENCY);
        assertThat(rates().books().reward()).isEqualTo(Reward.XP_BOTTLE);
        assertThat(file.text).isEqualTo(SHIPPED.replace("items:\n  reward: xp-bottle", "items:\n  reward: currency"));
    }

    @Test
    void xpLevelPaysItemsInLevels() throws Exception {
        ImportReport report = run(yaml -> yaml.set("Settings.Currency", "xp_level"));

        assertThat(report.imported()).containsExactly("tinkerer.yml: currency money to xp_levels",
            "tinkerer.yml: items.reward xp-bottle to currency");
        assertThat(report.warnings()).containsExactly(CeTinkerImport.LEVELS);
        assertThat(rates().currency()).isEqualTo("xp_levels");
        assertThat(rates().items().reward()).isEqualTo(Reward.CURRENCY);
    }

    @Test
    void anUnknownCurrencyIsSkipped() throws IOException {
        ImportReport report = run(yaml -> yaml.set("Settings.Currency", "Gems"));

        assertThat(report.skipped()).containsExactly(SOURCE + "Settings.Currency Gems is no currency of"
            + " CrazyEnchantments, whose bottles then gave nothing. It is not imported. Set currency and"
            + " items.reward" + BY_HAND);
        assertThat(report.imported()).isEmpty();
        assertThat(file.writes).isZero();
    }

    @Test
    void aMissingCurrencyIsNotEdited() throws IOException {
        quiet(run(yaml -> yaml.set("Settings.Currency", null)));
        quiet(run(yaml -> yaml.set("Settings.Currency", "xp_total")));
        quiet(run(yaml -> yaml.set("Settings", null)));
        assertThat(file.writes).isZero();
    }

    @Test
    void theCurrencyIsNotChangedWhileBooksArePaidInIt() throws Exception {
        String paid = SHIPPED.replace("books:\n  reward: xp-bottle", "books:\n  reward: currency");
        file.text = paid;

        ImportReport levels = run(yaml -> yaml.set("Settings.Currency", "XP_Level"));

        assertThat(levels.skipped()).containsExactly(SOURCE + "Settings.Currency XP_Level is not imported, because"
            + " books are paid in currency of tinkerer.yml too. Set currency and items.reward by hand.");
        assertThat(levels.imported()).isEmpty();
        assertThat(file.text).isEqualTo(paid);
        assertThat(run(yaml -> yaml.set("Settings.Currency", "Vault")).imported())
            .containsExactly("tinkerer.yml: items.reward xp-bottle to currency");
        assertThat(rates().books().reward()).isEqualTo(Reward.CURRENCY);
    }

    @Test
    void anEntryThatHoldsTheAmountAlreadyIsLeftAlone() throws IOException {
        quiet(run(yaml -> {
            yaml.set(VANILLA + "MENDING", "0, 40");
            yaml.set(VANILLA + "BINDING_CURSE", 0);
        }));
        assertThat(file.writes).isZero();
    }

    @Test
    void anEntryWithAnotherAmountIsReplacedAndTheLineShowsTheOld() throws IOException {
        ImportReport report = run(yaml -> yaml.set(VANILLA + "MENDING", "30, 2"));
        String first = SHIPPED.replace("minecraft:mending: 40", "minecraft:mending: {base: 30, per-level: 2}");

        assertThat(report.imported()).containsExactly(ENTRY + "minecraft:mending 40 to {base: 30, per-level: 2}");
        assertThat(file.text).isEqualTo(first);

        ImportReport again = run(yaml -> yaml.set(VANILLA + "MENDING", "0, 7"));

        assertThat(again.imported()).containsExactly(ENTRY + "minecraft:mending {base: 30, per-level: 2} to 7");
        assertThat(file.text).isEqualTo(SHIPPED.replace("minecraft:mending: 40", "minecraft:mending: 7"));
    }

    @Test
    void anEmptyMapInBracesTakesTheEntries() throws Exception {
        String start = SHIPPED.substring(0, SHIPPED.lastIndexOf("  enchantments:"));
        file.text = start + "  enchantments: {}\n";

        ImportReport report = run(yaml -> {
            yaml.set(VANILLA + "DAMAGE_ALL", "50, 2");
            yaml.set(CRAZY + "Viper.Items", "0, 9");
        });

        assertThat(report.imported()).containsExactly(ENTRY + "minecraft:sharpness none to {base: 50, per-level: 2}",
            ENTRY + "viper none to 9");
        assertThat(report.skipped()).isEmpty();
        assertThat(file.text)
            .isEqualTo(start + "  enchantments: {minecraft:sharpness: {base: 50, per-level: 2}, viper: 9}\n");
        assertThat(rates().items().baseOf("minecraft:sharpness")).isEqualTo(50);
        assertThat(rates().items().perLevel("viper")).isEqualTo(9);
        assertThat(rates().books().enchantments()).isEmpty();

        ImportReport again = run(yaml -> yaml.set(CRAZY + "Viper.Items", "3, 9"));

        assertThat(again.imported()).containsExactly(ENTRY + "viper 9 to {base: 3, per-level: 9}");
        assertThat(file.text).endsWith(
            "  enchantments: {minecraft:sharpness: {base: 50, per-level: 2}, viper: {base: 3, per-level: 9}}\n");
    }

    @Test
    void aQuotedKeyGetsOneLineWithTheAmountsToSet() throws Exception {
        String quoted = SHIPPED.replace("    minecraft:mending: 40", "    \"minecraft:mending\": 40");
        file.text = quoted;

        ImportReport report = run(yaml -> {
            yaml.set(VANILLA + "MENDING", "30, 2");
            yaml.set(VANILLA + "DAMAGE_ALL", "50, 2");
        });

        assertThat(report.imported()).containsExactly(ENTRY + "minecraft:sharpness none to {base: 50, per-level: 2}");
        assertThat(report.skipped()).containsExactly("tinkerer.yml: these amounts could not be set, because the file"
            + " writes items.enchantments or one of its keys in a form the import does not change. Set them by"
            + " hand: minecraft:mending: {base: 30, per-level: 2}.");
        assertThat(file.text).isEqualTo(quoted + "    minecraft:sharpness: {base: 50, per-level: 2}\n");
        assertThat(rates().items().perLevel("minecraft:mending")).isEqualTo(40);
    }

    private static final Consumer<YamlConfiguration> EDITS = yaml -> {
        yaml.set("Settings.Currency", "Vault");
        yaml.set(VANILLA + "DAMAGE_ALL", "50, 2");
        yaml.set(VANILLA + "MENDING", "0, 45");
        yaml.set(CRAZY + "Viper.Items", "100, 0");
        yaml.set(CRAZY + "Viper.Book", "9, 9");
        yaml.set(VANILLA + "SHARPNESS", "1, 1");
    };

    @Test
    void commentsAndTheOrderOfTheFileStay() throws Exception {
        ImportReport report = run(EDITS);

        assertThat(report.imported()).containsExactly("tinkerer.yml: items.reward xp-bottle to currency",
            ENTRY + "minecraft:sharpness none to {base: 50, per-level: 2}", ENTRY + "minecraft:mending 40 to 45",
            ENTRY + "viper none to {base: 100, per-level: 0}");
        assertThat(report.skipped()).hasSize(2);
        assertThat(file.text).isEqualTo(SHIPPED.replace("items:\n  reward: xp-bottle", "items:\n  reward: currency")
            .replace("minecraft:mending: 40", "minecraft:mending: 45")
            + "    minecraft:sharpness: {base: 50, per-level: 2}\n    viper: {base: 100, per-level: 0}\n");
        assertThat(String.valueOf(file.text).lines().filter(line -> line.startsWith("#")))
            .containsExactlyElementsOf(SHIPPED.lines().filter(line -> line.startsWith("#")).toList());
        assertThat(rates().items().enchantments().keySet()).containsExactly("minecraft:mending",
            "minecraft:binding_curse", "minecraft:vanishing_curse", "minecraft:sharpness", "viper");
        assertThat(file.writes).isEqualTo(1);
    }

    @Test
    void aSecondImportChangesNothing() throws IOException {
        ImportReport first = run(EDITS);
        String after = file.text;

        ImportReport again = run(EDITS);

        assertThat(again.imported()).isEmpty();
        assertThat(again.warnings()).isEmpty();
        assertThat(again.skipped()).isEqualTo(first.skipped());
        assertThat(file.text).isEqualTo(after);
        assertThat(file.writes).isEqualTo(1);
    }

    @Test
    void previewEqualsApply() throws IOException {
        ImportReport preview = run(true, EDITS);

        assertThat(file.text).isEqualTo(SHIPPED);
        assertThat(file.writes).isZero();
        ImportReport apply = run(false, EDITS);
        assertThat(preview).isEqualTo(apply);
        assertThat(apply.imported()).hasSize(4);
        assertThat(apply.warnings()).containsExactly(CeTinkerImport.MONEY);
    }

    @Test
    void aFileThatChangedMeanwhileIsNotWrittenAndNoLineSaysImported() throws IOException {
        file.stale = true;

        ImportReport report = run(EDITS);

        assertThat(report.imported()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(report.skipped()).hasSize(3).contains(STALE);
        assertThat(file.text).isEqualTo(SHIPPED);
    }

    @Test
    void aMissingAndABrokenTinkererFileAreSkipped() throws IOException {
        Consumer<YamlConfiguration> edit = yaml -> {
            yaml.set("Settings.Currency", "Vault");
            yaml.set(VANILLA + "DAMAGE_ALL", "50, 2");
            yaml.set(VANILLA + "MENDING", "lots");
            yaml.set(CRAZY + "Viper.Book", "9, 9");
            yaml.set(VANILLA + "MADE_UP", null);
            yaml.set(VANILLA + "LURE", null);
        };
        file.text = null;

        ImportReport missing = run(edit);

        assertThat(missing.skipped()).hasSize(3).first()
            .isEqualTo("tinkerer.yml does not exist, so no tinkerer amount is imported.");
        assertThat(missing.skipped()).element(1).asString().contains("MENDING lots is not one or two whole numbers");
        assertThat(missing.skipped()).last().asString().contains("the Book amounts of Viper");
        assertThat(missing.imported()).isEmpty();
        assertThat(missing.warnings()).isEmpty();
        file.text = SHIPPED.replace("currency: money", "currency: gems");
        assertThat(run(edit).skipped()).hasSize(3).first().isEqualTo("tinkerer.yml has errors or is not UTF-8, so no"
            + " tinkerer amount is imported. Fix it, then import again.");
        assertThat(file.writes).isZero();
    }

    @Test
    void editedTextsAndItemsNameWhatToSetByHand() throws IOException {
        ImportReport report = run(yaml -> {
            yaml.set("Settings.GUIName", "&cSell your things");
            yaml.set("Settings.TradeButton", "&eTrade it all");
            yaml.set("Settings.TradeButton-Type", "EMERALD");
            yaml.set("Settings.BottleOptions.Model.Key", "bottle");
            yaml.set("Settings.BottleOptions.Lore", List.of("&a%total% XP"));
        });

        assertThat(report.skipped()).containsExactlyInAnyOrder(
            SOURCE + "Settings.TradeButton-Type EMERALD is not imported. The item is fixed in Glintwork.",
            SOURCE + "Settings.BottleOptions.Model.Key bottle is not imported. Glintwork has no item model setting.");
        assertThat(report.imported()).containsExactly(
            "lang/en.yml: gui.tinkerer.title Tinkerer to Sell your things",
            "lang/en.yml: gui.tinkerer.confirm.name <green>Sell to <green>Trade it all",
            "lang/en.yml: xp-bottle.lore to <!italic><gold><points> XP");
        assertThat(report.warnings()).containsExactly("The colours of the texts of Tinker.yml are not imported. Each"
            + " text keeps the style its line has in lang/en.yml.", "Items made before the import keep the name and"
            + " lore they have, and do not stack with new ones.");
        assertThat(lang.writes).isEqualTo(1);
        assertThat(file.writes).isZero();
    }

    @Test
    void theTextsAreImportedWithoutATinkererFileAndNotWithoutALanguageFile() throws IOException {
        file = new MemoryFile("tinkerer.yml", null);
        YamlConfiguration yaml = CeConfigFixture.source(CeKeys.TINKER);
        yaml.set("Settings.GUIName", "Sell your things");
        ImportReport.Builder none = ImportReport.builder();

        ImportReport report = run(edit -> edit.set("Settings.GUIName", "Sell your things"));
        new CeTinkerImport(CeConfigFixture.DEFAULTS, CeAliases.load(), () -> catalog, server)
            .run(yaml, false, CeFilesFixture.tinkerer(), null, false, none);

        assertThat(report.imported()).containsExactly("lang/en.yml: gui.tinkerer.title Tinkerer to Sell your things");
        assertThat(report.skipped()).containsExactly("tinkerer.yml does not exist, so no tinkerer amount is"
            + " imported.");
        assertThat(none.build().imported()).isEmpty();
        assertThat(none.build().skipped()).isEmpty();
    }

    @Test
    void keysCrazyEnchantmentsDoesNotReadAreListed() throws IOException {
        ImportReport report = run(yaml -> {
            yaml.set("Settings.Made-Up", 1);
            yaml.set(CRAZY + "Viper.Bonus", 3);
            yaml.set(CRAZY + "Loose", "1, 1");
            yaml.set("Other", true);
        });

        assertThat(report.warnings()).containsExactly("CrazyEnchantments 2.9.0 does not read these keys of Tinker.yml:"
            + " Settings.Made-Up, " + CRAZY + "Viper.Bonus, " + CRAZY + "Loose, Other.");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).isEmpty();
    }

    @Test
    void everyValueCountsAsRead() throws IOException {
        ImportReport report = run(yaml -> {
            yaml.set("Settings.Made-Up", 1);
            yaml.set("Settings.TradeButton-Lore", List.of("a", "b"));
            yaml.set(VANILLA + "MENDING", null);
            yaml.set(CRAZY + "Zapper.Items", "1, 1");
        });

        assertThat(report.read()).isEqualTo(253 + 1 + 1 - 1 + 1);
    }
}
