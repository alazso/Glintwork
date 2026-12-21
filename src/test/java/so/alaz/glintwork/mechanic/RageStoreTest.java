package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.DiagnosticReport;

class RageStoreTest {

    private static final Duration IDLE = Duration.ofSeconds(5);

    private final AtomicLong clock = new AtomicLong(1_000);
    private final RageStore rages = new RageStore(clock::get);
    private final UUID steve = id("Steve");
    private final UUID alex = id("Alex");

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private RageStore.Stack raise(UUID holder) {
        return raise(holder, Rage.ATTACKED);
    }

    private RageStore.Stack raise(UUID holder, String reset) {
        return rages.raise(holder, 5, IDLE, Rage.ACTION_BAR, reset);
    }

    private void pass(Duration time) {
        clock.addAndGet(time.toNanos());
    }

    /** The value of the line labelled {@code label}. */
    private String line(String label) {
        return rages.lines(() -> 0).stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow()
            .value();
    }

    @Test
    void eachHitThatStandsAddsOneUpToTheMost() {
        List<Integer> hits = IntStream.range(0, 7).mapToObj(hit -> raise(steve).hits()).toList();

        assertThat(hits).containsExactly(1, 2, 3, 4, 5, 5, 5);
        assertThat(rages.hits(steve)).isEqualTo(5);
        assertThat(rages.hits(alex)).isZero();
        assertThat(line("Hits that built rage")).isEqualTo("7");
    }

    @Test
    void aRageThatCountsMoreThanTheMostOfAnotherWeaponKeepsItsHits() {
        for (int hit = 0; hit < 8; hit++) {
            rages.raise(steve, 10, IDLE, Rage.ACTION_BAR, Rage.ATTACKED);
        }

        RageStore.Stack stack = rages.raise(steve, 5, IDLE, Rage.NONE, Rage.ANY);

        assertThat(stack.hits()).isEqualTo(8);
        assertThat(stack.display()).isEqualTo(Rage.NONE);
        assertThat(stack.reset()).isEqualTo(Rage.ANY);
    }

    @Test
    void aRageRunsOutAfterItsIdleTimeAndThenCountsAsNone() {
        raise(steve);

        pass(IDLE.minusNanos(1));
        assertThat(rages.hits(steve)).isOne();
        pass(Duration.ofNanos(1));
        assertThat(rages.hits(steve)).isZero();
        assertThat(rages.holds(steve)).isFalse();
        assertThat(line("Holders with rage")).isEqualTo("0");
        assertThat(line("Rage ended after idle time")).isEqualTo("1");
        assertThat(line("Rage ended by death, world change or leaving")).isEqualTo("0");

        assertThat(raise(steve).hits()).isOne();
    }

    @Test
    void aRageThatRanOutStartsAgainAtOneHitAndCountsOnce() {
        raise(steve);
        raise(steve);
        pass(IDLE);

        assertThat(raise(steve).hits()).isOne();
        assertThat(line("Rage ended after idle time")).isEqualTo("1");
    }

    @Test
    void eachRaiseStartsTheIdleTimeAgain() {
        raise(steve);
        pass(Duration.ofSeconds(4));
        raise(steve);
        pass(Duration.ofSeconds(4));

        assertThat(rages.hits(steve)).isEqualTo(2);
        pass(Duration.ofSeconds(1));
        assertThat(rages.hits(steve)).isZero();
    }

    @Test
    void leftIsTheTimeUntilTheRageRunsOut() {
        assertThat(rages.left(steve)).isZero();

        RageStore.Stack stack = raise(steve);
        assertThat(stack.until()).isEqualTo(clock.get() + IDLE.toNanos());
        assertThat(rages.left(steve)).isEqualTo(IDLE);
        pass(Duration.ofSeconds(2));
        assertThat(rages.left(steve)).isEqualTo(Duration.ofSeconds(3));
        pass(Duration.ofSeconds(3));
        assertThat(rages.left(steve)).isZero();
        assertThat(rages.holds(steve)).isFalse();
        assertThat(line("Rage ended after idle time")).isEqualTo("1");
    }

    @Test
    void endAndForgetDropTheHolderAndCountItOnce() {
        raise(steve);
        raise(steve);
        raise(alex);
        assertThat(rages.holds(steve)).isTrue();

        RageStore.Stack ended = rages.end(steve);
        assertThat(ended).isNotNull();
        assertThat(ended.hits()).isEqualTo(2);
        assertThat(rages.end(steve)).isNull();
        rages.forget(alex);
        rages.forget(alex);

        assertThat(rages.holds(steve)).isFalse();
        assertThat(rages.hits(steve)).isZero();
        assertThat(rages.hits(alex)).isZero();
        assertThat(line("Holders with rage")).isEqualTo("0");
        assertThat(line("Rage ended by death, world change or leaving")).isEqualTo("2");
        assertThat(line("Rage ended after idle time")).isEqualTo("0");
    }

