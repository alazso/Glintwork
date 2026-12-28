package so.alaz.glintwork.enchanter.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;
import static so.alaz.glintwork.enchanter.ShopFixtures.scripted;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.random.RandomGenerator;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockDispenseLootEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootTable;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import so.alaz.glintwork.config.AcquisitionSettings;
import so.alaz.glintwork.config.AcquisitionSettings.Common;
import so.alaz.glintwork.config.AcquisitionSettings.Gives;
import so.alaz.glintwork.config.AcquisitionSettings.Loot;
import so.alaz.glintwork.config.AcquisitionSettings.LootLine;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.AcquisitionStats;
import so.alaz.glintwork.enchanter.Gift;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.engine.bukkit.CopiedData;
import so.alaz.glintwork.item.Book;
import so.alaz.taffy.platform.WorldMatcher;

class LootSourceTest {

    private static final AcquisitionSource LOOT = AcquisitionSource.LOOT;
    private static final Categories SHIPPED = ShopFixtures.shipped();
    private static final String DUNGEON = "chests/simple_dungeon";

    /** One enchantment of each shipped category, each with a highest level of 5. */
    private static final EnchantmentRegistry ENCHANTMENTS = registry(enchantment("a_common", true, 5, "common"),
        enchantment("d_rare", true, 5, "rare"), enchantment("e_legendary", true, 5, "legendary"),
        enchantment("f_mythical", true, 5, "mythical"), enchantment("g_glintwork", true, 5, "glintwork"));

    private final AcquisitionGifts gifts = mock(AcquisitionGifts.class);
    private final AcquisitionStats stats = mock(AcquisitionStats.class);
    private final ItemStack handed = mock(ItemStack.class);
    private final ItemStack bread = mock(ItemStack.class);
    private final ItemStack bones = mock(ItemStack.class);
    private AcquisitionSettings settings = loot(Gives.BOOK, false, false, AcquisitionSettings.DEFAULTS.loot()
        .tables(), "*");
    private boolean standby;

    LootSourceTest() {
        when(gifts.item(any())).thenReturn(handed);
    }

    /**
     * A chest in the world "world" that fills from a loot table for a player who may roll. The event hands out a
     * copy of the chest, whose data is never the live data.
     */
    private static final class Fill {

        final Player player = mock(Player.class);
        final World world = mock(World.class);
        final Chest copy = mock(Chest.class);
        final Chest live = mock(Chest.class);
        final CopiedData copyData = new CopiedData();
        final CopiedData liveData = new CopiedData();
        final LootGenerateEvent event = mock(LootGenerateEvent.class);

        /** A fill of the table {@code key} into a chest with {@code free} empty slots, of {@code loot}. */
        Fill(String key, int free, ItemStack... loot) {
            when(world.getName()).thenReturn("world");
            when(player.hasPermission(LOOT.permission())).thenReturn(true);
            Block block = mock(Block.class);
            when(block.getState(false)).thenReturn(live);
            when(copy.getBlock()).thenReturn(block);
            when(copy.getPersistentDataContainer()).thenReturn(copyData);
            when(live.getPersistentDataContainer()).thenReturn(liveData);
            Inventory half = inventory(free);
            when(copy.getBlockInventory()).thenReturn(half);
            Inventory both = inventory(free + 27);
            when(copy.getInventory()).thenReturn(both);
            LootTable table = mock(LootTable.class);
            when(table.getKey()).thenReturn(NamespacedKey.fromString(key));
            when(event.getWorld()).thenReturn(world);
            when(event.getEntity()).thenReturn(player);
            when(event.getInventoryHolder()).thenReturn(copy);
            when(event.getLootTable()).thenReturn(table);
            when(event.getLoot()).thenReturn(List.of(loot));
        }
    }

    /** An inventory of 27 slots of which {@code free} are empty. */
    private static Inventory inventory(int free) {
        ItemStack[] contents = new ItemStack[Math.max(27, free)];
        ItemStack stone = mock(ItemStack.class);
        Arrays.fill(contents, free, contents.length, stone);
        Inventory inventory = mock(Inventory.class);
        when(inventory.getContents()).thenReturn(contents);
        return inventory;
    }

