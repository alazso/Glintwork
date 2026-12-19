package so.alaz.glintwork.mechanic;

import java.util.Objects;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * What the farming effects read from the server and do to a player's items. Every method runs on the thread that
 * owns the player and the blocks it is given. No method changes a block.
 */
public interface FarmServer {

    /** The inventory slot of the off hand. */
    int OFF_HAND = 40;
    /** The number of hotbar slots, numbered from 0. */
    int HOTBAR = 9;

    /**
     * A stack a player carries that plants a crop.
     *
     * @param slot the inventory slot that holds it: {@link #OFF_HAND} or a hotbar slot
     * @param crop the id of the type of the block it places, such as {@code wheat}
     * @param item a copy of one of the stack, as the place event carries it
     * @param data the block it places, at its first stage
     */
    record Source(int slot, String crop, ItemStack item, BlockData data) {

        /** Checks that every part is set. */
        public Source {
            Objects.requireNonNull(crop, "crop");
            Objects.requireNonNull(item, "item");
            Objects.requireNonNull(data, "data");
        }

        /** Whether the stack is in the off hand. */
        public boolean offHand() {
            return slot == OFF_HAND;
        }

        /**
         * The hand the place event names: the off hand for the off hand, and the main hand for any hotbar slot,
         * since no hand names a hotbar slot that is not selected.
         */
        public EquipmentSlot hand() {
            return offHand() ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
        }
    }

    /** A copy of what a slot held, taken right before a place. */
    interface Snapshot {
    }

    /** Whether {@code player} is in creative mode. */
    boolean creative(Player player);

    /** A copy of one of the item in the main hand of {@code player} when it is a hoe, or {@code null}. */
    @Nullable ItemStack hoe(Player player);

    /**
     * Whether the server's hoe does not till for {@code player} now: on a server version that has this rule, the off
     * hand holds an item that blocks attacks, such as a shield, and the player is not sneaking.
     */
    boolean shieldStopsTilling(Player player);

    /** The farmland a hoe makes, dry. */
    BlockData farmland();

    /** The hotbar slot {@code player} has selected, from 0 to 8. */
    int selected(Player player);

    /**
     * What {@code slot} of {@code player} holds as a seed: a stack of an item that places a block, with no data
     * beside what its type gives every stack, such as a custom name, lore or a model. {@code null} for an empty slot
     * and any other stack.
     *
     * @param slot {@link #OFF_HAND} or a hotbar slot
     */
    @Nullable Source source(Player player, int slot);

    /** Whether {@code data} placed at {@code target} stays there, as the server decides for a placed crop. */
    boolean survives(Block target, BlockData data);

    /** A copy of what the slot of {@code source} holds now, amount included. */
    Snapshot snapshot(Player player, Source source);

    /**
     * Takes one item from the slot of {@code source}, only when the slot holds exactly what {@code before} copied.
     *
     * @return whether one was taken
     */
    boolean take(Player player, Source source, Snapshot before);

    /** Damages the item in the main hand of {@code player} by {@code amount}, as the server does, before Unbreaking. */
    void wear(Player player, int amount);

    /** The block data of {@code block} with the age {@code age}. The block data must hold an age. */
    BlockData grown(Block block, int age);

    /** The age of {@code block} when it is a {@code crop} whose block data holds one, else -1. */
    int age(Block block, String crop);

    /** Plays the place sound of {@code data} at {@code block}. */
    void plantSound(Block block, BlockData data);

    /** Shows the particles and plays the sound of bone meal used on {@code block}. */
    void growEffect(Block block);

    /** Sends {@code player} its inventory as the server holds it. */
    void refresh(Player player);
}
