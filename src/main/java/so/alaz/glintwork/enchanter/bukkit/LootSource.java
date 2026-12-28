package so.alaz.glintwork.enchanter.bukkit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseLootEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootTable;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.AcquisitionSettings;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.AcquisitionDraw;
import so.alaz.glintwork.enchanter.AcquisitionStats;
import so.alaz.glintwork.item.ItemData;

/** Rolls when a player's opening fills a container from a loot table, or a vault rewards a player. */
public final class LootSource implements Listener {

    /** The mark a container gets when the source rolls for it: {@code glintwork:loot_rolled}, a byte of 1. */
    static final NamespacedKey ROLLED = new NamespacedKey(ItemData.NAMESPACE, "loot_rolled");

    private static final AcquisitionSource SOURCE = AcquisitionSource.LOOT;

    private final Supplier<AcquisitionSettings> settings;
    private final Supplier<Categories> categories;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final BooleanSupplier chances;
    private final BooleanSupplier standby;
    private final AcquisitionGifts gifts;
    private final AcquisitionStats stats;
    private final RandomGenerator random;

    /**
     * @param settings gives the settings in effect
     * @param categories gives the categories in effect
     * @param enchantments gives the enchantments in effect
     * @param chances whether books have percents
     * @param standby whether no source gives anything
     * @param gifts makes the gifts
     * @param stats counts what the source did
     * @param random draws the rolls and the gifts
     */
    public LootSource(Supplier<AcquisitionSettings> settings, Supplier<Categories> categories,
                      Supplier<EnchantmentRegistry> enchantments, BooleanSupplier chances, BooleanSupplier standby,
                      AcquisitionGifts gifts, AcquisitionStats stats, RandomGenerator random) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.categories = Objects.requireNonNull(categories, "categories");
        this.enchantments = Objects.requireNonNull(enchantments, "enchantments");
        this.chances = Objects.requireNonNull(chances, "chances");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.gifts = Objects.requireNonNull(gifts, "gifts");
        this.stats = Objects.requireNonNull(stats, "stats");
        this.random = Objects.requireNonNull(random, "random");
    }

    /**
     * Rolls for a fill at a player's opening of a container whose loot table a line of {@code tables} gives a
     * chance, and adds the book to the loot when the roll passes. A container rolls once while {@code refills} is
     * off, and a container without a free slot for the book does not roll. Runs on the thread of the container.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFill(LootGenerateEvent event) {
        AcquisitionSettings.Loot loot = settings.get().loot();
        if (!loot.common().enabled() || standby.getAsBoolean()) {
            return;
        }
        if (event.isPlugin() && !loot.pluginFills() || !(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!loot.common().worlds().matches(event.getWorld().getName())) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.WORLD);
            return;
        }
        int chance = chance(loot, event.getLootTable());
        if (chance == 0) {
            return;
        }
        InventoryHolder holder = event.getInventoryHolder();
        PersistentDataContainer marks = marks(holder);
        if (marks != null && marks.has(ROLLED, PersistentDataType.BYTE) && !loot.refills()) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.REFILLED);
            return;
        }
        if (!player.hasPermission(SOURCE.permission())) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.PERMISSION);
            return;
        }
        if (!room(stacks(event.getLoot()), free(holder))) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.NO_ROOM);
            return;
        }
        if (marks != null) {
            marks.set(ROLLED, PersistentDataType.BYTE, (byte) 1);
        }
        roll(loot, chance, event.getLoot(), event::setLoot);
    }

    /**
     * Rolls for the reward a trial chamber vault gives a player, and adds the book to it when the roll passes.
     * Vanilla rewards each player once per vault, so a vault keeps no mark. Runs on the thread of the vault.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVault(BlockDispenseLootEvent event) {
        AcquisitionSettings.Loot loot = settings.get().loot();
        if (!loot.common().enabled() || standby.getAsBoolean()) {
            return;
        }
        Block block = event.getBlock();
        Player player = event.getPlayer();
        if (block.getType() != Material.VAULT || player == null) {
            return;
        }
        if (!loot.common().worlds().matches(block.getWorld().getName())) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.WORLD);
            return;
        }
        int chance = chance(loot, event.getLootTable());
        if (chance == 0) {
            return;
        }
        if (!player.hasPermission(SOURCE.permission())) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.PERMISSION);
            return;
        }
        roll(loot, chance, event.getDispensedLoot(), event::setDispensedLoot);
    }

    /** Counts a roll and, when it passes and a category is left, hands {@code set} the loot with the book added. */
    private void roll(AcquisitionSettings.Loot loot, int chance, List<ItemStack> drawn,
                      Consumer<List<ItemStack>> set) {
        stats.rolled(SOURCE);
        if (!AcquisitionDraw.passes(chance, random)) {
            return;
        }
        AcquisitionDraw.draw(loot.common().weights(), loot.common().gives(), categories.get(), enchantments.get(),
            chances.getAsBoolean(), random).ifPresentOrElse(gift -> {
                List<ItemStack> filled = new ArrayList<>(drawn);
                filled.add(gifts.item(gift));
                set.accept(filled);
                stats.given(SOURCE, gift.kind());
            }, () -> stats.empty(SOURCE));
    }

    /** The chance {@code loot} gives {@code table}, 0 when no line matches it. */
    private static int chance(AcquisitionSettings.Loot loot, @Nullable LootTable table) {
        if (table == null) {
            return 0;
        }
        OptionalInt chance = loot.chance(table.getKey().asString());
        return chance.orElse(0);
    }

    /** Whether a fill of {@code stacks} non-empty stacks into {@code free} empty slots leaves a slot for one more. */
    static boolean room(int stacks, int free) {
        return stacks < free;
    }

    /**
     * The empty slots of the inventory a fill of {@code holder} goes into: the block inventory of a chest, which one
     * half of a double chest is, else the inventory of {@code holder}; -1 for no holder.
     */
    static int free(@Nullable InventoryHolder holder) {
        if (holder == null) {
            return -1;
        }
        Inventory inventory = holder instanceof Chest chest ? chest.getBlockInventory() : holder.getInventory();
        int free = 0;
        for (ItemStack stack : inventory.getContents()) {
            if (stack == null || stack.isEmpty()) {
                free++;
            }
        }
        return free;
    }

    /**
     * Where the mark of {@code holder} is kept: the data of the live block entity of a block container, by
     * {@code getBlock().getState(false)}, since the holder of the event is a copy; the data of an entity such as a
     * chest minecart; {@code null} for any other holder.
     */
    static @Nullable PersistentDataContainer marks(@Nullable InventoryHolder holder) {
        if (holder instanceof BlockState copy) {
            return copy.getBlock().getState(false) instanceof TileState live ? live.getPersistentDataContainer() : null;
        }
        return holder instanceof Entity entity ? entity.getPersistentDataContainer() : null;
    }

    private static int stacks(Collection<ItemStack> loot) {
        int stacks = 0;
        for (ItemStack stack : loot) {
            if (stack != null && !stack.isEmpty()) {
                stacks++;
            }
        }
        return stacks;
    }
}
