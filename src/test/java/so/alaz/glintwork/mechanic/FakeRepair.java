package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.Slot;

/**
 * The server of the repair types, for tests without a server. It answers for an entity by its name: the items of
 * every entity may be repaired but those of the names in {@link #idle}. What each entity has in each slot is in
 * {@link #put}; a slot not set is empty. Each repair asked for is written down in the calls, such as
 * {@code repair self chest 4}, with the durability asked for; reads are not.
 */
public final class FakeRepair implements RepairServer {

    /**
     * An item in a slot.
     *
     * @param carries the ids of the active enchantments that count on it in its slot
     * @param lost the durability it has lost
     * @param lasting whether it is unbreakable or has no durability
     */
    public record Item(Set<String> carries, int lost, boolean lasting) {

        /** Copies the ids. */
        public Item {
            carries = Set.copyOf(carries);
        }

        /** An item that carries {@code ids} and has lost {@code lost} durability. */
        public static Item of(int lost, String... ids) {
            return new Item(Set.of(ids), lost, false);
        }

        /** An unbreakable item that carries {@code ids} and has lost {@code lost} durability. */
        public static Item unbreakable(int lost, String... ids) {
            return new Item(Set.of(ids), lost, true);
        }
    }

    /** The names of the entities whose items are not repaired, as a player in creative mode. */
    public final Set<String> idle = new HashSet<>();
    /** Runs at the start of each repair, as a plugin that changes the inventory right before the write. */
    public Runnable meanwhile = () -> { };
    private final Map<String, Map<Slot, Item>> items = new HashMap<>();
    private final List<String> calls;

    /** A server that writes its calls down in a list of its own. */
    public FakeRepair() {
        this(new ArrayList<>());
    }

    /** A server that writes its calls down in {@code calls}. */
    public FakeRepair(List<String> calls) {
        this.calls = calls;
    }

    /** Puts {@code item} in {@code slot} of the entity named {@code name}. */
    public FakeRepair put(String name, Slot slot, Item item) {
        items.computeIfAbsent(name, key -> new EnumMap<>(Slot.class)).put(slot, item);
        return this;
    }

    /** The durability the item in {@code slot} of the entity named {@code name} has lost. */
    public int lost(String name, Slot slot) {
        Item item = items.getOrDefault(name, Map.of()).get(slot);
        if (item == null) {
            throw new IllegalArgumentException(name + " has nothing in " + slot);
        }
        return item.lost();
    }

    @Override
    public boolean repairs(LivingEntity actor) {
        return !idle.contains(actor.getName());
    }

    @Override
    public int wear(LivingEntity actor, Slot slot, String id) {
        Item item = carrier(actor, slot, id);
        return item == null ? -1 : item.lasting() ? 0 : item.lost();
    }

    @Override
    public int repair(LivingEntity actor, Slot slot, String id, int points) {
        meanwhile.run();
        calls.add("repair " + actor.getName() + " " + slot.id() + " " + points);
        Item item = carrier(actor, slot, id);
        if (item == null || item.lasting()) {
            return 0;
        }
        int restored = Math.max(0, Math.min(points, item.lost()));
        put(actor.getName(), slot, new Item(item.carries(), item.lost() - restored, false));
        return restored;
    }

    private @Nullable Item carrier(LivingEntity actor, Slot slot, String id) {
        Item item = items.getOrDefault(actor.getName(), Map.of()).get(slot);
        return item != null && item.carries().contains(id) ? item : null;
    }
}
