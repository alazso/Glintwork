package so.alaz.glintwork.engine;

import java.util.Collection;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Predicate;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.item.StoredEnchant;

/** Works out what worn items give. */
public final class WornPlan {

    private WornPlan() {
    }

    /**
     * What the active enchantments of {@code held} give, without those {@code withheld} answers true for by id, with
     * the stronger of two equal things kept.
     */
    public static WornEffects of(Collection<Held> held, TypeRegistry<Passive> passives, Predicate<String> withheld) {
        WornEffects effects = new WornEffects();
        for (Held item : held) {
            for (StoredEnchant stored : item.enchants()) {
                EnchantmentDefinition definition = stored.activeDefinition().orElse(null);
                if (definition == null || withheld.test(stored.id())) {
                    continue;
                }
                for (TypeUse use : definition.passives()) {
                    passives.find(use.type()).ifPresent(passive ->
                        passive.contribute(stored.level(), use.options(), effects));
                }
            }
        }
        return effects;
    }

    /**
     * The highest level of each active enchantment of {@code held} that gives something while worn or binds the
     * {@code interval} trigger, by id.
     */
    public static SortedMap<String, Integer> giving(Collection<Held> held) {
        SortedMap<String, Integer> giving = new TreeMap<>();
        for (Held item : held) {
            for (StoredEnchant stored : item.enchants()) {
                stored.activeDefinition().filter(definition -> !definition.passives().isEmpty()
                        || !definition.bindings(BuiltInTriggers.INTERVAL).isEmpty())
                    .ifPresent(definition -> giving.merge(stored.id(), stored.level(), Math::max));
            }
        }
        return giving;
    }
}
