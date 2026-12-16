package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.config.TinkererFile.Rates;
import so.alaz.glintwork.config.TinkererFile.Reward;
import so.alaz.glintwork.enchanter.TinkererPayout.Item;
import so.alaz.glintwork.enchanter.TinkererPayout.Kind;
import so.alaz.glintwork.enchanter.TinkererPayout.Totals;

class TinkererSelectionTest {

    private static final TinkererFile RATES = TinkererPayoutTest.RATES;
    private static final Map<String, Item> ITEMS = Map.of(
        "book", new Item(Kind.BOOK, Map.of("viper", 1), 1),
        "pick", new Item(Kind.ITEM, Map.of("minecraft:mending", 1), 1),
        "dust", new Item(Kind.TOKEN, Map.of(), 1),
        "dirt", new Item(Kind.ITEM, Map.of(), 1),
        "heap", new Item(Kind.BOOK, Map.of("viper", 100), 1));
    private static final Function<String, Item> READ = ITEMS::get;

    private final TinkererSelection<String> empty = TinkererSelection.empty(RATES);

    @Test
    void aClickPicksASellableStackAndASecondClickLetsItGo() {
        TinkererSelection.Toggle<String> picked = empty.toggle(3, "book", RATES, READ);

        assertThat(picked.refusal()).isNull();
        assertThat(picked.selection().picks()).containsExactly(
            Map.entry(3, new TinkererSelection.Pick<>("book", Reward.MYSTERY_DUST, 12)));
        TinkererSelection.Toggle<String> letGo = picked.selection().toggle(3, "something else", RATES, READ);
        assertThat(letGo.refusal()).isNull();
        assertThat(letGo.selection().picks()).isEmpty();
        assertThat(empty.toggle(4, null, RATES, READ).selection()).isEqualTo(empty);
    }

    @Test
    void theTotalIsTheSumOfEveryPickInEachReward() {
        TinkererSelection<String> selection = empty.toggle(0, "book", RATES, READ).selection()
            .toggle(1, "pick", RATES, READ).selection().toggle(2, "book", RATES, READ).selection();

        assertThat(selection.totals()).isEqualTo(new Totals(0, 12 + 12, 55));
        assertThat(selection.picks().keySet()).containsExactly(0, 1, 2);
        assertThat(empty.totals()).isEqualTo(Totals.NONE);
    }

    @Test
    void aStackThatCannotBeSoldIsNotPickedAndTheToggleSaysWhy() {
        assertThat(empty.toggle(0, "dust", RATES, READ))
            .isEqualTo(new TinkererSelection.Toggle<>(empty, TinkererPayout.TOKEN));
        assertThat(empty.toggle(0, "dirt", RATES, READ).refusal()).isEqualTo(TinkererPayout.NOT_ENCHANTED);
    }

    @Test
    void aPickThatTakesTheTotalAboveOneSaleIsRefused() {
        TinkererSelection<String> selection = empty;
        for (int slot = 0; slot < 2; slot++) {
            selection = selection.toggle(slot, "heap", RATES, READ).selection();
        }
        int picked = selection.picks().size();

        TinkererSelection.Toggle<String> toggle = selection.toggle(9, "heap", RATES, READ);

        assertThat(picked).isEqualTo(2);
        assertThat(toggle.refusal()).isEqualTo(TinkererPayout.TOO_MUCH);
        assertThat(toggle.selection()).isEqualTo(selection);
    }

    @Test
    void onlyThePicksWhoseSlotStillHoldsTheirCopyAreKeptInOrder() {
        TinkererSelection<String> selection = empty.toggle(0, "book", RATES, READ).selection()
            .toggle(1, "pick", RATES, READ).selection().toggle(2, "book", RATES, READ).selection();
        Map<Integer, String> inventory = new HashMap<>(Map.of(0, "book", 1, "pick", 2, "book"));

        assertThat(selection.held(inventory::get, Objects::equals)).isSameAs(selection);

        inventory.remove(0);
        inventory.put(2, "dust");
        TinkererSelection<String> held = selection.held(inventory::get, Objects::equals);

        assertThat(held.rates()).isEqualTo(RATES);
        assertThat(held.picks()).containsExactly(
            Map.entry(1, new TinkererSelection.Pick<>("pick", Reward.CURRENCY, 55)));
        assertThat(held.toggle(0, "pick", RATES, READ).selection().picks().keySet()).containsExactly(1, 0);
        assertThat(empty.held(inventory::get, Objects::equals)).isSameAs(empty);
    }

