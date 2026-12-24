package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.bukkit.GameMode;
import org.bukkit.block.BlockFace;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.enchanter.DustApply;
import so.alaz.glintwork.enchanter.LostBookNotice;
import so.alaz.glintwork.enchanter.MysteryDustOpen;
import so.alaz.glintwork.enchanter.ScramblerApply;
import so.alaz.glintwork.enchanter.ScrollNotice;
import so.alaz.glintwork.enchanter.ShopNotices;
import so.alaz.glintwork.enchanter.ShopOffer;
import so.alaz.glintwork.enchanter.ShopOffers;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.glintwork.enchanter.TinkererNotice;
import so.alaz.glintwork.enchanter.TinkererSelection;

/**
 * A survival player without any permission of an operator, on a server whose owner set {@code books.chances} to
 * false: what each book, dust, scroll and scrambler the player holds does, what the shop, a lost book and the
 * tinkerer hand out, and that the percents a book stores count again once the owner sets the key back.
 */
@ExtendWith(InlineMocks.class)
class BookChancesPlayerTest {

    private static final BookSettings OFF = new BookSettings(true, true, true, false, false);
    private static final Board.Area STEVE = Board.Area.STEVE;
    private static final int SLOT = 11;
    private static final int MAIN = 0;

    private static Rig rig(BookSettings settings) {
        Rig rig = new Rig();
        rig.threads.paper();
        rig.bukkit.mode(STEVE, GameMode.SURVIVAL);
        rig.bookSettings = settings;
        return rig;
    }

    /** Steve left-clicks {@code cursor} on {@code item} in a slot of his own inventory. */
    private static Rig.Pressed click(Rig rig, String cursor, String item) {
        rig.board.steve.set(Slots.CURSOR, cursor);
        rig.board.steve.set(SLOT, item);
        int raw = rig.board.raw(rig.bukkit.screen(STEVE), new Board.Spot(STEVE, SLOT));
        return rig.press(STEVE, Press.LEFT, raw, List.of());
    }

    private static ShopPurchase.Buyer<ItemStack> buyer(Rig rig) {
        return new ShopPurchase.Buyer<>(Board.STEVE, "Steve", new BukkitSlots(rig.bukkit.player(STEVE)));
    }

    private static List<String> books(Rig rig) {
        return rig.board.snapshot().totals().keySet().stream().filter(name -> name.startsWith("book_")).toList();
    }

    private static void assertRefused(Rig rig, Rig.Pressed pressed, String key) {
        assertThat(pressed.cancelled()).as("the click is cancelled, so the server moves nothing").isTrue();
        Ledger.assertUnchanged(pressed.before(), pressed.after());
        assertThat(rig.last()).contains(new Rig.Told(Board.STEVE, key, false));
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
    }

    @Test
    void aBookThatWouldAlwaysDestroyGoesOnAndTheBookIsUsedUp() {
        Rig rig = rig(OFF);
        rig.roll = 99.9;

        Rig.Pressed pressed = click(rig, "book_viper_3_0_100*1", "sword*1");

        assertThat(pressed.cancelled()).isTrue();
        assertThat(rig.board.steve.get(SLOT)).isEqualTo("sword+viper:3*1");
        assertThat(rig.board.steve.get(Slots.CURSOR)).isNull();
    }

    @Test
    void aProtectedItemKeepsItsProtectionAndItsPlaces() {
        Rig rig = rig(OFF);
        rig.roll = 99.9;

        click(rig, "book_viper_3_0_100*1", "sword+glow:1+white*1");

        assertThat(Stacks.state(Stacks.held(rig.board.steve.get(SLOT))))
            .isEqualTo(Stacks.state(Stacks.held("sword+glow:1+white*1")).with("viper", 3));
    }

    @Test
    void theSameBookDestroysAgainOnceTheOwnerSetsChancesBack() {
        Rig rig = rig(OFF);
        rig.roll = 99.9;
        rig.board.steve.set(20, "book_viper_3_0_100*1");
        rig.bookSettings = BookSettings.DEFAULTS;

        Rig.Pressed pressed = click(rig, "book_viper_3_0_100*1", "sword*1");

        assertThat(pressed.cancelled()).isTrue();
        assertThat(rig.board.steve.get(SLOT)).as("the stored 0 success and 100 destroy decide").isNull();
        assertThat(rig.board.steve.get(20)).as("a book that lay in the inventory kept its percents")
            .isEqualTo("book_viper_3_0_100*1");
    }

