package so.alaz.glintwork.enchanter.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;
import static so.alaz.glintwork.enchanter.ShopFixtures.scripted;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.random.RandomGenerator;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import so.alaz.glintwork.config.AcquisitionSettings;
import so.alaz.glintwork.config.AcquisitionSettings.Gives;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.AcquisitionStats;
import so.alaz.glintwork.enchanter.Gift;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.EnchantGate;
import so.alaz.glintwork.item.ItemEnchanter;
import so.alaz.glintwork.item.StationListener;
import so.alaz.taffy.platform.WorldMatcher;

class TableSourceTest {

    private static final AcquisitionSource TABLE = AcquisitionSource.ENCHANTING_TABLE;
    private static final Categories SHIPPED = ShopFixtures.shipped();

    /** Three common enchantments and one of each other shipped category, each with a highest level of 5. */
    private static final EnchantmentRegistry ENCHANTMENTS = registry(enchantment("a_common", true, 5, "common"),
        enchantment("b_common", true, 5, "common"), enchantment("c_common", true, 5, "common"),
        enchantment("d_rare", true, 5, "rare"), enchantment("e_legendary", true, 5, "legendary"),
        enchantment("f_mythical", true, 5, "mythical"), enchantment("g_glintwork", true, 5, "glintwork"));

    private final ItemEnchanter enchanter = mock(ItemEnchanter.class);
    private final AcquisitionGifts gifts = mock(AcquisitionGifts.class);
    private final AcquisitionStats stats = mock(AcquisitionStats.class);
    private final ItemStack handed = mock(ItemStack.class);
    private AcquisitionSettings settings = table(true, Gives.ENCHANTMENT, AcquisitionSettings.WHOLE, "*");
    private boolean chances;
    private boolean standby;

    /** One click on a button of an enchanting table, with the player, the item and the world it happens in. */
    private static final class Enchant {

        final Player player = mock(Player.class);
        final ItemStack item = mock(ItemStack.class);
        final EnchantItemEvent event = mock(EnchantItemEvent.class);

        /**
         * A survival player at level 30 in the world "world" who enchants an item of {@code type} that holds
         * {@code held} vanilla enchantments, and gets {@code added} more.
         */
        Enchant(Material type, int button, int cost, int held, int added) {
            World world = mock(World.class);
            when(world.getName()).thenReturn("world");
            Block block = mock(Block.class);
            when(block.getWorld()).thenReturn(world);
            when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
            when(player.getLevel()).thenReturn(30);
            when(player.getName()).thenReturn("Alex");
            when(player.hasPermission(TABLE.permission())).thenReturn(true);
            when(item.getType()).thenReturn(type);
            when(item.getEnchantments()).thenReturn(vanilla(held));
            when(event.getEnchanter()).thenReturn(player);
            when(event.getEnchantBlock()).thenReturn(block);
            when(event.getItem()).thenReturn(item);
            when(event.whichButton()).thenReturn(button);
            when(event.getExpLevelCost()).thenReturn(cost);
            when(event.getEnchantsToAdd()).thenReturn(vanilla(added));
        }

        /** A sword enchanted with the third button at 30 levels, which gets two vanilla enchantments. */
        Enchant() {
            this(Material.DIAMOND_SWORD, TableSource.THIRD, 30, 0, 2);
        }
    }

    TableSourceTest() {
        when(gifts.item(any())).thenReturn(handed);
    }

