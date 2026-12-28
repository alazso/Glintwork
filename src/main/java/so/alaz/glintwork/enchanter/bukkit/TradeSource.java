package so.alaz.glintwork.enchanter.bukkit;

import io.papermc.paper.event.player.PlayerTradeEvent;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import so.alaz.glintwork.config.AcquisitionSettings;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.AcquisitionDraw;
import so.alaz.glintwork.enchanter.AcquisitionStats;

/** Rolls when a librarian gets a new trade, and keeps the permission at each purchase. */
public final class TradeSource implements Listener {

    private static final AcquisitionSource SOURCE = AcquisitionSource.TRADES;

    private final Supplier<AcquisitionSettings> settings;
    private final Supplier<Categories> categories;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final BooleanSupplier chances;
    private final BooleanSupplier standby;
    private final AcquisitionGifts gifts;
    private final AcquisitionStats stats;
    private final RandomGenerator random;
    private final Predicate<Villager> librarian;

    /**
     * @param settings gives the settings in effect
     * @param categories gives the categories in effect
     * @param enchantments gives the enchantments in effect
     * @param chances whether books have percents
     * @param standby whether no source gives anything
     * @param gifts makes the gifts and tells players
     * @param stats counts what the source did
     * @param random draws the rolls and the gifts
     */
    public TradeSource(Supplier<AcquisitionSettings> settings, Supplier<Categories> categories,
                       Supplier<EnchantmentRegistry> enchantments, BooleanSupplier chances,
                       BooleanSupplier standby, AcquisitionGifts gifts, AcquisitionStats stats,
                       RandomGenerator random) {
        this(settings, categories, enchantments, chances, standby, gifts, stats, random, TradeSource::librarian);
    }

    /**
     * A source that asks {@code librarian} whether a villager is a librarian.
     *
     * @param settings gives the settings in effect
     * @param categories gives the categories in effect
     * @param enchantments gives the enchantments in effect
     * @param chances whether books have percents
     * @param standby whether no source gives anything
     * @param gifts makes the gifts and tells players
     * @param stats counts what the source did
     * @param random draws the rolls and the gifts
     * @param librarian whether a villager has the librarian profession
     */
    TradeSource(Supplier<AcquisitionSettings> settings, Supplier<Categories> categories,
                Supplier<EnchantmentRegistry> enchantments, BooleanSupplier chances, BooleanSupplier standby,
                AcquisitionGifts gifts, AcquisitionStats stats, RandomGenerator random,
                Predicate<Villager> librarian) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.categories = Objects.requireNonNull(categories, "categories");
        this.enchantments = Objects.requireNonNull(enchantments, "enchantments");
        this.chances = Objects.requireNonNull(chances, "chances");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.gifts = Objects.requireNonNull(gifts, "gifts");
        this.stats = Objects.requireNonNull(stats, "stats");
        this.random = Objects.requireNonNull(random, "random");
        this.librarian = Objects.requireNonNull(librarian, "librarian");
    }

    /**
     * Rolls for a new enchanted book trade of a librarian of {@code min-level} or higher, and makes the trade sell
     * the gift in place of the vanilla book when the roll passes. No player takes part, so no permission is asked.
     * Runs on the thread of the villager.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAcquire(VillagerAcquireTradeEvent event) {
        AcquisitionSettings.Trades trades = settings.get().trades();
        if (!trades.common().enabled() || standby.getAsBoolean()) {
            return;
        }
        MerchantRecipe vanilla = event.getRecipe();
        if (!(event.getEntity() instanceof Villager villager) || !librarian.test(villager)
            || vanilla.getResult().getType() != Material.ENCHANTED_BOOK) {
            return;
        }
        if (villager.getVillagerLevel() < trades.minLevel()) {
            return;
        }
        if (!trades.common().worlds().matches(villager.getWorld().getName())) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.WORLD);
            return;
        }
        stats.rolled(SOURCE);
        if (!AcquisitionDraw.passes(trades.chance(), random)) {
            return;
        }
        AcquisitionDraw.draw(trades.common().weights(), trades.common().gives(), categories.get(),
            enchantments.get(), chances.getAsBoolean(), random).ifPresentOrElse(gift -> {
                event.setRecipe(replaced(vanilla, gifts.item(gift), trades));
                stats.given(SOURCE, gift.kind());
            }, () -> stats.empty(SOURCE));
    }

    /**
     * Refuses the take of a villager trade whose result is a Glintwork book or lost book by a player without the
     * permission of the source, whether the source is on or not, so the permission also closes trades made
     * earlier. Runs on the thread of the player.
     */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent event) {
        if (!gifts.found(event.getTrade().getResult())) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission(SOURCE.permission())) {
            event.setCancelled(true);
            gifts.refuseTrade(player);
        }
    }

    /**
     * The trade that sells {@code result} in place of {@code vanilla}: the ingredients, uses, experience reward,
     * villager experience, price multiplier, demand and special price of {@code vanilla}, the max uses of
     * {@code trades}, and discounts ignored unless {@code trades} allows them.
     */
    static MerchantRecipe replaced(MerchantRecipe vanilla, ItemStack result, AcquisitionSettings.Trades trades) {
        MerchantRecipe recipe = new MerchantRecipe(result, vanilla.getUses(), trades.maxUses(),
            vanilla.hasExperienceReward(), vanilla.getVillagerExperience(), vanilla.getPriceMultiplier(),
            vanilla.getDemand(), vanilla.getSpecialPrice(), !trades.discounts());
        recipe.setIngredients(vanilla.getIngredients());
        return recipe;
    }

    /** Whether {@code villager} has the librarian profession. Needs a running server. */
    private static boolean librarian(Villager villager) {
        return Villager.Profession.LIBRARIAN.equals(villager.getProfession());
    }
}