    @Test
    void aDustTheplayerHoldsIsKeptAndTheBookKeepsItsStoredPercents() {
        for (String dust : List.of("dust_success_25*3", "dust_destroy_10*1")) {
            Rig rig = rig(OFF);

            assertRefused(rig, click(rig, dust, "book_viper_3_40_25*1"), DustApply.NO_CHANCES);

            assertThat(rig.board.steve.get(SLOT)).isEqualTo("book_viper_3_40_25*1");
            assertThat(rig.board.steve.get(Slots.CURSOR)).isEqualTo(dust);
        }
    }

    @Test
    void theSameDustWorksAgainOnceTheOwnerSetsChancesBack() {
        Rig rig = rig(OFF);
        assertRefused(rig, click(rig, "dust_success_25*3", "book_viper_3_40_25*1"), DustApply.NO_CHANCES);
        rig.bookSettings = BookSettings.DEFAULTS;

        Rig.Pressed pressed = click(rig, "dust_success_25*3", "book_viper_3_40_25*1");

        assertThat(pressed.cancelled()).isTrue();
        assertThat(rig.board.steve.get(SLOT)).isEqualTo("book_viper_3_65_25*1");
        assertThat(rig.board.steve.get(Slots.CURSOR)).isEqualTo("dust_success_25*2");
    }

    @Test
    void aMysteryDustClickedOnABookGetsTheSameAnswerAsOneThatIsNotOpened() {
        Rig rig = rig(OFF);

        assertRefused(rig, click(rig, "dust_mystery_50*2", "book_viper_3_40_25*1"), MysteryDustOpen.NO_CHANCES);

        assertThat(rig.board.steve.get(SLOT)).isEqualTo("book_viper_3_40_25*1");
        assertThat(rig.board.steve.get(Slots.CURSOR)).isEqualTo("dust_mystery_50*2");
    }

    @Test
    void aMysteryDustIsNotOpenedAndStaysInTheHand() {
        Rig rig = rig(OFF);
        rig.board.steve.set(MAIN, "dust_mystery_50*2");
        Ledger.Snapshot before = rig.board.snapshot();

        PlayerInteractEvent event = rig.events.post(new PlayerInteractEvent(rig.bukkit.player(STEVE),
            Action.RIGHT_CLICK_AIR, Stacks.held("dust_mystery_50*2"), null, BlockFace.SELF, EquipmentSlot.HAND));
        rig.threads.drain();

        assertThat(event.useItemInHand()).isEqualTo(Event.Result.DENY);
        Ledger.assertUnchanged(before, rig.board.snapshot());
        assertThat(rig.last()).contains(new Rig.Told(Board.STEVE, MysteryDustOpen.NO_CHANCES, false));
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
    }

    @Test
    void aScramblerThePlayerHoldsIsKeptAndTheBookKeepsItsStoredPercents() {
        Rig rig = rig(OFF);

        assertRefused(rig, click(rig, "scrambler*1", "book_viper_3_40_25*1"), ScramblerApply.NO_CHANCES);
        rig.bookSettings = BookSettings.DEFAULTS;
        Rig.Pressed back = click(rig, "scrambler*1", "book_viper_3_40_25*1");

        assertThat(back.cancelled()).isTrue();
        assertThat(rig.board.steve.get(Slots.CURSOR)).isNull();
        assertThat(rig.board.steve.get(SLOT)).startsWith("book_viper_3_").isNotEqualTo("book_viper_3_40_25*1");
    }

    @Test
    void aBlackScrollGivesABookThatIsSureAndNamesNoPercent() {
        Rig rig = rig(OFF);

        Rig.Pressed pressed = click(rig, "scroll_black*1", "sword+viper:3*1");

        assertThat(pressed.cancelled()).isTrue();
        assertThat(rig.board.steve.get(SLOT)).isEqualTo("sword*1");
        assertThat(rig.board.steve.get(Slots.CURSOR)).isNull();
        assertThat(books(rig)).containsExactly("book_viper_3_100_0");
        assertThat(rig.last()).contains(new Rig.Told(Board.STEVE, ScrollNotice.BLACK_NO_CHANCES, true));
    }

    @Test
    void aWhiteScrollStillGoesOnAnItem() {
        Rig rig = rig(OFF);

        click(rig, "scroll_white*1", "sword+viper:3*1");

        assertThat(rig.board.steve.get(SLOT)).isEqualTo("sword+viper:3+white*1");
    }

