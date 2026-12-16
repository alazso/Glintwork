package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.info.InfoFixtures.definition;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;

class InfoSearchTest {

    private static final List<EnchantmentDefinition> ALL = List.of(
        definition("viper", true, Set.of("sword")), definition("lifesteal", true, Set.of("sword")),
        definition("vampire", true, Set.of("sword")), definition("twin_a", true, Set.of("sword")),
        definition("twin_b", true, Set.of("sword")));
    private static final Function<String, String> NAMES = Map.of("viper", "Natterngift", "lifesteal", "Lebensraub",
        "vampire", "Vampir", "twin_a", "Zwilling", "twin_b", "Zwilling")::get;

    private static List<String> ids(List<EnchantmentDefinition> definitions) {
        return definitions.stream().map(EnchantmentDefinition::id).toList();
    }

    @Test
    void aPartOfTheNameOrOfTheIdFindsTheEnchantmentInAnyCase() {
        assertThat(ids(InfoSearch.find(ALL, "RAUB", NAMES))).containsExactly("lifesteal");
        assertThat(ids(InfoSearch.find(ALL, "  steal ", NAMES))).containsExactly("lifesteal");
        assertThat(ids(InfoSearch.find(ALL, "v", NAMES))).containsExactly("viper", "vampire");
        assertThat(ids(InfoSearch.find(ALL, "zwill", NAMES))).containsExactly("twin_a", "twin_b");
        assertThat(InfoSearch.find(ALL, "dragon", NAMES)).isEmpty();
        assertThat(ids(InfoSearch.find(ALL, " ", NAMES)))
            .containsExactly("lifesteal", "viper", "vampire", "twin_a", "twin_b");
    }

    @Test
    void aViewShowsTheSortedListOfItsGroupOrWhatItsQueryFinds() throws Exception {
        InfoIndex index = InfoIndex.of(InfoFixtures.groups(), EnchantmentRegistry.of(List.of(
            definition("viper", true, Set.of("sword")), definition("lifesteal", true, Set.of("sword")),
            definition("ward", true, Set.of("sword")), definition("rekt", true, Set.of("axe")),
            definition("vampire", false, Set.of("sword")))));
        Function<String, String> german = Map.of("viper", "Natterngift", "lifesteal", "Lebensraub", "ward", "Abwehr",
            "rekt", "Rekt", "vampire", "Vampir")::get;

        assertThat(ids(InfoSearch.shown(InfoView.group("sword"), index, german)))
            .containsExactly("ward", "lifesteal", "viper");
        assertThat(ids(InfoSearch.shown(InfoView.group("sword"), index, id -> id)))
            .containsExactly("lifesteal", "viper", "ward");
        assertThat(ids(InfoSearch.shown(InfoView.search("GIFT"), index, german))).containsExactly("viper");
        assertThat(InfoSearch.shown(InfoView.search("gift"), index, id -> id)).isEmpty();
        assertThat(InfoSearch.shown(InfoView.search("vamp"), index, german)).isEmpty();
        assertThat(InfoSearch.shown(InfoView.group("boots"), index, german)).isEmpty();
        assertThat(InfoSearch.shown(InfoView.groups(), index, german)).isEmpty();
        assertThat(ids(InfoSearch.shown(new InfoView("axe", "gift", 2), index, german))).containsExactly("rekt");
    }

    @Test
    void theOrderIsByNameAndThenById() {
        assertThat(ids(InfoSearch.sorted(ALL, NAMES)))
            .containsExactly("lifesteal", "viper", "vampire", "twin_a", "twin_b");
        assertThat(ids(InfoSearch.sorted(List.of(), NAMES))).isEmpty();
    }
}
