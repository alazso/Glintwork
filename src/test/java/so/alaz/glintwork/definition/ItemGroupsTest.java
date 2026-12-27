package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

class ItemGroupsTest {

    private static final MaterialSource MATERIALS = new TestMaterials();

    static ItemGroups read(String text) throws ConfigLoadException {
        return ItemGroups.read(StrictYaml.parse(text, "groups.yml"), "groups.yml", MATERIALS);
    }

    static String shipped() throws Exception {
        try (InputStream stream = ItemGroupsTest.class.getResourceAsStream("/groups.yml")) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<String> errors(String text) {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class, () -> read(text));
        assertThat(failure).as("the file loads").isNotNull();
        assertThat(failure.problems()).allMatch(problem -> problem.severity() == ConfigProblem.Severity.ERROR);
        return failure.problems().stream().map(ConfigProblem::message).toList();
    }

    @Test
    void theShippedFileHoldsTheTenCrazyEnchantmentsTypesAndTheNewerGear() throws Exception {
        ItemGroups groups = read(shipped());

        assertThat(groups.ids()).contains("helmet", "boots", "armor", "bow", "sword", "axe", "hoe", "pickaxe",
            "tool", "damaged_items", "crossbow", "trident", "mace", "spear", "shield", "elytra", "fishing_rod");
        assertThat(groups.materials("helmet")).hasSize(8).contains("turtle_helmet", "copper_helmet");
        assertThat(groups.materials("armor")).hasSize(29).contains("netherite_boots", "copper_chestplate");
        assertThat(groups.materials("sword")).containsExactly("copper_sword", "diamond_sword", "golden_sword",
            "iron_sword", "netherite_sword", "stone_sword", "wooden_sword");
        assertThat(groups.materials("tool")).hasSize(29).contains("shears", "netherite_hoe", "copper_shovel");
        assertThat(groups.materials("damaged_items"))
            .contains("elytra", "mace", "bow", "shears", "leather_boots", "fishing_rod")
            .doesNotContain("stick");
    }

    @Test
    void aSetOfGroupsAcceptsAnItemOfAnyOfThem() throws Exception {
        ItemGroups groups = read(shipped());

        assertThat(groups.matches(List.of("sword", "mace"), "mace")).isTrue();
        assertThat(groups.matches(List.of("sword", "mace"), "diamond_sword")).isTrue();
        assertThat(groups.matches(List.of("sword", "mace"), "diamond_pickaxe")).isFalse();
        assertThat(groups.matches(List.of(), "mace")).isFalse();
        assertThat(groups.contains("nowhere", "mace")).isFalse();
    }

    @Test
    void aGroupAddsTagsAndIncludesAndThenTakesTheExcludedItemsOut() throws Exception {
        ItemGroups groups = read("""
            groups:
              blade:
                tags: [minecraft:swords]
                materials: MACE
                exclude: [wooden_sword]
              weapon:
                include: blade
                materials: [bow]
                exclude: [mace]
            """);

        assertThat(groups.materials("blade")).containsExactly("diamond_sword", "golden_sword", "iron_sword", "mace",
            "netherite_sword", "stone_sword");
        assertThat(groups.materials("weapon")).contains("bow", "iron_sword").doesNotContain("mace", "wooden_sword");
    }

    @Test
    void anIncludeIsReadWhateverTheOrderOfTheGroups() throws Exception {
        ItemGroups groups = read("""
            groups:
              outer: {include: [inner]}
              inner: {materials: [bow]}
            """);

        assertThat(groups.ids()).containsExactly("outer", "inner");
        assertThat(groups.materials("outer")).containsExactly("bow");
    }

    @Test
    void aGroupIncludesTheGroupsItsIncludesIncludeEachOnce() throws Exception {
        ItemGroups groups = read("""
            groups:
              gear: {include: [armor, feet]}
              armor: {include: [head, feet]}
              head: {materials: [iron_helmet]}
              feet: {materials: [iron_boots]}
            """);

        assertThat(groups.included("gear")).containsExactly("armor", "head", "feet");
        assertThat(groups.included("armor")).containsExactly("head", "feet");
        assertThat(groups.included("head")).isEmpty();
        assertThat(groups.included("nowhere")).isEmpty();
        assertThat(read(shipped()).included("armor")).containsExactly("helmet", "chestplate", "leggings", "boots");
        assertThat(ItemGroups.EMPTY.included("armor")).isEmpty();
    }

    static Stream<Arguments> mistakes() {
        return Stream.of(
            Arguments.of("groups: {}\n", "groups holds no group; add at least one group with its materials."),
            Arguments.of("groups:\n  sword: {materials: [diamond_sord]}\n",
                "groups.sword.materials[0] is \"diamond_sord\", which is not an item of this server;"
                    + " use diamond_sword."),
            Arguments.of("groups:\n  sword: {materials: unobtainium}\n",
                "groups.sword.materials is \"unobtainium\", which is not an item of this server;"
                    + " use the id of an item, such as diamond_sword."),
            Arguments.of("groups:\n  sword: {materials: [bow], exclude: [boww]}\n",
                "groups.sword.exclude[0] is \"boww\", which is not an item of this server; use bow."),
            Arguments.of("groups:\n  sword: {tags: [sords]}\n",
                "groups.sword.tags[0] is \"sords\", which is not an item tag of this server;"
                    + " use the id of an item tag, such as swords."),
            Arguments.of("groups:\n  sword: {materials: [bow]}\n  blade: {include: [swrod]}\n",
                "groups.blade.include[0] is \"swrod\", which is not another item group of this file; use sword."),
            Arguments.of("groups:\n  sword: {include: [sword]}\n",
                "groups.sword.include[0] is \"sword\", which is not another item group of this file"),
            Arguments.of("groups:\n  a: {include: [b]}\n  b: {include: [a]}\n",
                "groups.a.include includes itself through a, b; remove one of these includes."),
            Arguments.of("groups:\n  Sword: {materials: [bow]}\n", "groups.Sword is not a group id; rename it to"),
            Arguments.of("groups:\n  sword: bow\n", "groups.sword is \"bow\", which is not a group of keys;"),
            Arguments.of("groups:\n  sword: {tags: [empty]}\n",
                "groups.sword holds no item; add materials, tags or include, or remove the group."),
            Arguments.of("groups:\n  sword: {materials: [bow], exclude: [bow]}\n", "groups.sword holds no item;"),
            Arguments.of("groups:\n  sword: {material: [bow]}\n",
                "groups.sword.material is not a key this file has; rename it to materials, or remove it."),
            Arguments.of("groups:\n  sword: {types: [bow]}\n",
                "groups.sword.types is not a key of an item group; rename it to materials."),
            Arguments.of("groups:\n  sword: {materials: [bow]}\nextra: 1\n",
                "extra is not a key this file has; remove it."));
    }

    @ParameterizedTest
    @MethodSource("mistakes")
    void aMistakeIsAnErrorThatNamesItsPath(String text, String expected) {
        assertThat(errors(text)).anyMatch(line -> line.contains(expected), expected);
    }

    @Test
    void oneMistakeGivesOneError() {
        assertThat(errors("groups:\n  sword: {materials: [diamond_sord]}\n  blade: {include: [sword]}\n"))
            .hasSize(1);
        assertThat(errors("groups:\n  a: {include: [b]}\n  b: {include: [a]}\n")).hasSize(1);
    }

    @Test
    void everyMistakeOfAFileIsReported() {
        assertThat(errors("groups:\n  sword: {materials: [sord]}\n  axe: {materials: [aex]}\n")).hasSize(2);
    }
}
