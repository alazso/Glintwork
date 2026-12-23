package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.Relations.Relation;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.platform.DiagnosticReport;

class RelationProviderTest {

    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    private final Player alex = Fakes.player("Alex");
    private final Player sam = Fakes.player("Sam");
    private final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    private final List<String> errors = new ArrayList<>();
    private final List<Throwable> thrown = new ArrayList<>();

    private RelationProvider provider(RelationSource... sources) {
        return new RelationProvider(List.of(sources), (source, error) -> {
            errors.add(source);
            thrown.add(error);
        }, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Scripted source(String name, Relation answer) {
        return new Scripted(name, () -> answer);
    }

    private Scripted failing(String name, RuntimeException failure) {
        return new Scripted(name, () -> {
            throw failure;
        });
    }

    @Test
    void withoutASourceThatIsOnEveryPairIsNeutralAndNoOneHasAFriend() {
        assertThat(provider().between(alex, sam)).isEqualTo(Relation.NEUTRAL);
        assertThat(provider().friendless(alex)).isEqualTo(Relations.NO_SOURCE);

        Scripted off = source("Scoreboard teams", Relation.FRIENDLY);
        off.state = HookState.SWITCHED_OFF;
        RelationProvider provider = provider(off);
        assertThat(provider.between(alex, sam)).isEqualTo(Relation.NEUTRAL);
        assertThat(provider.friendless(alex)).isEqualTo(Relations.NO_SOURCE);
        assertThat(asked).isEmpty();
        assertThat(Relations.NONE.between(alex, sam)).isEqualTo(Relation.NEUTRAL);
        assertThat(Relations.NONE.friendless(alex)).isEqualTo(Relations.NO_SOURCE);
    }

    @Test
    void anEntityAndItselfAreNeutralWithoutAskingOrCounting() {
        RelationProvider provider = provider(source("Scoreboard teams", Relation.FRIENDLY));

        assertThat(provider.between(alex, alex)).isEqualTo(Relation.NEUTRAL);
        assertThat(asked).isEmpty();
        assertThat(value(provider, "Relation calls")).isEqualTo("friendly 0, neutral 0, hostile 0, unknown 0");
    }

    @Test
    void aSourceThatSaysFriendlyWinsAndStopsTheAsking() {
        IllegalStateException broken = new IllegalStateException("broken");
        assertThat(provider(source("A", Relation.NEUTRAL), source("B", Relation.FRIENDLY)).between(alex, sam))
            .isEqualTo(Relation.FRIENDLY);
        assertThat(provider(source("A", Relation.HOSTILE), source("B", Relation.FRIENDLY)).between(alex, sam))
            .isEqualTo(Relation.FRIENDLY);
        assertThat(provider(failing("A", broken), source("B", Relation.FRIENDLY)).between(alex, sam))
            .isEqualTo(Relation.FRIENDLY);

        asked.clear();
        assertThat(provider(source("A", Relation.FRIENDLY), source("B", Relation.HOSTILE)).between(alex, sam))
            .isEqualTo(Relation.FRIENDLY);
        assertThat(asked).containsExactly("A");
    }

    @Test
    void aFailureMakesTheAnswerUnknownThenHostileWinsOverNeutral() {
        assertThat(provider(failing("A", new IllegalStateException()), source("B", Relation.NEUTRAL))
            .between(alex, sam)).isEqualTo(Relation.UNKNOWN);
        assertThat(provider(source("A", Relation.UNKNOWN), source("B", Relation.HOSTILE)).between(alex, sam))
            .isEqualTo(Relation.UNKNOWN);
        assertThat(provider(source("A", null), source("B", Relation.NEUTRAL)).between(alex, sam))
            .isEqualTo(Relation.UNKNOWN);
        assertThat(provider(source("A", Relation.HOSTILE), source("B", Relation.NEUTRAL)).between(alex, sam))
            .isEqualTo(Relation.HOSTILE);
        assertThat(provider(source("A", Relation.NEUTRAL), source("B", Relation.NEUTRAL)).between(alex, sam))
            .isEqualTo(Relation.NEUTRAL);
        Scripted linkage = new Scripted("A", () -> {
            throw new NoClassDefFoundError("so/alaz/Party");
        });
        assertThat(provider(linkage).between(alex, sam)).isEqualTo(Relation.UNKNOWN);
    }

    @Test
    void aSourceThatIsNotOnIsNotAsked() {
        Scripted loading = source("A", Relation.FRIENDLY);
        loading.state = HookState.LOADING;

        assertThat(provider(loading, source("B", Relation.NEUTRAL)).between(alex, sam)).isEqualTo(Relation.NEUTRAL);
        assertThat(asked).containsExactly("B");
    }

    @Test
    void aSourceThatIsThereButBrokenIsNotAskedAndMakesTheAnswerUnknown() {
        for (HookState state : List.of(HookState.FAILED, HookState.API_MISSING, HookState.NOT_VISIBLE)) {
            asked.clear();
            Scripted party = source("Party", Relation.FRIENDLY);
            party.state = state;
            Scripted teams = source("Scoreboard teams", Relation.NEUTRAL);
            teams.friendless = () -> "the player is on no scoreboard team";
            RelationProvider provider = provider(party, teams);

            assertThat(provider.between(alex, sam)).as(state.name()).isEqualTo(Relation.UNKNOWN);
            assertThat(provider.friendless(alex)).as(state.name()).isNull();
            assertThat(asked).containsExactly("Scoreboard teams");
            assertThat(provider(teams, party).between(alex, sam)).isEqualTo(Relation.UNKNOWN);
        }
        Scripted party = source("Party", Relation.FRIENDLY);
        party.state = HookState.FAILED;
        assertThat(provider(party, source("Scoreboard teams", Relation.FRIENDLY)).between(alex, sam))
            .isEqualTo(Relation.FRIENDLY);
        assertThat(errors).isEmpty();
    }

    @Test
    void theFirstThrowOfEachSourceIsReportedOnceAndEveryOneIsCounted() {
        RelationProvider provider = provider(failing("Scoreboard teams", new IllegalStateException("first")),
            failing("Party Plugin", new IllegalArgumentException("second")));

        provider.between(alex, sam);
        provider.between(sam, alex);

        assertThat(errors).containsExactly("relations.scoreboard-teams", "relations.party-plugin");
        assertThat(value(provider, "Scoreboard teams failures"))
            .isEqualTo("2, last IllegalStateException at 2026-12-17 10:00:00 +00:00");
        assertThat(value(provider, "Party Plugin failures"))
            .isEqualTo("2, last IllegalArgumentException at 2026-12-17 10:00:00 +00:00");
    }

    @Test
    void theLastFailureIsDatedInTheZoneOfTheClockWithItsOffset() {
        RelationProvider provider = new RelationProvider(List.of(failing("Scoreboard teams",
            new IllegalStateException("first"))), (source, error) -> errors.add(source),
            Clock.fixed(NOW, ZoneId.of("America/Los_Angeles")));

        provider.between(alex, sam);
        provider.between(sam, alex);

        assertThat(value(provider, "Scoreboard teams failures"))
            .isEqualTo("2, last IllegalStateException at 2026-12-17 02:00:00 -08:00");
    }

    @Test
    void theFirstUnknownAnswerOfASourceIsReportedOnceBesideItsFirstThrow() {
        Relation[] answer = {Relation.UNKNOWN};
        Scripted party = new Scripted("Party", () -> {
            if (answer[0] == null) {
                throw new IllegalStateException("down");
            }
            return answer[0];
        });
        RelationProvider provider = provider(party);

        provider.between(alex, sam);
        provider.between(alex, sam);
        assertThat(errors).containsExactly("relations.party");
        assertThat(thrown.getFirst()).isInstanceOf(IllegalStateException.class)
            .hasMessage("Party answered unknown");
        assertThat(value(provider, "Party failures"))
            .isEqualTo("2, last an unknown answer at 2026-12-17 10:00:00 +00:00");

        answer[0] = null;
        provider.between(alex, sam);
        provider.between(alex, sam);
        assertThat(errors).containsExactly("relations.party", "relations.party");
        assertThat(thrown.getLast()).hasMessage("down");

        RelationProvider empty = provider(source("Silent", null));
        empty.between(alex, sam);
        assertThat(thrown.getLast()).hasMessage("Silent answered null");
    }

    @Test
    void friendlessJoinsTheReasonsOfEverySourceThatIsOn() {
        Scripted teams = source("Scoreboard teams", Relation.NEUTRAL);
        teams.friendless = () -> "the player is on no scoreboard team";
        Scripted party = source("Party", Relation.NEUTRAL);
        party.friendless = () -> "the player is in no party";

        assertThat(provider(teams, party).friendless(alex))
            .isEqualTo("the player is on no scoreboard team; the player is in no party");
        party.friendless = () -> null;
        assertThat(provider(teams, party).friendless(alex)).isNull();

        party.friendless = () -> {
            throw new IllegalStateException("broken");
        };
        RelationProvider provider = provider(teams, party);
        assertThat(provider.friendless(alex)).isNull();
        assertThat(provider.friendless(alex)).isNull();
        assertThat(errors).containsExactly("relations.party");
        assertThat(value(provider, "Party failures")).startsWith("2, last IllegalStateException");
    }

    @Test
    void aStatusThatThrowsFailsTheCallAndIsCounted() {
        Scripted broken = source("Party", Relation.FRIENDLY);
        broken.state = null;
        RelationProvider provider = provider(broken);

        assertThat(provider.between(alex, sam)).isEqualTo(Relation.UNKNOWN);
        assertThat(provider.friendless(alex)).isNull();
        assertThat(provider.statuses()).extracting(HookStatus::state).containsExactly(HookState.FAILED);
        assertThat(asked).isEmpty();
        assertThat(errors).containsExactly("relations.party");
    }

    @Test
    void theDiagnosticsLinesShowEachSourceItsFailuresAndTheCalls() {
        Scripted teams = source("Scoreboard teams", Relation.FRIENDLY);
        teams.reason = "Teams with friendly fire off make friends";
        Scripted party = source("Party", Relation.NEUTRAL);
        party.state = HookState.NOT_INSTALLED;
        RelationProvider provider = provider(teams, party);
        provider.between(alex, sam);
        provider.between(sam, alex);

        assertThat(provider.statuses()).extracting(HookStatus::plugin).containsExactly("Scoreboard teams", "Party");
        assertThat(provider.lines()).extracting(DiagnosticReport.Line::plain).containsExactly(
            "Source: " + teams.status().line(), "Scoreboard teams failures: 0",
            "Source: " + party.status().line(), "Party failures: 0",
            "Relation calls: friendly 2, neutral 0, hostile 0, unknown 0");
        assertThat(provider.lines().getFirst()).isEqualTo(DiagnosticReport.Line.redacted("Source",
            teams.status().line()));
    }

    @Test
    void callsFromManyThreadsAreAllCounted() throws Exception {
        RelationProvider provider = provider(source("Scoreboard teams", Relation.HOSTILE));
        ExecutorService pool = Executors.newFixedThreadPool(4);
        for (int index = 0; index < 400; index++) {
            pool.execute(() -> provider.between(alex, sam));
        }
        pool.shutdown();
        assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();

        assertThat(value(provider, "Relation calls")).isEqualTo("friendly 0, neutral 0, hostile 400, unknown 0");
    }

    private static String value(RelationProvider provider, String label) {
        return provider.lines().stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow()
            .value();
    }

    /** A source that answers what a test set and writes down each question. */
    private final class Scripted implements RelationSource {

        private final String name;
        private final Supplier<@Nullable Relation> answer;
        /** The state of the status; {@code null} makes the status throw. */
        @Nullable HookState state = HookState.ON;
        @Nullable String reason;
        Supplier<@Nullable String> friendless = () -> null;

        Scripted(String name, Supplier<@Nullable Relation> answer) {
            this.name = name;
            this.answer = answer;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public HookStatus status() {
            if (state == null) {
                throw new IllegalStateException("no status");
            }
            return new HookStatus(name, state, null, reason);
        }

        @Override
        public Relation between(LivingEntity actor, LivingEntity other) {
            asked.add(name);
            return answer.get();
        }

        @Override
        public @Nullable String friendless(LivingEntity actor) {
            return friendless.get();
        }
    }
}
