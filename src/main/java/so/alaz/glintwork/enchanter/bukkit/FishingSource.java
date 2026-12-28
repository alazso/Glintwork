package so.alaz.glintwork.enchanter.bukkit;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.AcquisitionSettings;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.enchanter.AcquisitionDraw;
import so.alaz.glintwork.enchanter.AcquisitionStats;
import so.alaz.glintwork.enchanter.Gift;
import so.alaz.glintwork.engine.MotionCheck;
import so.alaz.glintwork.engine.MotionTracker;

/**
 * Rolls when a player reels in a fish. Keeps, for each player who fished since joining, the view of the last fish
 * event, the last hook that rolled, and the gift of the reel in progress; each entry is touched only by events of
 * its player, one at a time.
 */
public final class FishingSource implements Listener {

    private static final AcquisitionSource SOURCE = AcquisitionSource.FISHING;

    private final Supplier<AcquisitionSettings> settings;
    private final Supplier<Categories> categories;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final BooleanSupplier chances;
    private final BooleanSupplier standby;
    private final AcquisitionGifts gifts;
    private final AcquisitionStats stats;
    private final RandomGenerator random;
    private final Function<Player, MotionTracker.Sample> motion;
    private final Map<UUID, Angler> anglers = new ConcurrentHashMap<>();

    /** What the source keeps of one player. Only the events of that player read or write it. */
    private static final class Angler {
        final MotionTracker tracker = new MotionTracker();
        @Nullable UUID rolledHook;
        @Nullable Reel reel;
    }

    /** The gift that replaced the catch of {@code event}, and the item it became. */
    private record Reel(PlayerFishEvent event, Gift gift, ItemStack book) {
    }

    /**
     * @param settings gives the settings in effect
     * @param categories gives the categories in effect
     * @param enchantments gives the enchantments in effect
     * @param chances whether books have percents
     * @param standby whether no source gives anything
     * @param gifts makes the gifts and tells the players
     * @param stats counts what the source did
     * @param random draws the rolls and the gifts
     * @param motion reads the view of a player on the thread that owns the player
     */
    public FishingSource(Supplier<AcquisitionSettings> settings, Supplier<Categories> categories,
                         Supplier<EnchantmentRegistry> enchantments, BooleanSupplier chances,
                         BooleanSupplier standby, AcquisitionGifts gifts, AcquisitionStats stats,
                         RandomGenerator random, Function<Player, MotionTracker.Sample> motion) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.categories = Objects.requireNonNull(categories, "categories");
        this.enchantments = Objects.requireNonNull(enchantments, "enchantments");
        this.chances = Objects.requireNonNull(chances, "chances");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.gifts = Objects.requireNonNull(gifts, "gifts");
        this.stats = Objects.requireNonNull(stats, "stats");
        this.random = Objects.requireNonNull(random, "random");
        this.motion = Objects.requireNonNull(motion, "motion");
    }

    /**
     * Rolls for a plain fish of {@code replaces} reeled in from the water, once for each hook, and puts the book in
     * its place when the roll passes. Every fish event of the player samples the view while {@code turned-within}
     * is above zero. Runs at {@link EventPriority#LOW}, so the book is in place before the fish trigger at
     * {@link EventPriority#HIGH} reads the catch. Keeps the gift for {@link #onReelOutcome} and tells nothing.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        AcquisitionSettings.Fishing fishing = settings.get().fishing();
        if (!fishing.common().enabled() || standby.getAsBoolean()) {
            return;
        }
        Player player = event.getPlayer();
        Angler angler = anglers.computeIfAbsent(player.getUniqueId(), id -> new Angler());
        MotionCheck check = fishing.turnedWithin().isZero() ? null : angler.tracker.check(motion.apply(player));
        // A catch from the water is not in the world yet during the event; an item on the hook already is.
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH || !(event.getCaught() instanceof Item caught)
            || caught.isValid()) {
            return;
        }
        ItemStack stack = caught.getItemStack();
        if (stack.isEmpty() || stack.hasItemMeta()
            || !fishing.replaces().contains(ServerMaterials.id(stack.getType()))) {
            return;
        }
        FishHook hook = event.getHook();
        UUID hookId = hook.getUniqueId();
        if (hookId.equals(angler.rolledHook) || fishing.openWaterOnly() && !hook.isInOpenWater()) {
            return;
        }
        if (check != null && check.unturned(fishing.turnedWithin()) != null) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.IDLE);
            return;
        }
        if (!fishing.common().worlds().matches(player.getWorld().getName())) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.WORLD);
            return;
        }
        if (!player.hasPermission(SOURCE.permission())) {
            stats.skipped(SOURCE, AcquisitionStats.Skip.PERMISSION);
            return;
        }
        angler.rolledHook = hookId;
        stats.rolled(SOURCE);
        if (!AcquisitionDraw.passes(fishing.chance(), random)) {
            return;
        }
        Optional<Gift> drawn = AcquisitionDraw.draw(fishing.common().weights(), fishing.common().gives(),
            categories.get(), enchantments.get(), chances.getAsBoolean(), random);
        if (drawn.isEmpty()) {
            stats.empty(SOURCE);
            return;
        }
        ItemStack book = gifts.item(drawn.get());
        caught.setItemStack(book);
        angler.reel = new Reel(event, drawn.get(), book);
    }

    /**
     * Tells the player and counts the gift kept for this same event, only when the reel was not cancelled and the
     * caught item is still the book. Runs at {@link EventPriority#MONITOR}, after every plugin that may cancel the
     * reel, and receives a cancelled reel too, which drops the kept gift.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onReelOutcome(PlayerFishEvent event) {
        Angler angler = anglers.get(event.getPlayer().getUniqueId());
        if (angler == null) {
            return;
        }
        Reel reel = angler.reel;
        angler.reel = null;
        if (reel == null || reel.event() != event || event.isCancelled()) {
            return;
        }
        if (event.getCaught() instanceof Item caught && caught.getItemStack().isSimilar(reel.book())) {
            stats.given(SOURCE, reel.gift().kind());
            gifts.tell(event.getPlayer(), reel.gift());
        }
    }

    /** Drops what was kept for a player who left. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        anglers.remove(event.getPlayer().getUniqueId());
    }
}
