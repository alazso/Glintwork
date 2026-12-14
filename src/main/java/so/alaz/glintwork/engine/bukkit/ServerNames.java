package so.alaz.glintwork.engine.bukkit;

import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Registry;

/** The ids of things the running server knows, in lower case without a namespace. */
public final class ServerNames {

    private ServerNames() {
    }

    /** The ids of the potion effect types, such as {@code night_vision}. */
    public static Set<String> potions() {
        return Registry.MOB_EFFECT.keyStream().map(key -> key.getKey()).collect(Collectors.toUnmodifiableSet());
    }

    /** The ids of the attributes, such as {@code max_health}. */
    public static Set<String> attributes() {
        return Registry.ATTRIBUTE.keyStream().map(key -> key.getKey()).collect(Collectors.toUnmodifiableSet());
    }
}