    /**
     * A map of {@code size} vanilla enchantments. Only its size is read, and an {@link Enchantment} cannot be made
     * without a server, so its keys are texts.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Map<Enchantment, Integer> vanilla(int size) {
        Map entries = new HashMap<>();
        for (int index = 0; index < size; index++) {
            entries.put("vanilla_" + index, 1);
        }
        return entries;
    }

    private static AcquisitionSettings table(boolean enabled, Gives gives, int chance, String... worlds) {
        return new AcquisitionSettings(new AcquisitionSettings.Table(new AcquisitionSettings.Common(enabled, gives,
            WorldMatcher.of(List.of(worlds)), AcquisitionSettings.WEIGHTS), chance, 30),
            AcquisitionSettings.DEFAULTS.loot(), AcquisitionSettings.DEFAULTS.fishing(),
            AcquisitionSettings.DEFAULTS.trades());
    }

    private TableSource source(RandomGenerator random) {
        return new TableSource(() -> settings, () -> SHIPPED, () -> ENCHANTMENTS, () -> chances, () -> standby,
            enchanter, gifts, stats, random);
    }

    /** Lets {@code ids} go on the item of {@code enchant} as new enchantments, and refuses every other id. */
    private void fits(Enchant enchant, String... ids) {
        when(enchanter.fitsNew(eq(enchant.item), anyString(), anyInt(), any(Applicant.class), anyInt()))
            .thenAnswer(call -> List.of(ids).contains(call.<String>getArgument(1)));
    }

    private static void usedUp(RandomGenerator random) {
        assertThatThrownBy(() -> random.nextInt(1)).isInstanceOf(NoSuchElementException.class);
    }

    private Gift told(Enchant enchant) {
        ArgumentCaptor<Gift> gift = ArgumentCaptor.forClass(Gift.class);
        verify(gifts).tell(eq(enchant.player), gift.capture());
        return gift.getValue();
    }

    private void nothingHappened() {
        verifyNoInteractions(stats, gifts, enchanter);
    }

    @Test
    void atTheShippedChanceDraw499GivesAndDraw500GivesNothing() {
        int shipped = AcquisitionSettings.DEFAULTS.table().chance();
        assertThat(shipped).isEqualTo(500);
        settings = table(true, Gives.ENCHANTMENT, shipped, "*");
        Enchant passed = new Enchant();
        fits(passed, "a_common", "b_common", "c_common");
        when(enchanter.addAlongside(eq(passed.item), eq("a_common"), eq(1), any(Applicant.class), eq(2)))
            .thenReturn(true);
        RandomGenerator random = scripted(499, 0, 0, 0);

        source(random).onEnchant(passed.event);

        usedUp(random);
        verify(stats).rolled(TABLE);
        verify(stats).given(TABLE, Gift.Kind.ENCHANTMENT);
        assertThat(told(passed)).isEqualTo(new Gift(Gift.Kind.ENCHANTMENT, "common", Book.sure("a_common", 1)));
        verify(gifts, never()).hand(any(), any());

        clearInvocations(stats, gifts, enchanter);
        Enchant missed = new Enchant();
        random = scripted(500);
        source(random).onEnchant(missed.event);

        usedUp(random);
        verify(stats).rolled(TABLE);
        verify(stats, never()).given(any(), any());
        verifyNoInteractions(gifts, enchanter);
    }

    @Test
    void aChanceOfZeroGivesNothingAndDrawsNothingAndAChanceOfAHundredDrawsTheCategoryFirst() {
        settings = table(true, Gives.ENCHANTMENT, 0, "*");
        source(scripted()).onEnchant(new Enchant().event);

        verify(stats).rolled(TABLE);
        verifyNoInteractions(gifts, enchanter);

        clearInvocations(stats);
        settings = table(true, Gives.ENCHANTMENT, AcquisitionSettings.WHOLE, "*");
        Enchant enchant = new Enchant();
        fits(enchant, "d_rare");
        when(enchanter.addAlongside(any(), any(), anyInt(), any(), anyInt())).thenReturn(true);
        RandomGenerator random = scripted(60, 0, 1);

        source(random).onEnchant(enchant.event);

        usedUp(random);
        assertThat(told(enchant)).isEqualTo(new Gift(Gift.Kind.ENCHANTMENT, "rare", Book.sure("d_rare", 3)));
        verify(stats).given(TABLE, Gift.Kind.ENCHANTMENT);
    }

