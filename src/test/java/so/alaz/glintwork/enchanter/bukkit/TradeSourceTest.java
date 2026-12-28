package so.alaz.glintwork.enchanter.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;
import static so.alaz.glintwork.enchanter.ShopFixtures.scripted;

import io.papermc.paper.event.player.PlayerTradeEvent;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.random.RandomGenerator;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import so.alaz.glintwork.config.AcquisitionSettings;
import so.alaz.glintwork.config.AcquisitionSettings.Common;
import so.alaz.glintwork.config.AcquisitionSettings.Gives;
import so.alaz.glintwork.config.AcquisitionSettings.Trades;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.AcquisitionStats;
import so.alaz.glintwork.enchanter.Gift;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.item.Book;
import so.alaz.taffy.platform.WorldMatcher;

class TradeSourceTest {

    private static final AcquisitionSource TRADES = AcquisitionSource.TRADES;
    private static final Categories SHIPPED = ShopFixtures.shipped();

    /** One enchantment of each shipped category, each with a highest level of 5. */
    private static final EnchantmentRegistry ENCHANTMENTS = registry(enchantment("a_common", true, 5, "common"),
        enchantment("d_rare", true, 5, "rare"), enchantment("e_legendary", true, 5, "legendary"),
        enchantment("f_mythical", true, 5, "mythical"), enchantment("g_glintwork", true, 5, "glintwork"));

    private final AcquisitionGifts gifts = mock(AcquisitionGifts.class);
    private final AcquisitionStats stats = mock(AcquisitionStats.class);
    private final ItemStack sold = item(Material.BOOK);
    private final Set<Villager> librarians = new HashSet<>();
    private AcquisitionSettings settings = trades(true, Gives.LOST_BOOK, 1000, false, "*");
    private boolean standby;

    TradeSourceTest() {
        when(gifts.item(any())).thenReturn(sold);
    }

    /**
     * A mocked item of {@code type} whose copy is itself, so a {@link MerchantRecipe}, which copies each
     * ingredient, holds the same item.
     */
    private static ItemStack item(Material type) {
        ItemStack item = mock(ItemStack.class);
        when(item.getType()).thenReturn(type);
        when(item.clone()).thenReturn(item);
        return item;
    }

    /** A new trade of a villager in the world "world", as the server offers it before the event. */
    private final class Acquire {

        final Villager villager = mock(Villager.class);
        final ItemStack emeralds = item(Material.EMERALD);
        final ItemStack book = item(Material.BOOK);
        final ItemStack result;
        final MerchantRecipe vanilla;
        final VillagerAcquireTradeEvent event = mock(VillagerAcquireTradeEvent.class);

        /** A trade of {@code result} by a librarian, or by another villager, of {@code level}. */
        Acquire(boolean librarian, int level, Material result) {
            this.result = item(result);
            World world = mock(World.class);
            when(world.getName()).thenReturn("world");
            when(villager.getWorld()).thenReturn(world);
            when(villager.getVillagerLevel()).thenReturn(level);
            if (librarian) {
                librarians.add(villager);
            }
            vanilla = new MerchantRecipe(this.result, 1, 12, true, 10, 0.2f, 3, -2, false);
            vanilla.setIngredients(List.of(emeralds, book));
            when(event.getEntity()).thenReturn(villager);
            when(event.getRecipe()).thenReturn(vanilla);
        }

        /** An enchanted book trade of an apprentice librarian. */
        Acquire() {
            this(true, 2, Material.ENCHANTED_BOOK);
        }
    }

    /** A take of the result of a villager trade by a player, who has the permission when {@code allowed}. */
    private static PlayerTradeEvent take(ItemStack result, Player player, boolean allowed) {
        when(player.hasPermission(TRADES.permission())).thenReturn(allowed);
        MerchantRecipe trade = new MerchantRecipe(result, 0, 4, true, 10, 0.2f, 0, 0, true);
        PlayerTradeEvent event = mock(PlayerTradeEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getTrade()).thenReturn(trade);
        return event;
    }

    private static AcquisitionSettings trades(boolean enabled, Gives gives, int chance, boolean discounts,
                                              String... worlds) {
        return trades(new Common(enabled, gives, WorldMatcher.of(List.of(worlds)), AcquisitionSettings.WEIGHTS),
            chance, discounts);
    }

    private static AcquisitionSettings trades(Common common, int chance, boolean discounts) {
        AcquisitionSettings defaults = AcquisitionSettings.DEFAULTS;
        return new AcquisitionSettings(defaults.table(), defaults.loot(), defaults.fishing(),
            new Trades(common, chance, 2, 4, discounts));
    }

    private TradeSource source(RandomGenerator random) {
        return new TradeSource(() -> settings, () -> SHIPPED, () -> ENCHANTMENTS, () -> false, () -> standby, gifts,
            stats, random, librarians::contains);
    }

    private static void usedUp(RandomGenerator random) {
        assertThatThrownBy(() -> random.nextInt(1)).isInstanceOf(NoSuchElementException.class);
    }