    private static AcquisitionSettings loot(Gives gives, boolean refills, boolean pluginFills, List<LootLine> tables,
                                            String... worlds) {
        AcquisitionSettings defaults = AcquisitionSettings.DEFAULTS;
        return new AcquisitionSettings(defaults.table(), new Loot(new Common(true, gives,
            WorldMatcher.of(List.of(worlds)), AcquisitionSettings.WEIGHTS), refills, pluginFills, tables),
            defaults.fishing(), defaults.trades());
    }

    private static List<LootLine> everyTable(int chance) {
        return List.of(LootLine.of("*", chance));
    }

    private LootSource source(RandomGenerator random) {
        return new LootSource(() -> settings, () -> SHIPPED, () -> ENCHANTMENTS, () -> false, () -> standby, gifts,
            stats, random);
    }

    private static void usedUp(RandomGenerator random) {
        assertThatThrownBy(() -> random.nextInt(1)).isInstanceOf(NoSuchElementException.class);
    }

    private static List<ItemStack> filled(LootGenerateEvent event) {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ItemStack>> loot = ArgumentCaptor.forClass(List.class);
        verify(event).setLoot(loot.capture());
        return loot.getValue();
    }

    private static boolean rolled(CopiedData data) {
        return data.has(LootSource.ROLLED, PersistentDataType.BYTE);
    }

    @Test
    void aFillWithoutAPlayerGivesNothing() {
        settings = loot(Gives.BOOK, false, false, everyTable(AcquisitionSettings.WHOLE), "*");
        Fill hopper = new Fill("minecraft:" + DUNGEON, 27);
        when(hopper.event.getEntity()).thenReturn(null);
        Fill mob = new Fill("minecraft:" + DUNGEON, 27);
        Zombie zombie = mock(Zombie.class);
        when(mob.event.getEntity()).thenReturn(zombie);

        source(scripted()).onFill(hopper.event);
        source(scripted()).onFill(mob.event);

        verifyNoInteractions(stats, gifts);
        verify(hopper.event, never()).setLoot(anyList());
        verify(mob.event, never()).setLoot(anyList());
        assertThat(rolled(hopper.liveData)).isFalse();
    }

    @Test
    void theShippedTablesGiveADungeonChestFivePercentAndAVillageChestNothing() {
        Fill dungeon = new Fill("minecraft:" + DUNGEON, 27, bread);
        RandomGenerator random = scripted(499, 0, 0, 0);

        source(random).onFill(dungeon.event);

        usedUp(random);
        verify(stats).rolled(LOOT);
        verify(gifts).item(new Gift(Gift.Kind.BOOK, "common", Book.sure("a_common", 1)));
        assertThat(filled(dungeon.event)).containsExactly(bread, handed);
        verify(stats).given(LOOT, Gift.Kind.BOOK);
        verify(gifts, never()).tell(any(), any());
        verify(gifts, never()).hand(any(), any());

        clearInvocations(stats, gifts);
        Fill missed = new Fill("minecraft:" + DUNGEON, 27, bread);
        random = scripted(500);
        source(random).onFill(missed.event);

        usedUp(random);
        verify(stats).rolled(LOOT);
        verify(stats, never()).given(any(), any());
        verify(missed.event, never()).setLoot(anyList());

        clearInvocations(stats, gifts);
        Fill village = new Fill("minecraft:chests/village/village_plains_house", 27, bread);
        Fill tower = new Fill("mypack:chests/tower", 27, bread);
        source(scripted()).onFill(village.event);
        source(scripted()).onFill(tower.event);

        verifyNoInteractions(stats, gifts);
        assertThat(rolled(village.liveData)).isFalse();

        settings = loot(Gives.LOST_BOOK, false, false, everyTable(AcquisitionSettings.WHOLE), "*");
        Fill sure = new Fill("minecraft:" + DUNGEON, 27, bread);
        random = scripted(99);
        source(random).onFill(sure.event);

        usedUp(random);
        verify(gifts).item(new Gift(Gift.Kind.LOST_BOOK, "glintwork", null));
        verify(stats).given(LOOT, Gift.Kind.LOST_BOOK);
    }

