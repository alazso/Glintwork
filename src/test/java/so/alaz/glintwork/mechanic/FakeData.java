package so.alaz.glintwork.mechanic;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import org.bukkit.block.data.BlockData;

/**
 * Block data that knows a block type and an age and nothing else, for tests without a server.
 *
 * @param type the id of the block type
 * @param age the age, 0 for a block without one
 */
public record FakeData(String type, int age) implements InvocationHandler {

    /** Block data of {@code type} at {@code age}. */
    public static BlockData of(String type, int age) {
        return (BlockData) Proxy.newProxyInstance(FakeData.class.getClassLoader(), new Class<?>[] {BlockData.class},
            new FakeData(type, age));
    }

    /** What {@code data}, made by {@link #of}, holds. */
    public static FakeData of(BlockData data) {
        return (FakeData) Proxy.getInvocationHandler(data);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] arguments) {
        return switch (method.getName()) {
            case "getAsString", "toString" -> type + "[age=" + age + "]";
            case "hashCode" -> hashCode();
            case "equals" -> arguments[0] instanceof BlockData other && Proxy.isProxyClass(other.getClass())
                && equals(Proxy.getInvocationHandler(other));
            default -> throw new UnsupportedOperationException(method.getName());
        };
    }
}