    @Test
    void aRageThatRanOutCountsAsIdleWhoeverDropsIt() {
        raise(steve);
        raise(alex);
        pass(IDLE);

        rages.forget(steve);
        assertThat(rages.end(alex)).isNull();

        assertThat(line("Rage ended after idle time")).isEqualTo("2");
        assertThat(line("Rage ended by death, world change or leaving")).isEqualTo("0");
    }

    @Test
    void clearDropsEveryHolder() {
        raise(steve);
        raise(alex);

        rages.clear();

        assertThat(rages.holds(steve)).isFalse();
        assertThat(rages.holds(alex)).isFalse();
        assertThat(rages.hits(steve)).isZero();
        assertThat(line("Holders with rage")).isEqualTo("0");
    }

    @Test
    void expiredHoldersAreSweptWhenManyAreKept() {
        for (int holder = 0; holder < 300; holder++) {
            raise(id("holder " + holder));
        }
        assertThat(rages.holds(id("holder 0"))).isTrue();
        pass(IDLE);

        raise(steve);

        assertThat(rages.holds(id("holder 0"))).isFalse();
        assertThat(rages.holds(id("holder 299"))).isFalse();
        assertThat(rages.holds(steve)).isTrue();
        assertThat(line("Holders with rage")).isEqualTo("1");
        assertThat(line("Rage ended after idle time")).isEqualTo("300");
    }

    @Test
    void aHolderAlreadyKeptSweepsNothing() {
        for (int holder = 0; holder < RageStore.SWEEP; holder++) {
            raise(id("holder " + holder));
        }
        pass(IDLE);

        raise(id("holder 0"));

        assertThat(rages.holds(id("holder 1"))).isTrue();
    }

    @Test
    void theLinesCountTheHitsRageMadeStrongerLeftAloneOrFoundUnharmed() {
        rages.stronger();
        rages.stronger();
        rages.leftAlone();
        rages.unharmed();
        rages.unharmed();
        rages.unharmed();

        assertThat(rages.lines(() -> 4)).extracting(DiagnosticReport.Line::value)
            .containsExactly("0", "0", "2", "1", "3", "0", "0", "0", "4");
    }

    @Test
    void aFreshStoreShowsItsLinesAtZero() {
        assertThat(rages.lines(() -> 0)).extracting(DiagnosticReport.Line::label, DiagnosticReport.Line::value)
            .containsExactly(tuple("Holders with rage", "0"), tuple("Hits that built rage", "0"),
                tuple("Hits rage made stronger", "0"), tuple("Hits rage left alone", "0"),
                tuple("Hits that dealt no damage", "0"), tuple("Rage ended by damage", "0"),
                tuple("Rage ended after idle time", "0"),
                tuple("Rage ended by death, world change or leaving", "0"), tuple("Rage bars shown", "0"));
    }

    @Test
    void damageFromAnEntityEndsARageThatEndsWhenAttacked() {
        raise(steve);
        raise(steve);

        RageStore.Stack ended = rages.hurt(steve, true);

        assertThat(ended).isNotNull();
        assertThat(ended.hits()).isEqualTo(2);
        assertThat(ended.display()).isEqualTo(Rage.ACTION_BAR);
        assertThat(rages.hits(steve)).isZero();
        assertThat(rages.hurt(steve, true)).isNull();
        assertThat(line("Rage ended by damage")).isEqualTo("1");
        assertThat(line("Rage ended by death, world change or leaving")).isEqualTo("0");
    }

    @Test
    void otherDamageEndsItOnlyWhenItEndsOnAnyDamage() {
        raise(steve);
        raise(alex, Rage.ANY);

        assertThat(rages.hurt(steve, false)).isNull();
        assertThat(rages.hurt(alex, false)).isNotNull();

        assertThat(rages.hits(steve)).isOne();
        assertThat(rages.hits(alex)).isZero();
        assertThat(rages.hurt(id("Sam"), true)).isNull();
        assertThat(line("Rage ended by damage")).isEqualTo("1");
    }

    @Test
    void damageAfterTheRageRanOutEndsNothing() {
        raise(steve);
        pass(IDLE);

        assertThat(rages.hurt(steve, true)).isNull();

        assertThat(rages.holds(steve)).isFalse();
        assertThat(line("Rage ended by damage")).isEqualTo("0");
        assertThat(line("Rage ended after idle time")).isEqualTo("1");
    }
}
