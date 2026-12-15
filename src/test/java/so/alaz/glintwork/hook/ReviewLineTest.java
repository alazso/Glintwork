package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.hook.ReviewLine.Replay;

class ReviewLineTest {

    private static final Instant NOON = Instant.parse("2026-03-04T12:00:00Z");

    private static ReviewEntry entry(String reference, Instant time) {
        return new ReviewEntry(reference, time, ExchangeOutcome.NEEDS_REVIEW, new UUID(1, 2), "Steve", "shop", "money",
            "12.50", "give 1x book", "give: full; undo: declined; refund: not moved");
    }

    @Test
    void anEntryIsOneLineOfTabSeparatedFields() {
        assertThat(ReviewLine.open(entry("ABC234", NOON))).isEqualTo("OPEN\tABC234\t2026-03-04T12:00:00Z\tNEEDS_REVIEW\t"
            + new UUID(1, 2) + "\tSteve\tshop\tmoney\t12.50\tgive 1x book\tgive: full; undo: declined; refund: not moved");
        assertThat(ReviewLine.resolved("ABC234", NOON, "Alex")).isEqualTo("RESOLVED\tABC234\t2026-03-04T12:00:00Z\tAlex");
    }

    @Test
    void tabsLineBreaksAndBackslashesSurviveTheFile() {
        ReviewEntry odd = new ReviewEntry("ABC234", NOON, ExchangeOutcome.PAYMENT_UNKNOWN, new UUID(3, 4), "St\teve\\n",
            "shop", "money", "1", "take 1 of a\r\nb@3", "java.lang.IllegalStateException: C:\\data\tlost\n");

        String line = ReviewLine.open(odd);

        assertThat(line).doesNotContain("\n").doesNotContain("\r");
        assertThat(line.split("\t")).hasSize(11);
        assertThat(ReviewLine.replay(List.of(line))).isEqualTo(new Replay(List.of(odd), 0, Set.of("ABC234")));
    }

    @Test
    void anEmptyFieldIsWrittenAsADash() {
        ReviewEntry bare = new ReviewEntry("ABC234", NOON, ExchangeOutcome.NEEDS_REVIEW, new UUID(1, 2), "", "", "-",
            "-", "", "");

        assertThat(bare.playerName()).isEqualTo("-");
        assertThat(ReviewLine.open(bare)).endsWith("\t-\t-\t-\t-\t-\t-");
        assertThat(ReviewLine.replay(List.of(ReviewLine.open(bare))).open()).containsExactly(bare);
        assertThat(ReviewLine.resolved("ABC234", NOON, "")).endsWith("\t-");
    }

    @Test
    void aResolvedReferenceIsLeftOutWhereverItsLineStands() {
        ReviewEntry first = entry("AAAAAA", NOON);
        ReviewEntry second = entry("BBBBBB", NOON.plusSeconds(60));
        ReviewEntry third = entry("CCCCCC", NOON.minusSeconds(60));

        Replay replay = ReviewLine.replay(List.of(ReviewLine.resolved("BBBBBB", NOON, "Alex"), ReviewLine.open(first),
            ReviewLine.open(second), "", ReviewLine.open(third), ReviewLine.resolved("ZZZZZZ", NOON, "Alex")));

        assertThat(replay.open()).containsExactly(third, first);
        assertThat(replay.unreadable()).isZero();
        assertThat(replay.references()).containsExactlyInAnyOrder("AAAAAA", "BBBBBB", "CCCCCC", "ZZZZZZ");
    }

    @Test
    void aResolutionEndsOnlyTheListingAboveIt() {
        ReviewEntry first = entry("AAAAAA", NOON);
        ReviewEntry second = entry("AAAAAA", NOON.plusSeconds(60));
        ReviewEntry third = entry("AAAAAA", NOON.plusSeconds(120));

        Replay once = ReviewLine.replay(List.of(ReviewLine.open(first),
            ReviewLine.resolved("AAAAAA", NOON.plusSeconds(30), "Alex"), ReviewLine.open(second)));
        Replay twice = ReviewLine.replay(List.of(ReviewLine.open(first), ReviewLine.open(second),
            ReviewLine.resolved("AAAAAA", NOON.plusSeconds(90), "Alex"), ReviewLine.open(third),
            ReviewLine.resolved("AAAAAA", NOON.plusSeconds(150), "Alex")));

        assertThat(once.open()).containsExactly(second);
        assertThat(once.references()).containsExactly("AAAAAA");
        assertThat(twice.open()).containsExactly(third);
    }

    @Test
    void aLineThatCannotBeReadIsCountedAndPassedOver() {
        String good = ReviewLine.open(entry("AAAAAA", NOON));

        Replay replay = ReviewLine.replay(List.of("garbage", good, "OPEN\tAAAAAB\tyesterday", good.replace("2026", "soon"),
            good.replace("NEEDS_REVIEW", "LOST"), good.replace(new UUID(1, 2).toString(), "steve"),
            "RESOLVED\tAAAAAA", good + "\\", good + "\\x", "CLOSED\tAAAAAA\t2026-03-04T12:00:00Z\tAlex"));

        assertThat(replay.open()).containsExactly(entry("AAAAAA", NOON));
        assertThat(replay.unreadable()).isEqualTo(9);
    }
}
