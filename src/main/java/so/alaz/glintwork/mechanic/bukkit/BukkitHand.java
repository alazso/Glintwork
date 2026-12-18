package so.alaz.glintwork.mechanic.bukkit;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Tool;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.glintwork.mechanic.Hand;

/** The main hand of one player, read through its data components. */
final class BukkitHand implements Hand {

    private final Player player;
    private final String enchantment;
    private final EquipmentReader equipment;

    BukkitHand(Player player, String enchantment, EquipmentReader equipment) {
        this.player = player;
        this.enchantment = enchantment;
        this.equipment = equipment;
    }

    @Override
    public State read() {
        ItemStack tool = player.getInventory().getItemInMainHand();
        boolean unbreakable = tool.hasData(DataComponentTypes.UNBREAKABLE);
        Integer max = tool.getData(DataComponentTypes.MAX_DAMAGE);
        int remaining = unbreakable || max == null ? Integer.MAX_VALUE
            : max - tool.getDataOrDefault(DataComponentTypes.DAMAGE, 0);
        Tool component = tool.getData(DataComponentTypes.TOOL);
        int level = equipment.stored(tool).stream().filter(stored -> stored.id().equals(enchantment))
            .mapToInt(StoredEnchant::level).max().orElse(0);
        return new State(ServerMaterials.id(tool.getType()), !tool.isEmpty(), unbreakable, remaining,
            component == null ? 0 : component.damagePerBlock(), level);
    }
}
