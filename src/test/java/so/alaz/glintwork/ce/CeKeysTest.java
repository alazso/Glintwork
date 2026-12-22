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
        List<CeKeys.Rule> rules = CeKeys.all(FILE);

        for (String path : CeConfigFixture.DEFAULTS.paths(FILE)) {
            assertThat(rules).as(path).filteredOn(rule -> matches(rule, path)).hasSize(1)
                .containsExactly(CeKeys.rule(FILE, path).orElseThrow());
        }
    }

    @Test
    void noTwoRulesHaveOnePattern() {
        Set<String> seen = new HashSet<>();

        assertThat(CeKeys.all(FILE)).allSatisfy(rule -> assertThat(seen.add(rule.pattern())).as(rule.pattern())
            .isTrue());
    }

    @Test
    void everyRuleStandsForAKeyOfTheDefaultFileOrOneItLacks() {
        Set<String> paths = CeConfigFixture.DEFAULTS.paths(FILE);

        for (CeKeys.Rule rule : CeKeys.all(FILE)) {
            boolean lacking = rule.pattern().endsWith(".Player")
                || rule.pattern().equals("Settings.Dust.MysteryDust.PercentRange.Min");
            assertThat(paths.stream().anyMatch(path -> matches(rule, path))).as(rule.pattern())
                .isEqualTo(!lacking);
        }
    }

    @Test
    void aNotedKeyHasANoteAndTheOthersHaveNone() {
        for (CeKeys.Rule rule : CeKeys.all(FILE)) {
            assertThat(rule.note() != null).as(rule.pattern()).isEqualTo(rule.kind() == CeKeys.Kind.NOTED);
            if (rule.kind() != CeKeys.Kind.NOTED) {
                assertThat(rule.shape()).as(rule.pattern()).isEqualTo(CeKeys.Shape.VALUE);
            }
            if (rule.shape() != CeKeys.Shape.VALUE) {
                assertThat(rule.absent()).as(rule.pattern()).isNull();
            }
        }
        assertThat(CeKeys.all(FILE)).filteredOn(rule -> rule.kind() == CeKeys.Kind.IMPORTED).hasSize(28)
            .allSatisfy(rule -> assertThat(rule.absent()).isNotNull());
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

        assertThat(named).contains("shop.items.scrambler.cost", "blacksmith.cost", "dust.mystery.failed",
            "scrolls.black.destroy", "protection-crystals.success").hasSizeGreaterThan(30);
    }

    @Test
    void aKeyWithoutARuleAndAnotherFileHaveNone() {
        assertThat(CeKeys.rule(FILE, "Settings.Made-Up")).isEmpty();
        assertThat(CeKeys.rule(FILE, "Categories.Common")).isEmpty();
        assertThat(CeKeys.rule(FILE, "Categories.Common.Cost.More")).isEmpty();
        assertThat(CeKeys.rule(FILE, "Other.Common.Cost")).isEmpty();
        assertThat(CeKeys.rule("Tinker.yml", "Settings.Prefix")).isEmpty();
        assertThat(CeKeys.all("Tinker.yml")).isEmpty();
        assertThat(CeKeys.rule(FILE, "Categories.Heroic.Cost").orElseThrow().absent()).isEqualTo("100");
        assertThat(CeKeys.rule(FILE, "Settings.EnchantmentOptions.Ally-Mobs.Fox").orElseThrow().shape())
            .isEqualTo(CeKeys.Shape.TEXT);
        assertThat(CeKeys.rule(FILE, "Categories.Common.Name").orElseThrow().note())
            .isEqualTo("Set category.<id>.name in the lang file by hand.");
    }
}
