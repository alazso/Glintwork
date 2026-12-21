package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.Objects;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.hook.XpBars;

/**
 * What the effects on the player a hit struck read from the server. Every method runs on the thread that owns the
 * entities it is given, except {@link #owned}, which may be asked of any entity.
 */
public interface PvpServer {

    /** The armor slots of a player, head to feet. */
    List<Slot> ARMOR = List.of(Slot.HEAD, Slot.CHEST, Slot.LEGS, Slot.FEET);
    /** The number of slots of a player's inventory that are neither armor nor the off hand: 9 hotbar slots first. */
    int STORAGE = 36;
    /** The number of hotbar slots, numbered from 0. */
    int HOTBAR = 9;

    /**
     * What an entity is, as the effects on the player a hit struck see it.
     *
     * @param player whether it is a player
     * @param character whether it is a player a plugin made to stand for a non-player character, such as a Citizens
     *     NPC
     * @param mode its game mode, {@code null} for an entity that is no player
     * @param viewing whether it has a container open: any screen but its own inventory
     * @param carrying whether it holds an item on the cursor or in the crafting grid of its own inventory, which the
     *     server gives back to its inventory, or drops, when the screen closes
     */
    record Person(boolean player, boolean character, @Nullable GameMode mode, boolean viewing, boolean carrying) {

        /** What every entity that is no player is. */
        public static final Person NONE = new Person(false, false, null, false, false);
    }

    /**
     * An item a player wears in an armor slot.
     *
     * @param slot the armor slot
     * @param type the id of its type, such as {@code iron_boots}
     * @param bound whether it carries Curse of Binding
     * @param gliding whether the player glides with it right now
     * @param wears whether wear takes durability from it: it has durability and is not unbreakable
     */
    record Piece(Slot slot, String type, boolean bound, boolean gliding, boolean wears) {

        /** Checks that every part is set. */
        public Piece {
            Objects.requireNonNull(slot, "slot");
            Objects.requireNonNull(type, "type");
        }
    }

    /**
     * Which slots of a player's inventory beside armor and the off hand are empty.
     *
     * @param empty for each of the {@link #STORAGE} slots, hotbar first, whether it is empty
     * @param selected the hotbar slot the player holds, from 0 to 8
     */
    record Storage(List<Boolean> empty, int selected) {

        /** Copies the slots. */
        public Storage {
            empty = List.copyOf(empty);
        }
    }

    /** A copy of what a player's armor and hotbar slots held when it was taken. */
    interface Snapshot {
    }

    /** What became of a piece the server was asked to wear. */
    enum Wear {
        /** It lost durability. */
        WORN,
        /** It lost no durability, as when Unbreaking or a plugin spares it. */
        SPARED,
        /** It wore out and broke. */
        BROKE,
        /** It changed since the copy was taken, so it was not worn. */
        CHANGED
    }

    /** Whether the current thread owns {@code entity}. */
    boolean owned(LivingEntity entity);

    /** What {@code entity} is. */
    Person person(LivingEntity entity);

    /** Whether {@code event} is a hit whose damage a shield blocked. */
    boolean shieldBlocked(Event event);

    /**
     * Whether {@code event} is a hit whose damage, after armor and absorption, takes the last health of
     * {@code victim}.
     */
    boolean lethal(Event event, LivingEntity victim);

    /** A copy of the armor and hotbar slots of {@code player}, for the writes that follow to check against. */
    Snapshot snapshot(LivingEntity player);

    /** The items {@code player} wears in its armor slots, head to feet; an empty slot is left out. */
    List<Piece> pieces(LivingEntity player);

    /** Which inventory slots of {@code player} are empty. */
    Storage storage(LivingEntity player);

    /**
     * Moves the item {@code player} wears in {@code from} into the empty inventory slot {@code to}, only when the
     * armor slot still holds what {@code before} copied and slot {@code to} is still empty. The item is never copied
     * and never lost: after a write that fails, it is in exactly one of the two slots.
     *
     * @param to an inventory slot from 0 to 35; 0 to 8 are the hotbar
     * @return whether the item moved
     */
    boolean move(LivingEntity player, Slot from, int to, Snapshot before);

    /**
     * Puts the items of the hotbar of {@code player} in a new order, slot {@code i} taking the item slot
     * {@code from[i]} held, only when every hotbar slot still holds what {@code before} copied. It first stops a use
     * of the main hand, such as a drawn bow, and writes nothing when the hotbar changed as the use stopped. It never
     * changes the slot the player holds or the off hand. No item is copied or lost: a write that fails puts the whole
     * hotbar back.
     *
     * @param from for each of the {@link #HOTBAR} slots, the hotbar slot whose item it takes; each slot once
     * @return whether the hotbar changed
     */
    boolean shuffle(LivingEntity player, int[] from, Snapshot before);

    /**
     * Takes {@code amount} durability from the item {@code player} wears in {@code slot}, before Unbreaking, as the
     * server wears armor, only when the slot still holds what {@code before} copied. A piece worn out breaks.
     */
    Wear wear(LivingEntity player, Slot slot, int amount, Snapshot before);

    /** The level and the bar of {@code player}, or {@code null} for an entity that is no player. */
    @Nullable XpBars.Bar xp(LivingEntity player);

    /**
     * Writes {@code after} as the level and the bar of {@code player}, only when they still read {@code before}. No
     * point goes through the server's way of giving experience, so Mending repairs nothing and the lifetime count of
     * the player stays as it is.
     *
     * @return whether the level and the bar were written
     */
    boolean xp(LivingEntity player, XpBars.Bar before, XpBars.Bar after);
}
