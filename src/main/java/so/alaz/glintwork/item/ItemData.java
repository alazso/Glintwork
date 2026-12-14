package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import so.alaz.glintwork.engine.Ids;

/**
 * The one reader and the one writer of the state Glintwork keeps on an item. Lore is never read.
 *
 * <p>The data sits under the {@code glintwork} namespace: {@code schema} (the layout version), {@code enchants}
 * (a container with one whole number for each enchantment id), {@code slots}, {@code white_scroll} and
 * {@code crystal}. An item with an empty state holds none of them.
 *
 * <p>Stateless and safe to call from any thread that may touch the item.
 */
public final class ItemData {

    /** The layout version this build reads and writes. */
    public static final int SCHEMA = 1;

    /** The namespace of every key. */
    public static final String NAMESPACE = "glintwork";

    static final NamespacedKey SCHEMA_KEY = new NamespacedKey(NAMESPACE, "schema");
    static final NamespacedKey ENCHANTS = new NamespacedKey(NAMESPACE, "enchants");
    static final NamespacedKey SLOTS = new NamespacedKey(NAMESPACE, "slots");
    static final NamespacedKey WHITE_SCROLL = new NamespacedKey(NAMESPACE, "white_scroll");
    static final NamespacedKey CRYSTAL = new NamespacedKey(NAMESPACE, "crystal");
    private static final List<NamespacedKey> STATE_KEYS = List.of(SCHEMA_KEY, ENCHANTS, SLOTS, WHITE_SCROLL, CRYSTAL);

    private final List<ForeignFormat> foreign;

    /** @param foreign the formats of other plugins to keep in step, copied */
    public ItemData(List<ForeignFormat> foreign) {
        this.foreign = List.copyOf(foreign);
    }

    /** Reads the state of an item. Changes nothing. */
    public ItemView read(PersistentDataContainerView data) {
        if (data.has(SCHEMA_KEY)) {
            Integer schema = data.has(SCHEMA_KEY, PersistentDataType.INTEGER)
                ? data.get(SCHEMA_KEY, PersistentDataType.INTEGER) : null;
            if (schema == null || schema > SCHEMA) {
                return new ItemView(ItemState.EMPTY, ItemView.Source.NEWER, List.of(
                    "The item holds Glintwork data of schema " + (schema == null ? "of an unknown form" : schema)
                        + ", which this build (schema " + SCHEMA + ") does not read or change."));
            }
        }
        if (STATE_KEYS.stream().noneMatch(data::has)) {
            return ItemView.NONE;
        }
        List<String> notes = new ArrayList<>();
        Map<String, Integer> enchants = new TreeMap<>();
        PersistentDataContainer stored = data.has(ENCHANTS, PersistentDataType.TAG_CONTAINER)
            ? data.get(ENCHANTS, PersistentDataType.TAG_CONTAINER) : null;
        if (stored != null) {
            for (NamespacedKey key : stored.getKeys()) {
                Integer level = stored.has(key, PersistentDataType.INTEGER)
                    ? stored.get(key, PersistentDataType.INTEGER) : null;
                if (!NAMESPACE.equals(key.getNamespace()) || !Ids.valid(key.getKey()) || level == null || level < 1) {
                    notes.add("The entry " + key + " of the stored enchantments is not an enchantment with a level"
                        + " of 1 or more, so it is not read.");
                } else {
                    enchants.put(key.getKey(), level);
                }
            }
        } else if (data.has(ENCHANTS)) {
            notes.add("The stored enchantments are not a container, so they are not read.");
        }
        int slots = data.has(SLOTS, PersistentDataType.INTEGER) ? data.get(SLOTS, PersistentDataType.INTEGER) : 0;
        return new ItemView(new ItemState(enchants, slots, data.has(WHITE_SCROLL), data.has(CRYSTAL)),
            ItemView.Source.GLINTWORK, notes);
    }

    /**
     * Makes {@code state} the state of the item. An empty state removes every Glintwork key and, in the same
     * call, the state each foreign format holds.
     *
     * @return {@code false} when the item holds data of a newer schema, in which case nothing changed
     */
    public boolean write(PersistentDataContainer data, ItemState state) {
        if (!read(data).writable()) {
            return false;
        }
        if (state.isEmpty()) {
            STATE_KEYS.forEach(data::remove);
            foreign.forEach(format -> format.clear(data));
            return true;
        }
        data.set(SCHEMA_KEY, PersistentDataType.INTEGER, SCHEMA);
        if (state.enchants().isEmpty()) {
            data.remove(ENCHANTS);
        } else {
            PersistentDataContainer stored = data.getAdapterContext().newPersistentDataContainer();
            state.enchants().forEach((id, level) ->
                stored.set(new NamespacedKey(NAMESPACE, id), PersistentDataType.INTEGER, level));
            data.set(ENCHANTS, PersistentDataType.TAG_CONTAINER, stored);
        }
        if (state.slots() == 0) {
            data.remove(SLOTS);
        } else {
            data.set(SLOTS, PersistentDataType.INTEGER, state.slots());
        }
        flag(data, WHITE_SCROLL, state.whiteScroll());
        flag(data, CRYSTAL, state.crystal());
        return true;
    }

    private static void flag(PersistentDataContainer data, NamespacedKey key, boolean set) {
        if (set) {
            data.set(key, PersistentDataType.BYTE, (byte) 1);
        } else {
            data.remove(key);
        }
    }
}
