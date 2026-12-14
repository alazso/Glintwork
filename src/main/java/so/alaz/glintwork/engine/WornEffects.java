package so.alaz.glintwork.engine;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * What the items an entity wears give it while they are worn. Where two items give the same thing, the stronger
 * one counts. Not thread-safe.
 */
public final class WornEffects {

    private final Map<String, Integer> potions = new TreeMap<>();
    private final Map<Modifier, Double> attributes = new TreeMap<>();

    /**
     * One attribute change.
     *
     * @param attribute the id of the attribute, such as {@code max_health}
     * @param operation {@code add}, {@code multiply_base} or {@code multiply_total}
     */
    public record Modifier(String attribute, String operation) implements Comparable<Modifier> {

        @Override
        public int compareTo(Modifier other) {
            int byAttribute = attribute.compareTo(other.attribute);
            return byAttribute != 0 ? byAttribute : operation.compareTo(other.operation);
        }
    }

    /** Adds the potion effect {@code type} at {@code amplifier}, 0 for level one. The highest amplifier is kept. */
    public void potion(String type, int amplifier) {
        potions.merge(type, amplifier, Math::max);
    }

    /** Adds a change to an attribute. Of two amounts for one attribute and operation, the one farther from zero is kept. */
    public void attribute(String attribute, String operation, double amount) {
        attributes.merge(new Modifier(attribute, operation), amount,
            (first, second) -> Math.abs(second) > Math.abs(first) ? second : first);
    }

    /** The amplifier of each potion effect, by the id of its type. */
    public Map<String, Integer> potions() {
        return Collections.unmodifiableMap(potions);
    }

    /** The amount of each attribute change. */
    public Map<Modifier, Double> attributes() {
        return Collections.unmodifiableMap(attributes);
    }

    /** Whether nothing is given. */
    public boolean isEmpty() {
        return potions.isEmpty() && attributes.isEmpty();
    }
}
