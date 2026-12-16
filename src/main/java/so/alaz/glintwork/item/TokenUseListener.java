package so.alaz.glintwork.item;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Dispenser;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Camel;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Wolf;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Keeps a token from being used as the plain item of its material: placed as a block, thrown, eaten, fed to an
 * animal, handed to an allay, used on a sign or fired by a dispenser. On standby a token in Glintwork's own format
 * stays kept, and a token in the format of another plugin is left to that plugin.
 */
public final class TokenUseListener implements Listener {

    /** Materials a horse, donkey, mule or llama eats from the hand. */
    private static final Set<Material> HORSE_FOOD = Set.of(Material.SUGAR, Material.WHEAT, Material.HAY_BLOCK,
        Material.APPLE, Material.CARROT, Material.GOLDEN_CARROT, Material.GOLDEN_APPLE,
        Material.ENCHANTED_GOLDEN_APPLE);

    /** Materials an animal takes or replaces in the hand without them being its breeding food. */
    private static final Set<Material> ANIMAL_TAKES = Set.of(Material.BUCKET, Material.BOWL, Material.BONE);

    private final Set<Location> ejecting = ConcurrentHashMap.newKeySet();

    private final Predicate<@Nullable ItemStack> token;
    private final Predicate<ItemStack> own;
    private final BooleanSupplier standby;
    private final BiConsumer<Location, Runnable> nextTick;

    /**
     * @param token whether an item is a book or another token
     * @param own whether an item holds the data of a token in Glintwork's own format
     * @param standby whether Glintwork stands by
     * @param nextTick runs a task one tick later on the thread that owns a location
     */
    public TokenUseListener(Predicate<@Nullable ItemStack> token, Predicate<ItemStack> own, BooleanSupplier standby,
                            BiConsumer<Location, Runnable> nextTick) {
        this.token = Objects.requireNonNull(token, "token");
        this.own = Objects.requireNonNull(own, "own");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.nextTick = Objects.requireNonNull(nextTick, "nextTick");
    }

    /** Whether a sign uses up an item of this material. */
    public static boolean signTakes(Material material) {
        return material == Material.INK_SAC || material == Material.GLOW_INK_SAC || material == Material.HONEYCOMB
            || Tag.ITEMS_DYES.isTagged(material);
    }

    /**
     * Whether a right click on a mob with an item uses the item up or hands it over. An allay takes any item into
     * its hand, and a dancing allay takes an amethyst shard to duplicate itself.
     *
     * @param allay whether the mob is an allay
     * @param material the material of the item
     * @param animal whether the mob is an animal
     * @param horse whether the mob is a horse, a donkey, a mule or a llama
     * @param breeds whether the item is the animal's breeding food
     * @param dye whether the item is a dye and the mob takes a dye
     */
    public static boolean mobTakes(boolean allay, Material material, boolean animal, boolean horse, boolean breeds,
                                   boolean dye) {
        return allay || mobTakes(material, animal, horse, breeds, dye);
    }

    /**
     * Whether a right click with a dye on this mob uses the dye up: a sheep takes it on its wool, a wolf or a cat
     * on its collar.
     *
     * @param mob the mob clicked
     */
    public static boolean takesDye(LivingEntity mob) {
        return mob instanceof Sheep || mob instanceof Wolf || mob instanceof Cat;
    }

    /**
     * Whether a right click on a mob that is no allay with an item of this material uses the item up.
     *
     * @param animal whether the mob is an animal
     * @param horse whether the mob is a horse, a donkey, a mule or a llama
     * @param breeds whether the item is the animal's breeding food
     * @param dye whether the item is a dye and the mob takes a dye
     */
    public static boolean mobTakes(Material material, boolean animal, boolean horse, boolean breeds, boolean dye) {
        return material == Material.NAME_TAG
            || horse && HORSE_FOOD.contains(material)
            || animal && (breeds || dye || ANIMAL_TAKES.contains(material));
    }

    /**
     * Whether the use of a token is refused: always for a token in Glintwork's own format, and for any other token
     * while Glintwork does not stand by. An item that is no token is never refused.
     *
     * @param token whether the item is a token
     * @param own whether the item holds the data of a token in Glintwork's own format
     * @param standby whether Glintwork stands by
     */
    public static boolean kept(boolean token, boolean own, boolean standby) {
        return token && (own || !standby);
    }

    private boolean kept(@Nullable ItemStack item) {
        return item != null && !item.isEmpty() && token.test(item)
            && kept(true, own.test(item), standby.getAsBoolean());
    }

    /** Refuses to place a token as a block. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (kept(event.getItemInHand())) {
            event.setCancelled(true);
        }
    }

    /**
     * Refuses the use of a token in the hand, and its use on a sign that would take it. Other blocks still answer
     * the click. A right click in the air arrives cancelled, so cancelled events are handled too.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if ((event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK)
            || item == null || !kept(item)) {
            return;
        }
        event.setUseItemInHand(Event.Result.DENY);
        Block clicked = event.getClickedBlock();
        if (clicked != null && Tag.ALL_SIGNS.isTagged(clicked.getType()) && signTakes(item.getType())) {
            event.setUseInteractedBlock(Event.Result.DENY);
        }
    }

    /**
     * Refuses a right click on a mob that would use the token up, and any right click on an allay with a token.
     * Mounting and other clicks stay.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFeed(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof LivingEntity mob)) {
            return;
        }
        ItemStack item = event.getPlayer().getInventory().getItem(event.getHand());
        if (kept(item) && mobTakes(mob instanceof Allay, item.getType(), mob instanceof Animals,
            mob instanceof AbstractHorse && !(mob instanceof Camel),
            mob instanceof Animals animal && animal.isBreedItem(item),
            Tag.ITEMS_DYES.isTagged(item.getType()) && takesDye(mob))) {
            event.setCancelled(true);
        }
    }

    /**
     * Keeps a dispenser from firing, placing or using a token, and drops the token in front of the dispenser one
     * tick later as the same item, once per dispenser and tick. A dropper is left alone.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.DISPENSER || !kept(event.getItem())) {
            return;
        }
        event.setCancelled(true);
        Location at = block.getLocation();
        if (!ejecting.add(at)) {
            return;
        }
        ItemStack fired = event.getItem().clone();
        nextTick.accept(at, () -> {
            ejecting.remove(at);
            eject(block, fired);
        });
    }

    private static void eject(Block block, ItemStack fired) {
        if (!(block.getState(false) instanceof Dispenser dispenser)
            || !(block.getBlockData() instanceof Directional directional)) {
            return;
        }
        Inventory inventory = dispenser.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack == null || !stack.isSimilar(fired)) {
                continue;
            }
            ItemStack dropped = stack.asOne();
            stack.subtract();
            inventory.setItem(slot, stack.isEmpty() ? null : stack);
            BlockFace face = directional.getFacing();
            Location front = block.getLocation().add(0.5 + face.getModX() * 0.7, 0.5 + face.getModY() * 0.7,
                0.5 + face.getModZ() * 0.7);
            Item entity = block.getWorld().dropItem(front, dropped);
            entity.setVelocity(face.getDirection().multiply(0.2));
            return;
        }
    }
}
