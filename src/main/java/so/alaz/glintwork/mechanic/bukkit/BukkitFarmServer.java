package so.alaz.glintwork.mechanic.bukkit;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Effect;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.SoundGroup;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockType;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.PlayerInventory;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.mechanic.FarmServer;

/**
 * The farming effects' view of a Paper or Folia server. Every method runs on the thread that owns the player and
 * the blocks it is given; none changes a block.
 */
public final class BukkitFarmServer implements FarmServer {

    private static final Pattern VERSION = Pattern.compile("^(\\d{1,4})\\.(\\d{1,4})");

    private final boolean shieldRule;
    private final Items items;

    /**
     * @param version the Minecraft version of the server, such as {@code 26.1.2}; from 26.3 on, a hoe in the main
     *     hand does not till while the off hand holds an item that blocks attacks and the player is not sneaking
     */
    public BukkitFarmServer(String version) {
        this(shieldRule(version), new ServerItems());
    }

    /**
     * @param shieldRule whether a hoe in the main hand does not till while the off hand holds an item that blocks
     *     attacks and the player is not sneaking
     * @param items what the server's registries hold about items
     */
    BukkitFarmServer(boolean shieldRule, Items items) {
        this.shieldRule = shieldRule;
        this.items = items;
    }

    /** Whether the server of {@code version} applies the shield rule to a hoe: 26.3 and later. */
    static boolean shieldRule(String version) {
        Matcher matcher = VERSION.matcher(version);
        if (!matcher.find()) {
            return false;
        }
        int major = Integer.parseInt(matcher.group(1));
        int minor = Integer.parseInt(matcher.group(2));
        return major > 26 || major == 26 && minor >= 3;
    }

    @Override
    public boolean creative(Player player) {
        return player.getGameMode() == GameMode.CREATIVE;
    }

    @Override
    public @Nullable ItemStack hoe(Player player) {
        ItemStack main = player.getInventory().getItemInMainHand();
        return items.hoe(main.getType()) ? main.asOne() : null;
    }

    @Override
    public boolean shieldStopsTilling(Player player) {
        return shieldRule && !player.isSneaking() && items.blocksAttacks(player.getInventory().getItemInOffHand());
    }

    @Override
    public BlockData farmland() {
        Farmland farmland = (Farmland) Material.FARMLAND.createBlockData();
        farmland.setMoisture(0);
        return farmland;
    }

    @Override
    public int selected(Player player) {
        return player.getInventory().getHeldItemSlot();
    }

    @Override
    public @Nullable Source source(Player player, int slot) {
        ItemStack stack = player.getInventory().getItem(slot);
        if (stack == null || stack.isEmpty() || !stack.isSimilar(items.plain(stack.getType()))) {
            return null;
        }
        Placed placed = items.block(stack.getType());
        return placed == null ? null : new Source(slot, placed.id(), stack.asOne(), placed.data());
    }

    @Override
    public boolean survives(Block target, BlockData data) {
        return data.isSupported(target);
    }

    @Override
    public Snapshot snapshot(Player player, Source source) {
        ItemStack held = player.getInventory().getItem(source.slot());
        return new Copy(held == null ? null : held.clone());
    }

    @Override
    public boolean take(Player player, Source source, Snapshot before) {
        PlayerInventory inventory = player.getInventory();
        ItemStack now = inventory.getItem(source.slot());
        ItemStack copy = before instanceof Copy found ? found.item() : null;
        if (now == null || copy == null || now.isEmpty() || !now.equals(copy)) {
            return false;
        }
        inventory.setItem(source.slot(), now.getAmount() <= 1 ? null : now.asQuantity(now.getAmount() - 1));
        return true;
    }

    @Override
    public void wear(Player player, int amount) {
        player.damageItemStack(EquipmentSlot.HAND, amount);
    }

    @Override
    public BlockData grown(Block block, int age) {
        BlockData data = block.getBlockData();
        if (data instanceof Ageable ageable) {
            ageable.setAge(age);
        }
        return data;
    }

    @Override
    public int age(Block block, String crop) {
        return ServerMaterials.id(block.getType()).equals(crop) && block.getBlockData() instanceof Ageable ageable
            ? ageable.getAge() : -1;
    }

    @Override
    public void plantSound(Block block, BlockData data) {
        SoundGroup group = data.getSoundGroup();
        block.getWorld().playSound(block.getLocation().toCenterLocation(), group.getPlaceSound(), SoundCategory.BLOCKS,
            (group.getVolume() + 1f) / 2f, group.getPitch() * 0.8f);
    }

    @Override
    public void growEffect(Block block) {
        block.getWorld().playEffect(block.getLocation(), Effect.BONE_MEAL_USE, 15);
    }

    @Override
    public void refresh(Player player) {
        player.updateInventory();
    }

    /**
     * What a slot held right before a place.
     *
     * @param item a copy of the stack, {@code null} for an empty slot
     */
    private record Copy(@Nullable ItemStack item) implements Snapshot {
    }

    /** What the server's registries hold about items. */
    interface Items {

        /** Whether an item of {@code type} is a hoe. */
        boolean hoe(Material type);

        /** Whether {@code stack} blocks attacks, as a shield does. */
        boolean blocksAttacks(ItemStack stack);

        /** A new stack of {@code type} that holds only the data its type gives every stack. */
        ItemStack plain(Material type);

        /** The block an item of {@code type} places, or {@code null} when it places none. */
        @Nullable Placed block(Material type);
    }

    /**
     * The block an item places.
     *
     * @param id the id of its type, such as {@code wheat}
     * @param data the block at its first stage
     */
    record Placed(String id, BlockData data) {
    }

    /** The registries of the running server. */
    private static final class ServerItems implements Items {

        @Override
        public boolean hoe(Material type) {
            return Tag.ITEMS_HOES.isTagged(type);
        }

        @Override
        public boolean blocksAttacks(ItemStack stack) {
            return stack.hasData(DataComponentTypes.BLOCKS_ATTACKS);
        }

        @Override
        public ItemStack plain(Material type) {
            return ItemStack.of(type);
        }

        @Override
        public @Nullable Placed block(Material type) {
            ItemType item = type.asItemType();
            if (item == null || !item.hasBlockType()) {
                return null;
            }
            BlockType block = item.getBlockType();
            return new Placed(block.getKey().getKey(), block.createBlockData());
        }
    }
}
