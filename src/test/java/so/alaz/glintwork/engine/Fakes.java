package so.alaz.glintwork.engine;

import java.lang.reflect.Proxy;
import java.util.UUID;
import org.bukkit.entity.LivingEntity;

/** Stand-ins for server objects, for tests without a server. */
public final class Fakes {

    private Fakes() {
    }

    /** A living entity that knows its name and its id and nothing else. */
    public static LivingEntity living(String name) {
        UUID id = UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return (LivingEntity) Proxy.newProxyInstance(Fakes.class.getClassLoader(), new Class<?>[] {LivingEntity.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "getUniqueId" -> id;
                case "getName" -> name;
                case "hashCode" -> id.hashCode();
                case "equals" -> proxy == arguments[0];
                case "toString" -> name;
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }
}
