package so.alaz.glintwork.engine;

import java.util.Collection;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.item.StoredEnchant;

/** Works out what worn items give. */
public final class WornPlan {

    private WornPlan() {
    }

    /** What the active enchantments of {@code held} give, with the stronger of two equal things kept. */
    public static WornEffects of(Collection<Held> held, TypeRegistry<Passive> passives) {
        WornEffects effects = new WornEffects();
        for (Held item : held) {
            for (StoredEnchant stored : item.enchants()) {
                EnchantmentDefinition definition = stored.activeDefinition().orElse(null);
                if (definition == null) {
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
}
