package so.alaz.glintwork.engine;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.Slot;

/**
 * One enchantment answering one trigger: what conditions test and effects act on. A trigger adds its values
 * through {@link ContextKey}s. It belongs to the thread of its event.
 */
public final class Activation {

    private final String trigger;
    private final LivingEntity actor;
    private final String enchantment;
    private final int level;
    private final @Nullable Slot slot;
    private final Map<ContextKey<?>, Object> values = new IdentityHashMap<>();
    private final List<String> notes = new ArrayList<>();
    private @Nullable Budget budget;
    private boolean claimsCancel;
    private boolean cancelStands;

    /**
     * @param trigger the id of the trigger
     * @param actor the entity that wears, holds or shot the enchanted item
     * @param enchantment the id of the enchantment
     * @param level the stored level
     * @param slot the slot of the item, or {@code null} when the item is not worn, as for a projectile
     */
    public Activation(String trigger, LivingEntity actor, String enchantment, int level, @Nullable Slot slot) {
        this.trigger = Objects.requireNonNull(trigger, "trigger");
        this.actor = Objects.requireNonNull(actor, "actor");
        this.enchantment = Objects.requireNonNull(enchantment, "enchantment");
        this.level = level;
        this.slot = slot;
    }

    /** The id of the trigger. */
    public String trigger() {
        return trigger;
    }

    /** The entity that wears, holds or shot the enchanted item. */
    public LivingEntity actor() {
        return actor;
    }

    /** The id of the enchantment. */
    public String enchantment() {
        return enchantment;
    }

    /** The stored level, 1 or more. */
    public int level() {
        return level;
    }

    /** The slot of the item, or empty when the item is not worn. */
    public Optional<Slot> slot() {
        return Optional.ofNullable(slot);
    }

    /** The value under {@code key}, or empty when the trigger gave none. */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> get(ContextKey<T> key) {
        return Optional.ofNullable((T) values.get(key));
    }

    /** Puts {@code value} under {@code key}. */
    public <T> Activation set(ContextKey<T> key, T value) {
        values.put(key, Objects.requireNonNull(value, "value"));
        return this;
    }

    /** What the activation may still affect. Available while its effects run. */
    public Budget budget() {
        if (budget == null) {
            throw new IllegalStateException("the budget exists only while the effects run");
        }
        return budget;
    }

    void budget(Budget budget) {
        this.budget = budget;
    }

    /**
     * Records that an effect of this activation cancels the event of its trigger. When the event then ends cancelled,
     * the effects this activation holds still run.
     */
    public void claimCancel() {
        claimsCancel = true;
    }

    /** Whether an effect of this activation cancels the event of its trigger. */
    boolean claimsCancel() {
        return claimsCancel;
    }

    /** Records that the event ended cancelled while this activation claims the cancel. */
    void cancelStood() {
        cancelStands = true;
    }

    /**
     * Whether the event ended cancelled while this activation claims the cancel. No plugin decided on such an event, so
     * the entity its trigger struck is asked about like any other.
     */
    boolean cancelStands() {
        return cancelStands;
    }

    /** Adds a sentence to the trace of this activation, for the explain command. */
    public void note(String note) {
        notes.add(note);
    }

    List<String> notes() {
        return notes;
    }
}
