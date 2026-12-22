package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.taffy.platform.CooldownManager;

/**
 * The activations of one event that other plugins can still cancel after the trigger fired, in the order they
 * fired. Each fired activation keeps its OUTCOME effects here until the trigger settles the event once. Made by
 * {@link Pipeline#pending}. Not thread-safe: it belongs to the thread of its event. {@link #abandon} touches no
 * entity but a projectile the calling thread owns, so it may run while that thread ticks another region.
 */
public final class Pending {

    /** The note of an activation whose cooldown was given back. */
    static final String GIVEN_BACK = "The cooldown was given back.";

    /** The events each thread settled as cancelled by a cancel an activation claimed. */
    private static final ThreadLocal<Claimed> CLAIMED = ThreadLocal.withInitial(Claimed::new);

    /** How many events one thread settled as cancelled by a cancel an activation claimed, and who claimed the last. */
    private static final class Claimed {

        private long count;
        private String claimers = "";
    }

    /**
     * The cooldown a fired activation started.
     *
     * @param manager the cooldowns of the actor the cooldown was set on
     * @param key the binding
     * @param length the cooldown
     * @param started the clock of the pending, or {@link System#nanoTime()} for an activation without one, just
     *     before the cooldown was set, in nanoseconds
     */
    record Cooldown(CooldownManager manager, String key, Duration length, long started) {
    }

    /**
     * One activation of the event.
     *
     * @param actor the id of the actor, for the trace
     * @param trigger the id of the trigger
     * @param key the binding, as the trace of an open frame records it: {@code id#index#trigger}
     * @param outer the frame open when the event arrived, or {@code null}
     * @param activation the activation
     * @param ended the attempt when it ended before firing, or {@code null} when it fired
     * @param frame the frame of the fired activation, or {@code null} when it ended before firing
     * @param held the OUTCOME effects the fired activation keeps, in file order
     * @param cooldown the cooldown the fired activation started, or {@code null}; given back when the event ends
     *     cancelled or every effect of the activation reported that it changed nothing
     * @param claim the turn the activation took under the {@code per} option of its trigger, or {@code null}
     * @param nanos the time spent on it when the trigger fired
     */
    record Entry(UUID actor, String trigger, String key, Execution.@Nullable Frame outer, Activation activation,
                 @Nullable Attempt ended, Execution.@Nullable Frame frame, List<TypeUse> held,
                 @Nullable Cooldown cooldown, Turns.@Nullable Taken claim, long nanos) {
    }

    private final Pipeline pipeline;
    private final String event;
    private final LongSupplier nanos;
    private final List<Entry> entries = new ArrayList<>();
    private boolean settled;

    /**
     * @param pipeline traces, counts and runs the activations
     * @param event names the event in the trace, such as {@code hit}
     * @param nanos the clock of the cooldown refunds, in nanoseconds
     */
    Pending(Pipeline pipeline, String event, LongSupplier nanos) {
        this.pipeline = pipeline;
        this.event = event;
        this.nanos = nanos;
    }

    /** The clock of the cooldown refunds, in nanoseconds. */
    long now() {
        return nanos.getAsLong();
    }

    /** Adds an activation; refused once the event is settled. */
    void add(Entry entry) {
        if (settled) {
            throw new IllegalStateException("the " + event + " is settled");
        }
        entries.add(entry);
    }

    /** Whether no enchantment answered the event. */
    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /**
     * How many events the calling thread settled as cancelled while an activation that fired on them claimed the
     * cancel, as {@code damage_cancel} claims it. The count only grows, so reading it before and after a call tells
     * whether an event the call caused on this thread ended that way.
     */
    public static long claimedCancels() {
        return CLAIMED.get().count;
    }

    /**
     * The ids of the enchantments that claimed the cancel of the last event {@link #claimedCancels} counted on the
     * calling thread, joined by commas; empty before the first.
     */
    public static String lastClaimers() {
        return CLAIMED.get().claimers;
    }

