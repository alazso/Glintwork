package so.alaz.glintwork.mechanic.bukkit;

import java.util.function.Supplier;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.mechanic.BlockView;
import so.alaz.glintwork.mechanic.Hand;
import so.alaz.glintwork.mechanic.MiningServer;

/** The mining and farming effects' view of a Paper or Folia server. */
public final class BukkitMiningServer implements MiningServer {

    private final Supplier<EquipmentReader> equipment;

    /**
     * @param equipment gives the reader of the enchantments on an item; asked at each call of
     *     {@link #hand(Player, String)}, so it may be made after this server
     */
    public BukkitMiningServer(Supplier<EquipmentReader> equipment) {
        this.equipment = equipment;
    }

    @Override
    public BlockView view(Player player, Block origin) {
        return new BukkitBlockView(origin.getWorld(), player.getInventory().getItemInMainHand().clone());
    }

    @Override
    public Hand hand(Player player, String enchantment) {
        return new BukkitHand(player, enchantment, equipment.get());
    }

    @Override
    public String type(Block block) {
        return ServerMaterials.id(block.getType());
    }
}
