package so.alaz.glintwork.mechanic.bukkit;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import so.alaz.glintwork.mechanic.MinedFaces;

/**
 * Records the block and face each player starts to dig. Both events run on the thread that owns the player, before
 * the break of the block they name.
 */
public final class FaceListener implements Listener {

    private final MinedFaces faces;

    /** A listener that records into {@code faces}. */
    public FaceListener(MinedFaces faces) {
        this.faces = faces;
    }

    /** A left click on a block, which comes before every dig, an instant one included. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() == Action.LEFT_CLICK_BLOCK && event.getHand() == EquipmentSlot.HAND && block != null) {
            record(event.getPlayer(), block, event.getBlockFace());
        }
    }

    /** The first damage a player deals to a block. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamage(BlockDamageEvent event) {
        record(event.getPlayer(), event.getBlock(), event.getBlockFace());
    }

    private void record(Player player, Block block, BlockFace face) {
        faces.record(player.getUniqueId(), block.getWorld().getUID(), block.getX(), block.getY(), block.getZ(), face);
    }
}
