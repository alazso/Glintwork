package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OriginalsTest {

    private static final List<String> ARRIVED = List.of("updraft", "tremor", "spiked_hook", "nightfall",
        "nether_bane", "lucky_catch", "last_stand", "iron_stance", "glass_breaker", "frenzy", "extinguish",
        "ender_bane", "double_catch", "cure", "blood_pact", "blackout", "allure");

    @Test
    void thereIsNoHintWhenNothingArrived() {
        assertThat(Originals.hint(List.of(), false)).isEmpty();
        assertThat(Originals.hint(Set.of(), true)).isEmpty();
    }

    @Test
    void thereIsNoHintWhenTheShopSellsTheCategory() {
        assertThat(Originals.hint(ARRIVED, true)).isEmpty();
    }

    @Test
    void theHintIsOneLineThatNamesTheArrivedIdsSortedAndTheStepsToSellThem() {
        assertThat(Originals.hint(ARRIVED, false)).contains("New enchantments arrived in the category glintwork:"
            + " allure, blackout, blood_pact, cure, double_catch, ender_bane, extinguish, frenzy, glass_breaker,"
            + " iron_stance, last_stand, lucky_catch, nether_bane, nightfall, spiked_hook, tremor, updraft."
            + " They are enabled and work on items that hold them, and the shop does not sell them. To sell them, add"
            + " glintwork with a slot and a material under categories in menus/shop.yml, such as slot: 31 and"
            + " material: WRITTEN_BOOK, and run /glintwork reload. Until categories.yml has a category glintwork, its"
            + " price and ranges are those of the plugin.");
        assertThat(Originals.hint(ARRIVED, false).orElseThrow()).doesNotContain("\n");
    }

    @Test
    void theHintNamesOnlyWhatArrived() {
        assertThat(Originals.hint(List.of("tremor"), false).orElseThrow())
            .startsWith("New enchantments arrived in the category glintwork: tremor. They are enabled");
    }

    @Test
    void theExampleTheHintGivesIsTheButtonOfTheShippedShopFile() throws Exception {
        String shop;
        try (InputStream stream = OriginalsTest.class.getResourceAsStream("/menus/shop.yml")) {
            shop = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(shop).contains("  " + Originals.CATEGORY + ":\n    slot: 31\n    material: WRITTEN_BOOK\n");
        assertThat(Originals.hint(ARRIVED, false).orElseThrow()).contains("slot: 31 and material: WRITTEN_BOOK");
    }
}
