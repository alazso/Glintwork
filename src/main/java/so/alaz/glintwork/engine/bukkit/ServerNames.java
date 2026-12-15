package so.alaz.glintwork.engine.bukkit;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.event.entity.EntityDamageEvent;

/** The ids of things the running server knows, in lower case without a namespace. */
public final class ServerNames {

    private ServerNames() {
    }

    /** The ids of the potion effect types, such as {@code night_vision}. */
    public static Set<String> potions() {
        return Registry.MOB_EFFECT.keyStream().map(key -> key.getKey()).collect(Collectors.toUnmodifiableSet());
    }

    /** The ids of the entity types, such as {@code zombie}. */
    public static Set<String> entityTypes() {
        return Registry.ENTITY_TYPE.keyStream().map(key -> key.getKey()).collect(Collectors.toUnmodifiableSet());
    }

    /** The ids of the sounds, such as {@code entity.generic.explode}. */
    public static Set<String> sounds() {
        return Registry.SOUND_EVENT.keyStream().map(key -> key.getKey()).collect(Collectors.toUnmodifiableSet());
    }

    /** The ids of the particles that need no extra data, such as {@code flame}. */
    public static Set<String> particles() {
        return Arrays.stream(Particle.values()).filter(particle -> particle.getDataType() == Void.class)
            .map(particle -> particle.getKey().getKey()).collect(Collectors.toUnmodifiableSet());
    }

    /** The damage causes in lower case, such as {@code fall}. */
    public static Set<String> causes() {
        return Arrays.stream(EntityDamageEvent.DamageCause.values())
            .map(cause -> cause.name().toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
    }

    /** The ids of the attributes, such as {@code max_health}. */
    public static Set<String> attributes() {
        return Registry.ATTRIBUTE.keyStream().map(key -> key.getKey()).collect(Collectors.toUnmodifiableSet());
    }
}
