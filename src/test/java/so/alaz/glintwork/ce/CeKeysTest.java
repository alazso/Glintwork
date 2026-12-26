package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class CeKeysTest {

    private static final String FILE = CeKeys.CONFIG;
    private static final List<String> FILES = List.of(CeKeys.CONFIG, CeKeys.TINKER, CeKeys.BLOCKS, CeKeys.HEADS,
        CeKeys.KITS);
    private static final Pattern BY_HAND = Pattern.compile("Set (\\S+) in config\\.yml by hand\\.");

    private static boolean matches(CeKeys.Rule rule, String path) {
        String[] pattern = rule.pattern().split("\\.");
        String[] keys = path.split("\\.");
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

    @Test
    void everyKeyOfTheDefaultFileHasExactlyOneRule() {
        for (String file : FILES) {
            List<CeKeys.Rule> rules = CeKeys.all(file);

            assertThat(CeConfigFixture.DEFAULTS.paths(file)).as(file).isNotEmpty();
            for (String path : CeConfigFixture.DEFAULTS.paths(file)) {
                assertThat(rules).as(file + " " + path).filteredOn(rule -> matches(rule, path)).hasSize(1)
                    .containsExactly(CeKeys.rule(file, path).orElseThrow());
            }
        }
    }

    @Test
    void noTwoRulesHaveOnePattern() {
        for (String file : FILES) {
            Set<String> seen = new HashSet<>();

            assertThat(CeKeys.all(file)).isNotEmpty().allSatisfy(rule -> assertThat(seen.add(rule.pattern()))
                .as(file + " " + rule.pattern()).isTrue());
        }
    }

    @Test
    void everyRuleStandsForAKeyOfTheDefaultFileOrOneItLacks() {
        for (String file : FILES) {
            Set<String> paths = CeConfigFixture.DEFAULTS.paths(file);

            for (CeKeys.Rule rule : CeKeys.all(file)) {
                boolean lacking = rule.kind() == CeKeys.Kind.MARKER || file.equals(FILE)
                    && (rule.pattern().endsWith(".Player")
                    || rule.pattern().equals("Settings.Dust.MysteryDust.PercentRange.Min"));
                assertThat(paths.stream().anyMatch(path -> matches(rule, path))).as(file + " " + rule.pattern())
                    .isEqualTo(!lacking);
            }
        }
    }

    /** The imported keys of the file that hold a list of names. */
    private static final Set<String> NAMES = Set.of("Settings.EnchantmentOptions.Wings.Regions",
        "Settings.EnchantmentOptions.Wings.Worlds.Limitless-Flight-Worlds",
        "Settings.EnchantmentOptions.Wings.Worlds.Whitelisted");

    @Test
    void aNotedKeyHasANoteAndTheOthersHaveNone() {
        for (CeKeys.Rule rule : CeKeys.all(FILE)) {
            assertThat(rule.note() != null).as(rule.pattern()).isEqualTo(rule.kind() == CeKeys.Kind.NOTED);
            if (rule.kind() != CeKeys.Kind.NOTED) {
                CeKeys.Shape shape = CeLangImport.entries(FILE).stream()
                    .filter(entry -> entry.pattern().equals(rule.pattern())).findFirst()
                    .map(entry -> entry.form() == CeLangImport.Form.SUFFIX ? CeKeys.Shape.SPACED : CeKeys.Shape.TEXT)
                    .orElse(NAMES.contains(rule.pattern()) ? CeKeys.Shape.IDS : CeKeys.Shape.VALUE);
                assertThat(rule.shape()).as(rule.pattern()).isEqualTo(shape);
            }
            if (rule.shape() != CeKeys.Shape.VALUE) {
                assertThat(rule.absent()).as(rule.pattern())
                    .isEqualTo(rule.pattern().contains("Wings.Worlds.") && rule.kind() == CeKeys.Kind.IMPORTED ? ""
                        : null);
            }
        }
        assertThat(CeKeys.all(FILE)).filteredOn(rule -> rule.kind() == CeKeys.Kind.IMPORTED).hasSize(128)
            .filteredOn(rule -> rule.shape() == CeKeys.Shape.VALUE).hasSize(88)
            .allSatisfy(rule -> assertThat(rule.absent() == null).as(rule.pattern())
                .isEqualTo(rule.pattern().endsWith("Dust.PercentRange.Min")
                    || rule.pattern().equals("Categories.*.Item")));
    }

    @Test
    void everyKeyOfConfigYmlANoteNamesIsInTheShippedFile() {
        YamlConfiguration shipped = CeConfigFixture.parse(CeConfigFixture.shipped("/config.yml"));
        Set<String> named = new HashSet<>();

        for (CeKeys.Rule rule : CeKeys.all(FILE)) {
            Matcher note = BY_HAND.matcher(String.valueOf(rule.note()));
            if (note.find()) {
                named.add(note.group(1));
                assertThat(shipped.contains(note.group(1))).as(rule.pattern() + ": " + note.group(1)).isTrue();
            }
        }

        assertThat(named).containsExactlyInAnyOrder("blacksmith.cost", "protection-crystals.success");
    }

    @Test
    void theKeysOfTheOtherFilesHaveTheirRules() {
        CeKeys.Rule amount = CeKeys.rule(CeKeys.TINKER, "Tinker.Vanilla-Enchantments.DAMAGE_ALL").orElseThrow();
        assertThat(amount.kind()).isEqualTo(CeKeys.Kind.IMPORTED);
        assertThat(amount.absent()).isNull();
        assertThat(CeKeys.rule(CeKeys.TINKER, "Tinker.Crazy-Enchantments.Viper.Items")).isPresent();
        assertThat(CeKeys.rule(CeKeys.TINKER, "Tinker.Crazy-Enchantments.Viper.Book")).isPresent();
        assertThat(CeKeys.rule(CeKeys.TINKER, "Tinker.Crazy-Enchantments.Viper.Other")).isEmpty();
        assertThat(CeKeys.rule(CeKeys.TINKER, "Settings.GUIName").orElseThrow().kind())
            .isEqualTo(CeKeys.Kind.IMPORTED);
        assertThat(CeKeys.rule(CeKeys.TINKER, "Settings.GUIName").orElseThrow().note()).isNull();
        assertThat(CeKeys.rule(CeKeys.TINKER, "Settings.TradeButton-Type").orElseThrow().kind())
            .isEqualTo(CeKeys.Kind.NOTED);
        assertThat(CeKeys.rule(CeKeys.TINKER, "Settings.BottleOptions.Lore").orElseThrow().shape())
            .isEqualTo(CeKeys.Shape.TEXT);
        assertThat(CeKeys.rule(CeKeys.BLOCKS, "Block-List").orElseThrow().shape()).isEqualTo(CeKeys.Shape.IDS);
        assertThat(CeKeys.rule(CeKeys.HEADS, "HeadOdds.ZOMBIE_HEAD").orElseThrow().kind())
            .isEqualTo(CeKeys.Kind.UNREAD);
        assertThat(CeKeys.rule(CeKeys.HEADS, "HeadOdds")).isEmpty();
        CeKeys.Rule marker = CeKeys.rule(CeKeys.TINKER, "Settings.Tinker-Version").orElseThrow();
        assertThat(marker.kind()).isEqualTo(CeKeys.Kind.MARKER);
        assertThat(marker.note()).isNull();
        assertThat(marker.absent()).isNull();
    }

    @Test
    void theOptionsOfRageWingsAndTheThreeBreaksAreImportedAndTheBlacklistIsNot() {
        String options = "Settings.EnchantmentOptions.";
        for (String key : List.of("MaxRageLevel", "Break-Rage-On-Damage", "Rage-Boss-Bar", "Rage-Increase",
            "Blast-Full-Durability", "VeinMiner-Full-Durability", "TreeFeller-Full-Durability", "Wings.Enemy-Toggle",
            "Wings.Distance")) {
            CeKeys.Rule rule = CeKeys.rule(FILE, options + key).orElseThrow();
            assertThat(rule.kind()).as(key).isEqualTo(CeKeys.Kind.IMPORTED);
            assertThat(rule.shape()).as(key).isEqualTo(CeKeys.Shape.VALUE);
            assertThat(rule.absent()).as(key).isEqualTo(CeConfigFixture.DEFAULTS.of(FILE, options + key).orElseThrow());
        }
        for (String key : List.of("Wings.Regions", "Wings.Worlds.Limitless-Flight-Worlds",
            "Wings.Worlds.Whitelisted")) {
            CeKeys.Rule rule = CeKeys.rule(FILE, options + key).orElseThrow();
            assertThat(rule.kind()).as(key).isEqualTo(CeKeys.Kind.IMPORTED);
            assertThat(rule.shape()).as(key).isEqualTo(CeKeys.Shape.IDS);
            assertThat(rule.absent()).as(key).isEqualTo(key.startsWith("Wings.Worlds.") ? "" : null);
        }
        CeKeys.Rule blacklist = CeKeys.rule(FILE, options + "Wings.Worlds.Blacklisted").orElseThrow();
        assertThat(blacklist.kind()).isEqualTo(CeKeys.Kind.NOTED);
        assertThat(blacklist.note()).isEqualTo("Glintwork has no such setting.");
    }

    @Test
    void unsafeEnchantmentsSaysWhatGlintworkDoesWithLevelsAndKits() {
        assertThat(CeKeys.rule(FILE, "Settings.EnchantmentOptions.UnSafe-Enchantments").orElseThrow().note())
            .isEqualTo("Glintwork has no switch for this. Books, the shop and the blacksmith stop at the highest"
                + " level of an enchantment, and an item that already holds a higher level keeps it. Kits imported"
                + " from GKitz.yml follow this value: with false their levels stop at MaxPower.");
    }

    @Test
    void theKitsSwitchIsImportedAndTheKitsButtonIsNot() {
        CeKeys.Rule enabled = CeKeys.rule(FILE, "Settings.GKitz.Enabled").orElseThrow();
        assertThat(enabled.kind()).isEqualTo(CeKeys.Kind.IMPORTED);
        assertThat(enabled.absent()).isEqualTo("true");
        for (String key : List.of("InGUI", "Slot", "Item", "Glowing", "Name", "Lore", "Player")) {
            CeKeys.Rule rule = CeKeys.rule(FILE, "Settings.GKitz." + key).orElseThrow();
            assertThat(rule.kind()).as(key).isEqualTo(CeKeys.Kind.NOTED);
            assertThat(rule.note()).as(key).isEqualTo("Glintwork has no kits button in its shop: players open the"
                + " kits with /glintwork kits.");
        }
        assertThat(CeKeys.all(FILE)).noneMatch(rule -> String.valueOf(rule.note()).contains("Glintwork has no kits."));
    }

    @Test
    void theKeysOfGkitzThatTheImportComparesWithTheirDefaultsHaveTheirRules() {
        assertThat(CeKeys.all(CeKeys.KITS)).extracting(CeKeys.Rule::pattern).containsExactly("Settings.GUI-Size",
            "Settings.Inventory-Name", "Settings.GUI-Customization", "GKitz.*.Display.Name", "GKitz.*.Display.Lore");
        assertThat(CeKeys.all(CeKeys.KITS)).allMatch(rule -> rule.kind() == CeKeys.Kind.IMPORTED);
        assertThat(CeKeys.rule(CeKeys.KITS, "GKitz.Scout.Display.Lore").orElseThrow().shape())
            .isEqualTo(CeKeys.Shape.TEXT);
        assertThat(CeKeys.rule(CeKeys.KITS, "Settings.GUI-Size").orElseThrow().shape())
            .isEqualTo(CeKeys.Shape.VALUE);
        assertThat(CeKeys.rule(CeKeys.KITS, "GKitz.Scout.Cooldown")).isEmpty();
    }

    @Test
    void aKeyWithoutARuleAndAnotherFileHaveNone() {
        assertThat(CeKeys.rule(FILE, "Settings.Made-Up")).isEmpty();
        assertThat(CeKeys.rule(FILE, "Categories.Common")).isEmpty();
        assertThat(CeKeys.rule(FILE, "Categories.Common.Cost.More")).isEmpty();
        assertThat(CeKeys.rule(FILE, "Other.Common.Cost")).isEmpty();
        assertThat(CeKeys.rule(CeKeys.TINKER, "Settings.Prefix")).isEmpty();
        assertThat(CeKeys.rule("Messages.yml", "Settings.Prefix")).isEmpty();
        assertThat(CeKeys.all("Messages.yml")).isEmpty();
        assertThat(CeKeys.rule(FILE, "Categories.Heroic.Cost").orElseThrow().absent()).isEqualTo("100");
        assertThat(CeKeys.rule(FILE, "Settings.EnchantmentOptions.Ally-Mobs.Fox").orElseThrow().shape())
            .isEqualTo(CeKeys.Shape.TEXT);
        assertThat(CeKeys.rule(FILE, "Categories.Common.Name").orElseThrow().kind())
            .isEqualTo(CeKeys.Kind.IMPORTED);
        assertThat(CeKeys.rule(FILE, "Categories.Common.Lore").orElseThrow().kind()).isEqualTo(CeKeys.Kind.NOTED);
        assertThat(CeKeys.rule(FILE, "Categories.Common.LostBook.Name").orElseThrow().kind())
            .isEqualTo(CeKeys.Kind.NOTED);
    }
}
