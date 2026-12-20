package so.alaz.glintwork.engine.bukkit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataAdapterContext;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * A persistent data container held in a map that, as the server does, copies a nested container or a list when it
 * is stored and again when it is read, so a change to what was read is lost until it is stored back.
 */
public final class CopiedData implements PersistentDataContainer {

    private final Map<NamespacedKey, Object> values = new HashMap<>();

    private static Object copy(Object value) {
        if (value instanceof CopiedData data) {
            CopiedData copy = new CopiedData();
            data.values.forEach((key, inner) -> copy.values.put(key, copy(inner)));
            return copy;
        }
        if (value instanceof List<?> list) {
            List<Object> copy = new ArrayList<>();
            list.forEach(element -> copy.add(copy(element)));
            return copy;
        }
        return value;
    }

    /** The value stored under {@code key} as it is kept, without a copy, or {@code null}. */
    Object raw(NamespacedKey key) {
        return values.get(key);
    }

    @Override
    public <P, C> void set(NamespacedKey key, PersistentDataType<P, C> type, C value) {
        values.put(key, copy(type.toPrimitive(value, getAdapterContext())));
    }

    @Override
    public void remove(NamespacedKey key) {
        values.remove(key);
    }

    @Override
    public void readFromBytes(byte[] bytes, boolean clear) {
        throw new UnsupportedOperationException();
    }

    @Override
    public <P, C> boolean has(NamespacedKey key, PersistentDataType<P, C> type) {
        return type.getPrimitiveType().isInstance(values.get(key));
    }

    @Override
    public boolean has(NamespacedKey key) {
        return values.containsKey(key);
    }

    @Override
    public <P, C> C get(NamespacedKey key, PersistentDataType<P, C> type) {
        Object value = values.get(key);
        return type.getPrimitiveType().isInstance(value)
            ? type.fromPrimitive(type.getPrimitiveType().cast(copy(value)), getAdapterContext()) : null;
    }

    @Override
    public <P, C> C getOrDefault(NamespacedKey key, PersistentDataType<P, C> type, C fallback) {
        C value = get(key, type);
        return value == null ? fallback : value;
    }

    @Override
    public Set<NamespacedKey> getKeys() {
        return Set.copyOf(values.keySet());
    }

    @Override
    public boolean isEmpty() {
        return values.isEmpty();
    }

    @Override
    public void copyTo(PersistentDataContainer other, boolean replace) {
        throw new UnsupportedOperationException();
    }

    @Override
    public PersistentDataAdapterContext getAdapterContext() {
        return CopiedData::new;
    }

    @Override
    public byte[] serializeToBytes() {
        throw new UnsupportedOperationException();
    }

    @Override
    public PersistentDataType<?, ?> getPrimitiveStorageType(net.kyori.adventure.key.Key key) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int getSize() {
        return values.size();
    }
}