    private static MerchantRecipe offered(VillagerAcquireTradeEvent event) {
        ArgumentCaptor<MerchantRecipe> recipe = ArgumentCaptor.forClass(MerchantRecipe.class);
        verify(event).setRecipe(recipe.capture());
        return recipe.getValue();
    }

    @Test
    void atTheShippedChanceDraw999GivesAndDraw1000GivesNothing() {
        Acquire given = new Acquire();
        RandomGenerator random = scripted(999, 0);

        source(random).onAcquire(given.event);

        usedUp(random);
        verify(stats).rolled(TRADES);
        verify(gifts).item(new Gift(Gift.Kind.LOST_BOOK, "common", null));
        assertThat(offered(given.event).getResult()).isSameAs(sold);
        verify(stats).given(TRADES, Gift.Kind.LOST_BOOK);
        verify(gifts, never()).tell(any(), any());
        verify(gifts, never()).hand(any(), any());

        clearInvocations(stats, gifts);
        Acquire missed = new Acquire();
        random = scripted(1000);
        source(random).onAcquire(missed.event);

        usedUp(random);
        verify(stats).rolled(TRADES);
        verify(stats, never()).given(any(), any());
        verify(missed.event, never()).setRecipe(any());
        verifyNoInteractions(gifts);

        clearInvocations(stats);
        settings = trades(true, Gives.LOST_BOOK, 0, false, "*");
        Acquire zero = new Acquire();
        source(scripted()).onAcquire(zero.event);

        verify(zero.event, never()).setRecipe(any());
        verify(stats, never()).given(any(), any());
        verifyNoInteractions(gifts);

        settings = trades(true, Gives.BOOK, AcquisitionSettings.WHOLE, false, "*");
        Acquire sure = new Acquire();
        random = scripted(60, 0, 0);
        source(random).onAcquire(sure.event);

        usedUp(random);
        verify(gifts).item(new Gift(Gift.Kind.BOOK, "rare", Book.sure("d_rare", 2)));
        assertThat(offered(sure.event).getResult()).isSameAs(sold);
        verify(stats).given(TRADES, Gift.Kind.BOOK);
    }

    @Test
    void aNoviceLibrarianNeverRollsAtTheShippedMinLevel() {
        Acquire novice = new Acquire(true, 1, Material.ENCHANTED_BOOK);

        source(scripted()).onAcquire(novice.event);

        verifyNoInteractions(stats, gifts);
        verify(novice.event, never()).setRecipe(any());

        Acquire master = new Acquire(true, 5, Material.ENCHANTED_BOOK);
        source(scripted(0, 0)).onAcquire(master.event);

        verify(master.event).setRecipe(any());
    }

    @Test
    void onlyAnEnchantedBookTradeOfALibrarianRolls() {
        Acquire armorer = new Acquire(false, 3, Material.ENCHANTED_BOOK);
        Acquire paper = new Acquire(true, 3, Material.PAPER);
        Acquire wandering = new Acquire();
        WanderingTrader trader = mock(WanderingTrader.class);
        when(wandering.event.getEntity()).thenReturn(trader);

        source(scripted()).onAcquire(armorer.event);
        source(scripted()).onAcquire(paper.event);
        source(scripted()).onAcquire(wandering.event);

        verifyNoInteractions(stats, gifts, trader);
        verify(armorer.event, never()).setRecipe(any());
        verify(paper.event, never()).setRecipe(any());
        verify(wandering.event, never()).setRecipe(any());
    }

    @Test
    void theNewTradeKeepsThePriceUsesAndDemandAndIgnoresDiscounts() {
        Acquire acquire = new Acquire();

        source(scripted(0, 0)).onAcquire(acquire.event);

        MerchantRecipe offered = offered(acquire.event);
        assertThat(offered.getResult()).isSameAs(sold);
        assertThat(offered.getIngredients()).containsExactly(acquire.emeralds, acquire.book);
        assertThat(offered.getUses()).isEqualTo(1);
        assertThat(offered.getMaxUses()).isEqualTo(4);
        assertThat(offered.hasExperienceReward()).isTrue();
        assertThat(offered.getVillagerExperience()).isEqualTo(10);
        assertThat(offered.getPriceMultiplier()).isEqualTo(0.2f);
        assertThat(offered.getDemand()).isEqualTo(3);
        assertThat(offered.getSpecialPrice()).isEqualTo(-2);
        assertThat(offered.shouldIgnoreDiscounts()).isTrue();

        settings = trades(true, Gives.LOST_BOOK, 1000, true, "*");
        Acquire discounted = new Acquire();
        source(scripted(0, 0)).onAcquire(discounted.event);

        assertThat(offered(discounted.event).shouldIgnoreDiscounts()).isFalse();
        assertThat(TradeSource.replaced(acquire.vanilla, sold, new Trades(settings.trades().common(), 1000, 2, 64,
            false))).satisfies(recipe -> {
                assertThat(recipe.getMaxUses()).isEqualTo(64);
                assertThat(recipe.shouldIgnoreDiscounts()).isTrue();
                assertThat(recipe.getIngredients()).containsExactly(acquire.emeralds, acquire.book);
            });
    }

