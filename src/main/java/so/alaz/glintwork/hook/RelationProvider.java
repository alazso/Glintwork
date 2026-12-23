package so.alaz.glintwork.hook;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.BiConsumer;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.ServerTime;
import so.alaz.glintwork.engine.Relations;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Combines relation sources: a source that says friendly wins; otherwise a failure makes the answer unknown, then
 * a source that says hostile wins, and otherwise the pair is neutral. A source whose status is FAILED, API_MISSING
 * or NOT_VISIBLE counts as a failure without being asked. Never throws. Thread-safe.
 */
public final class RelationProvider implements Relations {

    /** The states of a source that is there but cannot be used. */
    private static final Set<HookState> BROKEN = Set.of(HookState.FAILED, HookState.API_MISSING,
        HookState.NOT_VISIBLE);

    private final List<RelationSource> sources;
    private final List<Failures> failures = new ArrayList<>();
    private final BiConsumer<String, Throwable> errors;
    private final Clock clock;
    private final LongAdder[] calls = new LongAdder[Relation.values().length];

    /**
     * @param sources the sources, asked in this order
     * @param errors receives the first throw and the first unknown answer of each source, under
     *     {@code relations.<name>}
     * @param clock dates the last failure of a source, in its zone
     */
    public RelationProvider(List<RelationSource> sources, BiConsumer<String, Throwable> errors, Clock clock) {
        this.sources = List.copyOf(sources);
        this.errors = errors;
        this.clock = clock;
        for (RelationSource source : this.sources) {
            failures.add(new Failures(source.name()));
        }
        for (int index = 0; index < calls.length; index++) {
            calls[index] = new LongAdder();
        }
    }

    @Override
    public Relation between(LivingEntity actor, LivingEntity other) {
        if (actor.equals(other)) {
            return Relation.NEUTRAL;
        }
        boolean failed = false;
        boolean hostile = false;
        for (int index = 0; index < sources.size(); index++) {
            HookStatus status = status(index);
            if (status == null || BROKEN.contains(status.state())) {
                failed = true;
                continue;
            }
            if (status.state() != HookState.ON) {
                continue;
            }
            Relation answer;
            try {
                answer = sources.get(index).between(actor, other);
            } catch (RuntimeException | LinkageError failure) {
                failures.get(index).thrown(failure);
                failed = true;
                continue;
            }
            if (answer == Relation.FRIENDLY) {
                return count(Relation.FRIENDLY);
            }
            if (answer == null || answer == Relation.UNKNOWN) {
                failures.get(index).unknown(answer == null ? "null" : "unknown");
                failed = true;
            } else if (answer == Relation.HOSTILE) {
                hostile = true;
            }
        }
        return count(failed ? Relation.UNKNOWN : hostile ? Relation.HOSTILE : Relation.NEUTRAL);
    }

    @Override
    public @Nullable String friendless(LivingEntity actor) {
        List<String> clauses = new ArrayList<>();
        boolean any = false;
        for (int index = 0; index < sources.size(); index++) {
            HookStatus status = status(index);
            if (status == null || BROKEN.contains(status.state())) {
                return null;
            }
            if (status.state() != HookState.ON) {
                continue;
            }
            any = true;
            String clause;
            try {
                clause = sources.get(index).friendless(actor);
            } catch (RuntimeException | LinkageError failure) {
                failures.get(index).thrown(failure);
                return null;
            }
            if (clause == null) {
                return null;
            }
            clauses.add(clause);
        }
        return any ? String.join("; ", clauses) : NO_SOURCE;
    }

    /** The status of each source, in order, for the startup log. */
    public List<HookStatus> statuses() {
        List<HookStatus> statuses = new ArrayList<>();
        for (int index = 0; index < sources.size(); index++) {
            HookStatus status = status(index);
            statuses.add(status != null ? status : new HookStatus(sources.get(index).name(), HookState.FAILED, null,
                "Its status could not be read"));
        }
        return statuses;
    }

    /** The lines of the diagnostics section on relations. Callable from any thread. */
    public List<DiagnosticReport.Line> lines() {
        List<DiagnosticReport.Line> lines = new ArrayList<>();
        List<HookStatus> statuses = statuses();
        for (int index = 0; index < sources.size(); index++) {
            Failures failed = failures.get(index);
            lines.add(DiagnosticReport.Line.redacted("Source", statuses.get(index).line()));
            String last = failed.last;
            lines.add(new DiagnosticReport.Line(failed.name + " failures",
                last == null ? Long.toString(failed.count.get()) : failed.count.get() + ", last " + last));
        }
        lines.add(new DiagnosticReport.Line("Relation calls", "friendly " + calls(Relation.FRIENDLY) + ", neutral "
            + calls(Relation.NEUTRAL) + ", hostile " + calls(Relation.HOSTILE) + ", unknown "
            + calls(Relation.UNKNOWN)));
        return lines;
    }

    private long calls(Relation relation) {
        return calls[relation.ordinal()].sum();
    }

    private Relation count(Relation relation) {
        calls[relation.ordinal()].increment();
        return relation;
    }

    /** The status of the source at {@code index}, or {@code null} after it threw, which is counted. */
    private @Nullable HookStatus status(int index) {
        try {
            return sources.get(index).status();
        } catch (RuntimeException | LinkageError failure) {
            failures.get(index).thrown(failure);
            return null;
        }
    }

    /** The failures of one source. Thread-safe. */
    private final class Failures {

        private final String name;
        private final String source;
        private final AtomicLong count = new AtomicLong();
        private final AtomicBoolean thrownReported = new AtomicBoolean();
        private final AtomicBoolean unknownReported = new AtomicBoolean();
        private volatile @Nullable String last;

        Failures(String name) {
            this.name = name;
            this.source = "relations." + name.toLowerCase(Locale.ROOT).replace(' ', '-');
        }

        void thrown(Throwable failure) {
            count.incrementAndGet();
            last = failure.getClass().getSimpleName() + " at " + ServerTime.text(clock.instant(), clock.getZone());
            if (thrownReported.compareAndSet(false, true)) {
                errors.accept(source, failure);
            }
        }

        void unknown(String word) {
            count.incrementAndGet();
            last = "an unknown answer at " + ServerTime.text(clock.instant(), clock.getZone());
            if (unknownReported.compareAndSet(false, true)) {
                errors.accept(source, new IllegalStateException(name + " answered " + word));
            }
        }
    }
}
