package so.alaz.glintwork.enchanter.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;
import static so.alaz.glintwork.enchanter.ShopFixtures.scripted;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.AcquisitionSettings;
import so.alaz.glintwork.config.AcquisitionSettings.Common;
import so.alaz.glintwork.config.AcquisitionSettings.Fishing;
import so.alaz.glintwork.config.AcquisitionSettings.Gives;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.AcquisitionStats;
import so.alaz.glintwork.enchanter.Gift;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.engine.MotionTracker;
import so.alaz.glintwork.engine.bukkit.TriggerListener;
import so.alaz.glintwork.item.Book;
import so.alaz.taffy.platform.WorldMatcher;

class FishingSourceTest {

    private static final AcquisitionSource FISHING = AcquisitionSource.FISHING;
    private static final Categories SHIPPED = ShopFixtures.shipped();
    private static final UUID WORLD = UUID.randomUUID();
    private static final long MINUTE = Duration.ofMinutes(1).toNanos();
    private static final long SECOND = Duration.ofSeconds(1).toNanos();

    /** One enchantment of each shipped category, each with a highest level of 5. */
    private static final EnchantmentRegistry ENCHANTMENTS = registry(enchantment("a_common", true, 5, "common"),
        enchantment("d_rare", true, 5, "rare"), enchantment("e_legendary", true, 5, "legendary"),
        enchantment("f_mythical", true, 5, "mythical"), enchantment("g_glintwork", true, 5, "glintwork"));

    private final AcquisitionGifts gifts = mock(AcquisitionGifts.class);
    private final AcquisitionStats stats = mock(AcquisitionStats.class);
    private final ItemStack handed = mock(ItemStack.class);
    private final Player player = mock(Player.class);
    private final List<MotionTracker.Sample> asked = new ArrayList<>();
    private AcquisitionSettings settings = fishing(Gives.LOST_BOOK, AcquisitionSettings.WHOLE, true,
        Duration.ofMinutes(5), "*");
    private boolean standby;
    private RandomGenerator script = scripted();
    private MotionTracker.Sample view = sample(0, 0, 0);
    private final FishingSource source;

