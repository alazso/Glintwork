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
 * {@code crystal}. An item with an empty state holds none of them. {@code foreign} holds the stamp of the
 * foreign data written with the state. {@code suffix} and {@code suffix_own} hold the count suffix a transmog scroll
 * appended to the name of the item: see {@link ItemPresenter}.
 *
 * <p>An item without Glintwork data has the state its foreign data holds. Glintwork data, once written, is the
 * state, unless the foreign data changed after that write: then the foreign values win for what the format can
 * hold.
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
    /** The key that holds the stamp of the foreign data written with the state. */
    public static final NamespacedKey FOREIGN_KEY = new NamespacedKey(NAMESPACE, "foreign");
    static final NamespacedKey SUFFIX = new NamespacedKey(NAMESPACE, "suffix");
    static final NamespacedKey SUFFIX_OWN = new NamespacedKey(NAMESPACE, "suffix_own");
    private static final List<NamespacedKey> STATE_KEYS = List.of(SCHEMA_KEY, ENCHANTS, SLOTS, WHITE_SCROLL, CRYSTAL);

    private final ForeignFormat foreign;

    /** @param foreign the format of another plugin to read and keep in step */
    public ItemData(ForeignFormat foreign) {
        this.foreign = java.util.Objects.requireNonNull(foreign, "foreign");
    }

    /** The format of the other plugin. */
    public ForeignFormat foreign() {
        return foreign;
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
            if (!foreign.present(data)) {
                return ItemView.NONE;
            }
            ForeignFormat.Held held = foreign.read(data);
            return new ItemView(held.state(), ItemView.Source.FOREIGN, held.notes());
        }
        List<String> notes = new ArrayList<>();
        Map<String, Integer> enchants = new TreeMap<>();
        PersistentDataContainer stored = data.has(ENCHANTS, PersistentDataType.TAG_CONTAINER)
            ? data.get(ENCHANTS, PersistentDataType.TAG_CONTAINER) : null;
        if (stored != null) {
            for (NamespacedKey key : keys(stored, notes)) {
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
        ItemState own = new ItemState(enchants, slots, data.has(WHITE_SCROLL), data.has(CRYSTAL));
        if (foreignChanged(data)) {
            ForeignFormat.Held held = foreign.read(data);
            notes.addAll(held.notes());
            if (held.readable()) {
                notes.addFirst("The data of the other plugin changed after Glintwork wrote the item, so its values are"
                    + " in effect.");
                return new ItemView(foreign.merge(own, held.state(), data.has(FOREIGN_KEY)), ItemView.Source.GLINTWORK,
                    notes);
            }
        }
        return new ItemView(own, ItemView.Source.GLINTWORK, notes);
    }

    /**
     * Whether the foreign data decides the state of the item: the item holds it and no Glintwork data, or it
     * changed after Glintwork wrote the item.
     */
    public boolean foreignLeads(PersistentDataContainerView data) {
        if (!foreign.present(data)) {
            return false;
        }
        if (STATE_KEYS.stream().noneMatch(data::has)) {
            return true;
        }
        return foreignChanged(data) && foreign.read(data).readable();
    }

    /**
     * Whether the foreign data differs from what the last write of Glintwork left. A write that mirrored stored
     * the stamp of what it wrote. A write that did not mirror removed the foreign state, so any there now is new.
     */
    private boolean foreignChanged(PersistentDataContainerView data) {
        Long stamp = data.has(FOREIGN_KEY, PersistentDataType.LONG) ? data.get(FOREIGN_KEY, PersistentDataType.LONG)
            : null;
        if (stamp != null) {
            return stamp != foreign.stamp(data);
        }
        return foreign.present(data) && !foreign.read(data).state().isEmpty();
    }

    /**
     * Whether writing the state in effect back would remove foreign state all of which Glintwork reads, or the
     * stamp of a mirrored write that no foreign state belongs to any more.
     */
    public boolean settles(PersistentDataContainerView data) {
        if (!read(data).writable()) {
            return false;
        }
        return foreign.present(data) ? foreign.redundant(data) : data.has(FOREIGN_KEY);
    }

    /** {@link #read} with every note the foreign data gives, for the inspect command. */
    public ItemView describe(PersistentDataContainerView data) {
        ItemView view = read(data);
        List<String> notes = new ArrayList<>(view.notes());
        if (view.source() == ItemView.Source.GLINTWORK) {
            foreign.read(data).notes().stream().filter(note -> !notes.contains(note)).forEach(notes::add);
        }
        foreign.token(data).ifPresent(notes::add);
        return new ItemView(view.state(), view.source(), notes);
    }

    /**
     * Makes {@code state} the state of the item and brings the foreign format in line with it in the same call.
     * An empty state removes every Glintwork key, the keys of the count suffix included, and the state the foreign
     * format holds.
     *
     * @return {@code false} when the item holds data of a newer schema, in which case nothing changed
     */
    public boolean write(PersistentDataContainer data, ItemState state) {
        if (!read(data).writable()) {
            return false;
        }
        if (state.isEmpty()) {
            STATE_KEYS.forEach(data::remove);
            data.remove(FOREIGN_KEY);
            data.remove(SUFFIX);
            data.remove(SUFFIX_OWN);
            foreign.mirror(data, state);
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
        if (foreign.mirror(data, state)) {
            data.set(FOREIGN_KEY, PersistentDataType.LONG, foreign.stamp(data));
        } else {
            data.remove(FOREIGN_KEY);
        }
        return true;
    }

    private static java.util.Set<NamespacedKey> keys(PersistentDataContainer stored, List<String> notes) {
        try {
            return stored.getKeys();
        } catch (IllegalArgumentException malformed) {
            notes.add("The stored enchantments hold an entry that is not an enchantment, so they are not read.");
            return java.util.Set.of();
        }
    }

    private static void flag(PersistentDataContainer data, NamespacedKey key, boolean set) {
        if (set) {
            data.set(key, PersistentDataType.BYTE, (byte) 1);
        } else {
            data.remove(key);
        }
    }
}
