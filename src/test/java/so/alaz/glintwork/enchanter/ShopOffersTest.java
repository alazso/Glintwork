package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.ShopFixtures.categories;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.entry;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.config.ShopItemSettings;
import so.alaz.glintwork.config.ShopSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Price;

class ShopOffersTest {

    private static final Categories CATEGORIES = categories("categories:\n"
        + entry("rare", 40, "money", "50", "5", "1") + "    lost-book: {cost: 7}\n"
        + entry("common", 20, "xp_levels", "50", "5", "1")
        + entry("hidden", 9, "xp_levels", "50", "5", "1") + "    lost-book: {enabled: false}\n");
    private static final EnchantmentRegistry ENCHANTMENTS =
        registry(enchantment("viper", true, 3, "rare"), enchantment("glow", false, 1, "common"));

    private static ShopSettings without(ShopItem... items) {
        Map<ShopItem, ShopItemSettings> changed = new EnumMap<>(ShopSettings.DEFAULTS.items());
        for (ShopItem item : items) {
            ShopItemSettings sold = changed.get(item);
            changed.put(item, new ShopItemSettings(new Price(false, sold.price().cost(), sold.price().currency()),
                sold.percent()));
        }
        return new ShopSettings(false, changed);
    }

    @Test
    void theLostBooksFollowTheFileAndShowWhetherTheirCategorySells() {
        ShopOffers offers = ShopOffers.of(CATEGORIES, ENCHANTMENTS, ShopSettings.DEFAULTS);

        assertThat(offers.group("lost-books")).containsExactly(
            new ShopOffers.Entry(new ShopOffer(ShopItem.LOST_BOOK, "rare", 0, new Price(true, 7, "money")), true),
            new ShopOffers.Entry(new ShopOffer(ShopItem.LOST_BOOK, "common", 0, new Price(true, 20, "xp_levels")),
                false));
    }

    @Test
    void eachGroupHoldsItsItemsInOrder() {
        ShopOffers offers = ShopOffers.of(CATEGORIES, ENCHANTMENTS, ShopSettings.DEFAULTS);

        assertThat(offers.group("dust")).extracting(entry -> entry.offer().item())
            .containsExactly(ShopItem.SUCCESS_DUST, ShopItem.DESTROY_DUST, ShopItem.MYSTERY_DUST);
        assertThat(offers.group("dust")).extracting(entry -> entry.offer().percent()).containsExactly(10, 10, 25);
        assertThat(offers.group("scrolls")).extracting(entry -> entry.offer().item())
            .containsExactly(ShopItem.WHITE_SCROLL, ShopItem.BLACK_SCROLL, ShopItem.TRANSMOG_SCROLL);
        assertThat(offers.group("crystals")).extracting(entry -> entry.offer().item())
            .containsExactly(ShopItem.SLOT_CRYSTAL, ShopItem.PROTECTION_CRYSTAL);
        assertThat(offers.group("scrambler")).singleElement().isEqualTo(new ShopOffers.Entry(
            new ShopOffer(ShopItem.SCRAMBLER, "", 0, new Price(true, 25, "xp_levels")), true));
        assertThat(offers.group("blacksmith")).isEmpty();
        assertThat(offers.group("dust")).allSatisfy(entry -> assertThat(entry.available()).isTrue());
    }

    @Test
    void anItemSwitchedOffIsLeftOut() {
        ShopOffers offers = ShopOffers.of(CATEGORIES, ENCHANTMENTS, without(ShopItem.DESTROY_DUST, ShopItem.SCRAMBLER));

        assertThat(offers.group("dust")).extracting(entry -> entry.offer().item())
            .containsExactly(ShopItem.SUCCESS_DUST, ShopItem.MYSTERY_DUST);
        assertThat(offers.group("scrambler")).isEmpty();
    }

    @Test
    void anItemWithoutSettingsIsLeftOut() {
        ShopOffers offers = ShopOffers.of(CATEGORIES, ENCHANTMENTS, new ShopSettings(false, Map.of()));

        assertThat(offers.group("dust")).isEmpty();
        assertThat(offers.group("lost-books")).hasSize(2);
    }

    @Test
    void theCurrentEntryIsFoundByItemAndCategory() {
        ShopOffers offers = ShopOffers.of(CATEGORIES, ENCHANTMENTS, ShopSettings.DEFAULTS);
        ShopOffer shown = new ShopOffer(ShopItem.LOST_BOOK, "common", 0, new Price(true, 99, "money"));

        assertThat(offers.current(shown)).map(ShopOffers.Entry::offer)
            .contains(new ShopOffer(ShopItem.LOST_BOOK, "common", 0, new Price(true, 20, "xp_levels")));
        assertThat(offers.current(new ShopOffer(ShopItem.LOST_BOOK, "hidden", 0, new Price(true, 9, "xp_levels"))))
            .isEmpty();
        assertThat(offers.current(new ShopOffer(ShopItem.LOST_BOOK, "gone", 0, new Price(true, 9, "xp_levels"))))
            .isEmpty();
        ShopOffer scrambler = offers.group("scrambler").getFirst().offer();
        assertThat(offers.current(scrambler)).map(ShopOffers.Entry::offer).contains(scrambler);
        assertThat(ShopOffers.of(CATEGORIES, ENCHANTMENTS, without(ShopItem.SCRAMBLER)).current(scrambler)).isEmpty();
    }

    @Test
    void theItemsKnowTheirIdsGroupsAndPercents() {
        assertThat(ShopItem.CONFIGURED).hasSize(9).doesNotContain(ShopItem.LOST_BOOK);
        assertThat(ShopItem.of("mystery-dust")).contains(ShopItem.MYSTERY_DUST);
        assertThat(ShopItem.of("lost-book")).contains(ShopItem.LOST_BOOK);
        assertThat(ShopItem.of("emerald")).isEmpty();
        assertThat(List.of(ShopItem.values())).filteredOn(ShopItem::hasPercent)
            .containsExactly(ShopItem.SUCCESS_DUST, ShopItem.DESTROY_DUST, ShopItem.MYSTERY_DUST);
        assertThat(ShopItem.SLOT_CRYSTAL.group()).isEqualTo("crystals");
        assertThat(ShopItem.SLOT_CRYSTAL.percent()).isZero();
    }
}
