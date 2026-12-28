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
 * or NOT_VISIBLE counts as a failure without being asked. Sources may be added and removed while it is asked; each
 * call reads the sources once and asks those. Never throws. Thread-safe.
 */
public final class RelationProvider implements Relations {

    /** The states of a source that is there but cannot be used. */
    private static final Set<HookState> BROKEN = Set.of(HookState.FAILED, HookState.API_MISSING,
        HookState.NOT_VISIBLE);

    /** The sources in the order they are asked; an immutable list, replaced as a whole under {@link #lock}. */
    private volatile List<Entry> entries;
    private final Object lock = new Object();
    private final Clock clock;
    private final LongAdder[] calls = new LongAdder[Relation.values().length];

    /**
     * @param sources the sources, asked in this order
     * @param errors receives the first throw and the first unknown answer of each of {@code sources}, under
     *     {@code relations.<name>}
     * @param clock dates the last failure of a source, in its zone
     */
    public RelationProvider(List<RelationSource> sources, BiConsumer<String, Throwable> errors, Clock clock) {
        this.clock = clock;
        List<Entry> built = new ArrayList<>();
        for (RelationSource source : sources) {
            built.add(new Entry(source, new Failures(source.name(), errors)));
        }
        entries = List.copyOf(built);
        for (int index = 0; index < calls.length; index++) {
            calls[index] = new LongAdder();
        }
    }

    /**
     * Adds {@code source} after the others, unless a source of the same name, ignoring case under the root locale,
     * is there. Callable from any thread; a call that asks at the same time sees the list before or after, never a
     * part.
     *
     * @param errors receives the first throw and the first unknown answer of {@code source}, under
     *     {@code relations.<name>}, in place of the reporter of the constructor
     * @return whether it was added
     */
    public boolean add(RelationSource source, BiConsumer<String, Throwable> errors) {
        String name = source.name();
        String key = name.toLowerCase(Locale.ROOT);
        synchronized (lock) {
            List<Entry> now = entries;
            for (Entry entry : now) {
                if (entry.failures().name.toLowerCase(Locale.ROOT).equals(key)) {
                    return false;
                }
            }
            List<Entry> next = new ArrayList<>(now);
            next.add(new Entry(source, new Failures(name, errors)));
            entries = List.copyOf(next);
            return true;
        }
    }

    /**
     * Removes {@code source}. Callable from any thread, as {@link #add}.
     *
     * @return whether it was there
     */
    public boolean remove(RelationSource source) {
        synchronized (lock) {
            List<Entry> now = entries;
            List<Entry> next = new ArrayList<>(now.size());
            for (Entry entry : now) {
                if (entry.source() != source) {
                    next.add(entry);
                }
            }
            if (next.size() == now.size()) {
                return false;
            }
            entries = List.copyOf(next);
            return true;
        }
    }

    @Override
    public Relation between(LivingEntity actor, LivingEntity other) {
        if (actor.equals(other)) {
            return Relation.NEUTRAL;
        }
        List<Entry> now = entries;
        boolean failed = false;
        boolean hostile = false;
        for (int index = 0; index < now.size(); index++) {
            Entry entry = now.get(index);
            HookStatus status = status(entry);
            if (status == null || BROKEN.contains(status.state())) {
                failed = true;
                continue;
            }
            if (status.state() != HookState.ON) {
                continue;
            }
            Relation answer;
            try {
                answer = entry.source().between(actor, other);
            } catch (RuntimeException | LinkageError failure) {
                entry.failures().thrown(failure);
                failed = true;
                continue;
            }
            if (answer == Relation.FRIENDLY) {
                return count(Relation.FRIENDLY);
            }
            if (answer == null || answer == Relation.UNKNOWN) {
                entry.failures().unknown(answer == null ? "null" : "unknown");
                failed = true;
            } else if (answer == Relation.HOSTILE) {
                hostile = true;
            }
        }
        return count(failed ? Relation.UNKNOWN : hostile ? Relation.HOSTILE : Relation.NEUTRAL);
    }

    @Override
    public @Nullable String friendless(LivingEntity actor) {
        List<Entry> now = entries;
        List<String> clauses = new ArrayList<>();
        boolean any = false;
        for (int index = 0; index < now.size(); index++) {
            Entry entry = now.get(index);
            HookStatus status = status(entry);
            if (status == null || BROKEN.contains(status.state())) {
                return null;
            }
            if (status.state() != HookState.ON) {
                continue;
            }
            any = true;
            String clause;
            try {
                clause = entry.source().friendless(actor);
            } catch (RuntimeException | LinkageError failure) {
                entry.failures().thrown(failure);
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
        return statuses(entries);
    }

    /** The lines of the diagnostics section on relations. Callable from any thread. */
    public List<DiagnosticReport.Line> lines() {
        List<Entry> now = entries;
        List<DiagnosticReport.Line> lines = new ArrayList<>();
        List<HookStatus> statuses = statuses(now);
        for (int index = 0; index < now.size(); index++) {
            Failures failed = now.get(index).failures();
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

    private List<HookStatus> statuses(List<Entry> now) {
        List<HookStatus> statuses = new ArrayList<>();
        for (Entry entry : now) {
            HookStatus status = status(entry);
            statuses.add(status != null ? status : new HookStatus(entry.failures().name, HookState.FAILED, null,
                "Its status could not be read"));
        }
        return statuses;
    }

    private long calls(Relation relation) {
        return calls[relation.ordinal()].sum();
    }

    private Relation count(Relation relation) {
        calls[relation.ordinal()].increment();
        return relation;
    }

    /** The status of the source of {@code entry}, or {@code null} after it threw, which is counted. */
    private static @Nullable HookStatus status(Entry entry) {
        try {
            return entry.source().status();
        } catch (RuntimeException | LinkageError failure) {
            entry.failures().thrown(failure);
            return null;
        }
    }

    /** A source and its failures. */
    private record Entry(RelationSource source, Failures failures) {
    }

    /** The failures of one source. Thread-safe. */
    private final class Failures {

        private final String name;
        private final String source;
        private final BiConsumer<String, Throwable> errors;
        private final AtomicLong count = new AtomicLong();
        private final AtomicBoolean thrownReported = new AtomicBoolean();
        private final AtomicBoolean unknownReported = new AtomicBoolean();
        private volatile @Nullable String last;

        Failures(String name, BiConsumer<String, Throwable> errors) {
            this.name = name;
            this.source = "relations." + name.toLowerCase(Locale.ROOT).replace(' ', '-');
            this.errors = errors;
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