    @Test
    void onlyTheThirdButtonAtMinCostOrMoreRolls() {
        settings = table(true, Gives.ENCHANTMENT, 500, "*");
        assertThat(TableSource.THIRD).isEqualTo(2);
        source(scripted()).onEnchant(new Enchant(Material.DIAMOND_SWORD, 0, 30, 0, 1).event);
        source(scripted()).onEnchant(new Enchant(Material.DIAMOND_SWORD, 1, 30, 0, 1).event);
        source(scripted()).onEnchant(new Enchant(Material.DIAMOND_SWORD, TableSource.THIRD, 29, 0, 1).event);

        nothingHappened();

        source(scripted(9999)).onEnchant(new Enchant(Material.DIAMOND_SWORD, TableSource.THIRD, 30, 0, 1).event);

        verify(stats).rolled(TABLE);
        verifyNoInteractions(gifts, enchanter);
    }

    @Test
    void anEnchantTheServerWillIgnoreDoesNotRoll() {
        source(scripted()).onEnchant(new Enchant(Material.DIAMOND_SWORD, TableSource.THIRD, 30, 0, 0).event);
        Enchant tooDear = new Enchant(Material.DIAMOND_SWORD, TableSource.THIRD, 31, 0, 2);
        source(scripted()).onEnchant(tooDear.event);

        nothingHappened();
    }

    @Test
    void creativeAndSpectatorPlayersDoNotRoll() {
        for (GameMode mode : List.of(GameMode.CREATIVE, GameMode.SPECTATOR)) {
            Enchant enchant = new Enchant();
            when(enchant.player.getGameMode()).thenReturn(mode);
            source(scripted()).onEnchant(enchant.event);
        }

        nothingHappened();

        settings = table(true, Gives.ENCHANTMENT, 500, "*");
        Enchant adventure = new Enchant();
        when(adventure.player.getGameMode()).thenReturn(GameMode.ADVENTURE);
        source(scripted(9999)).onEnchant(adventure.event);

        verify(stats).rolled(TABLE);
    }

    @Test
    void aPlayerWithoutThePermissionOrInAnotherWorldDoesNotRollAndIsCounted() {
        Enchant denied = new Enchant();
        when(denied.player.hasPermission(TABLE.permission())).thenReturn(false);
        source(scripted()).onEnchant(denied.event);

        verify(stats).skipped(TABLE, AcquisitionStats.Skip.PERMISSION);
        verify(stats, never()).rolled(any());

        clearInvocations(stats);
        settings = table(true, Gives.ENCHANTMENT, AcquisitionSettings.WHOLE, "survival*");
        Enchant elsewhere = new Enchant();
        source(scripted()).onEnchant(elsewhere.event);

        verify(stats).skipped(TABLE, AcquisitionStats.Skip.WORLD);
        verify(stats, never()).rolled(any());
        verify(elsewhere.player, never()).hasPermission(anyString());
        verifyNoInteractions(gifts, enchanter);
    }

    @Test
    void aBookAtTheTableIsNeverWrittenAndThePlayerGetsASeparateBook() {
        chances = true;
        Enchant book = new Enchant(Material.BOOK, TableSource.THIRD, 30, 0, 1);
        RandomGenerator random = scripted(0, 0, 1, 10, 3);

        source(random).onEnchant(book.event);

        usedUp(random);
        verifyNoInteractions(enchanter);
        verify(book.event, never()).setItem(any());
        Gift gift = new Gift(Gift.Kind.BOOK, "common", new Book("a_common", 2, 50, 3));
        verify(gifts).item(gift);
        verify(gifts).hand(book.player, handed);
        assertThat(told(book)).isEqualTo(gift);
        verify(stats).given(TABLE, Gift.Kind.BOOK);
    }

