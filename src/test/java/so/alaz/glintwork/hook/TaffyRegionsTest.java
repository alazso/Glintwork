package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.hook.RegionSource.Answer;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.hooks.RegionProvider;
import so.alaz.taffy.platform.ErrorReports;

@ExtendWith(InlineMocks.class)
class TaffyRegionsTest {

    private final Player player = Fakes.player("player");
    private final Location place = new Location(null, 1, 64, 1);
    private final List<String> reported = new ArrayList<>();
    private final TaffyRegions.Failures failures = new TaffyRegions.Failures(
        (source, error) -> reported.add(source + " " + error.getClass().getSimpleName()),
        InstantSource.fixed(Instant.parse("2026-12-17T10:00:00Z")), ZoneId.of("America/Los_Angeles"));
    private final ScriptedProvider provider = new ScriptedProvider();

    private TaffyRegions on() {
        return new TaffyRegions(new Detected<>(new HookStatus("WorldGuard", HookState.ON, "7.0.13", null), provider),
            failures);
    }

    private TaffyRegions off(HookState state) {
        return new TaffyRegions(new Detected<>(new HookStatus("WorldGuard", state, null, null), null), failures);
    }

    @ParameterizedTest
    @EnumSource(value = HookState.class, names = {"NOT_INSTALLED", "SWITCHED_OFF", "NOT_ENABLED", "NOT_REGISTERED"})
    void aWorldGuardThatIsAbsentOrOffAbstains(HookState state) {
        TaffyRegions regions = off(state);

        assertThat(regions.build(player, place)).isEqualTo(Answer.ABSTAIN);
        assertThat(regions.pvp(player, player)).isEqualTo(Answer.ABSTAIN);
        assertThat(regions.regionsAt(place)).isEmpty();
        assertThat(regions.status().state()).isEqualTo(state);
        assertThat(regions.name()).isEqualTo("WorldGuard");
    }

    @Test
    void anOnWorldGuardThatIsNotAvailableAbstains() {
        provider.available = false;

        assertThat(on().build(player, place)).isEqualTo(Answer.ABSTAIN);
        assertThat(on().regionsAt(place)).isEmpty();
        assertThat(provider.calls).isZero();
    }

    @ParameterizedTest
    @EnumSource(value = HookState.class, names = {"FAILED", "API_MISSING", "NOT_VISIBLE"})
    void aWorldGuardThatIsThereButBrokenFailsEveryCheck(HookState state) {
        TaffyRegions regions = off(state);

        assertThat(regions.build(player, place)).isEqualTo(Answer.FAILED);
        assertThat(regions.regionsAt(place)).isNull();
        assertThat(regions.pvp(player, player)).isEqualTo(Answer.ABSTAIN);
    }

    @Test
    void theBuildCheckAndTheLookupAnswerWhatWorldGuardSays() {
        TaffyRegions regions = on();
        assertThat(regions.build(player, place)).isEqualTo(Answer.ALLOW);
        provider.build = false;
        assertThat(regions.build(player, place)).isEqualTo(Answer.DENY);
        assertThat(regions.pvp(player, player)).isEqualTo(Answer.ABSTAIN);
        provider.regions = List.of("spawn");
        assertThat(regions.regionsAt(place)).containsExactly("spawn");
        assertThat(regions.failures()).isZero();
        assertThat(regions.lastFailure()).isNull();
        assertThat(regions.status()).isEqualTo(new HookStatus("WorldGuard", HookState.ON, "7.0.13", null));
    }

    @Test
    void aReportedFailureFailsTheCallThatMadeItAndNotTheNext() {
        TaffyRegions regions = on();
        provider.reportNext = true;
        assertThat(regions.build(player, place)).isEqualTo(Answer.FAILED);
        assertThat(regions.build(player, place)).isEqualTo(Answer.ALLOW);
        provider.reportNext = true;
        assertThat(regions.regionsAt(place)).isNull();
        assertThat(regions.regionsAt(place)).isEmpty();

        assertThat(regions.failures()).isEqualTo(2);
        assertThat(reported).containsExactly("hook.worldguard IllegalStateException");
        assertThat(regions.lastFailure()).isEqualTo("IllegalStateException at 2026-12-17 02:00:00 -08:00");
        assertThat(regions.status()).isEqualTo(new HookStatus("WorldGuard", HookState.FAILED, "7.0.13",
            "A region check threw IllegalStateException at 2026-12-17 02:00:00 -08:00, so Glintwork denied what it"
                + " asked about."));
    }

