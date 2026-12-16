package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.info.InfoFixtures.definition;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.taffy.config.StrictYaml;

class InfoIndexTest {

    private static List<String> ids(List<EnchantmentDefinition> definitions) {
        return definitions.stream().map(EnchantmentDefinition::id).toList();
    }

    @Test
    void groupsFollowTheGroupFileAndLeaveOutTheEmptyOnes() throws Exception {
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(
            definition("viper", true, Set.of("sword", "axe")),
            definition("blessed", true, Set.of("axe")),
            definition("springs", false, Set.of("boots")),
            definition("rogue", true, Set.of("wand", "orb"))));

        InfoIndex index = InfoIndex.of(InfoFixtures.groups(), registry);

        assertThat(index.groups()).containsExactly("sword", "axe", "orb", "wand");
        assertThat(ids(index.under("sword"))).containsExactly("viper");
        assertThat(ids(index.under("axe"))).containsExactly("blessed", "viper");
        assertThat(ids(index.under("orb"))).containsExactly("rogue");
        assertThat(index.under("boots")).isEmpty();
        assertThat(ids(index.enabled())).containsExactly("blessed", "rogue", "viper");
    }

    @Test
    void anEnchantmentIsAlsoListedUnderEachGroupItsGroupsIncludeOnce() throws Exception {
        ItemGroups groups = ItemGroups.read(StrictYaml.parse("""
            groups:
              helmet: {materials: [iron_helmet]}
              boots: {materials: [iron_boots]}
              chestplate: {materials: [iron_chestplate]}
              armor: {include: [helmet, boots, chestplate]}
              gear: {include: [armor, boots]}
              sword: {materials: [iron_sword]}
            """, "groups.yml"), "groups.yml", InfoFixtures.MATERIALS);
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(
            definition("valor", true, Set.of("armor")),
            definition("springs", true, Set.of("boots", "gear")),
            definition("glow", true, Set.of("helmet")),
            definition("dull", false, Set.of("gear")),
            definition("viper", true, Set.of("sword"))));

        InfoIndex index = InfoIndex.of(groups, registry);

        assertThat(index.groups()).containsExactly("helmet", "boots", "chestplate", "armor", "gear", "sword");
        assertThat(ids(index.under("helmet"))).containsExactly("glow", "springs", "valor");
        assertThat(ids(index.under("boots"))).containsExactly("springs", "valor");
        assertThat(ids(index.under("chestplate"))).containsExactly("springs", "valor");
        assertThat(ids(index.under("armor"))).containsExactly("springs", "valor");
        assertThat(ids(index.under("gear"))).containsExactly("springs");
        assertThat(ids(index.under("sword"))).containsExactly("viper");
    }

    @Test
    void aGroupThatListsNothingAfterTheIncludesStaysHidden() throws Exception {
        ItemGroups groups = ItemGroups.read(StrictYaml.parse("""
            groups:
              helmet: {materials: [iron_helmet]}
              armor: {include: [helmet]}
              sword: {materials: [iron_sword]}
            """, "groups.yml"), "groups.yml", InfoFixtures.MATERIALS);

        InfoIndex index = InfoIndex.of(groups, EnchantmentRegistry.of(List.of(definition("glow", true,
            Set.of("helmet")), definition("valor", false, Set.of("armor")))));

        assertThat(index.groups()).containsExactly("helmet");
        assertThat(index.under("armor")).isEmpty();
    }

    @Test
    void anEmptySnapshotListsNoGroup() {
        InfoIndex index = InfoIndex.of(ItemGroups.EMPTY, EnchantmentRegistry.EMPTY);

        assertThat(index.groups()).isEmpty();
        assertThat(index.enabled()).isEmpty();
    }
}
