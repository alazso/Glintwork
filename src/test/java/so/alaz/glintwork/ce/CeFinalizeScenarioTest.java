package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.item.BookData;
import so.alaz.glintwork.item.DustData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.LostBookData;
import so.alaz.glintwork.item.MemoryData;
import so.alaz.glintwork.item.MemoryItem;
import so.alaz.glintwork.item.ProtectionCrystalData;
import so.alaz.glintwork.item.ScramblerData;
import so.alaz.glintwork.item.ScrollData;
import so.alaz.glintwork.item.SlotCrystalData;
import so.alaz.glintwork.item.XpBottleData;

/** What an owner sees on a server that moved from CrazyEnchantments, around the finalize. */
class CeFinalizeScenarioTest {

    private static final List<String> ARMOR = List.of("items/enchanted-item", "items/white-scroll-protected-item",
        "items/crystal-protected-item", "items/limit-reducer-item");

    @TempDir
    Path plugins;

    private final SweepFixture server = new SweepFixture();
    private final CeFinalizeListener listener = new CeFinalizeListener(server.sweeps, server.conversion,
        server.finalized::get);

    /** What the inspect command and the token readers say about each slot of {@code inventory}. */
    private List<Object> reads(Inventory inventory) {
        List<Object> reads = new ArrayList<>();
        for (ItemStack item : server.contents.get(inventory)) {
            if (item == null) {
                reads.add("empty");
                continue;
            }
            MemoryData held = ((MemoryItem) item).data();
            reads.add(List.of(item.getType(), item.getAmount(), server.access.view(item).state(),
                new BookData(server.format).read(held), new LostBookData(server.format).read(held),
                new DustData(server.format).read(held), new ScrollData(server.format).read(held),
                new ScramblerData(server.format).read(held), new SlotCrystalData(server.format).read(held),
                new ProtectionCrystalData(server.format).read(held), new XpBottleData(server.format).read(held)));
        }
        return reads;
    }

    private long crazy(Inventory inventory) {
        long held = 0;
        for (ItemStack item : server.contents.get(inventory)) {
            if (item != null && CeItems.READ_KEYS.stream().anyMatch(item.getPersistentDataContainer()::has)) {
                held++;
            }
        }
        return held;
    }

    private Player kitted(int number) {
        Player player = server.player(number);
        for (int piece = 0; piece < ARMOR.size(); piece++) {
            player.getInventory().setItem(36 + piece, CeItems.fixture(ARMOR.get(piece)));
        }
        List<String> names = CeItems.captured();
        for (int slot = 0; slot < names.size(); slot++) {
            MemoryItem item = CeItems.fixture(names.get(slot));
            item.setAmount(slot % 2 == 0 ? 1 : 16);
            player.getInventory().setItem(slot, item);
            player.getEnderChest().setItem(26 - slot, CeItems.fixture(names.get(slot)));
        }
        player.getInventory().setItem(CeSweeps.OFF_HAND, CeItems.fixture("built/negative-limit-reducer-item"));
        return player;
    }

    @Test
    void aPlayerWithAFullCrazyEnchantmentsKitJoinsAfterTheFinalize() {
        Player steve = kitted(1);
        List<Object> inventory = reads(steve.getInventory());
        List<Object> ender = reads(steve.getEnderChest());
        long held = crazy(steve.getInventory()) + crazy(steve.getEnderChest());
        server.sweeps.start();
        PlayerJoinEvent join = mock(PlayerJoinEvent.class);
        when(join.getPlayer()).thenReturn(steve);

        listener.onJoin(join);
        server.tick();
        assertThat(server.stats.convertedCount()).isEqualTo(CeSweeps.CONVERSIONS_PER_TICK);
        int ticks = 1 + server.settle();

        assertThat(held).isEqualTo(43);
        assertThat(ticks).isEqualTo(11);
        assertThat(crazy(steve.getInventory())).isZero();
        assertThat(crazy(steve.getEnderChest())).isZero();
        assertThat(reads(steve.getInventory())).isEqualTo(inventory);
        assertThat(reads(steve.getEnderChest())).isEqualTo(ender);
        assertThat(server.stats.convertedCount()).isEqualTo(held);
        assertThat(server.stats.leftCount()).isZero();
        assertThat(server.errors).isEmpty();
        assertThat(server.sweeps.running()).isZero();
    }

    @Test
    void aPlayerWhoWasOnlineAtTheFinalizeIsConvertedWithoutRejoining() throws IOException {
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        CeMirror mirror = CeMirror.detect(plugins.resolve("Glintwork"), plugins.resolve("CrazyEnchantments"),
            error -> { });
        server.finalized.set(false);
        Player steve = kitted(1);
        List<Object> inventory = reads(steve.getInventory());
        CeFinalize finalize = new CeFinalize(mirror, server.standby::get,
            new FinalizeConfirm(Instant::now, new Random(3)), () -> {
                server.finalized.set(mirror.finalized());
                server.sweeps.start();
                server.sweeps.all();
            }, error -> { });

        String code = finalize.ask("console").code();
        server.tick();
        assertThat(server.steps).isEmpty();
        assertThat(crazy(steve.getInventory())).isEqualTo(24);
        assertThat(finalize.confirm("console", code)).isEqualTo(CeFinalize.Result.DONE);
        server.settle();

        assertThat(crazy(steve.getInventory())).isZero();
        assertThat(reads(steve.getInventory())).isEqualTo(inventory);
    }

