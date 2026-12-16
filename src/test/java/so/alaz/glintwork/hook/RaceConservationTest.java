package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.extension.ExtendWith;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.taffy.test.RaceRunner;

/**
 * Many threads starting the same exchanges at once, released together by Taffy's {@link RaceRunner}: of the
 * purchases, openings and clicks of one player that start before any of them ends, the guard lets exactly one
 * through, and the board ends with exactly that one done.
 */
@ExtendWith(InlineMocks.class)
class RaceConservationTest {

    private static final int CONTENDERS = 16;
    private static final int TARGET = 11;
    private static final String MONEY = Board.key(Currencies.MONEY, Board.Area.STEVE);

    private static ShopPurchase.Buyer<org.bukkit.inventory.ItemStack> buyer(Rig rig) {
        return new ShopPurchase.Buyer<>(Board.STEVE, "Steve", new BukkitSlots(rig.bukkit.player(Board.Area.STEVE)));
    }

    @RepeatedTest(5)
    void ofManyPurchasesAtOnceOneGoesThrough() throws Exception {
        Rig rig = new Rig();
        Ledger.Snapshot before = rig.board.snapshot();

        List<Boolean> started = RaceRunner.race(CONTENDERS, contender -> rig.purchase.buy(buyer(rig),
            rig.categories.find("rare").orElseThrow()));
        rig.threads.drain();

        assertThat(started).containsOnlyOnce(true);
        Ledger.assertConserved(before, rig.board.snapshot(),
            Ledger.Outcome.none().pays(MONEY, "40").gives("book_viper_3_70_25*1"));
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
    }

    @RepeatedTest(5)
    void ofAPurchaseAndOpeningsAtOnceOneGoesThrough() throws Exception {
        Rig rig = new Rig();
        rig.board.steve.set(0, "lost_rare*1");
        Ledger.Snapshot before = rig.board.snapshot();

        List<Boolean> started = RaceRunner.race(CONTENDERS, contender -> contender % 2 == 0
            ? rig.purchase.buy(buyer(rig), rig.categories.find("rare").orElseThrow())
            : rig.lostBookOpen.open(Rig.holder(rig.bukkit.player(Board.Area.STEVE)), 0, Stacks.held("lost_rare*1"),
                "rare"));
        rig.threads.drain();

        assertThat(started).containsOnlyOnce(true);
        Ledger.Outcome bought = Ledger.Outcome.none().pays(MONEY, "40").gives("book_viper_3_70_25*1");
        Ledger.Outcome opened = Ledger.Outcome.none().changes("lost_rare*1", "book_viper_3_70_25*1");
        Ledger.assertConserved(before, rig.board.snapshot(), started.indexOf(true) % 2 == 0 ? bought : opened);
    }

    @RepeatedTest(5)
    void ofManyClicksOfATokenAtOnceOneApplies() throws Exception {
        Rig rig = new Rig();
        rig.board.steve.set(Slots.CURSOR, "dust_success_25*3");
        rig.board.steve.set(TARGET, "book_viper_3_40_25*1");
        rig.bukkit.mode(Board.Area.STEVE, org.bukkit.GameMode.SURVIVAL);
        Ledger.Snapshot before = rig.board.snapshot();

        List<Boolean> cancelled = RaceRunner.race(CONTENDERS, contender -> rig.events.post(
            rig.bukkit.click(Board.Area.STEVE, org.bukkit.event.inventory.ClickType.LEFT, TARGET, 0)).isCancelled());
        rig.threads.drain();

        assertThat(cancelled).containsOnly(true);
        Ledger.assertConserved(before, rig.board.snapshot(),
            Ledger.Outcome.none().takes("dust_success_25*1").changes("book_viper_3_40_25*1", "book_viper_3_65_25*1"));
        assertThat(rig.told.stream().filter(Rig.Told::done)).hasSize(1);
    }
}
