package so.alaz.glintwork.mechanic.bukkit;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Tool;
import java.util.Set;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.glintwork.mechanic.Hand;

/**
 * The main hand of one player, read through its data components and compared with the held slot and a copy of the
 * main hand item taken when this hand is made.
 */
final class BukkitHand implements Hand {

    /** What a break changes on the tool; the rest of the item must stay as it was. */
    private static final Set<DataComponentType> WEAR = Set.of(DataComponentTypes.DAMAGE);

    private final Player player;
    private final String enchantment;
    private final EquipmentReader equipment;
    private final int slot;
    private final ItemStack first;

    BukkitHand(Player player, String enchantment, EquipmentReader equipment) {
        this.player = player;
        this.enchantment = enchantment;
        this.equipment = equipment;
        PlayerInventory inventory = player.getInventory();
        this.slot = inventory.getHeldItemSlot();
        this.first = inventory.getItemInMainHand().clone();
    }

    @Override
    public State read() {
        PlayerInventory inventory = player.getInventory();
        ItemStack tool = inventory.getItemInMainHand();
        boolean same = inventory.getHeldItemSlot() == slot && tool.matchesWithoutData(first, WEAR, true);
        boolean unbreakable = tool.hasData(DataComponentTypes.UNBREAKABLE);
        Integer max = tool.getData(DataComponentTypes.MAX_DAMAGE);
        int remaining = unbreakable || max == null ? Integer.MAX_VALUE
            : max - tool.getDataOrDefault(DataComponentTypes.DAMAGE, 0);
        Tool component = tool.getData(DataComponentTypes.TOOL);
        int level = equipment.stored(tool).stream().filter(stored -> stored.id().equals(enchantment))
            .mapToInt(StoredEnchant::level).max().orElse(0);
        return new State(!tool.isEmpty(), same, unbreakable, remaining,
            component == null ? 0 : component.damagePerBlock(), level);
    }
}
