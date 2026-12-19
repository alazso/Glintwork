package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.book;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.books;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.rules;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.state;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.sword;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.config.BlacksmithSettings;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemState;

class BlacksmithPlanTest {

    private static final BlacksmithPlan.Rules RULES = rules(10);

    private static BlacksmithPlan plan(BlacksmithPlan.Piece first, BlacksmithPlan.Piece second) {
        return BlacksmithPlan.of(first, second, RULES);
    }

    @Test
    void twoEqualBooksGiveOneBookOfTheNextLevelWithTheWorseRatesOfTheTwo() {
        BlacksmithPlan plan = plan(book(new Book("viper", 2, 80, 10)), book(new Book("viper", 2, 60, 25)));

        assertThat(plan.kind()).isEqualTo(BlacksmithPlan.Kind.BOOKS);
        assertThat(plan.combines()).isTrue();
        assertThat(plan.message()).isNull();
        assertThat(plan.book()).isEqualTo(new Book("viper", 3, 60, 25));
        assertThat(plan.state()).isNull();
        assertThat(plan.changes()).containsExactly(new BlacksmithPlan.Change("viper", 2, 3, 3));
        assertThat(plan.refused()).isEmpty();
        assertThat(plan.total()).isEqualTo(3);
        assertThat(plan.currency()).isEqualTo("money");
    }

    @ParameterizedTest(name = "{0}/{1} and {2}/{3} give {4}/{5}")
    @CsvSource({"100, 50, 80, 10, 80, 10", "80, 10, 100, 50, 80, 10", "100, 50, 100, 10, 100, 50",
        "80, 10, 60, 25, 60, 25"})
    void aBookThatNeverFailsAddsNoDestroyToAMerge(int firstSuccess, int firstDestroy, int secondSuccess,
                                                  int secondDestroy, int success, int destroy) {
        BlacksmithPlan plan = plan(book(new Book("viper", 2, firstSuccess, firstDestroy)),
            book(new Book("viper", 2, secondSuccess, secondDestroy)));

        assertThat(plan.kind()).isEqualTo(BlacksmithPlan.Kind.BOOKS);
        assertThat(plan.book()).isEqualTo(new Book("viper", 3, success, destroy));
    }

    @Test
    void booksOfAnotherEnchantmentOrLevelAreRefused() {
        assertThat(plan(book(new Book("viper", 2, 80, 10)), book(new Book("viper", 1, 80, 10))).message())
            .isEqualTo(BlacksmithPlan.DIFFERENT_BOOKS);
        BlacksmithPlan other = plan(book(new Book("viper", 1, 80, 10)), book(new Book("rekt", 1, 80, 10)));

        assertThat(other.kind()).isEqualTo(BlacksmithPlan.Kind.REFUSED);
        assertThat(other.combines()).isFalse();
        assertThat(other.message()).isEqualTo(BlacksmithPlan.DIFFERENT_BOOKS);
        assertThat(other.book()).isNull();
        assertThat(other.changes()).isEmpty();
        assertThat(other.total()).isZero();
    }

    @Test
    void booksAtTheHighestLevelOrOfAnUnknownOrSwitchedOffEnchantmentAreRefused() {
        BlacksmithPlan highest = plan(book(new Book("viper", 3, 80, 10)), book(new Book("viper", 3, 80, 10)));

        assertThat(highest.message()).isEqualTo(BlacksmithPlan.HIGHEST);
        assertThat(highest.details()).containsEntry("enchantment", "viper").containsEntry("max", "3");
        assertThat(plan(book(new Book("gone", 1, 80, 10)), book(new Book("gone", 1, 80, 10))).message())
            .isEqualTo(BlacksmithPlan.UNKNOWN);
        assertThat(plan(book(new Book("off", 1, 80, 10)), book(new Book("off", 1, 80, 10))).message())
            .isEqualTo(BlacksmithPlan.UNKNOWN);
    }

