package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WornDenialsTest {

    private final UUID steve = new UUID(0, 1);
    private final UUID alex = new UUID(0, 2);
    private final TraceLog trace = new TraceLog();
    private long now = 1000;
    private final WornDenials denials = new WornDenials(trace, () -> now);

    private static Attempt attempt(long millis, String id, int level, Attempt.Outcome outcome, String detail) {
        return new Attempt(millis, WornDenials.TRIGGER, id, level, outcome, detail, List.of());
    }

    @Test
    void aDenyGrantedOnAWornEnchantmentIsFound() {
        denials.record(steve, Map.of("gears", 3), Set.of());

        assertThat(denials.changed(steve, id -> true)).isTrue();
        assertThat(denials.found()).isEqualTo(1);
    }

    @Test
    void aDenyLiftedOnAWithheldEnchantmentIsFound() {
        denials.record(steve, Map.of("gears", 3), Set.of("gears"));

        assertThat(denials.changed(steve, id -> false)).isTrue();
        assertThat(denials.found()).isEqualTo(1);
    }

    @Test
    void nothingIsFoundWhileTheAnswersStay() {
        denials.record(steve, Map.of("gears", 3, "glowing", 1), Set.of("gears"));

        assertThat(denials.changed(steve, "gears"::equals)).isFalse();
        assertThat(denials.found()).isZero();
    }

    @Test
    void onlyTheWornIdsAreAsked() {
        List<String> asked = new ArrayList<>();
        denials.record(steve, Map.of("gears", 3), Set.of());

        denials.changed(steve, id -> {
            asked.add(id);
            return false;
        });

        assertThat(asked).containsExactly("gears");
    }

    @Test
    void anEntityThatWearsNothingWithWornEffectsIsNotWatched() {
        List<String> asked = new ArrayList<>();
        denials.record(steve, Map.of(), Set.of());

        assertThat(denials.watches(steve)).isFalse();
        assertThat(denials.changed(steve, id -> asked.add(id))).isFalse();
        assertThat(asked).isEmpty();

        denials.record(steve, Map.of("gears", 3), Set.of());
        assertThat(denials.watches(steve)).isTrue();
        denials.record(steve, Map.of(), Set.of());
        assertThat(denials.watches(steve)).isFalse();
        assertThat(denials.watched()).isZero();
    }

    @Test
    void aNewlyWithheldEnchantmentIsTracedOnceAsDenied() {
        denials.record(steve, Map.of("gears", 3), Set.of("gears"));
        now = 2000;
        denials.record(steve, Map.of("gears", 3), Set.of("gears"));

        assertThat(trace.of(steve))
            .containsExactly(attempt(1000, "gears", 3, Attempt.Outcome.DENIED, WornDenials.WITHHELD));
    }

    @Test
    void anEnchantmentGivenAgainWhileWornIsTracedAsFired() {
        denials.record(steve, Map.of("gears", 3), Set.of("gears"));
        now = 3000;
        denials.record(steve, Map.of("gears", 3), Set.of());

        assertThat(trace.of(steve)).containsExactly(
            attempt(1000, "gears", 3, Attempt.Outcome.DENIED, WornDenials.WITHHELD),
            attempt(3000, "gears", 3, Attempt.Outcome.FIRED, WornDenials.GIVEN));
    }

    @Test
    void takingOffAWithheldEnchantmentTracesNothingAndWearingItAgainTracesDenied() {
        denials.record(steve, Map.of("gears", 3), Set.of("gears"));
        now = 2000;
        denials.record(steve, Map.of("glowing", 1), Set.of());

        assertThat(trace.of(steve)).hasSize(1);

        now = 3000;
        denials.record(steve, Map.of("gears", 2, "glowing", 1), Set.of("gears"));

        assertThat(trace.of(steve)).containsExactly(
            attempt(1000, "gears", 3, Attempt.Outcome.DENIED, WornDenials.WITHHELD),
            attempt(3000, "gears", 2, Attempt.Outcome.DENIED, WornDenials.WITHHELD));
    }

    @Test
    void aWithheldIdThatIsNotWornIsIgnored() {
        denials.record(steve, Map.of("gears", 3), Set.of("gears", "hulk"));

        assertThat(denials.withheld()).isEqualTo(1);
        assertThat(trace.of(steve)).extracting(Attempt::enchantment).containsExactly("gears");
        assertThat(denials.changed(steve, "gears"::equals)).isFalse();
    }

    @Test
    void severalEnchantmentsAreTracedInIdOrder() {
        denials.record(steve, Map.of("hulk", 2, "gears", 3, "valor", 1), Set.of("valor", "gears"));
        denials.record(steve, Map.of("hulk", 2, "gears", 3, "valor", 1), Set.of("hulk"));

        assertThat(trace.of(steve)).extracting(Attempt::enchantment, Attempt::outcome).containsExactly(
            tuple("gears", Attempt.Outcome.DENIED),
            tuple("valor", Attempt.Outcome.DENIED),
            tuple("hulk", Attempt.Outcome.DENIED),
            tuple("gears", Attempt.Outcome.FIRED),
            tuple("valor", Attempt.Outcome.FIRED));
    }

    @Test
    void countsFollowEveryEntryAndForget() {
        denials.record(steve, Map.of("gears", 3, "hulk", 2), Set.of("gears", "hulk"));
        denials.record(alex, Map.of("valor", 1, "glowing", 1), Set.of("valor"));

        assertThat(denials.watched()).isEqualTo(2);
        assertThat(denials.withheld()).isEqualTo(3);

        denials.forget(steve);

        assertThat(denials.watches(steve)).isFalse();
        assertThat(denials.watches(alex)).isTrue();
        assertThat(denials.watched()).isEqualTo(1);
        assertThat(denials.withheld()).isEqualTo(1);
        assertThat(denials.changed(steve, id -> true)).isFalse();
    }

    @Test
    void theSystemClockTimesAttempts() {
        long before = System.currentTimeMillis();
        new WornDenials(trace).record(steve, Map.of("gears", 3), Set.of("gears"));

        assertThat(trace.of(steve).getFirst().millis()).isBetween(before, System.currentTimeMillis());
    }
}