    @Test
    void aFillAPluginRunsThroughTheLootTableApiGivesNothingUnlessPluginFillsIsOn() {
        settings = loot(Gives.LOST_BOOK, false, false, everyTable(AcquisitionSettings.WHOLE), "*");
        Fill plugin = new Fill("minecraft:" + DUNGEON, 27);
        when(plugin.event.isPlugin()).thenReturn(true);

        source(scripted()).onFill(plugin.event);

        verifyNoInteractions(stats, gifts);

        settings = loot(Gives.LOST_BOOK, false, true, everyTable(AcquisitionSettings.WHOLE), "*");
        RandomGenerator random = scripted(0);
        source(random).onFill(plugin.event);

        usedUp(random);
        verify(stats).rolled(LOOT);
        assertThat(filled(plugin.event)).containsExactly(handed);
    }

    @Test
    void aContainerRollsOnceUnlessRefillsIsOnAlsoWhenAPluginPutsItsLootTableBack() {
        settings = loot(Gives.LOST_BOOK, false, false, everyTable(500), "*");
        Fill first = new Fill("minecraft:" + DUNGEON, 27);
        RandomGenerator random = scripted(9999);

        source(random).onFill(first.event);

        usedUp(random);
        verify(stats).rolled(LOOT);
        assertThat(rolled(first.liveData)).isTrue();
        assertThat(first.liveData.get(LootSource.ROLLED, PersistentDataType.BYTE)).isEqualTo((byte) 1);
        assertThat(rolled(first.copyData)).isFalse();
        assertThat(LootSource.ROLLED).isEqualTo(NamespacedKey.fromString("glintwork:loot_rolled"));

        clearInvocations(stats);
        Fill refill = new Fill("minecraft:" + DUNGEON, 27);
        refill.liveData.set(LootSource.ROLLED, PersistentDataType.BYTE, (byte) 1);
        source(scripted()).onFill(refill.event);

        verify(stats).skipped(LOOT, AcquisitionStats.Skip.REFILLED);
        verify(stats, never()).rolled(any());
        verify(refill.event, never()).setLoot(anyList());
        verify(refill.player, never()).hasPermission(anyString());

        clearInvocations(stats);
        settings = loot(Gives.LOST_BOOK, true, false, everyTable(500), "*");
        random = scripted(0, 3);
        source(random).onFill(refill.event);

        usedUp(random);
        verify(stats).rolled(LOOT);
        assertThat(filled(refill.event)).containsExactly(handed);
        assertThat(rolled(refill.liveData)).isTrue();

        settings = loot(Gives.LOST_BOOK, false, false, everyTable(AcquisitionSettings.WHOLE), "*");
        StorageMinecart cart = mock(StorageMinecart.class);
        CopiedData cartData = new CopiedData();
        when(cart.getPersistentDataContainer()).thenReturn(cartData);
        Inventory inside = inventory(27);
        when(cart.getInventory()).thenReturn(inside);
        Fill mineshaft = new Fill("minecraft:chests/abandoned_mineshaft", 27);
        when(mineshaft.event.getInventoryHolder()).thenReturn(cart);
        source(scripted(0)).onFill(mineshaft.event);

        assertThat(rolled(cartData)).isTrue();
        source(scripted()).onFill(mineshaft.event);
        verify(stats).skipped(LOOT, AcquisitionStats.Skip.REFILLED);

        Fill denied = new Fill("minecraft:" + DUNGEON, 27);
        when(denied.player.hasPermission(LOOT.permission())).thenReturn(false);
        Fill full = new Fill("minecraft:" + DUNGEON, 0);
        Fill elsewhere = new Fill("minecraft:" + DUNGEON, 27);
        when(elsewhere.world.getName()).thenReturn("creative");
        settings = loot(Gives.LOST_BOOK, false, false, everyTable(AcquisitionSettings.WHOLE), "world");
        for (Fill skipped : List.of(denied, full, elsewhere)) {
            source(scripted()).onFill(skipped.event);
            assertThat(rolled(skipped.liveData)).isFalse();
            assertThat(rolled(skipped.copyData)).isFalse();
        }
        verify(stats).skipped(LOOT, AcquisitionStats.Skip.PERMISSION);
        verify(stats).skipped(LOOT, AcquisitionStats.Skip.NO_ROOM);
        verify(stats).skipped(LOOT, AcquisitionStats.Skip.WORLD);
    }

