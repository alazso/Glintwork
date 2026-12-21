package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.Objects;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.Slot;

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
     */
    record Piece(Slot slot, String type, boolean bound, boolean gliding) {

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

    /** A copy of what a player's armor slots held when it was taken. */
    interface Snapshot {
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

    /** A copy of the armor slots of {@code player}, for the writes that follow to check against. */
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
}