    @Test
    void givesBookOrLostBookHandsThatItemForAnyItemAndAsksNothingOfTheItem() {
        settings = table(true, Gives.BOOK, AcquisitionSettings.WHOLE, "*");
        Enchant sword = new Enchant();
        RandomGenerator random = scripted(95, 0, 2);

        source(random).onEnchant(sword.event);

        usedUp(random);
        Gift book = new Gift(Gift.Kind.BOOK, "glintwork", Book.sure("g_glintwork", 3));
        verify(gifts).hand(sword.player, handed);
        assertThat(told(sword)).isEqualTo(book);
        verify(stats).given(TABLE, Gift.Kind.BOOK);

        clearInvocations(stats, gifts);
        settings = table(true, Gives.LOST_BOOK, AcquisitionSettings.WHOLE, "*");
        Enchant other = new Enchant();
        random = scripted(94);

        source(random).onEnchant(other.event);

        usedUp(random);
        Gift lost = new Gift(Gift.Kind.LOST_BOOK, "mythical", null);
        verify(gifts).item(lost);
        verify(gifts).hand(other.player, handed);
        assertThat(told(other)).isEqualTo(lost);
        verify(stats).given(TABLE, Gift.Kind.LOST_BOOK);
        verifyNoInteractions(enchanter);
        verify(other.event, never()).setItem(any());
    }

    @Test
    void anItemNoEnchantmentFitsGetsABookOfTheDrawnCategory() {
        Enchant nothingFits = new Enchant();
        fits(nothingFits);
        RandomGenerator random = scripted(60, 0, 1);

        source(random).onEnchant(nothingFits.event);

        usedUp(random);
        Gift book = new Gift(Gift.Kind.BOOK, "rare", Book.sure("d_rare", 3));
        verify(enchanter).fitsNew(eq(nothingFits.item), eq("d_rare"), eq(1), any(Applicant.class), eq(2));
        verify(enchanter, never()).addAlongside(any(), any(), anyInt(), any(), anyInt());
        verify(gifts).hand(nothingFits.player, handed);
        assertThat(told(nothingFits)).isEqualTo(book);
        verify(stats).given(TABLE, Gift.Kind.BOOK);

        clearInvocations(stats, gifts, enchanter);
        Enchant holdsRare = new Enchant();
        fits(holdsRare, "a_common", "b_common", "c_common", "e_legendary", "f_mythical", "g_glintwork");
        random = scripted(84, 0, 0);

        source(random).onEnchant(holdsRare.event);

        usedUp(random);
        verify(enchanter, never()).addAlongside(any(), any(), anyInt(), any(), anyInt());
        verify(gifts).hand(holdsRare.player, handed);
        assertThat(told(holdsRare)).isEqualTo(new Gift(Gift.Kind.BOOK, "rare", Book.sure("d_rare", 2)));
    }

    @Test
    void theVanillaEnchantmentsOfTheEnchantCountTowardTheLimit() {
        Enchant enchant = new Enchant(Material.DIAMOND_SWORD, TableSource.THIRD, 30, 1, 3);
        fits(enchant, "a_common", "b_common", "c_common");
        when(enchanter.addAlongside(any(), any(), anyInt(), any(), anyInt())).thenReturn(true);
        RandomGenerator random = scripted(0, 2, 1);

        source(random).onEnchant(enchant.event);

        usedUp(random);
        for (String id : List.of("a_common", "b_common", "c_common")) {
            verify(enchanter).fitsNew(eq(enchant.item), eq(id), eq(1), any(Applicant.class), eq(4));
        }
        verify(enchanter).addAlongside(eq(enchant.item), eq("c_common"), eq(2), any(Applicant.class), eq(4));
        assertThat(told(enchant)).isEqualTo(new Gift(Gift.Kind.ENCHANTMENT, "common", Book.sure("c_common", 2)));
    }

    @Test
    void aWriteThatChangesNothingIsNeitherToldNorCountedAsAnEnchantment() {
        Enchant enchant = new Enchant();
        fits(enchant, "a_common", "b_common", "c_common");
        when(enchanter.addAlongside(any(), any(), anyInt(), any(), anyInt())).thenReturn(false);
        RandomGenerator random = scripted(0, 1, 1, 2, 0);

        source(random).onEnchant(enchant.event);

        usedUp(random);
        verify(enchanter).addAlongside(eq(enchant.item), eq("b_common"), eq(2), any(Applicant.class), eq(2));
        Gift book = new Gift(Gift.Kind.BOOK, "common", Book.sure("c_common", 1));
        verify(gifts, never()).tell(any(), argThat(gift -> gift.kind() == Gift.Kind.ENCHANTMENT));
        verify(stats, never()).given(TABLE, Gift.Kind.ENCHANTMENT);
        verify(gifts).item(book);
        verify(gifts).hand(enchant.player, handed);
        assertThat(told(enchant)).isEqualTo(book);
        verify(stats).given(TABLE, Gift.Kind.BOOK);
    }

