package so.alaz.glintwork.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.papermc.paper.plugin.configuration.PluginMeta;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.api.relation.Relation;
import so.alaz.glintwork.api.relation.SourceState;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.hook.RelationProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.platform.DiagnosticReport;

class ApiRelationSourceTest {

    private static final Instant NOW = Instant.parse("2026-12-28T10:00:00Z");

    private final Player alex = Fakes.player("Alex");
    private final Player sam = Fakes.player("Sam");
    private final Plugin owner = owner();
    private final ScriptedSource parties = new ScriptedSource("Parties", Relation.NEUTRAL);
    private final ApiRelationSource adapter = new ApiRelationSource(owner, parties, "Parties");
    /** What the provider reported, each as the key and the failure. */
    private final List<String> reported = new ArrayList<>();
    private final List<Throwable> failures = new ArrayList<>();
    /** Scoreboard teams, which see every pair as neutral, and then the source of the API. */
    private final RelationProvider provider = provider();

    private static Plugin owner() {
        Plugin owner = mock(Plugin.class);
        PluginMeta meta = mock(PluginMeta.class);
        when(owner.getName()).thenReturn("PartyPlugin");
        when(owner.getPluginMeta()).thenReturn(meta);
        when(meta.getVersion()).thenReturn("2.1.0");
        return owner;
    }

    private RelationProvider provider() {
        RelationProvider built = new RelationProvider(List.of(new Teams()), (key, error) -> {
            throw new AssertionError("scoreboard teams reported " + key, error);
        }, Clock.fixed(NOW, ZoneOffset.UTC));
        assertThat(built.add(adapter, (key, error) -> {
            reported.add(key);
            failures.add(error);
        })).isTrue();
        return built;
    }

    private String failuresLine() {
        return provider.lines().stream().filter(line -> line.label().equals("Parties failures")).findFirst()
            .orElseThrow().value();
    }

    @Test
    void theStatesOfASourceAreHookStatesThatNameItsPlugin() {
        HookStatus on = adapter.status();

        assertThat(on).isEqualTo(new HookStatus("Parties", HookState.ON, "2.1.0", "Registered by PartyPlugin."));
        assertThat(adapter.status()).isSameAs(on);
        assertThat(adapter.name()).isEqualTo("Parties");

        parties.state = () -> SourceState.OFF;
        HookStatus off = adapter.status();
        assertThat(off).isEqualTo(new HookStatus("Parties", HookState.SWITCHED_OFF, "2.1.0",
            "Registered by PartyPlugin."));
        assertThat(adapter.status()).isSameAs(off);

        parties.state = () -> SourceState.FAILED;
        HookStatus failed = adapter.status();
        assertThat(failed).isEqualTo(new HookStatus("Parties", HookState.FAILED, "2.1.0",
            "Registered by PartyPlugin."));
        assertThat(adapter.status()).isSameAs(failed);
        parties.state = () -> null;
        assertThat(adapter.status()).isSameAs(failed);

        verify(owner, times(1)).getPluginMeta();
        assertThat(parties.names).hasValue(0);
        assertThat(provider.lines().get(2)).isEqualTo(DiagnosticReport.Line.redacted("Source", failed.line()));
    }

    @Test
    void eachAnswerOfTheSourceIsTheRelationOfTheSameNameAndItsReasonPassesThrough() {
        for (Relation answer : Relation.values()) {
            parties.answer = () -> answer;
            assertThat(adapter.between(alex, sam)).isEqualTo(Relations.Relation.valueOf(answer.name()));
        }
        parties.answer = () -> Relation.FRIENDLY;
        assertThat(provider.between(alex, sam)).isEqualTo(Relations.Relation.FRIENDLY);
        parties.answer = () -> Relation.HOSTILE;
        assertThat(provider.between(alex, sam)).isEqualTo(Relations.Relation.HOSTILE);
        assertThat(parties.asked).containsExactly("Alex Sam", "Alex Sam", "Alex Sam", "Alex Sam", "Alex Sam");

        parties.reason = () -> "Alex is in no party";
        assertThat(provider.friendless(alex)).isEqualTo("the player is on no scoreboard team; Alex is in no party");
        parties.reason = () -> null;
        assertThat(provider.friendless(alex)).isNull();

        parties.state = () -> SourceState.OFF;
        parties.reason = () -> "Alex is in no party";
        assertThat(provider.between(alex, sam)).isEqualTo(Relations.Relation.NEUTRAL);
        assertThat(provider.friendless(alex)).isEqualTo("the player is on no scoreboard team");
        assertThat(parties.asked).hasSize(5);
        assertThat(reported).isEmpty();
    }