    @Test
    void aBookAndAnItemOrItemsOfTwoKindsAreNoPair() {
        BlacksmithPlan.Piece bow = new BlacksmithPlan.Piece(null, false, true, state("venom", 1), "bow", 0, 1,
            false);

        assertThat(plan(book(new Book("viper", 1, 80, 10)), sword(state("viper", 1))).message())
            .isEqualTo(BlacksmithPlan.NOT_A_PAIR);
        assertThat(plan(sword(state("viper", 1)), book(new Book("viper", 1, 80, 10))).message())
            .isEqualTo(BlacksmithPlan.NOT_A_PAIR);
        assertThat(plan(sword(state("viper", 1)), bow).message()).isEqualTo(BlacksmithPlan.NOT_A_PAIR);
    }

    @Test
    void stacksTokensAndItemsOfANewerGlintworkAreRefused() {
        BlacksmithPlan.Piece stack = new BlacksmithPlan.Piece(null, false, true, state("viper", 1), "iron_sword", 0,
            2, false);
        BlacksmithPlan.Piece dust = new BlacksmithPlan.Piece(null, true, true, ItemState.EMPTY, "sugar", 0, 1, false);
        BlacksmithPlan.Piece newer = new BlacksmithPlan.Piece(null, false, false, ItemState.EMPTY, "iron_sword", 0,
            1, false);

        assertThat(plan(stack, sword(state("viper", 1))).message()).isEqualTo(BlacksmithPlan.STACKED);
        assertThat(plan(sword(state("viper", 1)), stack).message()).isEqualTo(BlacksmithPlan.STACKED);
        assertThat(plan(dust, dust).message()).isEqualTo(BlacksmithPlan.TOKEN);
        assertThat(plan(sword(state("viper", 1)), dust).message()).isEqualTo(BlacksmithPlan.TOKEN);
        assertThat(plan(newer, sword(state("viper", 1))).message()).isEqualTo(BlacksmithPlan.UNREADABLE);
        assertThat(plan(sword(state("viper", 1)), newer).message()).isEqualTo(BlacksmithPlan.UNREADABLE);
    }

    @Test
    void twoItemsMergeEachEnchantmentToTheHigherLevelOrTheNextOneAndAddTheOthers() {
        BlacksmithPlan plan = plan(sword(state("viper", 1, "rekt", 2, "blindness", 1)),
            sword(state("viper", 3, "rekt", 2, "blindness", 1)));

        assertThat(plan.kind()).isEqualTo(BlacksmithPlan.Kind.ITEMS);
        assertThat(plan.state()).isEqualTo(state("viper", 3, "rekt", 3, "blindness", 2));
        assertThat(plan.changes()).containsExactly(new BlacksmithPlan.Change("viper", 1, 3, 6),
            new BlacksmithPlan.Change("rekt", 2, 3, 3), new BlacksmithPlan.Change("blindness", 1, 2, 3));
        assertThat(plan.total()).isEqualTo(12);
        assertThat(plan.refused()).isEmpty();
        assertThat(plan.book()).isNull();
    }

    @Test
    void anEnchantmentOnlyTheSecondItemHoldsIsAddedAtItsLevel() {
        BlacksmithPlan plan = plan(sword(state("viper", 2)), sword(state("rekt", 2)));

        assertThat(plan.state()).isEqualTo(state("viper", 2, "rekt", 2));
        assertThat(plan.changes()).singleElement().satisfies(change -> {
            assertThat(change.added()).isTrue();
            assertThat(change.cost()).isEqualTo(13);
        });
        assertThat(plan.total()).isEqualTo(13);
    }

    @Test
    void aGainedEnchantmentCostsThePriceOfAnEnchantmentAndOfEachLevelAboveTheFirst() {
        assertThat(plan(sword(state("viper", 1)), sword(state("rekt", 1))).changes())
            .containsExactly(new BlacksmithPlan.Change("rekt", 0, 1, 10));
        assertThat(plan(sword(state("viper", 1)), sword(state("rekt", 3))).changes())
            .containsExactly(new BlacksmithPlan.Change("rekt", 0, 3, 16));
    }

