package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.DiagnosticReport;

class IntervalTicketsTest {

    /** A player entity object; a rejoin makes another one with the same id. */
    private record Body(String name) {
    }

    /** One task the fake server accepted or refused. */
    private static final class Task implements IntervalTickets.Handle {

        private final IntervalTickets.Ticket<Body> ticket;
        private final Runnable retired;
        private final Duration delay;
        private boolean cancelled;

        Task(IntervalTickets.Ticket<Body> ticket, Runnable retired, Duration delay) {
            this.ticket = ticket;
            this.retired = retired;
            this.delay = delay;
        }

        @Override
        public void cancel() {
            cancelled = true;
        }

        @Override
        public boolean cancelled() {
            return cancelled;
        }
    }

    private final IntervalStats stats = new IntervalStats();
    private final List<Task> started = new ArrayList<>();
    private boolean refuse;
    private boolean retireWhenRefused;
    private final IntervalTickets<Body> tickets = new IntervalTickets<>(this::start, stats);
    private final UUID steve = new UUID(0, 1);
    private final Body body = new Body("steve");

    private IntervalTickets.@Nullable Handle start(IntervalTickets.Ticket<Body> ticket, Runnable retired,
                                                   Duration delay) {
        Task task = new Task(ticket, retired, delay);
        started.add(task);
        if (refuse) {
            if (retireWhenRefused) {
                retired.run();
            }
            return null;
        }
        return task;
    }

    private String value(String label) {
        return stats.lines(tickets::live).stream().filter(line -> line.label().equals(label))
            .map(DiagnosticReport.Line::value).findFirst().orElseThrow();
    }

    private String tasks() {
        return value("Interval tasks");
    }

    private String ended() {
        return value("Interval tasks ended");
    }

    private static String ended(int nothing, int left, int standby, int found, int errors) {
        return nothing + " nothing to run, " + left + " left or died, " + standby + " standby, " + found
            + " found stopped, " + errors + " errors";
    }

    @Test
    void aPlayerWithoutIntervalKeysGetsNoTask() {
        tickets.refresh(steve, body, false);

        assertThat(started).isEmpty();
        assertThat(tickets.live()).isZero();
        assertThat(tasks()).isEqualTo("0 running, 0 started");
        assertThat(ended()).isEqualTo(ended(0, 0, 0, 0, 0));
    }

