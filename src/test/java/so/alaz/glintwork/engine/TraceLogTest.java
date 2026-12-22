package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TraceLogTest {

    private static final String NURSERY = "nursery#0#interval";

    private final TraceLog trace = new TraceLog();
    private final UUID steve = new UUID(0, 1);
    private final UUID alex = new UUID(0, 2);

    private static Attempt attempt(long millis, String trigger, Attempt.Outcome outcome) {
        return new Attempt(millis, trigger, "nursery", 1, outcome, "", List.of());
    }

    private static Attempt check(long millis, Attempt.Outcome outcome) {
        return attempt(millis, BuiltInTriggers.INTERVAL, outcome);
    }

    @Test
    void intervalChecksDoNotPushOutOtherAttempts() {
        for (int hit = 0; hit < TraceLog.KEPT; hit++) {
            trace.record(steve, attempt(hit, "melee_hit", Attempt.Outcome.FIRED));
        }
        for (int second = 0; second < 1000; second++) {
            trace.latest(steve, NURSERY, check(second, Attempt.Outcome.CHANCE));
        }

        assertThat(trace.of(steve)).hasSize(TraceLog.KEPT).extracting(Attempt::trigger).containsOnly("melee_hit");
        assertThat(trace.checks(steve)).singleElement().satisfies(kept -> {
            assertThat(kept.key()).isEqualTo(NURSERY);
            assertThat(kept.latest().millis()).isEqualTo(999);
            assertThat(kept.lastFired()).isNull();
        });
    }

    @Test
    void theLastFiredCheckStaysWhileLaterChecksFail() {
        Attempt fired = check(1, Attempt.Outcome.FIRED);
        Attempt unchanged = check(3, Attempt.Outcome.UNCHANGED);

        trace.latest(steve, NURSERY, check(0, Attempt.Outcome.CHANCE));
        trace.latest(steve, NURSERY, fired);
        trace.latest(steve, NURSERY, check(2, Attempt.Outcome.CONDITION));
        trace.latest(steve, NURSERY, unchanged);

        assertThat(trace.checks(steve)).containsExactly(new TraceLog.Check(NURSERY, unchanged, fired));

        Attempt again = check(4, Attempt.Outcome.FIRED);
        trace.latest(steve, NURSERY, again);
        assertThat(trace.checks(steve)).containsExactly(new TraceLog.Check(NURSERY, again, again));
    }

    @Test
    void atMostThirtyTwoKeysAreKept() {
        for (int key = 0; key < 40; key++) {
            trace.latest(steve, "key" + key + "#0#interval", check(key, Attempt.Outcome.FIRED));
        }
        trace.latest(steve, "key8#0#interval", check(40, Attempt.Outcome.CHANCE));
        trace.latest(steve, "key40#0#interval", check(41, Attempt.Outcome.FIRED));

        List<TraceLog.Check> kept = trace.checks(steve);
        assertThat(kept).hasSize(TraceLog.CHECKED).extracting(TraceLog.Check::key)
            .startsWith("key10#0#interval", "key11#0#interval").endsWith("key8#0#interval", "key40#0#interval")
            .doesNotContain("key9#0#interval");
        assertThat(kept.get(TraceLog.CHECKED - 2).lastFired()).isEqualTo(check(8, Attempt.Outcome.FIRED));
    }

    @Test
    void forgetDropsTheChecks() {
        trace.latest(steve, NURSERY, check(0, Attempt.Outcome.FIRED));
        trace.record(steve, attempt(1, "melee_hit", Attempt.Outcome.FIRED));
        trace.latest(alex, NURSERY, check(2, Attempt.Outcome.FIRED));

        trace.forget(steve);

        assertThat(trace.checks(steve)).isEmpty();
        assertThat(trace.of(steve)).isEmpty();
        assertThat(trace.checks(alex)).hasSize(1);
        assertThat(trace.actors()).isEqualTo(1);
    }

    @Test
    void anActorWithOnlyChecksIsTracked() {
        trace.latest(steve, NURSERY, check(0, Attempt.Outcome.CHANCE));

        assertThat(trace.actors()).isEqualTo(1);
        assertThat(trace.of(steve)).isEmpty();

        trace.record(steve, attempt(1, "melee_hit", Attempt.Outcome.FIRED));
        trace.record(alex, attempt(2, "melee_hit", Attempt.Outcome.FIRED));
        assertThat(trace.actors()).isEqualTo(2);
        assertThat(trace.checks(alex)).isEmpty();
    }
}