    @Test
    void aLevelAboveTheHighestIsCappedAtTheHighest() {
        BlacksmithPlan raised = plan(sword(state("viper", 1)), sword(state("viper", 5)));
        BlacksmithPlan gained = plan(sword(state("rekt", 1)), sword(state("viper", 7)));

        assertThat(raised.combines()).isTrue();
        assertThat(raised.changes()).containsExactly(new BlacksmithPlan.Change("viper", 1, 3, 6));
        assertThat(raised.refused()).isEmpty();
        assertThat(gained.changes()).containsExactly(new BlacksmithPlan.Change("viper", 0, 3, 16));
        assertThat(plan(sword(state("viper", 3)), sword(state("viper", 5))).message())
            .isEqualTo(BlacksmithPlan.NOTHING);
        assertThat(plan(sword(state("viper", 3)), sword(state("viper", 3))).refused())
            .extracting(BlacksmithPlan.Refused::level, BlacksmithPlan.Refused::message)
            .containsExactly(tuple(4, "policy.level"));
    }

    @Test
    void withoutUpgradesAHeldEnchantmentDoesNotRiseAndIsListed() {
        BlacksmithPlan.Rules noUpgrade = new BlacksmithPlan.Rules(RULES.eligibility(), RULES.enchantments(),
            RULES.prices(), RULES.applicant(), false);

        BlacksmithPlan plan = BlacksmithPlan.of(sword(state("viper", 2, "rekt", 1)),
            sword(state("viper", 2, "rekt", 3, "blindness", 1)), noUpgrade);

        assertThat(plan.combines()).isTrue();
        assertThat(plan.state()).isEqualTo(state("viper", 2, "rekt", 1, "blindness", 1));
        assertThat(plan.changes()).containsExactly(new BlacksmithPlan.Change("blindness", 0, 1, 10));
        assertThat(plan.refused()).extracting(BlacksmithPlan.Refused::enchantment, BlacksmithPlan.Refused::level,
            BlacksmithPlan.Refused::message).containsExactly(tuple("viper", 3, BlacksmithPlan.NOT_UPGRADE),
                tuple("rekt", 3, BlacksmithPlan.NOT_UPGRADE));
        assertThat(plan.refused().getFirst().details()).containsEntry("enchantment", "viper")
            .containsEntry("held", "2");
        assertThat(BlacksmithPlan.of(sword(state("viper", 2)), sword(state("viper", 2)), noUpgrade).message())
            .isEqualTo(BlacksmithPlan.NOTHING);
    }

    @Test
    void aStackOfEqualBooksIsAPairThatCombinesLikeTwoBooks() {
        Book viper = new Book("viper", 1, 80, 10);

        BlacksmithPlan pair = BlacksmithPlan.pair(books(viper, 2), RULES);

        assertThat(BlacksmithPlan.pairs(books(viper, 2))).isTrue();
        assertThat(BlacksmithPlan.pairs(books(viper, 5))).isTrue();
        assertThat(pair).isEqualTo(plan(book(viper), book(viper)));
        assertThat(pair.book()).isEqualTo(new Book("viper", 2, 80, 10));
        assertThat(pair.lost()).isEqualTo(BlacksmithPlan.Lost.NONE);
        assertThat(BlacksmithPlan.pair(books(new Book("viper", 3, 80, 10), 2), RULES).message())
            .isEqualTo(BlacksmithPlan.HIGHEST);
    }

    @Test
    void anyOtherStackIsNoPairAndRefused() {
        BlacksmithPlan.Piece swords = new BlacksmithPlan.Piece(null, false, true, state("viper", 1), "iron_sword", 0,
            2, false);
        BlacksmithPlan.Piece dusts = new BlacksmithPlan.Piece(null, true, true, ItemState.EMPTY, "sugar", 0, 4, false);
        BlacksmithPlan.Piece single = book(new Book("viper", 1, 80, 10));

        assertThat(List.of(swords, dusts, single)).allSatisfy(piece -> {
            assertThat(BlacksmithPlan.pairs(piece)).isFalse();
            assertThat(BlacksmithPlan.pair(piece, RULES).message()).isEqualTo(BlacksmithPlan.STACKED);
        });
        assertThat(plan(books(new Book("viper", 1, 80, 10), 2), book(new Book("viper", 1, 80, 10))).message())
            .isEqualTo(BlacksmithPlan.STACKED);
    }

