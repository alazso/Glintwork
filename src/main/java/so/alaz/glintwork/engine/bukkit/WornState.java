package so.alaz.glintwork.engine.bukkit;

import java.util.function.BooleanSupplier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import so.alaz.glintwork.engine.Passive;
import so.alaz.glintwork.engine.TypeRegistry;
import so.alaz.glintwork.engine.WornEffects;
import so.alaz.glintwork.engine.WornPlan;
import so.alaz.glintwork.item.ItemData;

/**
 * Keeps the potion effects and attribute changes of worn enchantments on an entity in step with what it wears.
 *
 * <p>A potion effect of Glintwork is ambient, without particles and of infinite duration, and its type and
 * amplifier are recorded on the entity under {@code glintwork:worn}. Only an effect of that form and amplifier is
 * removed, so an effect of the same type from another source stays. An attribute change is a transient modifier
 * whose key is {@code glintwork:worn_<attribute>_<operation>}.
 *
 * <p>Every method runs on the thread that owns the entity.
 */
public final class WornState {

    private volatile BooleanSupplier standby = () -> false;

    private static final NamespacedKey WORN = new NamespacedKey(ItemData.NAMESPACE, "worn");
    private static final String MODIFIER_PREFIX = "worn_";

    private final EquipmentReader equipment;
    private final TypeRegistry<Passive> passives;
    private final ThreadLocal<Boolean> busy = ThreadLocal.withInitial(() -> false);

    /**
     * @param equipment reads what an entity wears
     * @param passives the registry passive types are looked up in
     */
    public WornState(EquipmentReader equipment, TypeRegistry<Passive> passives) {
        this.equipment = equipment;
        this.passives = passives;
    }

    /** Whether the calling thread is inside {@link #refresh} or {@link #clear}. */
    public boolean busy() {
        return busy.get();
    }

    /** Whether Glintwork recorded a potion effect of {@code type} on {@code entity}. */
    public boolean gave(LivingEntity entity, PotionEffectType type) {
        return recorded(entity).containsKey(type.getKey().getKey());
    }

    /** Sets the check that stops every worn effect while it answers {@code true}. */
    public void standDown(BooleanSupplier standby) {
        this.standby = java.util.Objects.requireNonNull(standby, "standby");
    }

    /** Brings {@code entity} in line with what it wears now. On standby that is nothing. */
    public void refresh(LivingEntity entity) {
        apply(entity, standby.getAsBoolean() ? new WornEffects() : WornPlan.of(equipment.held(entity), passives));
    }

    /** Removes everything Glintwork gave {@code entity}. */
    public void clear(LivingEntity entity) {
        apply(entity, new WornEffects());
    }

    private void apply(LivingEntity entity, WornEffects wanted) {
        if (!entity.isValid() && !entity.isDead()) {
            return;
        }
        busy.set(true);
        try {
            potions(entity, wanted.potions());
            attributes(entity, wanted.attributes());
        } finally {
            busy.set(false);
        }
    }

    private void potions(LivingEntity entity, Map<String, Integer> wanted) {
        Map<String, Integer> recorded = recorded(entity);
        if (recorded.isEmpty() && wanted.isEmpty()) {
            return;
        }
        recorded.forEach((id, amplifier) -> {
            PotionEffectType type = type(id);
            if (type != null && !amplifier.equals(wanted.get(id))) {
                remove(entity, type, amplifier);
            }
        });
        wanted.forEach((id, amplifier) -> {
            PotionEffectType type = type(id);
            if (type != null && !has(entity, type, amplifier)) {
                entity.addPotionEffect(new PotionEffect(type, PotionEffect.INFINITE_DURATION, amplifier, true, false,
                    true));
            }
        });
        PersistentDataContainer data = entity.getPersistentDataContainer();
        if (wanted.isEmpty()) {
            data.remove(WORN);
        } else {
            PersistentDataContainer worn = data.getAdapterContext().newPersistentDataContainer();
            wanted.forEach((id, amplifier) ->
                worn.set(new NamespacedKey(ItemData.NAMESPACE, id), PersistentDataType.INTEGER, amplifier));
            data.set(WORN, PersistentDataType.TAG_CONTAINER, worn);
        }
    }

