package so.alaz.glintwork.engine;

import java.util.Collection;
import java.util.Collections;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Predicate;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.item.StoredEnchant;

/**
 * The enchantments of the worn and held items of a player that the {@code interval} trigger runs.
 *
 * @param ids the ids, sorted
 */
public record IntervalPlan(SortedSet<String> ids) {

    /** Copies the ids. */
    public IntervalPlan {
        ids = Collections.unmodifiableSortedSet(new TreeSet<>(ids));
    }

    /**
     * The active enchantments of {@code held} whose definition binds the {@code interval} trigger, without those
     * {@code withheld} answers true for by id. {@code withheld} is asked only about those enchantments.
     */
    public static IntervalPlan of(Collection<Held> held, Predicate<String> withheld) {
        SortedSet<String> ids = new TreeSet<>();
        for (Held item : held) {
            for (StoredEnchant stored : item.enchants()) {
                EnchantmentDefinition definition = stored.activeDefinition().orElse(null);
                if (definition != null && !definition.bindings(BuiltInTriggers.INTERVAL).isEmpty()
                    && !ids.contains(stored.id()) && !withheld.test(stored.id())) {
                    ids.add(stored.id());
                }
            }
        }
        return new IntervalPlan(ids);
    }

    /** Whether the player needs an interval task: at least one enchantment is planned. */
    public boolean wanted() {
        return !ids.isEmpty();
    }
}