    @Test
    void theSecondItemNamesWhatItTakesWithItBesidesTheEnchantmentsThatMove() {
        BlacksmithPlan.Piece decorated = new BlacksmithPlan.Piece(null, false, true,
            new ItemState(Map.of("rekt", 1), 2, true, true), "iron_sword", 3, 1, true);

        BlacksmithPlan plan = plan(sword(state("viper", 1)), decorated);

        assertThat(plan.lost()).isEqualTo(new BlacksmithPlan.Lost(3, true, true, 2, true));
        assertThat(plan.lost().any()).isTrue();
        assertThat(plan(sword(state("viper", 1)), sword(state("rekt", 1))).lost())
            .isEqualTo(BlacksmithPlan.Lost.NONE);
        assertThat(BlacksmithPlan.Lost.NONE.any()).isFalse();
        assertThat(plan(sword(state("viper", 1)), new BlacksmithPlan.Piece(null, false, true, ItemState.EMPTY,
            "iron_sword", 2, 1, false)).lost()).isEqualTo(BlacksmithPlan.Lost.NONE);
    }

    @Test
    void aHigherLevelOnTheFirstItemStaysAndChangesNothing() {
        BlacksmithPlan plan = plan(sword(state("viper", 3, "rekt", 1)), sword(state("viper", 1, "rekt", 1)));

        assertThat(plan.changes()).containsExactly(new BlacksmithPlan.Change("rekt", 1, 2, 3));
        assertThat(plan.state()).isEqualTo(state("viper", 3, "rekt", 2));
    }

    @Test
    void aConflictingPairIsRefusedWithTheReason() {
        BlacksmithPlan plan = plan(sword(state("viper", 1)), sword(state("wither", 2)));

        assertThat(plan.combines()).isFalse();
        assertThat(plan.message()).isEqualTo(BlacksmithPlan.NOTHING);
        assertThat(plan.state()).isNull();
        assertThat(plan.refused()).singleElement().satisfies(refused -> {
            assertThat(refused.enchantment()).isEqualTo("wither");
            assertThat(refused.level()).isEqualTo(2);
            assertThat(refused.message()).isEqualTo("policy.conflict");
            assertThat(refused.details()).containsEntry("other", "viper");
        });
    }

    @Test
    void aConflictIsLeftOutWhileTheRestOfThePairCombines() {
        BlacksmithPlan plan = plan(sword(state("wither", 1)), sword(state("viper", 1, "rekt", 1)));

        assertThat(plan.combines()).isTrue();
        assertThat(plan.state()).isEqualTo(state("wither", 1, "rekt", 1));
        assertThat(plan.refused()).extracting(BlacksmithPlan.Refused::enchantment).containsExactly("viper");
        assertThat(plan.total()).isEqualTo(10);
    }

    @Test
    void twoEqualLevelsAtTheHighestAndEnchantmentsThePolicyRefusesAreListed() {
        BlacksmithPlan plan = plan(sword(state("blindness", 2)), sword(state("blindness", 2, "venom", 1, "off", 1,
            "rekt", 1)));

        assertThat(plan.state()).isEqualTo(state("blindness", 2, "rekt", 1));
        assertThat(plan.refused()).extracting(BlacksmithPlan.Refused::enchantment, BlacksmithPlan.Refused::message)
            .containsExactly(tuple("blindness", "policy.level"),
                tuple("venom", "policy.item"),
                tuple("off", "policy.disabled"));
    }

    @Test
    void theLimitOfThePolicyHoldsAcrossTheAddedEnchantments() {
        BlacksmithPlan plan = BlacksmithPlan.of(sword(state("viper", 1)), sword(state("rekt", 1, "blindness", 1,
            "viper", 1)), rules(2));

        assertThat(plan.state()).isEqualTo(state("viper", 2, "rekt", 1));
        assertThat(plan.refused()).singleElement().satisfies(refused -> {
            assertThat(refused.enchantment()).isEqualTo("blindness");
            assertThat(refused.message()).isEqualTo("policy.limit");
        });
    }