    FishingSourceTest() {
        when(gifts.item(any())).thenReturn(handed);
        when(handed.isSimilar(handed)).thenReturn(true);
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(player.getWorld()).thenReturn(world);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.hasPermission(FISHING.permission())).thenReturn(true);
        RandomGenerator random = new RandomGenerator() {
            @Override
            public long nextLong() {
                return script.nextLong();
            }

            @Override
            public int nextInt(int bound) {
                return script.nextInt(bound);
            }
        };
        source = new FishingSource(() -> settings, () -> SHIPPED, () -> ENCHANTMENTS, () -> false, () -> standby,
            gifts, stats, random, angler -> {
                asked.add(view);
                return view;
            });
    }

    /** One reel of a hook, with the fish it caught from the water before the server adds it to the world. */
    private final class Reel {

        final FishHook hook = mock(FishHook.class);
        final ItemStack fish = mock(ItemStack.class);
        final Item caught = mock(Item.class);
        final PlayerFishEvent event;

        /** A plain stack of {@code amount} of {@code type} caught in open water by a new hook. */
        Reel(Material type, int amount) {
            when(hook.getUniqueId()).thenReturn(UUID.randomUUID());
            when(hook.isInOpenWater()).thenReturn(true);
            when(fish.getType()).thenReturn(type);
            when(fish.getAmount()).thenReturn(amount);
            when(caught.getItemStack()).thenReturn(fish);
            event = new PlayerFishEvent(player, caught, hook, PlayerFishEvent.State.CAUGHT_FISH);
        }

        /** A cod caught in open water by a new hook. */
        Reel() {
            this(Material.COD, 1);
        }

        /** Another reel of the same hook. */
        Reel(Reel same) {
            UUID id = same.hook.getUniqueId();
            when(hook.getUniqueId()).thenReturn(id);
            when(hook.isInOpenWater()).thenReturn(true);
            when(fish.getType()).thenReturn(Material.COD);
            when(caught.getItemStack()).thenReturn(fish);
            event = new PlayerFishEvent(player, caught, hook, PlayerFishEvent.State.CAUGHT_FISH);
        }
    }

    private static AcquisitionSettings fishing(Gives gives, int chance, boolean openWaterOnly, Duration turnedWithin,
                                               String... worlds) {
        AcquisitionSettings defaults = AcquisitionSettings.DEFAULTS;
        return new AcquisitionSettings(defaults.table(), defaults.loot(), new Fishing(new Common(true, gives,
            WorldMatcher.of(List.of(worlds)), AcquisitionSettings.WEIGHTS), chance, openWaterOnly, turnedWithin,
            defaults.fishing().replaces()), defaults.trades());
    }

    /** The player in one place, looking at {@code yaw} degrees, at {@code nanos}. */
    private static MotionTracker.Sample sample(float yaw, double x, long nanos) {
        return new MotionTracker.Sample(WORLD, x, 64, 0, yaw, 0, null, false, nanos);
    }

    private void usedUp() {
        assertThatThrownBy(() -> script.nextInt(1)).isInstanceOf(NoSuchElementException.class);
    }

    /** Runs both handlers for {@code reel}, as the server runs them for one event. */
    private void reel(Reel reel) {
        source.onFish(reel.event);
        when(reel.caught.getItemStack()).thenReturn(handed);
        source.onReelOutcome(reel.event);
    }

    /** Whether a cod reeled in with the view {@code at} by a new hook rolls, at a chance of 100 percent. */
    private boolean rolls(MotionTracker.Sample at) {
        view = at;
        script = scripted(0);
        Reel reel = new Reel();
        source.onFish(reel.event);
        script = scripted();
        return mockingDetails(reel.caught).getInvocations().stream()
            .anyMatch(call -> call.getMethod().getName().equals("setItemStack"));
    }

    @Test
    void onlyAPlainCatchOfAReplacedItemFromOpenWaterRolls() {
        Reel hooked = new Reel();
        when(hooked.caught.isValid()).thenReturn(true);
        Reel named = new Reel();
        when(named.fish.hasItemMeta()).thenReturn(true);
        Reel stick = new Reel(Material.STICK, 1);
        Reel puddle = new Reel();
        when(puddle.hook.isInOpenWater()).thenReturn(false);
        Reel entity = new Reel();
        PlayerFishEvent hookedEntity = new PlayerFishEvent(player, entity.caught, entity.hook,
            PlayerFishEvent.State.CAUGHT_ENTITY);

        for (Reel reel : List.of(hooked, named, stick, puddle)) {
            source.onFish(reel.event);
            verify(reel.caught, never()).setItemStack(any());
        }
        source.onFish(hookedEntity);

        verifyNoInteractions(stats, gifts);

        settings = fishing(Gives.LOST_BOOK, AcquisitionSettings.WHOLE, false, Duration.ofMinutes(5), "*");
        script = scripted(0);
        source.onFish(puddle.event);

        usedUp();
        verify(stats).rolled(FISHING);
        verify(puddle.caught).setItemStack(handed);
        for (Material fish : List.of(Material.SALMON, Material.PUFFERFISH, Material.TROPICAL_FISH)) {
            script = scripted(0);
            source.onFish(new Reel(fish, 1).event);
            usedUp();
        }
        verify(stats, times(4)).rolled(FISHING);
    }

    @Test
    void oneHookRollsOnceEvenWhenItsReelIsCancelledAndTriedAgain() throws Exception {
        Reel first = new Reel();
        script = scripted(0);

        source.onFish(first.event);

        usedUp();
        verify(first.caught).setItemStack(handed);
        verify(stats).rolled(FISHING);
        verify(gifts, never()).tell(any(), any());
        verify(stats, never()).given(any(), any());

        when(first.caught.getItemStack()).thenReturn(handed);
        first.event.setCancelled(true);
        source.onReelOutcome(first.event);

        verify(gifts, never()).tell(any(), any());
        verify(stats, never()).given(any(), any());

        Reel again = new Reel(first);
        script = scripted();
        reel(again);

        verify(again.caught, never()).setItemStack(any());
        verify(stats).rolled(FISHING);
        verify(gifts, never()).tell(any(), any());

        Reel other = new Reel();
        script = scripted(60);
        source.onFish(other.event);

        verify(gifts, never()).tell(any(), any());
        when(other.caught.getItemStack()).thenReturn(handed);
        source.onReelOutcome(other.event);
        source.onReelOutcome(other.event);

        usedUp();
        Gift rare = new Gift(Gift.Kind.LOST_BOOK, "rare", null);
        verify(gifts).tell(player, rare);
        verify(stats).given(FISHING, Gift.Kind.LOST_BOOK);

        clearInvocations(gifts, stats);
        Reel replaced = new Reel();
        script = scripted(0);
        source.onFish(replaced.event);
        ItemStack salmon = mock(ItemStack.class);
        when(replaced.caught.getItemStack()).thenReturn(salmon);
        source.onReelOutcome(replaced.event);

        verify(stats).rolled(FISHING);
        verify(gifts, never()).tell(any(), any());
        verify(stats, never()).given(any(), any());

        source.onReelOutcome(new Reel().event);

        verify(gifts, never()).tell(any(), any());

        EventHandler outcome = FishingSource.class.getMethod("onReelOutcome", PlayerFishEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(outcome.priority()).isEqualTo(EventPriority.MONITOR);
        assertThat(outcome.ignoreCancelled()).isFalse();
    }

    @Test
    void theBookTakesThePlaceOfTheFishAsOneItemBeforeTheFishTrigger() throws Exception {
        Reel reel = new Reel();
        script = scripted(99);

        reel(reel);

        usedUp();
        Gift gift = new Gift(Gift.Kind.LOST_BOOK, "glintwork", null);
        verify(gifts).item(gift);
        verify(reel.caught).setItemStack(handed);
        verify(gifts).tell(player, gift);
        verify(gifts, never()).hand(any(), any());

        EventHandler fish = FishingSource.class.getMethod("onFish", PlayerFishEvent.class)
            .getAnnotation(EventHandler.class);
        EventHandler trigger = TriggerListener.class.getMethod("onFish", PlayerFishEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(fish.priority()).isEqualTo(EventPriority.LOW);
        assertThat(fish.ignoreCancelled()).isTrue();
        assertThat(trigger.priority()).isEqualTo(EventPriority.HIGH);
        assertThat(fish.priority().getSlot()).isLessThan(trigger.priority().getSlot());
    }

    @Test
    void atTheShippedChanceDraw49GivesAndDraw50GivesNothing() {
        int shipped = AcquisitionSettings.DEFAULTS.fishing().chance();
        assertThat(shipped).isEqualTo(50);
        settings = fishing(Gives.BOOK, shipped, true, Duration.ofMinutes(5), "*");
        Reel passed = new Reel();
        script = scripted(49, 0, 0, 0);

        reel(passed);

        usedUp();
        Gift book = new Gift(Gift.Kind.BOOK, "common", Book.sure("a_common", 1));
        verify(gifts).item(book);
        verify(passed.caught).setItemStack(handed);
        verify(gifts).tell(player, book);
        verify(stats).given(FISHING, Gift.Kind.BOOK);

        clearInvocations(stats, gifts);
        Reel missed = new Reel();
        script = scripted(50);
        reel(missed);

        usedUp();
        verify(stats).rolled(FISHING);
        verify(missed.caught, never()).setItemStack(any());
        verifyNoInteractions(gifts);

        clearInvocations(stats);
        settings = fishing(Gives.BOOK, 0, true, Duration.ofMinutes(5), "*");
        script = scripted();
        reel(new Reel());

        verify(stats).rolled(FISHING);
        verifyNoInteractions(gifts);

        settings = fishing(Gives.LOST_BOOK, AcquisitionSettings.WHOLE, true, Duration.ofMinutes(5), "*");
        script = scripted(85);
        reel(new Reel());

        usedUp();
        verify(gifts).tell(player, new Gift(Gift.Kind.LOST_BOOK, "legendary", null));
    }

    @Test
    void anAnglerWhoHasNotTurnedForMoreThanFiveMinutesDoesNotRoll() {
        assertThat(rolls(sample(10, 0, 0))).isTrue();
        assertThat(rolls(sample(10, 0, 4 * MINUTE + 59 * SECOND))).isTrue();
        assertThat(rolls(sample(10, 0, 5 * MINUTE + SECOND))).isFalse();
        verify(stats).skipped(FISHING, AcquisitionStats.Skip.IDLE);
        assertThat(rolls(sample(10.5f, 0, 5 * MINUTE + 2 * SECOND))).isTrue();
        assertThat(rolls(sample(10.5f, 0, 9 * MINUTE))).isTrue();
        assertThat(rolls(sample(10.5f, 0, 11 * MINUTE))).isFalse();

        PlayerFishEvent cast = new PlayerFishEvent(player, null, mock(FishHook.class),
            PlayerFishEvent.State.FISHING);
        view = sample(40, 0, 12 * MINUTE);
        source.onFish(cast);

        assertThat(asked).last().isEqualTo(view);
        assertThat(rolls(sample(40, 0, 16 * MINUTE))).isTrue();
    }

    @Test
    void turnedWithinZeroRollsForAnUnmovingAngler() {
        settings = fishing(Gives.LOST_BOOK, AcquisitionSettings.WHOLE, true, Duration.ZERO, "*");

        assertThat(rolls(sample(0, 0, 0))).isTrue();
        assertThat(rolls(sample(0, 0, 60 * MINUTE))).isTrue();
        assertThat(asked).isEmpty();
        verify(stats, never()).skipped(any(), any());
    }

    @Test
    void aTeleportBetweenCastsIsNoTurn() {
        assertThat(rolls(sample(0, 0, 0))).isTrue();
        assertThat(rolls(sample(90, 1000, 4 * MINUTE))).isTrue();
        assertThat(rolls(sample(90, 1000, 5 * MINUTE + SECOND))).isFalse();
        verify(stats).skipped(FISHING, AcquisitionStats.Skip.IDLE);
    }

    @Test
    void aPlayerWhoLeftIsForgotten() throws Exception {
        assertThat(rolls(sample(0, 0, 0))).isTrue();
        PlayerQuitEvent quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(player);

        source.onQuit(quit);

        assertThat(rolls(sample(0, 0, 6 * MINUTE))).isTrue();
        assertThat(rolls(sample(0, 0, 11 * MINUTE + SECOND))).isFalse();
        assertThat(FishingSource.class.getMethod("onQuit", PlayerQuitEvent.class).getAnnotation(EventHandler.class)
            .priority()).isEqualTo(EventPriority.MONITOR);
    }

    @Test
    void aPlayerWithoutThePermissionOrInAnotherWorldDoesNotRollAndIsCounted() {
        when(player.hasPermission(FISHING.permission())).thenReturn(false);
        Reel denied = new Reel();
        source.onFish(denied.event);

        verify(stats).skipped(FISHING, AcquisitionStats.Skip.PERMISSION);
        verify(stats, never()).rolled(any());
        verify(denied.caught, never()).setItemStack(any());

        settings = fishing(Gives.LOST_BOOK, AcquisitionSettings.WHOLE, true, Duration.ofMinutes(5), "ocean*");
        source.onFish(new Reel().event);

        verify(stats).skipped(FISHING, AcquisitionStats.Skip.WORLD);
        verify(stats, never()).rolled(any());
        verifyNoInteractions(gifts);

        settings = fishing(Gives.LOST_BOOK, AcquisitionSettings.WHOLE, true, Duration.ofMinutes(5), "*");
        when(player.hasPermission(FISHING.permission())).thenReturn(true);
        script = scripted(0);
        source.onFish(denied.event);

        usedUp();
        verify(stats).rolled(FISHING);
    }

    @Test
    void aCatchOnStandbyOrWhileOffIsLeftAlone() {
        standby = true;
        Reel reel = new Reel();
        reel(reel);

        settings = AcquisitionSettings.DEFAULTS;
        standby = false;
        reel(reel);

        verifyNoInteractions(stats, gifts);
        verify(reel.caught, never()).setItemStack(any());
        verify(player, never()).hasPermission(anyString());
        assertThat(asked).isEmpty();
        assertThat(AcquisitionSettings.DEFAULTS.fishing().common().enabled()).isFalse();
    }

    @Test
    void aCaughtStackOfTwoFishBecomesOneBook() {
        Reel two = new Reel(Material.SALMON, 2);
        script = scripted(0);

        source.onFish(two.event);

        usedUp();
        verify(two.caught).setItemStack(handed);
        verify(gifts).item(new Gift(Gift.Kind.LOST_BOOK, "common", null));
        verify(two.fish, never()).asQuantity(anyInt());
    }

    @Test
    void aPassedRollWithNoCategoryLeftLeavesTheFish() {
        AcquisitionSettings defaults = AcquisitionSettings.DEFAULTS;
        settings = new AcquisitionSettings(defaults.table(), defaults.loot(), new Fishing(new Common(true,
            Gives.BOOK, WorldMatcher.of(List.of("*")), Map.of("epic", 1)), AcquisitionSettings.WHOLE,
            true, Duration.ofMinutes(5), defaults.fishing().replaces()), defaults.trades());
        Reel reel = new Reel();

        reel(reel);

        verify(stats).rolled(FISHING);
        verify(stats).empty(FISHING);
        verify(reel.caught, never()).setItemStack(any());
        verifyNoInteractions(gifts);
    }
}