    @Test
    void aFailureThrownOutOfTheProviderFailsTheCall() {
        TaffyRegions regions = on();
        provider.thrown = new IllegalArgumentException("bad world");
        assertThat(regions.build(player, place)).isEqualTo(Answer.FAILED);
        provider.thrown = new NoSuchMethodError("canBuild");
        assertThat(regions.regionsAt(place)).isNull();
        provider.thrown = null;
        assertThat(regions.build(player, place)).isEqualTo(Answer.ALLOW);

        assertThat(regions.failures()).isEqualTo(2);
        assertThat(reported).containsExactly("hook.worldguard IllegalArgumentException");
        assertThat(regions.lastFailure()).startsWith("NoSuchMethodError");
    }

    @Test
    void withoutARegionPluginEveryQuestionAbstains() {
        RegionSource none = RegionSource.NONE;

        assertThat(none.name()).isEqualTo("Regions");
        assertThat(none.status()).isEqualTo(new HookStatus("Regions", HookState.SWITCHED_OFF, null, null));
        assertThat(none.failures()).isZero();
        assertThat(none.lastFailure()).isNull();
        assertThat(none.build(player, place)).isEqualTo(Answer.ABSTAIN);
        assertThat(none.pvp(player, player)).isEqualTo(Answer.ABSTAIN);
        assertThat(none.regionsAt(place)).isEmpty();
    }

    @Test
    void detectingOnAServerWithoutWorldGuardFindsItNotInstalled() {
        PluginManager plugins = mock(PluginManager.class);
        Server server = mock(Server.class);
        when(server.getPluginManager()).thenReturn(plugins);
        Plugin plugin = mock(Plugin.class);
        when(plugin.getServer()).thenReturn(server);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("TaffyRegionsTest"));

        TaffyRegions regions = TaffyRegions.worldGuard(plugin, (source, error) -> reported.add(source));

        assertThat(regions.status()).isEqualTo(new HookStatus("WorldGuard", HookState.NOT_INSTALLED, null, null));
        assertThat(regions.build(player, place)).isEqualTo(Answer.ABSTAIN);
        assertThat(reported).isEmpty();
    }

    @Test
    void aReportDuringDetectionIsPassedOnAndAReportDuringACallFailsIt() {
        TaffyRegions regions = TaffyRegions.detect(reports -> {
            reports.report("hook.worldguard", new IllegalArgumentException("detection"));
            provider.reports = reports;
            return new Detected<>(new HookStatus("WorldGuard", HookState.ON, "7.0.13", null), provider);
        }, (source, error) -> reported.add(source + " " + error.getClass().getSimpleName()));

        assertThat(reported).containsExactly("hook.worldguard IllegalArgumentException");
        assertThat(regions.failures()).isZero();
        assertThat(regions.build(player, place)).isEqualTo(Answer.ALLOW);

        provider.reportNext = true;
        assertThat(regions.build(player, place)).isEqualTo(Answer.FAILED);
        provider.reportNext = true;
        assertThat(regions.regionsAt(place)).isNull();
        assertThat(regions.failures()).isEqualTo(2);
        assertThat(regions.status().state()).isEqualTo(HookState.FAILED);
        assertThat(reported).containsExactly("hook.worldguard IllegalArgumentException",
            "hook.worldguard IllegalStateException");
    }

    /**
     * A region provider that answers what a test set, and reports or throws on request. A report goes through the
     * reports it was given at detection, or straight to the failures of the test without them.
     */
    private final class ScriptedProvider implements RegionProvider {

        boolean available = true;
        boolean build = true;
        List<String> regions = List.of();
        boolean reportNext;
        @Nullable Throwable thrown;
        @Nullable ErrorReports reports;
        int calls;

        private void fail() {
            calls++;
            if (thrown instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (thrown instanceof Error error) {
                throw error;
            }
            if (reportNext) {
                reportNext = false;
                IllegalStateException failure = new IllegalStateException("region data");
                if (reports != null) {
                    reports.report("hook.worldguard", failure);
                } else {
                    failures.record("hook.worldguard", failure);
                }
            }
        }

        @Override
        public boolean available() {
            return available;
        }

        @Override
        public List<String> regionsAt(Location location) {
            fail();
            return regions;
        }

        @Override
        public boolean canBuild(Player player, Location location) {
            fail();
            return build;
        }
    }
}
