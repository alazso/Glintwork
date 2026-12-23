package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CeNamesTest {

    private final CeAliases aliases = CeAliases.load();
    private final CeNames names = new CeNames(aliases);

    @Test
    void everyDustNameOfCrazyEnchantmentsIsADustKind() {
        Map<String, List<String>> kinds = Map.of(
            "success", List.of("s", "S", "success", "Success", "SuccessDust", "Succ"),
            "destroy", List.of("d", "destroy", "DESTROY", "DestroyDust", "Destroy", "royD"),
            "mystery", List.of("m", "M", "mystery", "Mystery", "MysteryDust", "ryD"),
            "failed", List.of("f", "F", "failed", "FAILED", "FailedDust", "Fail"));

        kinds.forEach((kind, typed) -> assertThat(typed).allSatisfy(name ->
            assertThat(names.dust(name)).as(name).isEqualTo(kind)));
    }

    @Test
    void aDustNameThatIsPartOfSeveralConfigNamesIsTheFirstOfThem() {
        assertThat(names.dust("D")).isEqualTo("success");
        assertThat(names.dust("Dust")).isEqualTo("success");
        assertThat(names.dust("d")).isEqualTo("destroy");
        assertThat(names.dust("st")).isEqualTo("success");
    }

    @Test
    void aDustNameThatStandsForNothingIsLeftAsTyped() {
        assertThat(names.dust("gold")).isEqualTo("gold");
        assertThat(names.dust("successdust")).isEqualTo("successdust");
        assertThat(names.dust("Z")).isEqualTo("Z");
    }

    @Test
    void everyScrollNameOfCrazyEnchantmentsIsAScrollKind() {
        Map<String, List<String>> kinds = Map.of(
            "black", List.of("b", "B", "black", "Black", "blackscroll", "BlackScroll"),
            "white", List.of("w", "W", "white", "WHITE", "whitescroll", "WhiteScroll"),
            "transmog", List.of("t", "T", "transmog", "Transmog", "transmogscroll", "TransmogScroll"));

        kinds.forEach((kind, typed) -> assertThat(typed).allSatisfy(name ->
            assertThat(names.scroll(name)).as(name).isEqualTo(kind)));
    }

    @Test
    void aScrollNameThatStandsForNothingIsLeftAsTyped() {
        assertThat(names.scroll("Scroll")).isEqualTo("Scroll");
        assertThat(names.scroll("bl")).isEqualTo("bl");
    }

    @Test
    void everyKeyOfCrazyEnchantmentsIsItsGlintworkIdAndBack() {
        assertThat(aliases.all()).isNotEmpty().allSatisfy((key, id) -> {
            assertThat(names.enchantment(key)).isEqualTo(id);
            assertThat(names.enchantment(key.toUpperCase(Locale.ROOT))).isEqualTo(id);
            assertThat(names.key(id)).isEqualToIgnoringCase(key);
        });
        assertThat(names.enchantment("Sticky-Shot")).isEqualTo("sticky_shot");
        assertThat(names.key("sticky_shot")).isEqualTo("Sticky-Shot");
    }

    @Test
    void anEnchantmentCrazyEnchantmentsDoesNotHaveKeepsItsName() {
        assertThat(names.enchantment("An_Original")).isEqualTo("An_Original");
        assertThat(names.key("an_original")).isEqualTo("an_original");
    }
}