    /**
     * Settles the event once; a second call, or one after {@link #abandon}, does nothing. Each activation that fired
     * runs the effects it keeps when the event was not cancelled, or when it claimed the cancel itself; the entity
     * its trigger struck is then asked about like any other. The others run nothing, give back a cooldown they
     * started and are traced as cancelled. On a cancelled event every activation that took a turn gives it back,
     * also one that the cooldown or the chance roll ended, except one that claimed the cancel itself. Every attempt is
     * traced and counted here, in the order the activations fired. A cancelled event whose cancel an activation that
     * fired claimed counts in {@link #claimedCancels}.
     *
     * @param cancelled whether the event is cancelled once every plugin handled it
     */
    public void settle(boolean cancelled) {
        if (settled) {
            return;
        }
        settled = true;
        String claimers = cancelled ? entries.stream()
            .filter(entry -> entry.ended() == null && entry.activation().claimsCancel())
            .map(entry -> entry.activation().enchantment()).distinct().collect(Collectors.joining(", ")) : "";
        String detail = "the " + event + " was cancelled" + (claimers.isEmpty() ? "" : " by " + claimers);
        if (!claimers.isEmpty()) {
            Claimed claimed = CLAIMED.get();
            claimed.count++;
            claimed.claimers = claimers;
        }
        for (Entry entry : entries) {
            Attempt ended = entry.ended();
            if (ended != null) {
                pipeline.record(entry, cancelled ? giveBack(entry, ended, true) : ended, entry.nanos());
            } else if (!cancelled) {
                pipeline.release(entry);
            } else if (entry.activation().claimsCancel()) {
                entry.activation().cancelStood();
                pipeline.release(entry);
            } else {
                drop(entry, detail, true);
            }
        }
    }

    /**
     * Settles an event whose outcome was never reported: no kept effect runs, the fired activations are traced as
     * cancelled and counted in {@link Pipeline#abandoned()}, and each gives back its cooldown only while less time
     * than the cooldown has passed since it was set. Every activation that took a turn gives it back while the
     * calling thread owns its projectile, and keeps it taken otherwise. It touches no other entity.
     */
    public void abandon() {
        if (settled) {
            return;
        }
        settled = true;
        for (Entry entry : entries) {
            Attempt ended = entry.ended();
            if (ended != null) {
                pipeline.record(entry, giveBack(entry, ended, false), entry.nanos());
            } else {
                pipeline.countAbandoned();
                drop(entry, "the outcome of the " + event + " was never reported", false);
            }
        }
    }

    /**
     * Ends a fired activation as cancelled, giving back its cooldown, always or only while less time than the
     * cooldown has passed since it was set, and its turn, on the thread of the event or only while the calling thread
     * owns the projectile.
     *
     * @param always whether the event was settled on its own thread rather than abandoned
     */
    private void drop(Entry entry, String detail, boolean always) {
        Cooldown cooldown = entry.cooldown();
        if (cooldown != null
            && (always || Duration.ofNanos(now() - cooldown.started()).compareTo(cooldown.length()) < 0)) {
            cooldown.manager().set(cooldown.key(), Duration.ZERO);
            entry.activation().note(GIVEN_BACK);
        }
        giveBack(entry, always);
        pipeline.record(entry, Pipeline.end(entry.activation(), Attempt.Outcome.CANCELLED, detail), entry.nanos());
    }

    /** {@code ended} with the note of the turn its activation gave back, or as it is when it gave none back. */
    private Attempt giveBack(Entry entry, Attempt ended, boolean owned) {
        if (!giveBack(entry, owned)) {
            return ended;
        }
        List<String> notes = new ArrayList<>(ended.notes());
        notes.add(Objects.requireNonNull(entry.claim(), "claim").note());
        return new Attempt(ended.millis(), ended.trigger(), ended.enchantment(), ended.level(), ended.outcome(),
            ended.detail(), notes);
    }

    /**
     * Gives back the turn the activation of {@code entry} took, notes it there and counts it.
     *
     * @param owned whether the calling thread is known to own the projectile; otherwise the projectile is asked
     * @return whether a turn was given back
     */
    private boolean giveBack(Entry entry, boolean owned) {
        Turns.Taken claim = entry.claim();
        if (claim == null || !owned && !claim.store().owned()) {
            return false;
        }
        claim.store().giveBack(claim.turn());
        entry.activation().note(claim.note());
        pipeline.countGivenBack();
        return true;
    }
}
