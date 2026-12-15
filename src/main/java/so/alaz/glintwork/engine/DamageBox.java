package so.alaz.glintwork.engine;

/**
 * The damage of one event while effects change it. The result is
 * {@code (original x multiplier + added) x share kept}, never below zero. Not thread-safe: it belongs to the
 * thread of its event.
 */
public final class DamageBox {

    private final double original;
    private double multiplier = 1;
    private double added;
    private double kept = 1;
    private boolean cancelled;
    private boolean changed;

    /** @param original the damage the event had */
    public DamageBox(double original) {
        this.original = original;
    }

    /** The damage the event had. */
    public double original() {
        return original;
    }

    /** Multiplies the damage dealt by {@code factor}, 0 or more. */
    public void multiply(double factor) {
        multiplier *= Math.max(0, factor);
        changed = true;
    }

    /** Adds {@code amount} to the damage dealt; a negative amount takes away. */
    public void add(double amount) {
        added += amount;
        changed = true;
    }

    /** Takes {@code share} of the damage away from what is taken: 0 keeps all of it and 1 keeps none. */
    public void reduce(double share) {
        kept *= 1 - Math.max(0, Math.min(1, share));
        changed = true;
    }

    /** Marks the hit as cancelled. */
    public void cancel() {
        cancelled = true;
        changed = true;
    }

    /** Whether an effect cancelled the hit. */
    public boolean cancelled() {
        return cancelled;
    }

    /** Whether any effect touched the damage. */
    public boolean changed() {
        return changed;
    }

    /** The damage after every change so far. */
    public double result() {
        return Math.max(0, (original * multiplier + added) * kept);
    }
}