    private static Map<String, Integer> recorded(LivingEntity entity) {
        Map<String, Integer> recorded = new TreeMap<>();
        PersistentDataContainer worn = entity.getPersistentDataContainer().get(WORN, PersistentDataType.TAG_CONTAINER);
        if (worn != null) {
            for (NamespacedKey key : worn.getKeys()) {
                Integer amplifier = worn.get(key, PersistentDataType.INTEGER);
                if (amplifier != null) {
                    recorded.put(key.getKey(), amplifier);
                }
            }
        }
        return recorded;
    }

    private static PotionEffectType type(String id) {
        return Registry.MOB_EFFECT.get(NamespacedKey.minecraft(id));
    }

    private static boolean ours(PotionEffect effect, int amplifier) {
        return effect.isInfinite() && effect.isAmbient() && effect.getAmplifier() == amplifier;
    }

    private static List<PotionEffect> chain(LivingEntity entity, PotionEffectType type) {
        List<PotionEffect> chain = new ArrayList<>();
        for (PotionEffect effect = entity.getPotionEffect(type); effect != null;
             effect = effect.getHiddenPotionEffect()) {
            chain.add(effect);
        }
        return chain;
    }

    private static boolean has(LivingEntity entity, PotionEffectType type, int amplifier) {
        return chain(entity, type).stream().anyMatch(effect -> ours(effect, amplifier));
    }

    /** Removes the effect of Glintwork and puts back every other effect of the type, weakest first. */
    private static void remove(LivingEntity entity, PotionEffectType type, int amplifier) {
        List<PotionEffect> chain = chain(entity, type);
        List<PotionEffect> others = chain.stream().filter(effect -> !ours(effect, amplifier)).toList();
        if (others.size() == chain.size()) {
            return;
        }
        entity.removePotionEffect(type);
        for (PotionEffect other : others.reversed()) {
            entity.addPotionEffect(new PotionEffect(type, other.getDuration(), other.getAmplifier(), other.isAmbient(),
                other.hasParticles(), other.hasIcon()));
        }
    }

    private static void attributes(LivingEntity entity, Map<WornEffects.Modifier, Double> wanted) {
        Map<NamespacedKey, Map.Entry<WornEffects.Modifier, Double>> byKey = new TreeMap<>();
        wanted.entrySet().forEach(entry -> byKey.put(new NamespacedKey(ItemData.NAMESPACE,
            MODIFIER_PREFIX + entry.getKey().attribute() + "_" + entry.getKey().operation()), entry));
        boolean changed = false;
        for (Attribute attribute : Registry.ATTRIBUTE) {
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance == null) {
                continue;
            }
            for (AttributeModifier modifier : List.copyOf(instance.getModifiers())) {
                NamespacedKey key = modifier.getKey();
                Map.Entry<WornEffects.Modifier, Double> entry = byKey.get(key);
                boolean mine = ItemData.NAMESPACE.equals(key.getNamespace()) && key.getKey().startsWith(MODIFIER_PREFIX);
                boolean kept = entry != null && entry.getKey().attribute().equals(attribute.getKey().getKey())
                    && entry.getValue() == modifier.getAmount();
                if (mine && !kept) {
                    instance.removeModifier(key);
                    changed = true;
                }
            }
        }
        for (Map.Entry<NamespacedKey, Map.Entry<WornEffects.Modifier, Double>> entry : byKey.entrySet()) {
            WornEffects.Modifier modifier = entry.getValue().getKey();
            Attribute attribute = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(modifier.attribute()));
            AttributeInstance instance = attribute == null ? null : entity.getAttribute(attribute);
            if (instance != null && instance.getModifier(entry.getKey()) == null) {
                instance.addTransientModifier(new AttributeModifier(entry.getKey(), entry.getValue().getValue(),
                    operation(modifier.operation())));
                changed = true;
            }
        }
        AttributeInstance health = entity.getAttribute(Attribute.MAX_HEALTH);
        if (changed && health != null && !entity.isDead() && entity.getHealth() > health.getValue()) {
            entity.setHealth(health.getValue());
        }
    }

    private static AttributeModifier.Operation operation(String name) {
        return switch (name) {
            case "multiply_base" -> AttributeModifier.Operation.ADD_SCALAR;
            case "multiply_total" -> AttributeModifier.Operation.MULTIPLY_SCALAR_1;
            default -> AttributeModifier.Operation.ADD_NUMBER;
        };
    }
}
