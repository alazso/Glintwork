package so.alaz.glintwork.drop.bukkit;

import io.papermc.paper.block.TileStateInventoryHolder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import org.bukkit.block.BlockState;
import org.bukkit.block.Campfire;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.Lootable;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.drop.DropTransforms;
import so.alaz.glintwork.engine.DropBox;

/**
 * Reads the facts of a block drop into a {@link DropBox} and applies the box to the drops of the event: smelting and
 * bonus items when block_drop fires, the counters and the pickup once the drop stands.
 */
public final class BukkitDrops {

    /**
     * What block_drop did to the drops of one event when it fired, kept until the drop stands.
     *
     * @param box the requests of the effects
     * @param result what smelting and bonus items made
     * @param offered the items of the drop list when smelting and bonus items finished, when {@code box} asks for a
     *     pickup
     */
    public record Shaped(DropBox box, DropTransforms.Result result, List<Item> offered) {

        /** {@code box} with no transform applied and no item offered to a pickup. */
        public static Shaped untouched(DropBox box) {
            return new Shaped(box, DropTransforms.Result.NONE, List.of());
        }
    }

    private final FurnaceRecipes recipes;
    private final DropTransforms transforms;
    private final Predicate<ItemStack> silkTouch;
    private final Predicate<Entity> owned;

    /**
     * @param recipes the furnace recipes smelting uses
     * @param transforms applies a box
     * @param silkTouch whether a tool has Silk Touch
     * @param owned whether the calling thread owns an entity
     */
    public BukkitDrops(FurnaceRecipes recipes, DropTransforms transforms, Predicate<ItemStack> silkTouch,
                       Predicate<Entity> owned) {
        this.recipes = Objects.requireNonNull(recipes, "recipes");
        this.transforms = Objects.requireNonNull(transforms, "transforms");
        this.silkTouch = Objects.requireNonNull(silkTouch, "silkTouch");
        this.owned = Objects.requireNonNull(owned, "owned");
    }

    /** The box of {@code event}, with the facts of its block. Call it on the thread of the event. */
    public DropBox box(BlockDropItemEvent event) {
        BlockState state = event.getBlockState();
        Player player = event.getPlayer();
        boolean ours = owned.test(player);
        return new DropBox(ServerMaterials.id(state.getType()), heldItems(state),
            silkTouch.test(player.getInventory().getItemInMainHand()), ours,
            ours && player.isOnline() && !player.isDead());
    }

    /**
     * Smelts the drops of {@code event} and adds the bonus items as {@code box} asks, counting nothing. Call it on the
     * thread of the event when block_drop fires.
     */
    public Shaped transform(BlockDropItemEvent event, DropBox box) {
        if (!box.requested()) {
            return Shaped.untouched(box);
        }
        List<Item> items = event.getItems();
        DropTransforms.Result result = transforms.transform(box,
            new EventDrops(items, event.getPlayer().getInventory(), recipes, List.of()));
        return new Shaped(box, result,
            box.picksUp() ? Collections.unmodifiableList(new ArrayList<>(items)) : List.of());
    }

    /**
     * Counts what {@link #transform} did and moves the offered drops that are still in the list into the inventory
     * when the box asks for it. Call it on the thread of the event once the drop stands.
     */
    public void settle(BlockDropItemEvent event, Shaped shaped) {
        DropBox box = shaped.box();
        if (!box.requested() && box.left().isEmpty()) {
            return;
        }
        Player player = event.getPlayer();
        boolean present = owned.test(player) && player.isOnline() && !player.isDead();
        transforms.settle(box, shaped.result(),
            new EventDrops(event.getItems(), player.getInventory(), recipes, shaped.offered()), present);
    }

    /**
     * Whether {@code state} held loose items that drop beside the block: a loot table not yet rolled, or the
     * contents of a container other than a shulker box, or campfire food. A shulker box keeps its contents inside
     * its own item.
     */
    static boolean heldItems(BlockState state) {
        if (state instanceof Lootable lootable && lootable.getLootTable() != null) {
            return true;
        }
        if (state instanceof ShulkerBox) {
            return false;
        }
        if (state instanceof TileStateInventoryHolder holder) {
            return !holder.getSnapshotInventory().isEmpty();
        }
        if (state instanceof Campfire campfire) {
            for (int slot = 0; slot < campfire.getSize(); slot++) {
                ItemStack item = campfire.getItem(slot);
                if (item != null && !item.isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }
}
