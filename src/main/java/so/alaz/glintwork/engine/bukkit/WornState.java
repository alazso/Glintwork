package so.alaz.glintwork.engine.bukkit;

import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.IntervalPlan;
import so.alaz.glintwork.engine.IntervalStats;
import so.alaz.glintwork.engine.Passive;
import so.alaz.glintwork.engine.TypeRegistry;
import so.alaz.glintwork.engine.WornDenials;
import so.alaz.glintwork.engine.WornEffects;
import so.alaz.glintwork.engine.WornPlan;
import so.alaz.glintwork.engine.WornWatcher;
import so.alaz.glintwork.item.ItemData;

/**
 * Keeps the potion effects and attribute changes of worn enchantments on an entity in step with what it wears.
 *
 * <p>A potion effect of Glintwork is given ambient, without particles and with infinite duration, and its type
 * and amplifier are recorded on the entity under {@code glintwork:worn}. An effect of infinite duration with a
 * recorded type and amplifier counts as the one Glintwork gave: the server clears the ambient flag when another
 * source gives the same type. An effect of the type with another duration or amplifier stays. An attribute
 * change is a transient modifier whose key is {@code glintwork:worn_<attribute>_<operation>}.
 *
 * <p>A player gets nothing from a worn enchantment whose deny permission is set. Each refresh of a player also starts
 * or ends its interval task, and {@link #clear} and standby end it. After each refresh of a player the watcher is told
 * which enchantments the interval trigger runs for it, and {@link #clear} tells the watcher the player left.
 * {@link #watches} and {@link #watch} may be called from any thread; every other method runs on the thread that owns
 * the entity.
 */
public final class WornState {

    private volatile BooleanSupplier standby = () -> false;
    private volatile WornWatcher watcher = WornWatcher.NONE;

    private static final NamespacedKey WORN = new NamespacedKey(ItemData.NAMESPACE, "worn");
    private static final String MODIFIER_PREFIX = "worn_";

    private final EquipmentReader equipment;
    private final TypeRegistry<Passive> passives;
    private final BiPredicate<LivingEntity, String> denied;
    private final WornDenials denials;
    private final IntervalTasks tasks;
    private final ThreadLocal<Boolean> busy = ThreadLocal.withInitial(() -> false);

    /**
     * @param equipment reads what an entity wears
     * @param passives the registry passive types are looked up in
     * @param denied whether an entity is denied an enchantment, by its id
     * @param denials the worn enchantments of each online player and which of them are withheld
     * @param tasks the interval task of each player
     */
    public WornState(EquipmentReader equipment, TypeRegistry<Passive> passives,
                     BiPredicate<LivingEntity, String> denied, WornDenials denials, IntervalTasks tasks) {
        this.equipment = equipment;
        this.passives = passives;
        this.denied = denied;
        this.denials = denials;
        this.tasks = tasks;
    }

    /** Whether the calling thread is inside {@link #refresh} or {@link #clear}. */
    public boolean busy() {
        return busy.get();
    }

    /** Whether Glintwork recorded a potion effect of {@code type} on {@code entity}. */
    public boolean gave(LivingEntity entity, PotionEffectType type) {
        return recorded(entity).containsKey(type.getKey().getKey());
    }

    /** Whether {@code entity} has the record of a potion effect Glintwork gave it. */
    public boolean marked(LivingEntity entity) {
        return entity.getPersistentDataContainer().has(WORN, PersistentDataType.TAG_CONTAINER);
    }

