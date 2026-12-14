package so.alaz.glintwork.definition;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/**
 * One enchantment as its file describes it. A definition with a mechanic has no triggers and no passives.
 *
 * @param id the id, which is the name of its file without {@code .yml}
 * @param enabled whether it does anything; a disabled enchantment stays on items and is inactive
 * @param maxLevel the highest level, 1 or more
 * @param groups the item groups it applies to, at least one
 * @param slots the slots it is active in, or empty for every slot its groups allow
 * @param categories the categories that offer it
 * @param conflicts the ids its file lists as conflicts; {@link EnchantmentRegistry#conflictsOf} gives both directions
 * @param triggers the triggers, empty for a definition with a mechanic
 * @param passives what it gives while its item is worn, empty for a definition with a mechanic
 * @param mechanicUse the mechanic, or {@code null} for a definition with triggers
 */
public record EnchantmentDefinition(
    String id,
    boolean enabled,
    int maxLevel,
    Set<String> groups,
    Set<Slot> slots,
    Set<String> categories,
    Set<String> conflicts,
    List<TriggerBinding> triggers,
    List<TypeUse> passives,
    @Nullable TypeUse mechanicUse) {

    /** Copies every collection. */
    public EnchantmentDefinition {
        groups = Set.copyOf(groups);
        slots = Set.copyOf(slots);
        categories = Set.copyOf(categories);
        conflicts = Set.copyOf(conflicts);
        triggers = List.copyOf(triggers);
        passives = List.copyOf(passives);
    }

    /** The mechanic, or empty for a definition with triggers. */
    public Optional<TypeUse> mechanic() {
        return Optional.ofNullable(mechanicUse);
    }

    /** The triggers of this definition that answer {@code trigger}, in file order. */
    public List<TriggerBinding> bindings(String trigger) {
        return triggers.stream().filter(binding -> binding.trigger().equals(trigger)).toList();
    }

    /** The lang key of the display name. */
    public String nameKey() {
        return "enchant." + id + ".name";
    }

    /** The lang key of the description. */
    public String descriptionKey() {
        return "enchant." + id + ".description";
    }
}