    @Test
    void wearingAKeyStartsOneTask() {
        tickets.refresh(steve, body, true);

        assertThat(started).singleElement().satisfies(task -> {
            assertThat(task.ticket.owner()).isSameAs(body);
            assertThat(task.delay).isEqualTo(Duration.ofSeconds(1));
        });
        assertThat(tickets.live()).isOne();
        assertThat(tasks()).isEqualTo("1 running, 1 started");
        assertThat(IntervalTickets.PERIOD).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void aSecondRefreshStartsNoSecondTask() {
        tickets.refresh(steve, body, true);
        tickets.refresh(steve, body, true);
        tickets.refresh(steve, body, true);

        assertThat(started).hasSize(1);
        assertThat(started.getFirst().cancelled).isFalse();
        assertThat(tasks()).isEqualTo("1 running, 1 started");
    }

    @Test
    void takingTheLastPieceOffStopsTheTask() {
        tickets.refresh(steve, body, true);

        tickets.refresh(steve, body, false);

        assertThat(started.getFirst().cancelled).isTrue();
        assertThat(tickets.live()).isZero();
        assertThat(ended()).isEqualTo(ended(1, 0, 0, 0, 0));

        tickets.refresh(steve, body, false);
        assertThat(ended()).isEqualTo(ended(1, 0, 0, 0, 0));
    }

    @Test
    void quitStopsTheTaskAndKeepsNoTicket() {
        tickets.refresh(steve, body, true);

        tickets.stop(steve, IntervalStats.Ended.LEFT_OR_DIED);

        assertThat(started.getFirst().cancelled).isTrue();
        assertThat(tickets.live()).isZero();
        assertThat(ended()).isEqualTo(ended(0, 1, 0, 0, 0));

        tickets.stop(steve, IntervalStats.Ended.LEFT_OR_DIED);
        assertThat(ended()).isEqualTo(ended(0, 1, 0, 0, 0));
    }

    @Test
    void quitThenRetiredCountsOneEnd() {
        tickets.refresh(steve, body, true);

        tickets.stop(steve, IntervalStats.Ended.LEFT_OR_DIED);
        started.getFirst().retired.run();

        assertThat(tickets.live()).isZero();
        assertThat(ended()).isEqualTo(ended(0, 1, 0, 0, 0));
    }

    @Test
    void aTaskTheServerRetiresIsDroppedAndCountedOnce() {
        tickets.refresh(steve, body, true);

        started.getFirst().retired.run();
        started.getFirst().retired.run();

        assertThat(tickets.live()).isZero();
        assertThat(ended()).isEqualTo(ended(0, 1, 0, 0, 0));

        tickets.refresh(steve, body, true);
        assertThat(started).hasSize(2);
        assertThat(tasks()).isEqualTo("1 running, 2 started");
    }

    @Test
    void retiredDropsOnlyItsOwnTicket() {
        Body rejoined = new Body("steve");
        tickets.refresh(steve, body, true);
        tickets.refresh(steve, rejoined, true);

        started.getFirst().retired.run();

        assertThat(started).hasSize(2);
        assertThat(started.getFirst().cancelled).isTrue();
        assertThat(started.getLast().ticket.owner()).isSameAs(rejoined);
        assertThat(started.getLast().cancelled).isFalse();
        assertThat(tickets.live()).isOne();
        assertThat(ended()).isEqualTo(ended(0, 0, 0, 1, 0));
    }

    @Test
    void aCancelledTicketIsReplacedAndCountedFoundStopped() {
        tickets.refresh(steve, body, true);
        started.getFirst().cancelled = true;

        tickets.refresh(steve, body, true);

        assertThat(started).hasSize(2);
        assertThat(started.getLast().cancelled).isFalse();
        assertThat(tickets.live()).isOne();
        assertThat(tasks()).isEqualTo("1 running, 2 started");
        assertThat(ended()).isEqualTo(ended(0, 0, 0, 1, 0));
    }

    @Test
    void aStopFromTheCheckOfAnOldTicketLeavesTheNewOneAlone() {
        tickets.refresh(steve, body, true);
        tickets.refresh(steve, new Body("steve"), true);

        tickets.stop(steve, started.getFirst().ticket, IntervalStats.Ended.NOTHING_TO_RUN);

        assertThat(started.getLast().cancelled).isFalse();
        assertThat(tickets.live()).isOne();
        assertThat(ended()).isEqualTo(ended(0, 0, 0, 1, 0));

        tickets.stop(steve, started.getLast().ticket, IntervalStats.Ended.ERROR);
        assertThat(started.getLast().cancelled).isTrue();
        assertThat(tickets.live()).isZero();
        assertThat(ended()).isEqualTo(ended(0, 0, 0, 1, 1));
    }

    @Test
    void aRefusedStartLeavesNoTicket() {
        refuse = true;

        tickets.refresh(steve, body, true);

        assertThat(started).hasSize(1);
        assertThat(tickets.live()).isZero();
        assertThat(tasks()).isEqualTo("0 running, 0 started");
        assertThat(ended()).isEqualTo(ended(0, 0, 0, 0, 0));
    }

    @Test
    void aRetiredCallbackInsideARefusedStartCountsNothing() {
        refuse = true;
        retireWhenRefused = true;

        tickets.refresh(steve, body, true);

        assertThat(tickets.live()).isZero();
        assertThat(tasks()).isEqualTo("0 running, 0 started");
        assertThat(ended()).isEqualTo(ended(0, 0, 0, 0, 0));

        refuse = false;
        tickets.refresh(steve, body, true);
        assertThat(tickets.live()).isOne();
    }

    @Test
    void aRefusedStartAfterAStoppedTaskDropsTheOldTicket() {
        tickets.refresh(steve, body, true);
        started.getFirst().cancelled = true;
        refuse = true;

        tickets.refresh(steve, body, true);

        assertThat(tickets.live()).isZero();
        assertThat(tasks()).isEqualTo("0 running, 1 started");
        assertThat(ended()).isEqualTo(ended(0, 0, 0, 1, 0));
    }

    @Test
    void closeCancelsEveryTaskAndCountsNoEnd() {
        UUID alex = new UUID(0, 2);
        tickets.refresh(steve, body, true);
        tickets.refresh(alex, new Body("alex"), true);

        tickets.close();

        assertThat(started).hasSize(2).allMatch(task -> task.cancelled);
        assertThat(tickets.live()).isZero();
        assertThat(ended()).isEqualTo(ended(0, 0, 0, 0, 0));

        tickets.stop(steve, IntervalStats.Ended.LEFT_OR_DIED);
        started.getLast().retired.run();
        tickets.refresh(steve, body, true);
        assertThat(started).hasSize(2);
        assertThat(tickets.live()).isZero();
        assertThat(ended()).isEqualTo(ended(0, 0, 0, 0, 0));
    }

    @Test
    void aNewTicketHasAFreshTracker() {
        MotionTracker.Sample here = new MotionTracker.Sample(new UUID(0, 9), 0, 64, 0, 0, 0, null, true, 0);
        tickets.refresh(steve, body, true);
        MotionTracker first = started.getFirst().ticket.motion();
        first.check(here);
        assertThat(first.check(here).first()).isFalse();

        tickets.refresh(steve, body, true);
        assertThat(started.getLast().ticket.motion()).isSameAs(first);
        tickets.stop(steve, IntervalStats.Ended.NOTHING_TO_RUN);
        tickets.refresh(steve, body, true);

        assertThat(started).hasSize(2);
        assertThat(started.getLast().ticket.motion()).isNotSameAs(first);
        assertThat(started.getLast().ticket.motion().check(here).first()).isTrue();
    }

    @Test
    void delaysSpreadOverTwentyTicks() {
        IntStream.range(0, 40).forEach(player -> tickets.refresh(new UUID(1, player), new Body("p" + player), true));

        assertThat(started).extracting(task -> task.delay.toMillis() / 50).containsExactlyElementsOf(
            IntStream.range(0, 40).mapToObj(start -> 20L + start % 20).toList());
        assertThat(tickets.live()).isEqualTo(40);
    }
}