    @Test
    void aChestOfBooksIsConvertedWhileItIsOpenAndNotAfterItCloses() {
        Player steve = server.player(1);
        Inventory chest = server.chest(27);
        for (int slot = 0; slot < 27; slot++) {
            chest.setItem(slot, CeItems.fixture("items/book"));
        }
        List<Object> before = reads(chest);
        server.sweeps.start();
        InventoryOpenEvent open = mock(InventoryOpenEvent.class);
        when(open.getPlayer()).thenReturn(steve);
        when(open.getInventory()).thenReturn(chest);
        InventoryCloseEvent close = mock(InventoryCloseEvent.class);
        when(close.getPlayer()).thenReturn(steve);

        server.show(steve, chest);
        listener.onOpen(open);
        server.tick();
        server.tick();
        assertThat(crazy(chest)).isEqualTo(19);
        server.show(steve, null);
        listener.onClose(close);
        server.settle();

        assertThat(crazy(chest)).isEqualTo(19);
        assertThat(reads(chest)).isEqualTo(before);
        assertThat(server.stats.convertedCount()).isEqualTo(8);
        server.show(steve, chest);
        listener.onOpen(open);
        server.settle();
        assertThat(crazy(chest)).isZero();
        assertThat(reads(chest)).isEqualTo(before);
    }

    @Test
    void aShulkerBoxItemInTheInventoryIsNotLookedInto() {
        Player steve = server.player(1);
        MemoryItem box = new MemoryItem(Material.SHULKER_BOX, 1, new MemoryData());
        steve.getInventory().setItem(0, box);
        steve.getInventory().setItem(1, CeItems.fixture("items/book"));

        assertThat(server.conversion.pending(box)).isFalse();
        server.sweeps.own(steve);
        server.settle();

        assertThat(steve.getInventory().getItem(0)).isSameAs(box);
        assertThat(crazy(steve.getInventory())).isZero();
    }

    @Test
    void aSwordWithAnEnchantmentFromAnotherCrazyEnchantmentsAddonKeepsThatEntry() {
        Player steve = server.player(1);
        MemoryItem sword = CeItems.fixture("items/enchanted-item");
        sword.data().set(CeItemFormat.ENCHANTS, PersistentDataType.STRING,
            "{\"enchants\":{\"Viper\":3,\"AddonOnly\":4}}");
        steve.getInventory().setItem(0, sword);

        server.sweeps.own(steve);
        server.settle();

        MemoryItem after = (MemoryItem) steve.getInventory().getItem(0);
        assertThat(after.data().get(CeItemFormat.ENCHANTS, PersistentDataType.STRING))
            .isEqualTo("{\"enchants\":{\"AddonOnly\":4}}");
        assertThat(server.access.view(after).state()).isEqualTo(ItemState.EMPTY.with("viper", 3));
        assertThat(server.access.describe(after).notes()).singleElement().asString().contains("AddonOnly");
        server.sweeps.own(steve);
        server.settle();
        assertThat(steve.getInventory().getItem(0)).isSameAs(after);
        assertThat(server.stats.convertedCount()).isEqualTo(1);
    }

    @Test
    void theServerRestartsAfterTheFinalizeAndStaysFinalized() throws IOException {
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        CeMirror mirror = CeMirror.detect(plugins.resolve("Glintwork"), plugins.resolve("CrazyEnchantments"),
            error -> { });
        CeFinalize finalize = new CeFinalize(mirror, () -> false, new FinalizeConfirm(Instant::now, new Random(3)),
            () -> { }, error -> { });
        assertThat(finalize.confirm("console", finalize.ask("console").code())).isEqualTo(CeFinalize.Result.DONE);

        CeMirror restarted = CeMirror.detect(plugins.resolve("Glintwork"), plugins.resolve("CrazyEnchantments"),
            error -> { });
        server.finalized.set(restarted.finalized());
        Player steve = kitted(1);
        List<Object> inventory = reads(steve.getInventory());
        server.sweeps.start();
        server.sweeps.all();
        server.settle();

        assertThat(restarted.finalized()).isTrue();
        assertThat(restarted.active()).isFalse();
        assertThat(crazy(steve.getInventory())).isZero();
        assertThat(reads(steve.getInventory())).isEqualTo(inventory);
        assertThat(new CeFinalize(restarted, () -> false, new FinalizeConfirm(Instant::now, new Random(3)),
            () -> { }, error -> { }).ask("console").result()).isEqualTo(CeFinalize.Result.ALREADY);
    }

    @Test
    void twoAdminsCannotConfirmEachOthersCode() throws IOException {
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        CeMirror mirror = CeMirror.detect(plugins.resolve("Glintwork"), plugins.resolve("CrazyEnchantments"),
            error -> { });
        CeFinalize finalize = new CeFinalize(mirror, () -> false, new FinalizeConfirm(Instant::now, new Random(3)),
            () -> { }, error -> { });
        String steve = finalize.ask("steve").code();
        String alex = finalize.ask("alex").code();

        assertThat(alex).isNotEqualTo(steve);
        assertThat(finalize.confirm("steve", alex)).isEqualTo(CeFinalize.Result.WRONG_CODE);
        assertThat(finalize.confirm("console", alex)).isEqualTo(CeFinalize.Result.NO_CODE);
        assertThat(finalize.confirm("steve", steve)).isEqualTo(CeFinalize.Result.NO_CODE);

        assertThat(mirror.finalized()).isFalse();
        assertThat(mirror.active()).isTrue();
        assertThat(finalize.confirm("alex", alex)).isEqualTo(CeFinalize.Result.DONE);
    }
}