    @Test
    void theBookIsAddedOnceAndTheOtherLootStays() {
        settings = loot(Gives.LOST_BOOK, false, false, everyTable(AcquisitionSettings.WHOLE), "*");
        Fill fill = new Fill("minecraft:" + DUNGEON, 27, bread, bones);
        RandomGenerator random = scripted(60);

        source(random).onFill(fill.event);

        usedUp(random);
        assertThat(filled(fill.event)).containsExactly(bread, bones, handed);
        verify(gifts).item(new Gift(Gift.Kind.LOST_BOOK, "rare", null));
        verify(stats).rolled(LOOT);
        verify(stats).given(LOOT, Gift.Kind.LOST_BOOK);
    }

    @Test
    void aChestMinecartFillCountsTheFreeSlotsOfTheMinecart() {
        settings = loot(Gives.LOST_BOOK, false, false, everyTable(AcquisitionSettings.WHOLE), "*");
        StorageMinecart cart = mock(StorageMinecart.class);
        when(cart.getPersistentDataContainer()).thenReturn(new CopiedData());
        Inventory full = inventory(1);
        when(cart.getInventory()).thenReturn(full);
        Fill fill = new Fill("minecraft:chests/abandoned_mineshaft", 27, bread);
        when(fill.event.getInventoryHolder()).thenReturn(cart);

        source(scripted()).onFill(fill.event);

        verify(stats).skipped(LOOT, AcquisitionStats.Skip.NO_ROOM);
        assertThat(LootSource.free(cart)).isEqualTo(1);

        Inventory room = inventory(2);
        when(cart.getInventory()).thenReturn(room);
        when(cart.getPersistentDataContainer()).thenReturn(new CopiedData());
        source(scripted(0)).onFill(fill.event);

        assertThat(filled(fill.event)).containsExactly(bread, handed);
    }

    @Test
    void aContainerWithoutAFreeSlotForTheBookGetsNothing() {
        assertThat(LootSource.room(3, 3)).isFalse();
        assertThat(LootSource.room(3, 4)).isTrue();
        assertThat(LootSource.room(0, 0)).isFalse();
        assertThat(LootSource.room(0, -1)).isFalse();
        assertThat(LootSource.free(null)).isEqualTo(-1);
        assertThat(LootSource.marks(null)).isNull();

        settings = loot(Gives.LOST_BOOK, false, false, everyTable(AcquisitionSettings.WHOLE), "*");
        ItemStack air = mock(ItemStack.class);
        when(air.isEmpty()).thenReturn(true);
        Fill threeIntoThree = new Fill("minecraft:" + DUNGEON, 3, bread, bones, handed);
        source(scripted()).onFill(threeIntoThree.event);

        verify(stats).skipped(LOOT, AcquisitionStats.Skip.NO_ROOM);
        verify(threeIntoThree.event, never()).setLoot(anyList());
        assertThat(LootSource.free(threeIntoThree.copy)).isEqualTo(3);

        Fill threeIntoFour = new Fill("minecraft:" + DUNGEON, 4, bread, bones, handed);
        source(scripted(0)).onFill(threeIntoFour.event);

        assertThat(filled(threeIntoFour.event)).hasSize(4);

        Fill withAir = new Fill("minecraft:" + DUNGEON, 3, bread, air, bones);
        source(scripted(0)).onFill(withAir.event);

        assertThat(filled(withAir.event)).containsExactly(bread, air, bones, handed);

        clearInvocations(stats);
        Fill noHolder = new Fill("minecraft:" + DUNGEON, 27);
        when(noHolder.event.getInventoryHolder()).thenReturn(null);
        source(scripted()).onFill(noHolder.event);

        verify(stats).skipped(LOOT, AcquisitionStats.Skip.NO_ROOM);
        verify(stats, never()).rolled(any());
    }

