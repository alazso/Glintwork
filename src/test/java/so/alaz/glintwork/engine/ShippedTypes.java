package so.alaz.glintwork.engine;

import java.util.List;
import java.util.Set;

/** The built-in engine types, with the server names the enchantment files inside the plugin jar use. */
public final class ShippedTypes {

    private ShippedTypes() {
    }

    /**
     * The registries with every built-in type, as the plugin registers them, over a host that only records.
     *
     * @param groups the ids of the item groups a condition may name
     */
    public static EngineTypes of(Set<String> groups) {
        EngineTypes types = EngineTypes.empty();
        RecordingHost host = new RecordingHost();
        Names names = new Names(() -> List.of("night_vision", "health_boost", "poison", "water_breathing",
            "fire_resistance", "speed", "strength", "resistance", "slowness", "mining_fatigue", "jump_boost", "haste",
            "blindness", "nausea", "wither", "hunger", "weakness"), () -> List.of("zombie"),
            () -> List.of("entity.generic.explode", "item.firecharge.use"), () -> List.of("explosion"),
            () -> List.of("entity_attack", "entity_sweep_attack", "fall", "projectile"), () -> groups);
        BuiltInTriggers.register(types.triggers());
        BuiltInPassives.register(types.passives(), names.potions(), () -> List.of("max_health"));
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, host, names, new RecordingProtection(host.calls), Relations.NONE);
        BuiltInConditions.register(types, host, names, Relations.NONE);
        BuiltInState.register(types, new Marks(() -> 0L), host);
        return types;
    }
}
