package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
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
 * entity, so it may run while that thread ticks another region.
 */
public final class Pending {

    /** The note of an activation whose cooldown was given back. */
    static final String GIVEN_BACK = "The cooldown was given back.";

    /**
     * The cooldown a fired activation started.
     *
     * @param manager the cooldowns of the actor the cooldown was set on
     * @param key the binding
     * @param length the cooldown
     * @param started the clock of the pending just before the cooldown was set, in nanoseconds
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
     * @param cooldown the cooldown the fired activation started, or {@code null}
     * @param nanos the time spent on it when the trigger fired
     */
    record Entry(UUID actor, String trigger, String key, Execution.@Nullable Frame outer, Activation activation,
                 @Nullable Attempt ended, Execution.@Nullable Frame frame, List<TypeUse> held,
                 @Nullable Cooldown cooldown, long nanos) {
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
     * Settles the event once; a second call, or one after {@link #abandon}, does nothing. Each activation that fired
     * runs the effects it keeps when the event was not cancelled, or when it claimed the cancel itself; the entity
     * its trigger struck is then asked about like any other. The others run nothing, give back a cooldown they
     * started and are traced as cancelled. Every attempt is traced and counted here, in the order the activations
     * fired.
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
        for (Entry entry : entries) {
            Attempt ended = entry.ended();
            if (ended != null) {
                pipeline.record(entry, ended, entry.nanos());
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
     * than the cooldown has passed since it was set. It touches no entity.
     */
    public void abandon() {
        if (settled) {
            return;
        }
        settled = true;
        for (Entry entry : entries) {
            Attempt ended = entry.ended();
            if (ended != null) {
                pipeline.record(entry, ended, entry.nanos());
            } else {
                pipeline.countAbandoned();
                drop(entry, "the outcome of the " + event + " was never reported", false);
            }
        }
    }

    private void drop(Entry entry, String detail, boolean always) {
        Cooldown cooldown = entry.cooldown();
        if (cooldown != null
            && (always || Duration.ofNanos(now() - cooldown.started()).compareTo(cooldown.length()) < 0)) {
            cooldown.manager().set(cooldown.key(), Duration.ZERO);
            entry.activation().note(GIVEN_BACK);
        }
        pipeline.record(entry, Pipeline.end(entry.activation(), Attempt.Outcome.CANCELLED, detail), entry.nanos());
    }
}