    @Test
    void aBookOfTheShopAndOfALostBookIsSure() {
        Rig rig = rig(OFF);
        rig.board.steve.set(MAIN, "lost_common*1");

        assertThat(rig.purchase.buy(buyer(rig), rig.categories.find("rare").orElseThrow())).isTrue();
        rig.threads.drain();
        assertThat(rig.last()).contains(new Rig.Told(Board.STEVE, ShopNotices.BOUGHT_NO_CHANCES, true));
        assertThat(rig.lostBookOpen.open(Rig.holder(rig.bukkit.player(STEVE)), MAIN, Stacks.held("lost_common*1"),
            "common")).isTrue();
        rig.threads.drain();

        assertThat(rig.last()).contains(new Rig.Told(Board.STEVE, LostBookNotice.OPENED_NO_CHANCES, true));
        assertThat(books(rig)).containsExactlyInAnyOrder("book_viper_3_100_0", "book_glow_1_100_0");
    }

    @Test
    void aDustOrAScramblerOfAShopPageThatWasOpenIsNotSold() {
        Rig rig = rig(BookSettings.DEFAULTS);
        ShopOffers shown = rig.offers();
        rig.bookSettings = OFF;
        Ledger.Snapshot before = rig.board.snapshot();

        for (ShopItem item : List.of(ShopItem.SUCCESS_DUST, ShopItem.DESTROY_DUST, ShopItem.MYSTERY_DUST,
            ShopItem.SCRAMBLER)) {
            ShopOffer offer = shown.group(item.group()).stream().map(ShopOffers.Entry::offer)
                .filter(sold -> sold.item() == item).findFirst().orElseThrow();

            assertThat(rig.itemPurchase.buy(buyer(rig), offer)).isTrue();
            rig.threads.drain();

            assertThat(rig.last()).as(item.id())
                .contains(new Rig.Told(Board.STEVE, ShopNotices.ITEM_UNAVAILABLE, false));
        }
        Ledger.assertUnchanged(before, rig.board.snapshot());
        assertThat(rig.offers().group("dust")).isEmpty();
        assertThat(rig.offers().group("scrambler")).isEmpty();
        assertThat(rig.offers().group("scrolls")).isEqualTo(shown.group("scrolls"));
    }

    @Test
    void theTinkererTakesNoBookItWouldPayInMysteryDust() {
        Rig rig = rig(BookSettings.DEFAULTS);
        rig.tinkererFile = new TinkererFile("money", 25,
            new TinkererFile.Rates(TinkererFile.Reward.MYSTERY_DUST, 2, 3, Map.of()), rig.tinkererFile.items());
        rig.board.steve.set(SLOT, "book_viper_3_40_25*1");
        ItemStack held = Stacks.held("book_viper_3_40_25*1");
        TinkererSelection<ItemStack> picked = TinkererSelection.<ItemStack>empty(rig.tinkererRates())
            .toggle(SLOT, held, rig.tinkererRates(), Rig::payout).selection();
        assertThat(picked.totals().dust()).isEqualTo(11);
        rig.bookSettings = OFF;
        Ledger.Snapshot before = rig.board.snapshot();

        assertThat(rig.sale.sell(Rig.holder(rig.bukkit.player(STEVE)), picked)).isTrue();
        rig.threads.drain();

        Ledger.assertUnchanged(before, rig.board.snapshot());
        assertThat(rig.last()).contains(new Rig.Told(Board.STEVE, TinkererNotice.CHANGED, false));
        TinkererSelection.Toggle<ItemStack> again = TinkererSelection.<ItemStack>empty(rig.tinkererRates())
            .toggle(SLOT, held, rig.tinkererRates(), Rig::payout);
        assertThat(again.refusal()).isEqualTo("tinkerer.refused.no-chances");
        assertThat(again.selection().picks()).isEmpty();
    }

    @Test
    void atTheDefaultEveryItemDoesWhatItDidBefore() {
        Rig rig = rig(BookSettings.DEFAULTS);
        rig.roll = 99.9;

        Rig.Pressed failed = click(rig, "book_viper_3_40_0*1", "sword*1");

        assertThat(failed.cancelled()).isTrue();
        assertThat(rig.board.steve.get(SLOT)).isEqualTo("sword+slots=-1*1");
        assertThat(rig.offers().group("dust")).hasSize(3);
        assertThat(rig.tinkererRates()).isSameAs(rig.tinkererFile);
    }
}
