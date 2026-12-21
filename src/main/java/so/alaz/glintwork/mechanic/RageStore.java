package so.alaz.glintwork.mechanic;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import org.jetbrains.annotations.Nullable;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * The rage of each holder of the effect {@code rage}: the hits that built it, when it runs out and which damage to the
 * holder ends it. A rage runs out its idle time after the hit that last raised it. The first call that finds a rage
 * that ran out drops it, and a new holder sweeps out every rage that ran out once {@value #SWEEP} holders are kept, so
 * a rage that ran out counts as ended after idle time whichever call drops it. Nothing is kept across a restart. Safe
 * to use from any thread; the rage of a holder is raised and ended on the thread that owns the holder.
 */
public final class RageStore {

    /** The number of holders kept from which a new holder sweeps out the rages that ran out. */
    static final int SWEEP = 256;

    /**
     * The rage of one holder.
     *
     * @param hits the hits that built it, 1 or more
     * @param until when it runs out, on the clock of the store
     * @param display where the hit that last raised it shows rage, such as {@code action_bar}
     * @param reset which damage to the holder ends it: {@code attacked}, damage another entity deals, or {@code any}
     */
    public record Stack(int hits, long until, String display, String reset) {
    }

    private final Map<UUID, Stack> stacks = new ConcurrentHashMap<>();
    private final LongSupplier nanos;
    private final LongAdder built = new LongAdder();
    private final LongAdder stronger = new LongAdder();
    private final LongAdder leftAlone = new LongAdder();
    private final LongAdder unharmed = new LongAdder();
    private final LongAdder damaged = new LongAdder();
    private final LongAdder ranOut = new LongAdder();
    private final LongAdder ended = new LongAdder();

    /** @param nanos the clock, in nanoseconds from any fixed point */
    public RageStore(LongSupplier nanos) {
        this.nanos = nanos;
    }

    /** The hits that built the rage of {@code holder}, 0 when it has none or it ran out. */
    public int hits(UUID holder) {
        Stack stack = live(holder, nanos.getAsLong());
        return stack == null ? 0 : stack.hits();
    }

    /** How long the rage of {@code holder} lasts, zero when it has none or it ran out. */
    public Duration left(UUID holder) {
        long now = nanos.getAsLong();
        Stack stack = live(holder, now);
        return stack == null ? Duration.ZERO : Duration.ofNanos(stack.until() - now);
    }

    /**
     * Counts one more hit for the rage of {@code holder}, up to {@code most}, and starts its idle time again. A rage
     * that ran out starts again at one hit, and a rage that already counts more than {@code most} keeps its hits.
     *
     * @param most the most hits that build rage, 1 or more
     * @param idle how long the rage lasts after this hit
     * @param display where this hit shows rage
     * @param reset which damage to the holder ends the rage after this hit: {@code attacked} or {@code any}
     * @return the rage after the hit
     */
    public Stack raise(UUID holder, int most, Duration idle, String display, String reset) {
        long now = nanos.getAsLong();
        if (stacks.size() >= SWEEP && !stacks.containsKey(holder)) {
            sweep(now);
        }
        built.increment();
        return stacks.compute(holder, (id, before) -> {
            int hits = 0;
            if (before != null && ran(before, now)) {
                ranOut.increment();
            } else if (before != null) {
                hits = before.hits();
            }
            return new Stack(Math.max(hits, Math.min(hits + 1, most)), now + idle.toNanos(), display, reset);
        });
    }

    /** Counts a hit that stood, hurt a foe and that rage made stronger. */
    public void stronger() {
        stronger.increment();
    }

    /** Counts a hit on an entity that is no foe, which rage left alone. */
    public void leftAlone() {
        leftAlone.increment();
    }

    /** Counts a hit on a foe that took neither health nor absorption, which built no rage. */
    public void unharmed() {
        unharmed.increment();
    }

    /**
     * Ends the rage of {@code holder} for damage that took health or absorption from it, when the rage ends on that
     * damage: any damage under {@code reset: any}, and under {@code reset: attacked} only damage another entity dealt.
     *
     * @param byEntity whether an entity other than {@code holder} caused the damage
     * @return the rage that ended, or {@code null} when it had none, it ran out or it does not end on this damage
     */
    public @Nullable Stack hurt(UUID holder, boolean byEntity) {
        Stack stack = live(holder, nanos.getAsLong());
        if (stack == null || !(byEntity || Rage.ANY.equals(stack.reset())) || !stacks.remove(holder, stack)) {
            return null;
        }
        damaged.increment();
        return stack;
    }

    /**
     * Ends the rage of {@code holder}, as on its death or a change of world.
     *
     * @return the rage that ended, or {@code null} when it had none or it ran out
     */
    public @Nullable Stack end(UUID holder) {
        return drop(holder);
    }

    /** Drops the rage of {@code holder}, as when it leaves the server or is removed. */
    public void forget(UUID holder) {
        drop(holder);
    }

    /** Drops every rage, as when the plugin stops. */
    public void clear() {
        stacks.clear();
    }

    /** Whether a rage of {@code holder} is kept, whether it ran out or not. */
    public boolean holds(UUID holder) {
        return stacks.containsKey(holder);
    }

    /**
     * The lines of the diagnostics on rage. The rages that ran out are swept out first.
     *
     * @param bars the number of rage bars shown
     */
    public List<DiagnosticReport.Line> lines(IntSupplier bars) {
        sweep(nanos.getAsLong());
        return List.of(
            new DiagnosticReport.Line("Holders with rage", Integer.toString(stacks.size())),
            new DiagnosticReport.Line("Hits that built rage", Long.toString(built.sum())),
            new DiagnosticReport.Line("Hits rage made stronger", Long.toString(stronger.sum())),
            new DiagnosticReport.Line("Hits rage left alone", Long.toString(leftAlone.sum())),
            new DiagnosticReport.Line("Hits that dealt no damage", Long.toString(unharmed.sum())),
            new DiagnosticReport.Line("Rage ended by damage", Long.toString(damaged.sum())),
            new DiagnosticReport.Line("Rage ended after idle time", Long.toString(ranOut.sum())),
            new DiagnosticReport.Line("Rage ended by death, world change or leaving", Long.toString(ended.sum())),
            new DiagnosticReport.Line("Rage bars shown", Integer.toString(bars.getAsInt())));
    }

    /** Removes the rage of {@code holder} and counts how it ended; gives it when it had not run out. */
    private @Nullable Stack drop(UUID holder) {
        Stack stack = stacks.remove(holder);
        if (stack == null) {
            return null;
        }
        if (ran(stack, nanos.getAsLong())) {
            ranOut.increment();
            return null;
        }
        ended.increment();
        return stack;
    }

    /** The rage of {@code holder} at {@code now}, or {@code null}; drops and counts one that ran out. */
    private @Nullable Stack live(UUID holder, long now) {
        Stack stack = stacks.get(holder);
        if (stack == null || !ran(stack, now)) {
            return stack;
        }
        if (stacks.remove(holder, stack)) {
            ranOut.increment();
        }
        return null;
    }

    /** Drops and counts every rage that ran out at {@code now}. */
    private void sweep(long now) {
        for (Map.Entry<UUID, Stack> entry : stacks.entrySet()) {
            if (ran(entry.getValue(), now) && stacks.remove(entry.getKey(), entry.getValue())) {
                ranOut.increment();
            }
        }
    }

    /** Whether {@code stack} ran out at {@code now}. */
    private static boolean ran(Stack stack, long now) {
        return stack.until() - now <= 0;
    }
}
