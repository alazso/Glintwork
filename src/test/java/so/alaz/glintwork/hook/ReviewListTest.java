package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReviewListTest {

    private static final UUID PLAYER = new UUID(1, 2);

    private final List<String> appended = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final Deque<String> references = new ArrayDeque<>(List.of("AAAAAA", "AAAAAA", "BBBBBB", "CCCCCC"));
    private Instant now = Instant.parse("2026-03-04T12:00:00Z");
    private final ReviewList reviews = new ReviewList(List.of(), appended::add, warnings::add, () -> now,
        references::poll);
    private final Exchange exchange = Exchange.charge(PLAYER, "Steve", "shop", "money", new BigDecimal("12.50"),
        Optional::empty, new ScriptedGoods());

    @Test
    void aListingIsKeptWarnedAndWritten() {
        ReviewEntry entry = reviews.add(ExchangeOutcome.PAYMENT_UNKNOWN, exchange, "java.lang.Error: lost");

        assertThat(entry).isEqualTo(new ReviewEntry("AAAAAA", now, ExchangeOutcome.PAYMENT_UNKNOWN, PLAYER, "Steve",
            "shop", "money", "12.50", "give 1x book", "java.lang.Error: lost"));
        assertThat(reviews.open()).containsExactly(entry);
        assertThat(appended).containsExactly(ReviewLine.open(entry));
        assertThat(warnings).containsExactly("Transaction AAAAAA needs an admin: PAYMENT_UNKNOWN, Steve (" + PLAYER
            + "), shop, 12.50 money, items: give 1x book, error: java.lang.Error: lost. See /glintwork transactions.");
    }

    @Test
    void aReferenceAnOpenEntryHasIsDrawnAgain() {
        ReviewEntry first = reviews.add(ExchangeOutcome.PAYMENT_UNKNOWN, exchange, "lost");
        now = now.plusSeconds(1);
        ReviewEntry second = reviews.add(ExchangeOutcome.NEEDS_REVIEW,
            Exchange.items(PLAYER, "Steve", "dust", Optional::empty, new ScriptedGoods()), "lost");

        assertThat(first.reference()).isEqualTo("AAAAAA");
        assertThat(second.reference()).isEqualTo("BBBBBB");
        assertThat(second.currency()).isEqualTo("-");
        assertThat(second.amount()).isEqualTo("-");
        assertThat(reviews.open()).containsExactly(first, second);
    }

    @Test
    void aResolvedEntryLeavesTheListOnce() {
        ReviewEntry entry = reviews.add(ExchangeOutcome.PAYMENT_UNKNOWN, exchange, "lost");
        now = now.plusSeconds(90);

        assertThat(reviews.resolve("aaaaaa", "Alex")).isTrue();
        assertThat(reviews.resolve("AAAAAA", "Alex")).isFalse();
        assertThat(reviews.resolve("QQQQQQ", "Alex")).isFalse();

        assertThat(reviews.open()).isEmpty();
        assertThat(appended).containsExactly(ReviewLine.open(entry), ReviewLine.resolved("AAAAAA", now, "Alex"));
    }

    @Test
    void theListIsBuiltAgainFromItsLines() {
        reviews.add(ExchangeOutcome.PAYMENT_UNKNOWN, exchange, "lost");
        now = now.plusSeconds(1);
        reviews.add(ExchangeOutcome.NEEDS_REVIEW, exchange, "give: full");
        now = now.plusSeconds(1);
        reviews.add(ExchangeOutcome.NEEDS_REVIEW, exchange, "give: full");
        reviews.resolve("BBBBBB", "Alex");
        appended.add("not a line");

        ReviewList again = new ReviewList(appended, line -> { }, line -> { }, () -> now, () -> "DDDDDD");

        assertThat(again.open()).isEqualTo(reviews.open()).hasSize(2);
        assertThat(again.unreadable()).isEqualTo(1);
        assertThat(reviews.unreadable()).isZero();
    }

    @Test
    void aReferenceIsNotDrawnAgainAfterItsEntryIsResolved() {
        ReviewEntry first = reviews.add(ExchangeOutcome.NEEDS_REVIEW, exchange, "give: full");
        reviews.resolve("AAAAAA", "Alex");
        now = now.plusSeconds(1);

        ReviewEntry second = reviews.add(ExchangeOutcome.PAYMENT_UNKNOWN, exchange, "lost");

        assertThat(first.reference()).isEqualTo("AAAAAA");
        assertThat(second.reference()).isEqualTo("BBBBBB");
        assertThat(new ReviewList(appended, line -> { }, line -> { }, () -> now, () -> "DDDDDD").open())
            .containsExactly(second);
    }

    @Test
    void aReferenceTheFileHoldsIsNotDrawnAgain() {
        ReviewEntry open = reviews.add(ExchangeOutcome.NEEDS_REVIEW, exchange, "give: full");
        List<String> file = List.of(ReviewLine.open(open),
            ReviewLine.open(new ReviewEntry("BBBBBB", now, ExchangeOutcome.NEEDS_REVIEW, PLAYER, "Steve", "shop",
                "money", "1", "give 1x book", "give: full")),
            ReviewLine.resolved("BBBBBB", now, "Alex"), ReviewLine.resolved("CCCCCC", now, "Alex"));
        Deque<String> drawn = new ArrayDeque<>(List.of("AAAAAA", "BBBBBB", "CCCCCC", "DDDDDD"));

        ReviewList again = new ReviewList(file, line -> { }, line -> { }, () -> now, drawn::poll);

        assertThat(again.add(ExchangeOutcome.PAYMENT_UNKNOWN, exchange, "lost").reference()).isEqualTo("DDDDDD");
    }

    @Test
    void goodsThatCannotBeDescribedAreStillListed() {
        ScriptedGoods goods = new ScriptedGoods();
        goods.describeFailure = new IllegalStateException("gone");

        ReviewEntry entry = reviews.add(ExchangeOutcome.NEEDS_REVIEW,
            Exchange.items(PLAYER, "Steve", "dust", Optional::empty, goods), "lost");

        assertThat(entry.items()).startsWith("not described");
    }

    @Test
    void aDrawnReferenceHasSixCharactersThatAreNotMistaken() {
        String reference = ReviewList.references(new Random(7)).get();

        assertThat(reference).hasSize(ReviewList.REFERENCE_LENGTH).matches("[A-HJKMNP-Z2-9]+");
        assertThat(ReviewList.ALPHABET).doesNotContain("0", "O", "1", "I", "L");
    }
}
