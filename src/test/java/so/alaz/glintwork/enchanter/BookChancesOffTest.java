package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.book;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.rules;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import so.alaz.glintwork.command.BookRates;
import so.alaz.glintwork.config.ScrollSettings;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.config.ShopSettings;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.config.TinkererFile.Reward;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.enchanter.TinkererPayout.Item;
import so.alaz.glintwork.enchanter.TinkererPayout.Kind;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.Scroll;

/** Every source of a book or a dust, and every notice that names a percent, while {@code books.chances} is off. */
class BookChancesOffTest {

    private static final Categories CATEGORIES = ShopFixtures.shipped();
    private static final Category LEGENDARY = CATEGORIES.find("legendary").orElseThrow();
    private static final EnchantmentDefinition VIPER =
        ShopFixtures.enchantment("viper", true, 3, "common", "rare", "legendary");
    private static final EnchantmentRegistry ENCHANTMENTS = ShopFixtures.registry(VIPER,
        ShopFixtures.enchantment("homeless", true, 1, "gone"));
    private static final ExchangeResult DONE = new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());
    private static final RandomGenerator NEVER = new RandomGenerator() {
        @Override
        public long nextLong() {
            throw new AssertionError("nothing is drawn");
        }

        @Override
        public int nextInt(int bound) {
            throw new AssertionError("nothing is drawn");
        }
    };
    private static final Book HELD = new Book("viper", 3, 37, 12);

    private static void assertNoPercent(Map<String, String> tags) {
        assertThat(tags).doesNotContainKeys("success", "destroy", "old_success", "old_destroy", "percent", "from",
            "to");
    }

    @Test
    void aBookOfTheShopOrOfALostBookIsSureAndOnlyItsEnchantmentAndLevelAreDrawn() {
        Book off = ShopDraw.draw(LEGENDARY, List.of(VIPER), ShopFixtures.scripted(0, 0), false);
        Book on = ShopDraw.draw(LEGENDARY, List.of(VIPER), ShopFixtures.scripted(0, 0, 1, 2), true);

        assertThat(off.enchantment()).isEqualTo("viper");
        assertThat(off).isEqualTo(Book.sure("viper", on.level()));
        assertThat(on).isEqualTo(ShopDraw.draw(LEGENDARY, List.of(VIPER), ShopFixtures.scripted(0, 0, 1, 2)));
    }

    @Test
    void aBookOfTheCommandIsSureUnlessItsPercentsAreGiven() {
        assertThat(BookRates.draw(VIPER, 2, CATEGORIES, null, null, NEVER, false)).isEqualTo(Book.sure("viper", 2));
        assertThat(BookRates.draw(VIPER, 2, CATEGORIES, 40, null, NEVER, false))
            .isEqualTo(new Book("viper", 2, 40, 0));
        assertThat(BookRates.draw(VIPER, 2, CATEGORIES, null, 30, NEVER, false))
            .isEqualTo(new Book("viper", 2, 100, 30));
        assertThat(BookRates.draw(VIPER, 2, CATEGORIES, null, null, ShopFixtures.scripted(3, 4), true))
            .isEqualTo(BookRates.draw(VIPER, 2, CATEGORIES, null, null, ShopFixtures.scripted(3, 4)));
    }

    @Test
    void aBlackScrollDrawsItsEnchantmentOnlyAndItsNoticeNamesNoPercent() {
        ScrollSettings settings = new ScrollSettings(new IntRange(30, 70), new IntRange(5, 20));
        ScrollApply.Target sword = new ScrollApply.Target(false, false, 1, true, true,
            ItemState.EMPTY.with("viper", 3).with("glow", 1), false, false, false);

        ScrollApply.Plan off = ScrollApply.plan(Scroll.BLACK, sword, false, settings, id -> true,
            ShopFixtures.scripted(1), false);
        ScrollApply.Plan on = ScrollApply.plan(Scroll.BLACK, sword, false, settings, id -> true,
            ShopFixtures.scripted(1, 10, 3), true);

        assertThat(off.outcome()).isEqualTo(ScrollApply.Outcome.APPLIED);
        assertThat(off.book()).isEqualTo(Book.sure("viper", 3));
        assertThat(off.next()).isEqualTo(ItemState.EMPTY.with("glow", 1));
        assertThat(on.book()).isEqualTo(new Book("viper", 3, 40, 8));
        ScrollNotice told = ScrollNotice.applied(DONE, off, false);
        assertThat(told.done()).isTrue();
        assertThat(told.key()).isEqualTo(ScrollNotice.BLACK_NO_CHANCES);
        assertThat(told.tags()).containsEntry("enchantment", "viper").containsEntry("level", "III");
        assertNoPercent(told.tags());
        assertThat(ScrollNotice.applied(DONE, on, true)).isEqualTo(ScrollNotice.applied(DONE, on));
        assertThat(ScrollApply.plan(Scroll.WHITE, sword, false, settings, id -> true, NEVER, false).outcome())
            .isEqualTo(ScrollApply.Outcome.APPLIED);
    }

    @Test
    void aScramblerIsRefusedOnABookAndNothingIsDrawn() {
        ScramblerApply.Plan plan = ScramblerApply.plan(new ScramblerApply.Target(HELD, false, 1, true, false), false,
            CATEGORIES, ENCHANTMENTS, NEVER, false);

        assertThat(plan.outcome()).isEqualTo(ScramblerApply.Outcome.REFUSED);
        assertThat(plan.message()).isEqualTo(ScramblerApply.NO_CHANCES);
        assertThat(plan.next()).isNull();
        assertThat(plan.cancels(false)).isTrue();
        assertThat(ScramblerNotice.refused(plan).done()).isFalse();
        assertThat(ScramblerApply.plan(new ScramblerApply.Target(HELD, false, 3, true, false), false, CATEGORIES,
            ENCHANTMENTS, NEVER, false).message()).isEqualTo(ScramblerApply.NO_CHANCES);
    }

    @Test
    void aScramblerOnAnythingButABookOfThePlayerDoesWhatItDidBefore() {
        for (ScramblerApply.Target target : List.of(new ScramblerApply.Target(null, true, 1, true, false),
            new ScramblerApply.Target(null, false, 1, true, false),
            new ScramblerApply.Target(HELD, false, 1, false, false),
            new ScramblerApply.Target(null, false, 1, false, true))) {
            assertThat(ScramblerApply.plan(target, false, CATEGORIES, ENCHANTMENTS, NEVER, false))
                .isEqualTo(ScramblerApply.plan(target, false, CATEGORIES, ENCHANTMENTS, NEVER));
        }
        ScramblerApply.Target own = new ScramblerApply.Target(HELD, false, 1, true, false);
        assertThat(ScramblerApply.plan(own, false, CATEGORIES, ENCHANTMENTS, ShopFixtures.scripted(5, 7), true))
            .isEqualTo(ScramblerApply.plan(own, false, CATEGORIES, ENCHANTMENTS, ShopFixtures.scripted(5, 7)));
    }

    @ParameterizedTest
    @EnumSource(value = Dust.Kind.class, names = {"SUCCESS", "DESTROY"})
    void aSuccessOrDestroyDustIsRefusedOnEveryBook(Dust.Kind kind) {
        Dust dust = new Dust(kind, 10);
        for (Book book : List.of(HELD, new Book("viper", 1, 100, 0), new Book("viper", 1, 0, 100))) {
            for (DustApply.Target target : List.of(new DustApply.Target(book, 1, false, true),
                new DustApply.Target(book, 5, false, true), new DustApply.Target(book, 1, false, false))) {
                DustApply.Plan plan = DustApply.plan(dust, target, false, false);

                assertThat(plan.outcome()).isEqualTo(DustApply.Outcome.REFUSED);
                assertThat(plan.message()).isEqualTo(DustApply.NO_CHANCES);
                assertThat(plan.next()).isNull();
                assertThat(plan.cancels(false)).isTrue();
                assertThat(plan.cancels(true)).isFalse();
                assertThat(DustNotice.refused(plan).done()).isFalse();
            }
        }
    }

    @Test
    void aMysteryDustClickedOnABookIsRefusedWithTheTextOfAMysteryDustThatIsNotOpened() {
        Dust mystery = new Dust(Dust.Kind.MYSTERY, 30);
        for (DustApply.Target target : List.of(new DustApply.Target(HELD, 1, false, true),
            new DustApply.Target(HELD, 5, false, true), new DustApply.Target(HELD, 1, false, false))) {
            DustApply.Plan plan = DustApply.plan(mystery, target, false, false);

            assertThat(plan.outcome()).isEqualTo(DustApply.Outcome.REFUSED);
            assertThat(plan.message()).isEqualTo(MysteryDustOpen.NO_CHANCES).isNotEqualTo("dust.refused.mystery");
            assertThat(plan.next()).isNull();
            assertThat(plan.cancels(false)).isTrue();
            assertThat(plan.cancels(true)).isFalse();
        }
    }

    @Test
    void theFileCheckNamesBooksPaidInMysteryDustOnlyWhileChancesAreOff() {
        TinkererFile dust = TinkererPayoutTest.RATES;
        TinkererFile bottles = new TinkererFile("money", 25,
            new TinkererFile.Rates(Reward.XP_BOTTLE, 2, 3, Map.of()), dust.items());

        assertThat(dust.warnings(List.of("first"), true)).containsExactly("first");
        assertThat(dust.warnings(List.of("first"), false)).hasSize(2).startsWith("first")
            .last().isEqualTo(dust.withDust(false).dustWarning().orElseThrow());
        assertThat(dust.withDust(false).warnings(List.of(), true)).isEmpty();
        assertThat(bottles.warnings(List.of(), false)).isEmpty();
    }

    @Test
    void aDustOnAnythingElseDoesWhatItDidBefore() {
        Dust success = new Dust(Dust.Kind.SUCCESS, 10);
        Dust mystery = new Dust(Dust.Kind.MYSTERY, 30);
        DustApply.Target book = new DustApply.Target(HELD, 1, false, true);
        DustApply.Target dirt = new DustApply.Target(null, 1, false, true);
        DustApply.Target dust = new DustApply.Target(null, 1, true, true);

        assertThat(DustApply.plan(success, dirt, false, false)).isEqualTo(DustApply.plan(success, dirt, false));
        assertThat(DustApply.plan(success, dust, false, false)).isEqualTo(DustApply.plan(success, dust, false));
        assertThat(DustApply.plan(mystery, dirt, false, false)).isEqualTo(DustApply.plan(mystery, dirt, false));
        assertThat(DustApply.plan(mystery, dust, false, false)).isEqualTo(DustApply.plan(mystery, dust, false));
        assertThat(DustApply.plan(mystery, book, false, true)).isEqualTo(DustApply.plan(mystery, book, false));
        assertThat(DustApply.plan(Dust.FAILED, book, false, false))
            .isEqualTo(DustApply.plan(Dust.FAILED, book, false));
        assertThat(DustApply.plan(success, book, false, true)).isEqualTo(DustApply.plan(success, book, false));
    }

    @Test
    void theShopSellsNoDustAndNoScramblerAndEverythingElseAsBefore() {
        ShopOffers on = ShopOffers.of(CATEGORIES, ENCHANTMENTS, ShopSettings.DEFAULTS);
        ShopOffers off = ShopOffers.of(CATEGORIES, ENCHANTMENTS, ShopSettings.DEFAULTS, false);

        assertThat(on.group("dust")).extracting(entry -> entry.offer().item())
            .containsExactly(ShopItem.SUCCESS_DUST, ShopItem.DESTROY_DUST, ShopItem.MYSTERY_DUST);
        assertThat(off.group("dust")).isEmpty();
        assertThat(off.group("scrambler")).isEmpty();
        assertThat(on.group("scrambler")).hasSize(1);
        assertThat(on.group("dust")).allSatisfy(entry -> assertThat(off.current(entry.offer())).isEmpty());
        for (String group : List.of("lost-books", "scrolls", "crystals")) {
            assertThat(off.group(group)).as(group).isEqualTo(on.group(group)).isNotEmpty();
        }
        assertThat(ShopOffers.of(CATEGORIES, ENCHANTMENTS, ShopSettings.DEFAULTS, true).group("dust"))
            .isEqualTo(on.group("dust"));
        assertThat(List.of(ShopItem.values()).stream().filter(ShopItem::needsChances)).containsExactly(
            ShopItem.SUCCESS_DUST, ShopItem.DESTROY_DUST, ShopItem.MYSTERY_DUST, ShopItem.SCRAMBLER);
    }

    @Test
    void theNoticesOfABoughtBookAndAnOpenedLostBookNameNoPercent() {
        ShopNotice bought = ShopNotices.of(DONE, LEGENDARY, HELD, false);
        LostBookNotice opened = LostBookNotice.of(DONE, LEGENDARY, HELD, false);

        assertThat(bought.bought()).isTrue();
        assertThat(bought.key()).isEqualTo(ShopNotices.BOUGHT_NO_CHANCES);
        assertThat(bought.tags()).containsEntry("enchantment", "viper").containsEntry("level", "III")
            .containsKey("amount");
        assertNoPercent(bought.tags());
        assertThat(bought.named()).isEqualTo(ShopNotices.of(DONE, LEGENDARY, HELD).named());
        assertThat(opened.opened()).isTrue();
        assertThat(opened.key()).isEqualTo(LostBookNotice.OPENED_NO_CHANCES);
        assertThat(opened.tags()).containsEntry("enchantment", "viper").containsEntry("level", "III");
        assertNoPercent(opened.tags());
        assertThat(ShopNotices.of(DONE, LEGENDARY, HELD, true)).isEqualTo(ShopNotices.of(DONE, LEGENDARY, HELD));
        assertThat(LostBookNotice.of(DONE, LEGENDARY, HELD, true))
            .isEqualTo(LostBookNotice.of(DONE, LEGENDARY, HELD));
    }

    @Test
    void theBlacksmithNamesNoPercentForTwoBooksAndStoresTheMergedPair() {
        BlacksmithPlan books =
            BlacksmithPlan.of(book(new Book("viper", 1, 80, 10)), book(new Book("viper", 1, 60, 20)), rules(10));
        BlacksmithPlan free = new BlacksmithPlan(BlacksmithPlan.Kind.BOOKS, null, Map.of(), books.changes(),
            List.of(), books.book(), null, 0, "xp_levels", BlacksmithPlan.Lost.NONE);

        BlacksmithNotice paid = BlacksmithNotice.of(DONE, books, false);
        BlacksmithNotice unpaid = BlacksmithNotice.of(DONE, free, false);

        assertThat(books.book()).isEqualTo(new Book("viper", 2, 60, 20));
        assertThat(paid.key()).isEqualTo("blacksmith.done.book-no-chances");
        assertThat(unpaid.key()).isEqualTo("blacksmith.done.book-free-no-chances");
        assertThat(paid.done()).isTrue();
        assertThat(paid.tags()).containsEntry("enchantment", "viper").containsEntry("level", "II")
            .containsEntry("amount", "3");
        assertNoPercent(paid.tags());
        assertNoPercent(unpaid.tags());
        assertThat(BlacksmithNotice.of(DONE, books, true)).isEqualTo(BlacksmithNotice.of(DONE, books));
    }

    @Test
    void aBookPaidInMysteryDustCannotBeSoldWhileNoDustIsHandedOut() {
        TinkererFile on = TinkererPayoutTest.RATES;
        TinkererFile off = on.withDust(false);
        Item viper = new Item(Kind.BOOK, Map.of("viper", 3), 1);
        Item pick = new Item(Kind.ITEM, Map.of("minecraft:mending", 1), 1);

        assertThat(on.dust()).isTrue();
        assertThat(on.withDust(true)).isSameAs(on);
        assertThat(off).isNotEqualTo(on);
        assertThat(off.withDust(true)).isEqualTo(on);
        assertThat(TinkererPayout.appraise(viper, off))
            .isEqualTo(new TinkererPayout.Appraisal(TinkererPayout.NO_DUST, null, 0));
        assertThat(TinkererPayout.appraise(viper, on).reward()).isEqualTo(Reward.MYSTERY_DUST);
        assertThat(TinkererPayout.appraise(pick, off)).isEqualTo(TinkererPayout.appraise(pick, on));
        TinkererFile bottles = new TinkererFile("money", 25,
            new TinkererFile.Rates(Reward.XP_BOTTLE, 2, 3, Map.of()), on.items());
        assertThat(TinkererPayout.appraise(viper, bottles.withDust(false)))
            .isEqualTo(TinkererPayout.appraise(viper, bottles));
        assertThat(TinkererPayout.appraise(new Item(Kind.TOKEN, Map.of(), 1), off).refusal())
            .isEqualTo(TinkererPayout.TOKEN);
        assertThat(on.dustWarning()).isEmpty();
        assertThat(bottles.withDust(false).dustWarning()).isEmpty();
        assertThat(off.dustWarning()).hasValueSatisfying(warning -> assertThat(warning)
            .startsWith("books.reward is mystery-dust").contains("books.chances is false", "xp-bottle"));
    }

    @Test
    void aSelectionPricedInDustLosesItsBooksOnceNoDustIsHandedOut() {
        TinkererFile on = TinkererPayoutTest.RATES;
        Function<String, Item> read = Map.of("book", new Item(Kind.BOOK, Map.of("viper", 1), 1),
            "pick", new Item(Kind.ITEM, Map.of("minecraft:mending", 1), 1))::get;
        TinkererSelection<String> picked = TinkererSelection.<String>empty(on).toggle(0, "book", on, read)
            .selection().toggle(1, "pick", on, read).selection();

        TinkererSelection<String> priced = picked.priced(on.withDust(false), read);

        assertThat(picked.totals().dust()).isPositive();
        assertThat(priced.rates()).isNotEqualTo(picked.rates());
        assertThat(priced.picks().keySet()).containsExactly(1);
        assertThat(priced.totals().dust()).isZero();
        assertThat(priced.toggle(0, "book", on.withDust(false), read).refusal()).isEqualTo(TinkererPayout.NO_DUST);
    }
}