    @Test
    void theSoldPicksDoNotComeBackWhenAnEqualStackFillsTheirSlotAgain() {
        TinkererSelection<String> selection = empty.toggle(0, "book", RATES, READ).selection()
            .toggle(9, "pick", RATES, READ).selection();
        Map<Integer, String> inventory = new HashMap<>(Map.of(0, "book", 5, "book"));
        TinkererNotice sold = new TinkererNotice(true, TinkererNotice.SOLD, Map.of("count", "2"), Map.of(),
            List.of());
        TinkererFile booksOnly = new TinkererFile("money", 25, new Rates(Reward.XP_BOTTLE, 1, 1, Map.of()),
            new Rates(Reward.CURRENCY, 0, 0, Map.of()));

        TinkererSelection<String> after = selection.told(sold, inventory::get, Objects::equals, booksOnly);
        inventory.put(9, "pick");

        assertThat(after).isEqualTo(TinkererSelection.<String>empty(booksOnly));
        assertThat(after.held(inventory::get, Objects::equals).picks()).isEmpty();
        assertThat(after.toggle(0, "book", booksOnly, READ).selection().picks()).containsOnlyKeys(0);
    }

    @Test
    void aSaleWhoseStacksStayTakenLeavesNoPick() {
        TinkererSelection<String> selection = empty.toggle(0, "book", RATES, READ).selection()
            .toggle(9, "pick", RATES, READ).selection();
        Map<Integer, String> inventory = new HashMap<>(Map.of(0, "book", 9, "pick"));

        for (String key : List.of(TinkererNotice.PAYOUT_UNKNOWN, TinkererNotice.NEEDS_REVIEW)) {
            assertThat(selection.told(TinkererNotice.of(key), inventory::get, Objects::equals, RATES))
                .isEqualTo(empty);
        }
    }

    @Test
    void anyOtherNoticeKeepsThePicksWhoseSlotStillHoldsTheirCopy() {
        TinkererSelection<String> selection = empty.toggle(0, "book", RATES, READ).selection()
            .toggle(9, "pick", RATES, READ).selection();
        Map<Integer, String> inventory = new HashMap<>(Map.of(0, "book", 9, "pick"));
        TinkererNotice redeemed = new TinkererNotice(true, TinkererNotice.REDEEMED, Map.of("points", "5"),
            Map.of(), List.of());

        assertThat(selection.told(TinkererNotice.of(TinkererNotice.BUSY), inventory::get, Objects::equals, RATES))
            .isSameAs(selection);
        assertThat(selection.told(redeemed, inventory::get, Objects::equals, RATES)).isSameAs(selection);

        inventory.remove(9);
        TinkererSelection<String> after = selection.told(TinkererNotice.of(TinkererNotice.PAYOUT_FAILED),
            inventory::get, Objects::equals, RATES);
        inventory.put(9, "pick");

        assertThat(after.rates()).isEqualTo(RATES);
        assertThat(after.picks()).containsOnlyKeys(0);
        assertThat(after.held(inventory::get, Objects::equals).picks()).containsOnlyKeys(0);
    }

    @Test
    void newRatesPriceEveryPickAgainAndDropWhatNoLongerSells() {
        TinkererSelection<String> selection = empty.toggle(0, "book", RATES, READ).selection()
            .toggle(1, "pick", RATES, READ).selection();
        TinkererFile booksOnly = new TinkererFile("money", 25, new Rates(Reward.XP_BOTTLE, 1, 1, Map.of()),
            new Rates(Reward.CURRENCY, 0, 0, Map.of()));

        TinkererSelection<String> priced = selection.priced(booksOnly, READ);

        assertThat(selection.priced(RATES, READ)).isSameAs(selection);
        assertThat(priced.rates()).isEqualTo(booksOnly);
        assertThat(priced.picks()).containsExactly(
            Map.entry(0, new TinkererSelection.Pick<>("book", Reward.XP_BOTTLE, 2)));
        assertThat(selection.toggle(5, "book", booksOnly, READ).selection().totals())
            .isEqualTo(new Totals(4, 0, 0));
    }
}