    @Test
    void theLimitIsThatOfTheApplicantAndTheItemValueOfTheFirstItem() {
        Eligibility capped = BlacksmithFixtures.eligibility(() -> new EnchantSettings(1, 2, false, false, false));
        BlacksmithPlan.Piece second = sword(state("rekt", 1, "blindness", 1));
        BlacksmithPlan.Rules plain = new BlacksmithPlan.Rules(capped, BlacksmithFixtures.ENCHANTMENTS,
            BlacksmithFixtures.PRICES, BlacksmithFixtures.STEVE, true);
        BlacksmithPlan.Rules raised = new BlacksmithPlan.Rules(capped, BlacksmithFixtures.ENCHANTMENTS,
            BlacksmithFixtures.PRICES, Applicant.of("Alex", permission -> false,
                () -> List.of("glintwork.base-limit.2", "glintwork.limit.3")), true);
        ItemState crystal = new ItemState(Map.of("viper", 1), 1, false, false);

        assertThat(BlacksmithPlan.of(sword(state("viper", 1)), second, plain).message())
            .isEqualTo(BlacksmithPlan.NOTHING);
        BlacksmithPlan valued = BlacksmithPlan.of(sword(crystal), second, plain);
        assertThat(valued.changes()).extracting(BlacksmithPlan.Change::enchantment).containsExactly("rekt");
        assertThat(valued.refused()).extracting(BlacksmithPlan.Refused::enchantment, BlacksmithPlan.Refused::message)
            .containsExactly(tuple("blindness", "policy.limit"));
        assertThat(BlacksmithPlan.of(sword(state("viper", 1)), second, raised).changes())
            .extracting(BlacksmithPlan.Change::enchantment).containsExactly("rekt");
        assertThat(BlacksmithPlan.of(sword(crystal), second, raised).changes())
            .extracting(BlacksmithPlan.Change::enchantment).containsExactly("rekt", "blindness");
    }

    @Test
    void thePermissionOfThePolicyIsAskedOfTheApplicant() {
        Eligibility strict = BlacksmithFixtures.eligibility(() -> new EnchantSettings(10, 10, false, true, false));
        BlacksmithPlan.Rules denied = new BlacksmithPlan.Rules(strict, BlacksmithFixtures.ENCHANTMENTS,
            BlacksmithFixtures.PRICES, BlacksmithFixtures.STEVE, true);
        BlacksmithPlan.Rules allowed = new BlacksmithPlan.Rules(strict, BlacksmithFixtures.ENCHANTMENTS,
            BlacksmithFixtures.PRICES, Applicant.of("Alex", "glintwork.enchant.rekt"::equals), true);

        assertThat(BlacksmithPlan.of(sword(state("viper", 1)), sword(state("rekt", 1)), denied).refused())
            .extracting(BlacksmithPlan.Refused::message).containsExactly("policy.permission");
        assertThat(BlacksmithPlan.of(sword(state("viper", 1)), sword(state("rekt", 1)), allowed).combines())
            .isTrue();
    }

    @Test
    void aSecondItemWithNothingForTheFirstIsRefused() {
        assertThat(plan(sword(state("viper", 2)), sword(ItemState.EMPTY)).message())
            .isEqualTo(BlacksmithPlan.NOTHING);
        assertThat(plan(sword(state("viper", 3)), sword(state("viper", 2))).refused()).isEmpty();
    }

    @Test
    void theFirstItemKeepsItsSlotsAndProtections() {
        ItemState protectedSword = new ItemState(Map.of("viper", 1), 2, true, true);

        BlacksmithPlan plan = plan(sword(protectedSword), sword(new ItemState(Map.of("rekt", 1), -1, false, false)));

        assertThat(plan.state()).isEqualTo(protectedSword.with("rekt", 1));
    }

    @Test
    void aFreeCombinationCostsNothing() {
        BlacksmithPlan.Rules free = new BlacksmithPlan.Rules(RULES.eligibility(), RULES.enchantments(),
            new BlacksmithSettings("xp_levels", 0, 0), RULES.applicant(), true);

        BlacksmithPlan plan = BlacksmithPlan.of(sword(state("viper", 1)), sword(state("viper", 1, "rekt", 1)), free);

        assertThat(plan.total()).isZero();
        assertThat(plan.currency()).isEqualTo("xp_levels");
        assertThat(plan.changes()).hasSize(2);
    }
}
