package so.alaz.glintwork.item;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataAdapterContext;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/** A persistent data container held in a map, for tests without a server. */
public final class MemoryData implements PersistentDataContainer {

    private final Map<NamespacedKey, Object> values = new HashMap<>();

    /** A copy of the stored values, with nested containers copied. */
    public Map<NamespacedKey, Object> snapshot() {
        Map<NamespacedKey, Object> copy = new HashMap<>();
        values.forEach((key, value) -> copy.put(key, value instanceof MemoryData inner ? inner.snapshot() : value));
        return copy;
    }

    /** A container with the same values, with nested containers copied. */
    public MemoryData copy() {
        MemoryData copy = new MemoryData();
        values.forEach((key, value) -> copy.values.put(key, value instanceof MemoryData inner ? inner.copy() : value));
        return copy;
    }

    @Override
    public <P, C> void set(NamespacedKey key, PersistentDataType<P, C> type, C value) {
        values.put(key, type.toPrimitive(value, getAdapterContext()));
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
            ? type.fromPrimitive(type.getPrimitiveType().cast(value), getAdapterContext()) : null;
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
        return MemoryData::new;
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
