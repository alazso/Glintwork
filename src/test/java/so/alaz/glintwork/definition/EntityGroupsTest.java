package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import java.util.Locale;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

class EntityGroupsTest {

    private static final String ITEMS = "groups:\n  sword: {materials: [diamond_sword]}\n";

    private static ItemGroups read(String text, String defaults) throws Exception {
        return ItemGroups.read(StrictYaml.parse(text, "groups.yml"), "groups.yml", new TestMaterials(),
            defaults == null ? null : StrictYaml.parse(defaults, "groups.yml"));
    }

    private static List<String> errors(String text, String defaults) {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class, () -> read(text, defaults));
        assertThat(failure).as("the file loads").isNotNull();
        assertThat(failure.problems()).allMatch(problem -> problem.severity() == ConfigProblem.Severity.ERROR);
        return failure.problems().stream().map(ConfigProblem::message).toList();
    }

    @Test
    void theShippedFileHoldsTheThreeEntityGroups() throws Exception {
        ItemGroups groups = read(ItemGroupsTest.shipped(), null);

        assertThat(groups.entityIds()).containsExactly("end_mobs", "nether_mobs", "allure_spared");
        assertThat(groups.entities("end_mobs")).containsExactlyInAnyOrder("enderman", "endermite", "shulker",
            "ender_dragon");
        assertThat(groups.entities("nether_mobs")).containsExactlyInAnyOrder("blaze", "ghast", "magma_cube", "piglin",
            "piglin_brute", "zombified_piglin", "hoglin", "zoglin", "wither_skeleton");
        assertThat(groups.entities("allure_spared")).containsExactlyInAnyOrder("player", "armor_stand", "mannequin",
            "villager", "ender_dragon", "wither", "warden", "iron_golem", "shulker");
        for (String group : groups.entityIds()) {
            assertThat(groups.entities(group)).as(group)
                .allSatisfy(type -> assertThat(EntityType.valueOf(type.toUpperCase(Locale.ROOT)).getKey().getKey())
                    .isEqualTo(type))
                .doesNotContain("cushion", "sulfur_cube", "poplar_boat", "poplar_chest_boat");
        }
        assertThat(groups.entities("nether_mobs")).doesNotContain("strider", "happy_ghast", "wither", "skeleton");
        assertThat(groups.entities("end_mobs")).doesNotContainAnyElementsOf(groups.entities("nether_mobs"));
        assertThat(groups.holdsEntity("nether_mobs", "blaze")).isTrue();
        assertThat(groups.holdsEntity("nether_mobs", "zombie")).isFalse();
        assertThat(groups.holdsEntity("nowhere", "blaze")).isFalse();
        assertThat(groups.entities("nowhere")).isEmpty();
        assertThat(groups.defaultedEntities()).isEmpty();
        assertThat(groups.ids()).doesNotContainAnyElementsOf(groups.entityIds());
        assertThat(groups.blockIds()).doesNotContainAnyElementsOf(groups.entityIds());
        assertThat(ItemGroups.EMPTY.entityIds()).isEmpty();
    }

    @Test
    void anEntityGroupAddsTagsAndIncludesAndTakesTheExcludedTypesOut() throws Exception {
        ItemGroups groups = read(ITEMS + """
            entity-groups:
              bony: {tags: [minecraft:skeletons], exclude: [stray]}
              foes: {types: [minecraft:blaze, ZOMBIE, arrow], include: [bony], exclude: [BOGGED]}
            """, null);

        assertThat(groups.entityIds()).containsExactly("bony", "foes");
        assertThat(groups.entities("bony")).containsExactlyInAnyOrder("skeleton", "wither_skeleton", "bogged");
        assertThat(groups.entities("foes")).containsExactlyInAnyOrder("blaze", "zombie", "arrow", "skeleton",
            "wither_skeleton");
        assertThat(groups.holdsEntity("foes", "blaze")).isTrue();
        assertThat(groups.entities("sword")).isEmpty();
        assertThat(groups.blockIds()).isEmpty();
    }

    @Test
    void aShippedEntityGroupTheFileLeavesOutKeepsItsDefault() throws Exception {
        String defaults = ItemGroupsTest.shipped();
        YamlConfiguration old = StrictYaml.parse(ITEMS, "groups.yml");

        ItemGroups filled = ItemGroups.read(old, "groups.yml", new TestMaterials(),
            StrictYaml.parse(defaults, "groups.yml"));
        ItemGroups own = read(ITEMS + "entity-groups:\n  end_mobs: {types: [enderman]}\n", defaults);

        assertThat(filled.entityIds()).containsExactly("end_mobs", "nether_mobs", "allure_spared");
        assertThat(filled.defaultedEntities()).containsExactly("end_mobs", "nether_mobs", "allure_spared");
        assertThat(filled.entities("allure_spared")).contains("player", "villager");
        assertThat(filled.defaulted()).contains("glass", "ores");
        assertThat(old.getStringList("entity-groups.end_mobs.types")).contains("enderman", "ender_dragon");
        assertThat(own.entities("end_mobs")).containsExactly("enderman");
        assertThat(own.defaultedEntities()).containsExactly("nether_mobs", "allure_spared");
        assertThat(own.entityIds()).containsExactly("end_mobs", "nether_mobs", "allure_spared");
        assertThat(read(ITEMS + "entity-groups: {}\n", defaults).defaultedEntities())
            .containsExactly("end_mobs", "nether_mobs", "allure_spared");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "entity-groups: {end_mobs: {types: [endermn]}} | entity-groups.end_mobs.types[0] is \"endermn\", which is not"
            + " an entity type of this server; use enderman.",
        "entity-groups: {x: {types: [diamond_sword]}} | entity-groups.x.types[0] is \"diamond_sword\", which is not"
            + " an entity type of this server; diamond_sword is an item; use the id of an entity type, such as blaze.",
        "entity-groups: {x: {types: [qqqqqqqq]}} | entity-groups.x.types[0] is \"qqqqqqqq\", which is not an entity"
            + " type of this server; use the id of an entity type, such as blaze.",
        "entity-groups: {x: {types: [blaze], exclude: [blazee]}} | entity-groups.x.exclude[0] is \"blazee\", which is"
            + " not an entity type of this server; use blaze.",
        "entity-groups: {x: {tags: [swords]}} | entity-groups.x.tags[0] is \"swords\", which is not an entity type tag"
            + " of this server; swords is an item tag; use an entity type tag, such as skeletons.",
        "entity-groups: {x: {tags: [logs]}} | entity-groups.x.tags[0] is \"logs\", which is not an entity type tag of"
            + " this server; logs is a block tag; use an entity type tag, such as skeletons.",
        "entity-groups: {x: {tags: [nothing]}} | entity-groups.x.tags[0] is \"nothing\", which is not an entity type"
            + " tag of this server; use the id of an entity type tag, such as skeletons.",
        "entity-groups: {x: {include: [y]}} | entity-groups.x.include[0] is \"y\", which is not another entity group"
            + " of this file; remove it, because this build has none to choose from.",
        "entity-groups: {x: {include: [y]}, y: {include: [x]}} | entity-groups.x.include includes itself through x,"
            + " y; remove one of these includes.",
        "entity-groups: {x: {types: [blaze], exclude: [blaze]}} | entity-groups.x holds no entity; add types, tags or"
            + " include, or remove the group.",
        "entity-groups: {x: {tags: [empty]}} | entity-groups.x holds no entity; add types, tags or include, or remove"
            + " the group.",
        "entity-groups: [blaze] | entity-groups is [blaze], which is not a group of keys; put entity groups beneath"
            + " it.",
        "entity-groups: {x: blaze} | entity-groups.x is \"blaze\", which is not a group of keys; put types, tags,"
            + " include or exclude beneath it.",
        "entity-groups: {Bad: {types: [blaze]}} | entity-groups.Bad is not a group id; rename it to lowercase"
            + " letters, digits and underscores, starting with a letter.",
        "entity-groups: {x: {materials: [blaze]}} | entity-groups.x.materials is not a key of an entity group; rename"
            + " it to types.",
        "entity-groups: {x: {type: [blaze]}} | entity-groups.x.type is not a key this file has; rename it to types, or"
            + " remove it.",
        "entity-group: 1 | entity-group is not a key this file has; rename it to entity-groups, or remove it.",
        "block-groups: {rock: {types: [stone]}} | block-groups.rock.types is not a key of a block group; rename it"
            + " to materials.",
    })
    void aMistakeInAnEntityGroupNamesItsPath(String text, String expected) {
        assertThat(errors(ITEMS + text + "\n", null)).contains(expected);
    }

    @Test
    void oneMistakeGivesOneError() {
        assertThat(errors(ITEMS + "entity-groups: {x: {materials: [blaze]}}\n", null)).hasSize(1);
        assertThat(errors(ITEMS + "entity-groups: {x: {types: [blazee]}, y: {include: [x]}}\n", null)).hasSize(1);
        assertThat(errors(ITEMS + "block-groups: {rock: {types: [stone]}}\n", null)).hasSize(1);
        assertThat(errors("groups:\n  sword: {types: [diamond_sword]}\n", null)).hasSize(1);
    }

    @Test
    void aDefaultThatFailsSaysItComesFromThePlugin() {
        List<String> errors = errors(ITEMS, ITEMS + "entity-groups:\n  end_mobs: {types: [endermn]}\n");

        assertThat(errors).containsExactly(
            "entity-groups.end_mobs.types[0] is \"endermn\", which is not an entity type of this server; use"
                + " enderman.",
            "entity-groups.end_mobs comes from the plugin's defaults because groups.yml does not define it; add"
                + " entity-groups.end_mobs to groups.yml and set it yourself.");
    }
}