    /** A vault in the world "world" that rewards {@code player} from the ominous reward table. */
    private static BlockDispenseLootEvent vault(Material type, Player player, ItemStack... loot) {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(type);
        when(block.getWorld()).thenReturn(world);
        LootTable table = mock(LootTable.class);
        when(table.getKey()).thenReturn(NamespacedKey.minecraft("chests/trial_chambers/reward_ominous"));
        BlockDispenseLootEvent event = mock(BlockDispenseLootEvent.class);
        when(event.getBlock()).thenReturn(block);
        when(event.getPlayer()).thenReturn(player);
        when(event.getLootTable()).thenReturn(table);
        when(event.getDispensedLoot()).thenReturn(List.of(loot));
        return event;
    }

    @Test
    void aVaultGivesTheBookToThePlayerItRewardsAndATrialSpawnerOrNoPlayerGivesNothing() {
        Player player = mock(Player.class);
        when(player.hasPermission(LOOT.permission())).thenReturn(true);
        BlockDispenseLootEvent reward = vault(Material.VAULT, player, bread);
        RandomGenerator random = scripted(0, 25, 0, 0);

        source(random).onVault(reward);

        usedUp(random);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ItemStack>> loot = ArgumentCaptor.forClass(List.class);
        verify(reward).setDispensedLoot(loot.capture());
        assertThat(loot.getValue()).containsExactly(bread, handed);
        verify(gifts).item(new Gift(Gift.Kind.BOOK, "common", Book.sure("a_common", 1)));
        verify(stats).rolled(LOOT);
        verify(stats).given(LOOT, Gift.Kind.BOOK);

        clearInvocations(stats, gifts);
        BlockDispenseLootEvent spawner = vault(Material.TRIAL_SPAWNER, player, bread);
        BlockDispenseLootEvent nobody = vault(Material.VAULT, null, bread);
        source(scripted()).onVault(spawner);
        source(scripted()).onVault(nobody);

        verifyNoInteractions(stats, gifts);
        verify(spawner, never()).setDispensedLoot(anyList());

        when(player.hasPermission(LOOT.permission())).thenReturn(false);
        source(scripted()).onVault(vault(Material.VAULT, player, bread));

        verify(stats).skipped(LOOT, AcquisitionStats.Skip.PERMISSION);
        verify(stats, never()).rolled(any());
    }

    @Test
    void aPassedRollWithNoCategoryLeftKeepsTheLootAsItWas() {
        AcquisitionSettings defaults = AcquisitionSettings.DEFAULTS;
        settings = new AcquisitionSettings(defaults.table(), new Loot(new Common(true, Gives.BOOK,
            WorldMatcher.of(List.of("*")), Map.of("epic", 3)), false, false,
            everyTable(AcquisitionSettings.WHOLE)), defaults.fishing(), defaults.trades());
        Fill fill = new Fill("minecraft:" + DUNGEON, 27, bread);

        source(scripted()).onFill(fill.event);

        verify(stats).rolled(LOOT);
        verify(stats).empty(LOOT);
        verify(fill.event, never()).setLoot(anyList());
        verifyNoInteractions(gifts);
    }

    @Test
    void nothingHappensOnStandbyOrWhileOff() {
        settings = loot(Gives.BOOK, false, false, everyTable(AcquisitionSettings.WHOLE), "*");
        standby = true;
        Fill fill = new Fill("minecraft:" + DUNGEON, 27);
        Player player = mock(Player.class);
        source(scripted()).onFill(fill.event);
        source(scripted()).onVault(vault(Material.VAULT, player));

        standby = false;
        settings = AcquisitionSettings.DEFAULTS;
        source(scripted()).onFill(fill.event);
        source(scripted()).onVault(vault(Material.VAULT, player));

        verifyNoInteractions(stats, gifts, player);
        assertThat(rolled(fill.liveData)).isFalse();
        assertThat(AcquisitionSettings.DEFAULTS.loot().common().enabled()).isFalse();
    }

    @Test
    void bothHandlersRunAtHighAndIgnoreCancelledEvents() throws Exception {
        for (EventHandler handler : List.of(
            LootSource.class.getMethod("onFill", LootGenerateEvent.class).getAnnotation(EventHandler.class),
            LootSource.class.getMethod("onVault", BlockDispenseLootEvent.class).getAnnotation(EventHandler.class))) {
            assertThat(handler.priority()).isEqualTo(EventPriority.HIGH);
            assertThat(handler.ignoreCancelled()).isTrue();
        }
    }
}