    /** Whether {@code entity} has the record of a potion effect or an attribute modifier of Glintwork. */
    public boolean carries(LivingEntity entity) {
        if (marked(entity)) {
            return true;
        }
        for (Attribute attribute : Registry.ATTRIBUTE) {
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance != null && instance.getModifiers().stream().anyMatch(modifier -> mine(modifier.getKey()))) {
                return true;
            }
        }
        return false;
    }

    /** Sets the check that stops every worn effect while it answers {@code true}. */
    public void standDown(BooleanSupplier standby) {
        this.standby = Objects.requireNonNull(standby, "standby");
    }

    /** Sets the watcher told what the items of each player run. */
    public void watch(WornWatcher watcher) {
        this.watcher = Objects.requireNonNull(watcher, "watcher");
    }

    /**
     * Brings {@code entity} in line with what it wears now. On standby that is nothing. A player gets nothing from a
     * worn enchantment whose deny permission is set. For an online player, the worn enchantments and which of them
     * are denied are recorded for {@link #recheck}; a player that is not online has no record. The interval task of
     * a player starts or ends with what it wears.
     */
    public void refresh(LivingEntity entity) {
        if (standby.getAsBoolean()) {
            tasks.stop(entity, IntervalStats.Ended.STANDBY);
            denials.forget(entity.getUniqueId());
            apply(entity, new WornEffects());
            if (entity instanceof Player player) {
                watcher.worn(player, Collections.emptySortedSet());
            }
            return;
        }
        List<Held> held = equipment.held(entity);
        if (!(entity instanceof Player player)) {
            apply(entity, WornPlan.of(held, passives, id -> false));
            return;
        }
        SortedMap<String, Integer> giving = WornPlan.giving(held);
        Set<String> withheld = new TreeSet<>();
        for (String id : giving.keySet()) {
            if (denied.test(player, id)) {
                withheld.add(id);
            }
        }
        if (!apply(player, WornPlan.of(held, passives, withheld::contains))) {
            return;
        }
        if (player.isOnline()) {
            denials.record(player.getUniqueId(), giving, withheld);
        } else {
            denials.forget(player.getUniqueId());
        }
        IntervalPlan plan = IntervalPlan.of(held, withheld::contains);
        tasks.refresh(player, plan);
        watcher.worn(player, plan.ids());
    }

    /**
     * Refreshes {@code player} when the deny permission of an enchantment it wore at its last refresh answers
     * otherwise now. Does nothing on standby.
     */
    public void recheck(Player player) {
        if (!standby.getAsBoolean() && denials.changed(player.getUniqueId(), id -> denied.test(player, id))) {
            refresh(player);
        }
    }

    /**
     * Ends the interval task of {@code entity}, removes everything Glintwork gave it, drops its record and tells the
     * watcher a player left.
     */
    public void clear(LivingEntity entity) {
        tasks.stop(entity, IntervalStats.Ended.LEFT_OR_DIED);
        denials.forget(entity.getUniqueId());
        apply(entity, new WornEffects());
        if (entity instanceof Player player) {
            watcher.left(player);
        }
    }

    /** Whether the worn enchantments of {@code entity} are recorded for {@link #recheck}. */
    public boolean watches(UUID entity) {
        return denials.watches(entity);
    }

    /** @return whether the entity was there to bring in line */
    private boolean apply(LivingEntity entity, WornEffects wanted) {
        if (!entity.isValid() && !entity.isDead()) {
            return false;
        }
        busy.set(true);
        try {
            potions(entity, wanted.potions());
            attributes(entity, wanted.attributes());
        } finally {
            busy.set(false);
        }
        return true;
    }

    private void potions(LivingEntity entity, Map<String, Integer> wanted) {
        Map<String, Integer> recorded = recorded(entity);
        if (recorded.isEmpty() && wanted.isEmpty()) {
            return;
        }
        Map<String, Integer> left = new TreeMap<>();
        recorded.forEach((id, amplifier) -> {
            PotionEffectType type = type(id);
            if (type != null && !amplifier.equals(wanted.get(id)) && !remove(entity, type, amplifier)) {
                left.put(id, amplifier);
            }
        });
        // An equal effect that was on the entity before Glintwork recorded one is not recorded, so it is never
        // removed. An effect that could not be removed keeps its recorded amplifier, so the next refresh retries.
        Map<String, Integer> kept = new TreeMap<>();
        wanted.forEach((id, amplifier) -> {
            PotionEffectType type = type(id);
            if (type == null) {
                return;
            }
            boolean present = has(entity, type, amplifier);
            if (!present) {
                entity.addPotionEffect(new PotionEffect(type, PotionEffect.INFINITE_DURATION, amplifier, true, false,
                    true));
            }
            if (!present || amplifier.equals(recorded.get(id))) {
                kept.put(id, amplifier);
            }
        });
        kept.putAll(left);
        PersistentDataContainer data = entity.getPersistentDataContainer();
        if (kept.isEmpty()) {
            data.remove(WORN);
        } else {
            PersistentDataContainer worn = data.getAdapterContext().newPersistentDataContainer();
            kept.forEach((id, amplifier) ->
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
        return effect.isInfinite() && effect.getAmplifier() == amplifier;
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

    /**
     * Removes the effect of Glintwork and puts back every other effect of the type, weakest first.
     *
     * @return whether no effect of Glintwork of the type is left on the entity
     */
    private static boolean remove(LivingEntity entity, PotionEffectType type, int amplifier) {
        List<PotionEffect> chain = chain(entity, type);
        List<PotionEffect> others = chain.stream().filter(effect -> !ours(effect, amplifier)).toList();
        if (others.size() == chain.size()) {
            return true;
        }
        entity.removePotionEffect(type);
        for (PotionEffect other : others.reversed()) {
            entity.addPotionEffect(new PotionEffect(type, other.getDuration(), other.getAmplifier(), other.isAmbient(),
                other.hasParticles(), other.hasIcon()));
        }
        return !has(entity, type, amplifier);
    }

    private static boolean mine(NamespacedKey key) {
        return ItemData.NAMESPACE.equals(key.getNamespace()) && key.getKey().startsWith(MODIFIER_PREFIX);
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
                boolean mine = mine(key);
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
