package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.DoubleSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.item.BookApply.Kind;
import so.alaz.glintwork.item.BookApply.Plan;

/** What dropping a book on an item does while {@code books.chances} is off. */
class BookChancesApplyTest {

    private static final BookSettings OFF = new BookSettings(true, true, true, false, false);
    private static final DoubleSupplier NEVER = () -> {
        throw new AssertionError("no roll is asked while book chances are off");
    };

    private static Plan plan(Book book, int books, ItemState state, int items, Verdict verdict, boolean creative,
                             BookSettings settings, DoubleSupplier roll) {
        return BookApply.plan(book, books, state, items, verdict, creative, settings, roll, next -> {
            throw new AssertionError("no fail takes a place while book chances are off");
        });
    }

    @ParameterizedTest(name = "{0}% success, {1}% destroy")
    @CsvSource({"0, 100", "0, 0", "1, 99", "37, 12", "100, 0", "100, 100"})
    void everyBookGoesOnWithoutARoll(int success, int destroy) {
        Book book = new Book("viper", 2, success, destroy);

        Plan plan = plan(book, 1, ItemState.EMPTY, 1, Verdict.ALLOWED, false, OFF, NEVER);

        assertThat(plan.kind()).isEqualTo(Kind.ADDED);
        assertThat(plan.next()).isEqualTo(ItemState.EMPTY.with("viper", 2));
        assertThat(plan.message()).isEqualTo("book.added");
        assertThat(plan.consumesBook()).isTrue();
    }

    @Test
    void aRaiseGoesOnAndKeepsTheProtectionAndThePlacesOfTheItem() {
        ItemState held = ItemState.EMPTY.with("viper", 1).with("glow", 1).withWhiteScroll(true).withSlots(-2);

        Plan plan = plan(new Book("viper", 3, 0, 100), 1, held, 1, Verdict.ALLOWED, false, OFF, NEVER);

        assertThat(plan.kind()).isEqualTo(Kind.UPGRADED);
        assertThat(plan.next()).isEqualTo(held.with("viper", 3));
        assertThat(plan.next().whiteScroll()).isTrue();
        assertThat(plan.next().slots()).isEqualTo(-2);
    }

    @Test
    void everyRefusalStillRefusesAndUsesNothingUp() {
        Book book = new Book("viper", 2, 0, 100);
        ItemState holds = ItemState.EMPTY.with("viper", 2);
        Verdict limit = new Verdict(Verdict.Reason.LIMIT, false, Map.of());

        assertThat(plan(book, 2, ItemState.EMPTY, 1, Verdict.ALLOWED, false, OFF, NEVER).message())
            .isEqualTo("book.stacked-book");
        assertThat(plan(book, 1, ItemState.EMPTY, 3, Verdict.ALLOWED, false, OFF, NEVER).message())
            .isEqualTo("book.stacked-item");
        assertThat(plan(book, 1, ItemState.EMPTY, 1, Verdict.ALLOWED, true, OFF, NEVER).message())
            .isEqualTo("book.creative");
        assertThat(plan(book, 1, holds, 1, Verdict.ALLOWED, false, OFF, NEVER).message())
            .isEqualTo("book.not-upgrade");
        assertThat(plan(book, 1, ItemState.EMPTY.with("viper", 1), 1, Verdict.ALLOWED, false,
            new BookSettings(false, true, true, false, false), NEVER).message()).isEqualTo("book.not-upgrade");
        Plan refused = plan(book, 1, ItemState.EMPTY, 1, limit, false, OFF, NEVER);
        assertThat(refused.kind()).isEqualTo(Kind.REFUSED);
        assertThat(refused.message()).isEqualTo(limit.messageKey());
        assertThat(refused.consumesBook()).isFalse();
        for (Verdict.Reason reason : new Verdict.Reason[] {Verdict.Reason.UNKNOWN, Verdict.Reason.DISABLED,
            Verdict.Reason.ITEM}) {
            assertThat(plan(book, 1, ItemState.EMPTY, 1, new Verdict(reason, false, Map.of()), false, OFF, NEVER)
                .kind()).as(reason.name()).isEqualTo(Kind.PASS);
        }
    }

    @Test
    void withChancesOnTheStoredPercentsDecideAgainAndOneRollIsAsked() {
        Book book = new Book("viper", 2, 0, 100);
        AtomicInteger rolls = new AtomicInteger();
        DoubleSupplier roll = () -> {
            rolls.incrementAndGet();
            return 50;
        };

        assertThat(plan(book, 1, ItemState.EMPTY, 1, Verdict.ALLOWED, false, OFF, NEVER).kind())
            .isEqualTo(Kind.ADDED);
        Plan back = BookApply.plan(book, 1, ItemState.EMPTY, 1, Verdict.ALLOWED, false, BookSettings.DEFAULTS, roll,
            next -> 0);

        assertThat(back.kind()).isEqualTo(Kind.DESTROYED);
        assertThat(rolls).hasValue(1);
    }

    @Test
    void theFourValueSettingsHaveChancesOn() {
        assertThat(new BookSettings(true, true, true, false)).isEqualTo(BookSettings.DEFAULTS);
        assertThat(BookSettings.DEFAULTS.chances()).isTrue();
        assertThat(Book.sure("viper", 3)).isEqualTo(new Book("viper", 3, 100, 0));
    }
}