    @Test
    void aSourceThatThrowsOrAnswersNullFailsAndThePairIsUnknown() {
        IllegalStateException down = new IllegalStateException("down");
        parties.answer = () -> {
            throw down;
        };

        assertThat(provider.between(alex, sam)).isEqualTo(Relations.Relation.UNKNOWN);
        assertThat(provider.between(sam, alex)).isEqualTo(Relations.Relation.UNKNOWN);
        assertThat(reported).containsExactly("relations.parties");
        assertThat(failures.getFirst()).isSameAs(down);
        assertThat(failuresLine()).isEqualTo("2, last IllegalStateException at 2026-12-28 10:00:00 +00:00");

        parties.answer = () -> null;

        assertThat(provider.between(alex, sam)).isEqualTo(Relations.Relation.UNKNOWN);
        assertThat(reported).containsExactly("relations.parties", "relations.parties");
        assertThat(failures.getLast()).hasMessage("Parties answered null");
        assertThat(failuresLine()).isEqualTo("3, last an unknown answer at 2026-12-28 10:00:00 +00:00");

        parties.answer = () -> Relation.FRIENDLY;
        parties.state = () -> SourceState.FAILED;
        parties.asked.clear();

        assertThat(provider.between(alex, sam)).isEqualTo(Relations.Relation.UNKNOWN);
        assertThat(provider.friendless(alex)).isNull();
        assertThat(parties.asked).isEmpty();
        assertThat(failuresLine()).startsWith("3, ");
    }

    @Test
    void anyThrowableButAVirtualMachineErrorReachesTheProviderAsACountedFailure() {
        AssertionError assertion = new AssertionError("broken");
        IOException checked = new IOException("disk");
        parties.answer = () -> {
            throw assertion;
        };
        assertThat(provider.between(alex, sam)).isEqualTo(Relations.Relation.UNKNOWN);
        parties.answer = () -> {
            throw ScriptedSource.<RuntimeException>sneaky(checked);
        };
        assertThat(provider.between(alex, sam)).isEqualTo(Relations.Relation.UNKNOWN);
        assertThat(failuresLine()).startsWith("2, last IllegalStateException");

        parties.answer = () -> Relation.FRIENDLY;
        parties.state = () -> {
            throw assertion;
        };
        assertThat(provider.between(alex, sam)).isEqualTo(Relations.Relation.UNKNOWN);
        assertThat(provider.statuses().get(1).state()).isEqualTo(HookState.FAILED);
        parties.state = () -> SourceState.ON;
        parties.reason = () -> {
            throw ScriptedSource.<RuntimeException>sneaky(checked);
        };
        assertThat(provider.friendless(alex)).isNull();
        assertThat(failuresLine()).startsWith("5, last IllegalStateException");

        assertThat(reported).containsExactly("relations.parties");
        assertThat(failures.getFirst()).isInstanceOf(IllegalStateException.class).hasCause(assertion)
            .hasMessage("Parties threw java.lang.AssertionError: broken");
        parties.answer = () -> {
            throw assertion;
        };
        assertThatThrownBy(() -> adapter.between(alex, sam)).isInstanceOf(IllegalStateException.class)
            .hasCause(assertion);
        assertThatThrownBy(() -> adapter.friendless(alex)).isInstanceOf(IllegalStateException.class)
            .hasCause(checked);
        parties.state = () -> {
            throw ScriptedSource.<RuntimeException>sneaky(checked);
        };
        assertThatThrownBy(adapter::status).isInstanceOf(IllegalStateException.class).hasCause(checked);

        OutOfMemoryError memory = new OutOfMemoryError("full");
        LinkageError linkage = new NoClassDefFoundError("so/alaz/Party");
        parties.state = () -> SourceState.ON;
        parties.answer = () -> {
            throw memory;
        };
        assertThatThrownBy(() -> provider.between(alex, sam)).isSameAs(memory);
        parties.answer = () -> {
            throw linkage;
        };
        assertThatThrownBy(() -> adapter.between(alex, sam)).isSameAs(linkage);
        assertThat(provider.between(alex, sam)).isEqualTo(Relations.Relation.UNKNOWN);
        assertThat(failuresLine()).startsWith("6, last NoClassDefFoundError");
    }

    /** Scoreboard teams that see every pair as neutral and every player on no team. */
    private static final class Teams implements so.alaz.glintwork.hook.RelationSource {

        @Override
        public String name() {
            return "Scoreboard teams";
        }

        @Override
        public HookStatus status() {
            return new HookStatus("Scoreboard teams", HookState.ON, null, "Every team makes friends");
        }

        @Override
        public Relations.Relation between(LivingEntity actor, LivingEntity other) {
            return Relations.Relation.NEUTRAL;
        }

        @Override
        public @Nullable String friendless(LivingEntity actor) {
            return "the player is on no scoreboard team";
        }
    }
}
