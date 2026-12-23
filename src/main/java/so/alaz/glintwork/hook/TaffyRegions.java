package so.alaz.glintwork.hook;

import java.time.InstantSource;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.ServerTime;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.hooks.RegionProvider;
import so.alaz.taffy.platform.ErrorReports;

/**
 * The regions of WorldGuard through Taffy. Taffy answers a failed call with an allowing or empty result and reports
 * the failure; this class catches that report on the calling thread and answers {@link Answer#FAILED}, or
 * {@code null} for a lookup, instead. A hook that detection found broken while WorldGuard is installed and enabled
 * fails every build check and lookup in the same way. Thread-safe.
 */
public final class TaffyRegions implements RegionSource {

    /** The detection states of a WorldGuard that is there but cannot be used. */
    private static final Set<HookState> BROKEN = Set.of(HookState.FAILED, HookState.API_MISSING,
        HookState.NOT_VISIBLE);

    private final Detected<RegionProvider> detected;
    private final Failures failures;

    /**
     * @param detected WorldGuard as detection found it
     * @param failures records each failed call; it must receive the reports of the provider
     */
    TaffyRegions(Detected<RegionProvider> detected, Failures failures) {
        this.detected = detected;
        this.failures = failures;
    }

    /**
     * Detects WorldGuard.
     *
     * @param plugin the plugin that asks
     * @param errors receives a failed detection and the first failed call, each once
     */
    public static TaffyRegions worldGuard(Plugin plugin, BiConsumer<String, Throwable> errors) {
        return detect(reports -> RegionProvider.worldGuard(plugin, reports, true), errors);
    }

    /**
     * Runs {@code detection} with reports that go to {@code errors}, then sends every later report of the provider
     * to the failures of the returned regions.
     *
     * @param detection detects the provider, which reports its failures through the reports it is given
     * @param errors receives a failed detection and the first failed call, each once
     */
    static TaffyRegions detect(Function<ErrorReports, Detected<RegionProvider>> detection,
                               BiConsumer<String, Throwable> errors) {
        Failures failures = new Failures(errors, InstantSource.system(), ZoneId.systemDefault());
        ErrorReports reports = new ErrorReports();
        reports.install(errors);
        Detected<RegionProvider> detected = detection.apply(reports);
        reports.install(failures::record);
        return new TaffyRegions(detected, failures);
    }

    @Override
    public String name() {
        return detected.status().plugin();
    }

    @Override
    public HookStatus status() {
        HookStatus status = detected.status();
        String last = failures.last();
        if (last == null) {
            return status;
        }
        return new HookStatus(status.plugin(), HookState.FAILED, status.version(), "A region check threw " + last
            + ", so Glintwork denied what it asked about.");
    }

    @Override
    public long failures() {
        return failures.count();
    }

    @Override
    public @Nullable String lastFailure() {
        return failures.last();
    }

    @Override
    public Answer build(Player player, Location place) {
        RegionProvider provider = usable();
        if (provider == null) {
            return broken() ? Answer.FAILED : Answer.ABSTAIN;
        }
        Boolean allowed = call(() -> provider.canBuild(player, place));
        if (allowed == null) {
            return Answer.FAILED;
        }
        return allowed ? Answer.ALLOW : Answer.DENY;
    }

    /** Abstains: Taffy has no PvP query, and the probe lets WorldGuard answer through its damage listener. */
    @Override
    public Answer pvp(LivingEntity actor, LivingEntity target) {
        return Answer.ABSTAIN;
    }

    @Override
    public @Nullable List<String> regionsAt(Location place) {
        RegionProvider provider = usable();
        if (provider == null) {
            return broken() ? null : List.of();
        }
        return call(() -> provider.regionsAt(place));
    }

    /** The provider while WorldGuard is on and enabled, or {@code null}. */
    private @Nullable RegionProvider usable() {
        RegionProvider provider = detected.provider();
        HookState state = detected.status().state();
        return provider != null && state == HookState.ON && provider.available() ? provider : null;
    }

    private boolean broken() {
        return BROKEN.contains(detected.status().state());
    }

    /** The answer of {@code call}, or {@code null} when it failed. */
    private <T> @Nullable T call(Supplier<T> call) {
        failures.clear();
        T answer;
        try {
            answer = call.get();
        } catch (RuntimeException | LinkageError failure) {
            failures.record("hook.worldguard", failure);
            failures.take();
            return null;
        }
        return failures.take() ? null : answer;
    }

    /**
     * The failed calls of the provider. A report marks the call on the reporting thread as failed; the first one is
     * passed on. Thread-safe.
     */
    static final class Failures {

        private final ThreadLocal<Boolean> failed = ThreadLocal.withInitial(() -> false);
        private final AtomicLong count = new AtomicLong();
        private final AtomicBoolean passed = new AtomicBoolean();
        private final BiConsumer<String, Throwable> errors;
        private final InstantSource clock;
        private final ZoneId zone;
        private volatile @Nullable String last;

        /**
         * @param errors receives the first failure
         * @param clock dates the last failure
         * @param zone the time zone the date of the last failure is given in
         */
        Failures(BiConsumer<String, Throwable> errors, InstantSource clock, ZoneId zone) {
            this.errors = errors;
            this.clock = clock;
            this.zone = zone;
        }

        /** Records a failure of a call made on the calling thread. */
        void record(String source, Throwable error) {
            failed.set(true);
            count.incrementAndGet();
            last = error.getClass().getSimpleName() + " at " + ServerTime.text(clock.instant(), zone);
            if (passed.compareAndSet(false, true)) {
                errors.accept(source, error);
            }
        }

        void clear() {
            failed.set(false);
        }

        /** Whether a failure was recorded on the calling thread since {@link #clear()}, and clears it. */
        boolean take() {
            boolean was = failed.get();
            failed.set(false);
            return was;
        }

        long count() {
            return count.get();
        }

        @Nullable String last() {
            return last;
        }
    }
}