    @Test
    void aPassedRollWithNoCategoryLeftCountsAsEmptyAndGivesNothing() {
        settings = new AcquisitionSettings(new AcquisitionSettings.Table(new AcquisitionSettings.Common(true,
            Gives.ENCHANTMENT, WorldMatcher.of(List.of("*")), Map.of("epic", 5, "rare", 0)),
            AcquisitionSettings.WHOLE, 30), AcquisitionSettings.DEFAULTS.loot(),
            AcquisitionSettings.DEFAULTS.fishing(), AcquisitionSettings.DEFAULTS.trades());

        source(scripted()).onEnchant(new Enchant().event);

        verify(stats).rolled(TABLE);
        verify(stats).empty(TABLE);
        verify(stats, never()).given(any(), any());
        verifyNoInteractions(gifts, enchanter);
    }

    @Test
    void nothingHappensOnStandbyOrWhileOff() {
        standby = true;
        source(scripted()).onEnchant(new Enchant().event);

        nothingHappened();

        standby = false;
        settings = table(false, Gives.ENCHANTMENT, AcquisitionSettings.WHOLE, "*");
        source(scripted()).onEnchant(new Enchant().event);

        nothingHappened();
        assertThat(AcquisitionSettings.DEFAULTS.table().common().enabled()).isFalse();
    }

    @Test
    void theSourceRunsAtMonitorIgnoringCancelledEventsAfterTheStationGuardAtHighest() throws Exception {
        EventHandler source = TableSource.class.getMethod("onEnchant", EnchantItemEvent.class)
            .getAnnotation(EventHandler.class);
        EventHandler guard = StationListener.class.getMethod("onEnchant", EnchantItemEvent.class)
            .getAnnotation(EventHandler.class);

        assertThat(source.priority()).isEqualTo(EventPriority.MONITOR);
        assertThat(source.ignoreCancelled()).isTrue();
        assertThat(guard.priority()).isEqualTo(EventPriority.HIGHEST);
        assertThat(guard.ignoreCancelled()).isTrue();
        assertThat(source.priority().getSlot()).isGreaterThan(guard.priority().getSlot());
    }

    @Test
    void aCancelledEnchantmentFromTheTableGivesNothingAndIsCounted() {
        settings = table(true, Gives.ENCHANTMENT, AcquisitionSettings.DEFAULTS.table().chance(), "*");
        Enchant enchant = new Enchant();
        fits(enchant, "a_common", "b_common", "c_common");
        when(enchanter.cancelled(any(), eq(enchant.item), eq("a_common"), eq(1), any(Applicant.class)))
            .thenReturn(true);
        when(enchanter.addAlongside(any(), any(), anyInt(), any(), anyInt())).thenReturn(true);
        RandomGenerator random = scripted(499, 0, 0, 0);

        source(random).onEnchant(enchant.event);

        usedUp(random);
        verify(enchanter).cancelled(argThat(origin -> origin.route() == EnchantGate.Route.ENCHANTING_TABLE
            && origin.holder() == enchant.player && origin.plugin() == null), eq(enchant.item), eq("a_common"),
            eq(1), argThat(applicant -> applicant.sender() == enchant.player));
        verify(enchanter, never()).addAlongside(any(), any(), anyInt(), any(), anyInt());
        verifyNoInteractions(gifts);
        verify(stats).rolled(TABLE);
        verify(stats).stopped(TABLE);
        verify(stats, never()).given(any(), any());
        verify(stats, never()).empty(any());
    }
}