    @Test
    void aLibrarianInAWorldLeftOutDoesNotRollAndIsCounted() {
        settings = trades(true, Gives.LOST_BOOK, AcquisitionSettings.WHOLE, false, "survival");
        Acquire acquire = new Acquire();

        source(scripted()).onAcquire(acquire.event);

        verify(stats).skipped(TRADES, AcquisitionStats.Skip.WORLD);
        verify(stats, never()).rolled(any());
        verify(acquire.event, never()).setRecipe(any());
        verifyNoInteractions(gifts);
    }

    @Test
    void aPlayerWithoutThePermissionCannotTakeAGlintworkBookFromAVillager() {
        ItemStack found = item(Material.BOOK);
        when(gifts.found(found)).thenReturn(true);
        Player refused = mock(Player.class);
        PlayerTradeEvent denied = take(found, refused, false);

        source(scripted()).onTrade(denied);

        verify(denied).setCancelled(true);
        verify(gifts).refuseTrade(refused);

        Player allowed = mock(Player.class);
        PlayerTradeEvent taken = take(found, allowed, true);
        source(scripted()).onTrade(taken);

        verify(taken, never()).setCancelled(anyBoolean());
        verify(gifts, never()).refuseTrade(allowed);
        verifyNoInteractions(stats);
    }

    @Test
    void theRefusalRunsWhileTheSourceIsOffAndOnStandby() {
        ItemStack found = item(Material.BOOK);
        when(gifts.found(found)).thenReturn(true);
        Player player = mock(Player.class);

        settings = AcquisitionSettings.DEFAULTS;
        PlayerTradeEvent off = take(found, player, false);
        source(scripted()).onTrade(off);
        standby = true;
        PlayerTradeEvent waiting = take(found, player, false);
        source(scripted()).onTrade(waiting);

        verify(off).setCancelled(true);
        verify(waiting).setCancelled(true);
        verify(gifts, times(2)).refuseTrade(player);
    }

    @Test
    void aVanillaTradeIsNeverRefused() {
        ItemStack vanilla = item(Material.ENCHANTED_BOOK);
        Player player = mock(Player.class);
        PlayerTradeEvent event = take(vanilla, player, false);

        source(scripted()).onTrade(event);

        verify(event, never()).setCancelled(anyBoolean());
        verify(gifts, never()).refuseTrade(any());
        verify(player, never()).hasPermission(anyString());
    }

    @Test
    void aRollWithNoCategoryLeftKeepsTheVanillaTrade() {
        settings = trades(new Common(true, Gives.LOST_BOOK, WorldMatcher.of(List.of("*")), Map.of("epic", 3)),
            AcquisitionSettings.WHOLE, false);
        Acquire acquire = new Acquire();

        source(scripted()).onAcquire(acquire.event);

        verify(stats).rolled(TRADES);
        verify(stats).empty(TRADES);
        verify(acquire.event, never()).setRecipe(any());
        verifyNoInteractions(gifts);
    }

    @Test
    void theAcquisitionHasNoPlayerSoItChecksNoPermission() {
        Acquire acquire = new Acquire();

        source(scripted(0, 0)).onAcquire(acquire.event);

        verify(acquire.event).setRecipe(any());
        verify(acquire.villager, never()).hasPermission(anyString());
        verify(stats, never()).skipped(any(), any());
    }

    @Test
    void nothingHappensOnStandbyOrWhileOff() {
        standby = true;
        Acquire waiting = new Acquire();
        source(scripted()).onAcquire(waiting.event);

        standby = false;
        settings = AcquisitionSettings.DEFAULTS;
        Acquire off = new Acquire();
        source(scripted()).onAcquire(off.event);

        verifyNoInteractions(stats, gifts);
        verify(waiting.event, never()).setRecipe(any());
        verify(off.event, never()).setRecipe(any());
        assertThat(AcquisitionSettings.DEFAULTS.trades().common().enabled()).isFalse();
    }

    @Test
    void theAcquisitionRunsAtHighAndThePurchaseAtNormalBothIgnoringCancelledEvents() throws Exception {
        EventHandler acquire = TradeSource.class.getMethod("onAcquire", VillagerAcquireTradeEvent.class)
            .getAnnotation(EventHandler.class);
        EventHandler trade = TradeSource.class.getMethod("onTrade", PlayerTradeEvent.class)
            .getAnnotation(EventHandler.class);

        assertThat(acquire.priority()).isEqualTo(EventPriority.HIGH);
        assertThat(acquire.ignoreCancelled()).isTrue();
        assertThat(trade.priority()).isEqualTo(EventPriority.NORMAL);
        assertThat(trade.ignoreCancelled()).isTrue();
    }
}
