package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.book;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.rules;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.state;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.sword;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Book;

class BlacksmithNoticeTest {

    private static final ExchangeResult SUCCESS =
        new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());
    private static final BlacksmithPlan BOOKS =
        BlacksmithPlan.of(book(new Book("viper", 1, 80, 10)), book(new Book("viper", 1, 60, 20)), rules(10));
    private static final BlacksmithPlan ITEMS =
        BlacksmithPlan.of(sword(state("viper", 1)), sword(state("rekt", 1)), rules(10));

    @Test
    void aCombinationOfBooksNamesTheNewBookAndThePrice() {
        BlacksmithNotice notice = BlacksmithNotice.of(SUCCESS, BOOKS);

        assertThat(notice.done()).isTrue();
        assertThat(notice.reset()).isTrue();
        assertThat(notice.key()).isEqualTo(BlacksmithNotice.BOOK);
        assertThat(notice.tags()).containsEntry("enchantment", "viper").containsEntry("level", "II")
            .containsEntry("success", "60").containsEntry("destroy", "20").containsEntry("amount", "3");
        assertThat(notice.named()).containsEntry("enchantment", "enchant.viper.name")
            .containsEntry("currency", "exchange.currency.money");
    }

    @Test
    void aCombinationOfItemsNamesTheNumberOfChangesAndAFreeOneHasItsOwnMessage() {
        BlacksmithPlan free = new BlacksmithPlan(BlacksmithPlan.Kind.ITEMS, null, Map.of(), ITEMS.changes(),
            List.of(), null, ITEMS.state(), 0, "xp_levels", BlacksmithPlan.Lost.NONE);
        BlacksmithPlan freeBooks = new BlacksmithPlan(BlacksmithPlan.Kind.BOOKS, null, Map.of(), BOOKS.changes(),
            List.of(), BOOKS.book(), null, 0, "xp_levels", BlacksmithPlan.Lost.NONE);

        assertThat(BlacksmithNotice.of(SUCCESS, ITEMS).key()).isEqualTo(BlacksmithNotice.ITEM);
        assertThat(BlacksmithNotice.of(SUCCESS, ITEMS).tags()).containsEntry("changes", "1")
            .containsEntry("amount", "10");
        assertThat(BlacksmithNotice.of(SUCCESS, free).key()).isEqualTo("blacksmith.done.item-free");
        assertThat(BlacksmithNotice.of(SUCCESS, freeBooks).key()).isEqualTo("blacksmith.done.book-free");
    }

    @Test
    void anExchangeThatDidNotGoThroughKeepsItsMessageAndForgetsTheSelectionOnlyForMovedItems() {
        ExchangeResult balance = new ExchangeResult(ExchangeOutcome.REFUSED, Refusal.of(Refusal.Reason.BALANCE), "",
            null, Map.of("currency", "money", "amount", "10"));
        ExchangeResult slots = new ExchangeResult(ExchangeOutcome.REFUSED, Refusal.of(Refusal.Reason.SLOTS), "",
            null, Map.of());
        ExchangeResult reverted = new ExchangeResult(ExchangeOutcome.REVERTED, null, "", null, Map.of());

        BlacksmithNotice refused = BlacksmithNotice.of(balance, ITEMS);

        assertThat(refused.done()).isFalse();
        assertThat(refused.reset()).isFalse();
        assertThat(refused.key()).isEqualTo("exchange.refused.balance");
        assertThat(refused.tags()).containsEntry("amount", "10").containsEntry("reason", "")
            .doesNotContainKey("currency");
        assertThat(refused.named()).containsEntry("currency", "exchange.currency.money");
        assertThat(BlacksmithNotice.of(slots, ITEMS).reset()).isTrue();
        assertThat(BlacksmithNotice.of(reverted, ITEMS).reset()).isFalse();
        assertThat(BlacksmithNotice.of(reverted, ITEMS).named()).isEmpty();
    }

    @Test
    void aRefusedPlanNamesItsReasonAndTheEnchantment() {
        BlacksmithPlan highest =
            BlacksmithPlan.of(book(new Book("viper", 3, 80, 10)), book(new Book("viper", 3, 60, 20)), rules(10));

        BlacksmithNotice notice = BlacksmithNotice.refused(highest);

        assertThat(notice.key()).isEqualTo(BlacksmithPlan.HIGHEST);
        assertThat(notice.tags()).containsEntry("max", "3");
        assertThat(notice.named()).containsEntry("enchantment", "enchant.viper.name");
        assertThat(BlacksmithNotice.refused(BlacksmithPlan.of(sword(state("viper", 1)), sword(state()), rules(10)))
            .named()).isEmpty();
        assertThatNullPointerException().isThrownBy(() -> BlacksmithNotice.refused(ITEMS));
    }

    @Test
    void theNoticesWithoutAnExchangeChangeNothing() {
        assertThat(List.of(BlacksmithNotice.moved(), BlacksmithNotice.changed(), BlacksmithNotice.select(),
            BlacksmithNotice.busy(), BlacksmithNotice.denied(), BlacksmithNotice.error()))
            .extracting(BlacksmithNotice::key)
            .containsExactly(BlacksmithNotice.MOVED, BlacksmithNotice.CHANGED, BlacksmithNotice.SELECT,
                BlacksmithNotice.BUSY, BlacksmithNotice.DENIED, Refusal.Reason.ERROR.key());
        assertThat(BlacksmithNotice.moved().reset()).isTrue();
        assertThat(BlacksmithNotice.changed().reset()).isFalse();
        assertThat(BlacksmithNotice.busy().done()).isFalse();
        assertThat(BlacksmithNotice.denied().reset()).isFalse();
        assertThat(BlacksmithNotice.denied().selection()).isNull();
    }

    @Test
    void aNoticeResetsTheOpenSelectionOnlyWhileItIsTheOneThatWasConfirmed() {
        BlacksmithSelection<String> confirmed = BlacksmithSelection.<String>empty().click(3, "a*1").click(4, "b*1");
        BlacksmithSelection<String> again = BlacksmithSelection.<String>empty().click(3, "a*1").click(4, "b*1");
        BlacksmithSelection<String> other = BlacksmithSelection.<String>empty().click(5, "c*2", true);
        BlacksmithNotice done = BlacksmithNotice.of(SUCCESS, ITEMS).about(confirmed);
        BlacksmithNotice moved = BlacksmithNotice.moved().about(confirmed);
        BlacksmithNotice changed = BlacksmithNotice.changed().about(confirmed);

        assertThat(done.selection()).isEqualTo(confirmed);
        assertThat(done.key()).isEqualTo(BlacksmithNotice.ITEM);
        assertThat(done.next(confirmed)).isEqualTo(BlacksmithSelection.empty());
        assertThat(done.next(again)).isEqualTo(BlacksmithSelection.empty());
        assertThat(moved.next(confirmed)).isEqualTo(BlacksmithSelection.empty());
        assertThat(done.next(other)).isSameAs(other);
        assertThat(moved.next(BlacksmithSelection.<String>empty().click(3, "a*1"))).isEqualTo(
            BlacksmithSelection.<String>empty().click(3, "a*1"));
        assertThat(changed.next(confirmed)).isSameAs(confirmed);
        assertThat(BlacksmithNotice.moved().next(confirmed)).isSameAs(confirmed);
        assertThatNullPointerException().isThrownBy(() -> done.about(null));
    }
}
