package so.alaz.glintwork.engine;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Stand-ins for server objects, for tests without a server. */
public final class Fakes {

    private Fakes() {
    }

    /** A living entity that knows its name and its id and nothing else. */
    public static LivingEntity living(String name) {
        return entity(LivingEntity.class, name);
    }

    /** A player that knows its name and its id and nothing else. */
    public static Player player(String name) {
        return entity(Player.class, name);
    }

    private static <T extends LivingEntity> T entity(Class<T> type, String name) {
        UUID id = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
        return type.cast(Proxy.newProxyInstance(Fakes.class.getClassLoader(), new Class<?>[] {type},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "getUniqueId" -> id;
                case "getName" -> name;
                case "hashCode" -> id.hashCode();
                case "equals" -> proxy == arguments[0];
                case "toString" -> name;
                default -> throw new UnsupportedOperationException(method.getName());
            }));
    }
}
