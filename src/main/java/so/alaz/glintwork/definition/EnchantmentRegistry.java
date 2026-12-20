package so.alaz.glintwork.definition;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** The enchantments that loaded, as one immutable snapshot. A reload builds a new snapshot. */
public final class EnchantmentRegistry {

    /** A snapshot without enchantments. */
    public static final EnchantmentRegistry EMPTY = new EnchantmentRegistry(Map.of());

    private final Map<String, EnchantmentDefinition> definitions;
    private final Map<String, Set<String>> conflicts;
    private final Set<String> triggers;
    private final Set<String> generated;

    private EnchantmentRegistry(Map<String, EnchantmentDefinition> definitions) {
        this.definitions = Collections.unmodifiableMap(new TreeMap<>(definitions));
        Map<String, Set<String>> both = new LinkedHashMap<>();
        for (EnchantmentDefinition definition : definitions.values()) {
            for (String other : definition.conflicts()) {
                both.computeIfAbsent(definition.id(), id -> new TreeSet<>()).add(other);
                both.computeIfAbsent(other, id -> new TreeSet<>()).add(definition.id());
            }
        }
        both.replaceAll((id, others) -> Collections.unmodifiableSet(others));
        this.conflicts = Collections.unmodifiableMap(both);
        Set<String> used = new TreeSet<>();
        Set<String> answered = new TreeSet<>();
        for (EnchantmentDefinition definition : definitions.values()) {
            if (definition.enabled()) {
                for (TriggerBinding binding : definition.triggers()) {
                    used.add(binding.trigger());
                    if (binding.onGenerated() || binding.defends()) {
                        answered.add(binding.trigger());
                    }
                }
            }
        }
        this.triggers = Collections.unmodifiableSet(used);
        this.generated = Collections.unmodifiableSet(answered);
    }

    /**
     * A snapshot of {@code definitions}.
     *
     * @throws IllegalArgumentException when a definition lists a conflict that is not among them
     */
    public static EnchantmentRegistry of(Collection<EnchantmentDefinition> definitions) {
        Map<String, EnchantmentDefinition> byId = new LinkedHashMap<>();
        definitions.forEach(definition -> byId.put(definition.id(), definition));
        for (EnchantmentDefinition definition : definitions) {
            for (String other : definition.conflicts()) {
                if (!byId.containsKey(other)) {
                    throw new IllegalArgumentException(definition.id() + " conflicts with " + other
                        + ", which is not in the snapshot");
                }
            }
        }
        return new EnchantmentRegistry(byId);
    }

    /** Whether an enabled enchantment answers the trigger {@code trigger}. */
    public boolean uses(String trigger) {
        return triggers.contains(trigger);
    }

    /**
     * Whether an enabled enchantment answers the trigger {@code trigger} on an event Glintwork caused: one of its
     * bindings of that trigger has {@code on-generated: true} or {@link TriggerBinding#defends()}.
     */
    public boolean answersGenerated(String trigger) {
        return generated.contains(trigger);
    }

    /** The enchantment with the id {@code id}. */
    public Optional<EnchantmentDefinition> find(String id) {
        return Optional.ofNullable(definitions.get(id));
    }

    /** Every enchantment, in the order of the ids. */
    public Collection<EnchantmentDefinition> all() {
        return definitions.values();
    }

    /** The ids in alphabetical order. */
    public Set<String> ids() {
        return definitions.keySet();
    }

    /** How many enchantments the snapshot holds. */
    public int size() {
        return definitions.size();
    }

    /** The ids that cannot share an item with {@code id}, whichever of the two files lists the conflict. */
    public Set<String> conflictsOf(String id) {
        return conflicts.getOrDefault(id, Set.of());
    }

    /** Whether {@code first} and {@code second} cannot share an item. */
    public boolean conflict(String first, String second) {
        return conflictsOf(first).contains(second);
    }
}
