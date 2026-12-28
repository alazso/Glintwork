package so.alaz.glintwork.enchanter.bukkit;

import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.config.AcquisitionSettings;
import so.alaz.glintwork.config.AcquisitionSettings.Gives;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.AcquisitionDraw;
import so.alaz.glintwork.enchanter.AcquisitionStats;
import so.alaz.glintwork.enchanter.Gift;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.EnchantGate;
import so.alaz.glintwork.item.ItemEnchanter;

/** Rolls when a player enchants at an enchanting table. Runs on the thread of the player at the table. */
public final class TableSource implements Listener {

    /** The index of the third button, whose enchant costs three levels and three lapis. */
    static final int THIRD = 2;

    private static final AcquisitionSource SOURCE = AcquisitionSource.ENCHANTING_TABLE;

    private final Supplier<AcquisitionSettings> settings;
    private final Supplier<Categories> categories;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final BooleanSupplier chances;
    private final BooleanSupplier standby;
    private final ItemEnchanter enchanter;
    private final AcquisitionGifts gifts;
    private final AcquisitionStats stats;
    private final RandomGenerator random;

    /**
     * @param settings gives the settings in effect
     * @param categories gives the categories in effect
     * @param enchantments gives the enchantments in effect
     * @param chances whether books have percents
     * @param standby whether no source gives anything
     * @param enchanter puts an enchantment on the item at the table
     * @param gifts makes, hands and tells the gifts
     * @param stats counts what the source did
     * @param random draws the rolls and the gifts
     */
    public TableSource(Supplier<AcquisitionSettings> settings, Supplier<Categories> categories,
                       Supplier<EnchantmentRegistry> enchantments, BooleanSupplier chances, BooleanSupplier standby,
                       ItemEnchanter enchanter, AcquisitionGifts gifts, AcquisitionStats stats,
                       RandomGenerator random) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.categories = Objects.requireNonNull(categories, "categories");
        this.enchantments = Objects.requireNonNull(enchantments, "enchantments");
        this.chances = Objects.requireNonNull(chances, "chances");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.enchanter = Objects.requireNonNull(enchanter, "enchanter");
        this.gifts = Objects.requireNonNull(gifts, "gifts");
        this.stats = Objects.requireNonNull(stats, "stats");
        this.random = Objects.requireNonNull(random, "random");
    }

    /**
     * Rolls for an enchant that stands, with the third button at {@code min-cost} levels or more by a survival or
     * adventure player. A passed roll writes one enchantment on the item, or hands the player a book or a lost book,
     * as {@code gives} says; a book at the table is never written. An enchantment a plugin on the server cancels
     * gives nothing in its place and is counted. Runs at {@link EventPriority#MONITOR}, so no plugin cancels after
     * the item is written.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        AcquisitionSettings.Table table = settings.get().table();
        if (!table.common().enabled() || standby.getAsBoolean()) {
            return;
        }
        Player player = event.getEnchanter();
        GameMode mode = player.getGameMode();
        // The server enchants nothing for an event with no enchantment, or a cost above the level outside creative.
        if (event.getEnchantsToAdd().isEmpty()
            || mode != GameMode.CREATIVE && event.getExpLevelCost() > player.getLevel()) {
            return;
        }
        if (event.whichButton() != THIRD || event.getExpLevelCost() < table.minCost()
            || mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE) {
            return;
        }
        if (!table.common().worlds().matches(event.getEnchantBlock().getWorld().getName())) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.WORLD);
            return;
        }
        if (!player.hasPermission(SOURCE.permission())) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.PERMISSION);
            return;
        }
        stats.rolled(SOURCE);
        if (!AcquisitionDraw.passes(table.chance(), random)) {
            return;
        }
        Categories loaded = categories.get();
        EnchantmentRegistry registry = enchantments.get();
        boolean percents = chances.getAsBoolean();
        ItemStack item = event.getItem();
        Gives gives = table.common().gives();
        if (gives != Gives.ENCHANTMENT || item.getType() == Material.BOOK) {
            Gives kind = gives == Gives.ENCHANTMENT ? Gives.BOOK : gives;
            AcquisitionDraw.draw(table.common().weights(), kind, loaded, registry, percents, random)
                .ifPresentOrElse(gift -> hand(player, gift), () -> stats.empty(SOURCE));
            return;
        }
        Applicant applicant = Applicant.of(player);
        int vanilla = item.getEnchantments().size() + event.getEnchantsToAdd().size();
        Optional<Gift> drawn = AcquisitionDraw.forItem(table.common().weights(), loaded, registry,
            id -> enchanter.fitsNew(item, id, 1, applicant, vanilla), percents, random);
        if (drawn.isEmpty()) {
            stats.empty(SOURCE);
            return;
        }
        Gift gift = drawn.get();
        if (gift.kind() == Gift.Kind.ENCHANTMENT) {
            Book book = Objects.requireNonNull(gift.book(), "book");
            if (enchanter.cancelled(EnchantGate.Origin.of(EnchantGate.Route.ENCHANTING_TABLE, applicant), item,
                book.enchantment(), book.level(), applicant)) {
                stats.stopped(SOURCE);
                return;
            }
            if (enchanter.addAlongside(item, book.enchantment(), book.level(), applicant, vanilla)) {
                stats.given(SOURCE, Gift.Kind.ENCHANTMENT);
                gifts.tell(player, gift);
                return;
            }
            gift = AcquisitionDraw.book(loaded.find(gift.category()).orElseThrow(), registry, percents, random);
        }
        hand(player, gift);
    }

    private void hand(Player player, Gift gift) {
        gifts.hand(player, gifts.item(gift));
        stats.given(SOURCE, gift.kind());
        gifts.tell(player, gift);
    }
}
