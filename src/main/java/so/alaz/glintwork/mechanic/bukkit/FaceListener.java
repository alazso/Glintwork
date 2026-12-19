package so.alaz.glintwork.mechanic.bukkit;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import so.alaz.glintwork.mechanic.MinedFaces;

/**
 * Records the block and face each player starts to dig, and drops the record when the player stops digging that
 * block. The events run on the thread that owns the player.
 */
public final class FaceListener implements Listener {

    private final MinedFaces faces;

    /** A listener that records into {@code faces}. */
    public FaceListener(MinedFaces faces) {
        this.faces = faces;
    }

    /**
     * A left click on a block, which comes before every dig, an instant one included. A cancelled click starts no
     * dig.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onClick(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() == Action.LEFT_CLICK_BLOCK && event.getHand() == EquipmentSlot.HAND && block != null) {
            record(event.getPlayer(), block, event.getBlockFace());
        }
    }

    /**
     * The first damage a player deals to a block. A cancelled damage is recorded too: plugins that dig their own way
     * cancel it and break the block for the player.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamage(BlockDamageEvent event) {
        record(event.getPlayer(), event.getBlock(), event.getBlockFace());
    }

    /**
     * A dig the player stopped before the block broke. The server also sends it for a block the player is not
     * digging, so only a record of that block is dropped.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onAbort(BlockDamageAbortEvent event) {
        Block block = event.getBlock();
        faces.forget(event.getPlayer().getUniqueId(), block.getWorld().getUID(), block.getX(), block.getY(),
            block.getZ());
    }

    private void record(Player player, Block block, BlockFace face) {
        faces.record(player.getUniqueId(), block.getWorld().getUID(), block.getX(), block.getY(), block.getZ(), face);
    }
}
