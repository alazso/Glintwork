package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;
import static so.alaz.glintwork.enchanter.ShopFixtures.scripted;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.config.AcquisitionSettings;
import so.alaz.glintwork.config.AcquisitionSettings.Gives;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.item.Book;

class AcquisitionDrawTest {

    private static final Categories SHIPPED = ShopFixtures.shipped();

    /** One enabled enchantment for each shipped category, each with a highest level of 5. */
    private static final EnchantmentRegistry ONE_EACH = registry(enchantment("a_common", true, 5, "common"),
        enchantment("b_rare", true, 5, "rare"), enchantment("c_legendary", true, 5, "legendary"),
        enchantment("d_mythical", true, 5, "mythical"), enchantment("e_glintwork", true, 5, "glintwork"));

    /** A random whose bounded draws all answer {@code draw}. */
    private static RandomGenerator fixed(int draw) {
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new IllegalStateException("only bounded draws are answered");
            }

            @Override
            public int nextInt(int bound) {
                if (draw >= bound) {
                    throw new IllegalStateException("the draw " + draw + " is not under the bound " + bound);
                }
                return draw;
            }
        };
    }

    /** A random whose first bounded draw answers {@code draw} and every later one 0. */
    private static RandomGenerator first(int draw) {
        return new RandomGenerator() {
            private boolean drawn;

            @Override
            public long nextLong() {
                throw new IllegalStateException("only bounded draws are answered");
            }

            @Override
            public int nextInt(int bound) {
                int answer = drawn ? 0 : draw;
                drawn = true;
                if (answer >= bound) {
                    throw new IllegalStateException("the draw " + answer + " is not under the bound " + bound);
                }
                return answer;
            }
        };
    }

    private static void usedUp(RandomGenerator random) {
        assertThatThrownBy(() -> random.nextInt(1)).isInstanceOf(NoSuchElementException.class);
    }

    private static Map<String, Integer> weights(Object... pairs) {
        Map<String, Integer> weights = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            weights.put((String) pairs[index], (Integer) pairs[index + 1]);
        }
        return weights;
    }

    private static Predicate<String> offersShipped() {
        return AcquisitionDraw.offers(SHIPPED.ids(), ONE_EACH);
    }

    @Test
    void aChanceOfZeroNeverPassesAndDrawsNothing() {
        assertThat(AcquisitionDraw.passes(0, scripted())).isFalse();
        assertThat(AcquisitionDraw.passes(-1, scripted())).isFalse();
    }

    @Test
    void aChanceOfAHundredAlwaysPassesAndDrawsNothing() {
        assertThat(AcquisitionDraw.passes(AcquisitionSettings.WHOLE, scripted())).isTrue();
        assertThat(AcquisitionDraw.passes(AcquisitionSettings.WHOLE + 1, scripted())).isTrue();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 50, 500, 1000, 9999})
    void aChancePassesOnExactlyItsHundredthsOfTheTenThousandDraws(int hundredths) {
        int passed = 0;
        for (int draw = 0; draw < AcquisitionSettings.WHOLE; draw++) {
            RandomGenerator random = scripted(draw);
            if (AcquisitionDraw.passes(hundredths, random)) {
                passed++;
            }
            usedUp(random);
        }

        assertThat(passed).isEqualTo(hundredths);
    }

    @Test
    void theShippedWeightsGiveEachCategoryExactlyItsShareOfAHundredDraws() {
        Map<String, Integer> counts = new TreeMap<>();
        for (int draw = 0; draw < 100; draw++) {
            RandomGenerator random = scripted(draw);
            String category = AcquisitionDraw.category(AcquisitionSettings.WEIGHTS, offersShipped(), random)
                .orElseThrow();
            counts.merge(category, 1, Integer::sum);
            usedUp(random);
        }

        assertThat(counts).containsExactlyInAnyOrderEntriesOf(Map.of("common", 60, "rare", 25, "legendary", 9,
            "mythical", 1, "glintwork", 5));
        assertThatThrownBy(() -> AcquisitionDraw.category(AcquisitionSettings.WEIGHTS, offersShipped(),
            scripted(100))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aCategoryWithWeightZeroUnknownOrWithoutAnEnabledEnchantmentIsLeftOutAndTheOthersKeepTheirShares() {
        EnchantmentRegistry enchantments = registry(enchantment("a", true, 3, "common"),
            enchantment("b", true, 3, "rare"), enchantment("c", true, 3, "legendary"),
            enchantment("d", false, 3, "mythical"));
        Predicate<String> offers = AcquisitionDraw.offers(SHIPPED.ids(), enchantments);
        Map<String, Integer> weights = weights("common", 60, "rare", 25, "legendary", 0, "mythical", 1, "epic", 7);
        Map<String, Integer> counts = new TreeMap<>();

        for (int draw = 0; draw < 85; draw++) {
            counts.merge(AcquisitionDraw.category(weights, offers, scripted(draw)).orElseThrow(), 1, Integer::sum);
        }

        assertThat(counts).containsExactlyInAnyOrderEntriesOf(Map.of("common", 60, "rare", 25));
        assertThatThrownBy(() -> AcquisitionDraw.category(weights, offers, scripted(85)))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void weightsThatLeaveNoCategoryGiveNothingAndDrawNothing() {
        EnchantmentRegistry disabled = registry(enchantment("a", false, 3, "common"));
        Map<String, Integer> weights = weights("common", 60, "rare", 0, "epic", 5);

        assertThat(AcquisitionDraw.category(weights, AcquisitionDraw.offers(SHIPPED.ids(), disabled), scripted()))
            .isEmpty();
        assertThat(AcquisitionDraw.category(Map.of(), offersShipped(), scripted())).isEmpty();
        for (Gives gives : List.of(Gives.BOOK, Gives.LOST_BOOK)) {
            assertThat(AcquisitionDraw.draw(weights, gives, SHIPPED, disabled, true, scripted())).isEmpty();
        }
        assertThat(AcquisitionDraw.forItem(weights, SHIPPED, disabled, id -> true, true, scripted())).isEmpty();
    }

    @Test
    void theDrawsComeInTheOrderChanceCategoryEnchantmentLevelSuccessDestroy() {
        EnchantmentRegistry enchantments = registry(enchantment("a", true, 5, "rare"),
            enchantment("b", true, 5, "rare"), enchantment("c", true, 5, "common"));
        RandomGenerator random = scripted(499, 60, 1, 1, 20, 7);

        assertThat(AcquisitionDraw.passes(500, random)).isTrue();
        Optional<Gift> gift = AcquisitionDraw.draw(AcquisitionSettings.WEIGHTS, Gives.BOOK, SHIPPED, enchantments,
            true, random);

        assertThat(gift).contains(new Gift(Gift.Kind.BOOK, "rare", new Book("b", 3, 55, 17)));
        usedUp(random);
    }

    @Test
    void aLostBookDrawsTheCategoryAloneAndABookWithoutChancesIsSure() {
        RandomGenerator lost = scripted(60);

        assertThat(AcquisitionDraw.draw(AcquisitionSettings.WEIGHTS, Gives.LOST_BOOK, SHIPPED, ONE_EACH, true, lost))
            .contains(new Gift(Gift.Kind.LOST_BOOK, "rare", null));
        usedUp(lost);

        RandomGenerator sure = scripted(0, 0, 1);

        assertThat(AcquisitionDraw.draw(AcquisitionSettings.WEIGHTS, Gives.BOOK, SHIPPED, ONE_EACH, false, sure))
            .contains(new Gift(Gift.Kind.BOOK, "common", Book.sure("a_common", 2)));
        usedUp(sure);
    }

    @Test
    void anEnchantmentIsGivenOnlyForAnItem() {
        assertThatIllegalArgumentException().isThrownBy(() -> AcquisitionDraw.draw(AcquisitionSettings.WEIGHTS,
            Gives.ENCHANTMENT, SHIPPED, ONE_EACH, true, scripted()));
    }

    @ParameterizedTest
    @CsvSource({"ENCHANTING_TABLE, 500", "LOOT, 500", "FISHING, 50", "TRADES, 1000"})
    void aMillionSeededRollsOfEachShippedSourceLandWithinFiveStandardErrors(AcquisitionSource source,
                                                                            int hundredths) {
        Map<String, Integer> weights = AcquisitionSettings.DEFAULTS.common(source).weights();
        SplittableRandom random = new SplittableRandom(20_261_227L);
        int n = 1_000_000;
        int passed = 0;
        Map<String, Integer> counts = new TreeMap<>();
        for (int roll = 0; roll < n; roll++) {
            if (!AcquisitionDraw.passes(hundredths, random)) {
                continue;
            }
            passed++;
            Gift gift = AcquisitionDraw.draw(weights, Gives.BOOK, SHIPPED, ONE_EACH, true, random).orElseThrow();
            counts.merge(gift.category(), 1, Integer::sum);
        }

        double chance = hundredths / (double) AcquisitionSettings.WHOLE;
        assertThat((double) passed).isCloseTo(n * chance, within(5 * Math.sqrt(n * chance * (1 - chance)) + 1));
        int sum = weights.values().stream().mapToInt(Integer::intValue).sum();
        weights.forEach((category, weight) -> {
            double p = chance * weight / sum;
            assertThat((double) counts.getOrDefault(category, 0)).as(category)
                .isCloseTo(n * p, within(5 * Math.sqrt(n * p * (1 - p)) + 1));
        });
    }

    @Test
    void theWeightsAreWalkedInTheirOrder() {
        assertThat(AcquisitionDraw.category(AcquisitionSettings.WEIGHTS, offersShipped(), scripted(59)))
            .contains("common");
        assertThat(AcquisitionDraw.category(AcquisitionSettings.WEIGHTS, offersShipped(), scripted(60)))
            .contains("rare");
        assertThat(AcquisitionDraw.category(weights("rare", 25, "common", 60), offersShipped(), scripted(24)))
            .contains("rare");
        assertThat(AcquisitionDraw.category(weights("rare", 25, "common", 60), offersShipped(), scripted(25)))
            .contains("common");
    }

    @Test
    void anItemGetsOnlyAnEnchantmentThatFitsIt() {
        EnchantmentRegistry enchantments = registry(enchantment("a", true, 3, "common"),
            enchantment("b", true, 3, "common"), enchantment("c", true, 3, "common"));
        Predicate<String> fits = id -> !id.equals("b");
        RandomGenerator random = scripted(0, 1, 1);

        assertThat(AcquisitionDraw.forItem(AcquisitionSettings.WEIGHTS, SHIPPED, enchantments, fits, true, random))
            .contains(new Gift(Gift.Kind.ENCHANTMENT, "common", Book.sure("c", 2)));
        usedUp(random);
        assertThat(AcquisitionDraw.forItem(AcquisitionSettings.WEIGHTS, SHIPPED, enchantments, fits, true,
            scripted(0, 0, 0))).contains(new Gift(Gift.Kind.ENCHANTMENT, "common", Book.sure("a", 1)));
        assertThatThrownBy(() -> AcquisitionDraw.forItem(AcquisitionSettings.WEIGHTS, SHIPPED, enchantments, fits,
            true, scripted(0, 2, 0))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anItemNoEnchantmentOfTheCategoryFitsGetsABookOfThatCategory() {
        RandomGenerator random = scripted(60, 0, 0, 10, 5);

        assertThat(AcquisitionDraw.forItem(AcquisitionSettings.WEIGHTS, SHIPPED, ONE_EACH, id -> false, true,
            random)).contains(new Gift(Gift.Kind.BOOK, "rare", new Book("b_rare", 2, 45, 15)));
        usedUp(random);

        RandomGenerator sure = scripted(60, 0, 1);

        assertThat(AcquisitionDraw.forItem(AcquisitionSettings.WEIGHTS, SHIPPED, ONE_EACH, id -> false, false,
            sure)).contains(new Gift(Gift.Kind.BOOK, "rare", Book.sure("b_rare", 3)));
        usedUp(sure);
    }

    @Test
    void forItemAndDrawGiveEachCategoryTheSameOddsForEveryItem() {
        Map<String, Integer> fitsAll = new TreeMap<>();
        Map<String, Integer> fitsNone = new TreeMap<>();
        Map<String, Integer> books = new TreeMap<>();
        for (int draw = 0; draw < 100; draw++) {
            Gift all = AcquisitionDraw.forItem(AcquisitionSettings.WEIGHTS, SHIPPED, ONE_EACH, id -> true, true,
                first(draw)).orElseThrow();
            Gift none = AcquisitionDraw.forItem(AcquisitionSettings.WEIGHTS, SHIPPED, ONE_EACH, id -> false, true,
                first(draw)).orElseThrow();
            Gift book = AcquisitionDraw.draw(AcquisitionSettings.WEIGHTS, Gives.BOOK, SHIPPED, ONE_EACH, true,
                first(draw)).orElseThrow();
            assertThat(all.kind()).isEqualTo(Gift.Kind.ENCHANTMENT);
            assertThat(none.kind()).isEqualTo(Gift.Kind.BOOK);
            fitsAll.merge(all.category(), 1, Integer::sum);
            fitsNone.merge(none.category(), 1, Integer::sum);
            books.merge(book.category(), 1, Integer::sum);
        }

        assertThat(fitsAll).isEqualTo(fitsNone).isEqualTo(books).containsExactlyInAnyOrderEntriesOf(Map.of(
            "common", 60, "rare", 25, "legendary", 9, "mythical", 1, "glintwork", 5));
    }

    @Test
    void aBookOfACategoryIsDrawnAsTheShopDrawsIt() {
        RandomGenerator random = scripted(0, 1, 25, 20);

        assertThat(AcquisitionDraw.book(SHIPPED.find("legendary").orElseThrow(), ONE_EACH, true, random))
            .isEqualTo(new Gift(Gift.Kind.BOOK, "legendary", new Book("c_legendary", 4, 50, 35)));
        usedUp(random);
        assertThatIllegalArgumentException().isThrownBy(() -> AcquisitionDraw.book(
            SHIPPED.find("legendary").orElseThrow(), registry(), true, scripted()));
    }

    @Test
    void offersNeedsTheIdAndAnEnabledEnchantmentOfTheViewItIsGiven() {
        EnchantmentRegistry enchantments = registry(enchantment("a", true, 3, "common", "epic"),
            enchantment("d", false, 3, "mythical"));

        assertThat(AcquisitionDraw.offers(SHIPPED.ids(), enchantments).test("common")).isTrue();
        assertThat(AcquisitionDraw.offers(Set.of("rare"), enchantments).test("common")).isFalse();
        assertThat(AcquisitionDraw.offers(SHIPPED.ids(), enchantments).test("mythical")).isFalse();
        assertThat(AcquisitionDraw.offers(SHIPPED.ids(), enchantments).test("epic")).isFalse();
        assertThat(AcquisitionDraw.offers(Set.of("common", "epic"), enchantments).test("epic")).isTrue();
    }

    @Test
    void aGiftHoldsABookUnlessItIsALostBook() {
        Book book = Book.sure("a", 1);

        assertThatIllegalArgumentException().isThrownBy(() -> new Gift(Gift.Kind.LOST_BOOK, "rare", book));
        assertThatIllegalArgumentException().isThrownBy(() -> new Gift(Gift.Kind.BOOK, "rare", null));
        assertThatIllegalArgumentException().isThrownBy(() -> new Gift(Gift.Kind.ENCHANTMENT, "rare", null));
    }
}
