package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.enchanter.BlacksmithForge;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.enchanter.BlacksmithSelection;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitClaim;
import so.alaz.glintwork.enchanter.KitCooldowns;
import so.alaz.glintwork.enchanter.KitGate;
import so.alaz.glintwork.enchanter.KitItem;
import so.alaz.glintwork.enchanter.ShopOffer;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.glintwork.enchanter.TinkererSelection;
import so.alaz.glintwork.item.Applicant;
import so.alaz.taffy.test.RaceRunner;

/**
 * Many threads starting the same exchanges at once, released together by Taffy's {@link RaceRunner}: of the
 * purchases, openings and clicks of one player that start before any of them ends, the guard lets exactly one
 * through, and the board ends with exactly that one done, whether it buys a book or another item of the shop or
 * claims a kit. Two
 * clicks in one tick, each a round of two threads run {@link #ROUNDS} times, use one crystal of each kind, drink one
 * bottle of each kind, sell the picks of the tinkerer once and combine the selection of the blacksmith once.
 */
@ExtendWith(InlineMocks.class)
class RaceConservationTest {

    private static final int CONTENDERS = 16;
    private static final int TWO = 2;
    private static final int ROUNDS = 5;
    private static final int SECOND = 12;
    private static final int TARGET = 11;
    private static final String MONEY = Board.key(Currencies.MONEY, Board.Area.STEVE);
    private static final String LEVELS = Board.key(Currencies.XP_LEVELS, Board.Area.STEVE);
    private static final String POINTS = Board.key(Currencies.XP_POINTS, Board.Area.STEVE);

    private static ShopPurchase.Buyer<ItemStack> buyer(Rig rig) {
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

    /** A kit of four pieces of armor and 70 bread with a wait of an hour, for a player without the bypass. */
    @RepeatedTest(5)
    void twoClicksInOneTickClaimOnce() throws Exception {
        Rig rig = new Rig();
        rig.bukkit.denied.add(KitGate.BYPASS);
        KitRig.Store store = new KitRig.Store();
        List<KitClaim.Claimed> claimed = Collections.synchronizedList(new ArrayList<>());
        KitItem[] armor = KitRig.armor();
        Map<String, Kit> kits = Map.of("scout", KitRig.kit("scout", KitRig.HOUR, true, List.of("say hi"), armor[0],
            armor[1], armor[2], armor[3], KitRig.item("bread", 70)));
        KitClaim<ItemStack> claim = KitRig.claim(rig, kits, store, claimed::add);
        Ledger.Outcome once = Ledger.Outcome.none().gives("iron_helmet*1").gives("iron_chestplate*1")
            .gives("iron_leggings*1").gives("iron_boots*1").gives("bread*70");
        Ledger.Snapshot before = rig.board.snapshot();

        List<Boolean> started = RaceRunner.race(CONTENDERS,
            contender -> claim.claim(KitRig.receiver(rig, Board.Area.STEVE), "scout"));
        rig.threads.drain();

        assertThat(started).containsOnlyOnce(true);
        Ledger.assertConserved(before, rig.board.snapshot(), once);
        assertThat(rig.board.steve.get(KitRig.HEAD)).isEqualTo("iron_helmet*1");
        assertThat(store.saves).containsExactly(new KitCooldowns.Key(Board.STEVE, "scout"));
        assertThat(store.memory.size()).isEqualTo(1);
        assertThat(claimed).hasSize(1);
        assertThat(rig.told.stream().filter(Rig.Told::done)).hasSize(1);
        assertThat(rig.guard.held(Board.STEVE)).isFalse();

        assertThat(claim.claim(KitRig.receiver(rig, Board.Area.STEVE), "scout")).isTrue();
        rig.threads.drain();

        assertThat(rig.last()).map(Rig.Told::key).contains("kits.refused.cooldown.hours");
        Ledger.assertConserved(before, rig.board.snapshot(), once);
        assertThat(store.saves).hasSize(1);
        assertThat(claimed).hasSize(1);
        assertThat(rig.errors).isEmpty();
    }

    /** A claim and a free give of the same kit, started together: the hold of the player lets one of them start. */
    @RepeatedTest(5)
    void ofAClaimAndGivesOfAKitAtOnceOneGoesThrough() throws Exception {
        Rig rig = new Rig();
        KitRig.Store store = new KitRig.Store();
        Map<String, Kit> kits = Map.of("snack", KitRig.kit("snack", KitRig.HOUR, false, List.of(),
            KitRig.item("bread", 70)));
        KitClaim<ItemStack> claim = KitRig.claim(rig, kits, store, done -> { });
        Ledger.Snapshot before = rig.board.snapshot();

        List<Boolean> started = RaceRunner.race(CONTENDERS, contender -> contender % 2 == 0
            ? claim.claim(KitRig.receiver(rig, Board.Area.STEVE), "snack")
            : claim.give(KitRig.receiver(rig, Board.Area.STEVE), "snack", ended -> { }));
        rig.threads.drain();

        assertThat(started).containsOnlyOnce(true);
        Ledger.assertConserved(before, rig.board.snapshot(), Ledger.Outcome.none().gives("bread*70"));
        assertThat(store.saves).hasSize(started.indexOf(true) % 2 == 0 ? 1 : 0);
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

    /** A scrambler of the shipped shop settings, for 25 levels. */
    @RepeatedTest(5)
    void ofManyPurchasesOfAnItemAtOnceOneGoesThrough() throws Exception {
        Rig rig = new Rig();
        rig.board.bars.bars.put(Board.STEVE, new XpBars.Bar(30, 0.5F));
        ShopOffer scrambler = rig.offers().group("scrambler").getFirst().offer();
        Ledger.Snapshot before = rig.board.snapshot();

        List<Boolean> started = RaceRunner.race(CONTENDERS, contender -> rig.itemPurchase.buy(buyer(rig), scrambler));
        rig.threads.drain();

        assertThat(started).containsOnlyOnce(true);
        Ledger.assertConserved(before, rig.board.snapshot(),
            Ledger.Outcome.none().pays(LEVELS, "25").gives("scrambler*1"));
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
        assertThat(rig.reviews.open()).isEmpty();
    }

    /** A book of rare and a lost book of rare, each for 40 money: one of the two is bought. */
    @RepeatedTest(5)
    void ofABookAndALostBookBoughtAtOnceOneGoesThrough() throws Exception {
        Rig rig = new Rig();
        ShopOffer lostBook = rig.offers().group("lost-books").getFirst().offer();
        Ledger.Snapshot before = rig.board.snapshot();

        List<Boolean> started = RaceRunner.race(CONTENDERS, contender -> contender % 2 == 0
            ? rig.purchase.buy(buyer(rig), rig.categories.find("rare").orElseThrow())
            : rig.itemPurchase.buy(buyer(rig), lostBook));
        rig.threads.drain();

        assertThat(started).containsOnlyOnce(true);
        Ledger.Outcome book = Ledger.Outcome.none().pays(MONEY, "40").gives("book_viper_3_70_25*1");
        Ledger.Outcome lost = Ledger.Outcome.none().pays(MONEY, "40").gives("lost_rare*1");
        Ledger.assertConserved(before, rig.board.snapshot(), started.indexOf(true) % 2 == 0 ? book : lost);
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
    }

    @RepeatedTest(5)
    void ofManyClicksOfATokenAtOnceOneApplies() throws Exception {
        Rig rig = new Rig();
        rig.board.steve.set(Slots.CURSOR, "dust_success_25*3");
        rig.board.steve.set(TARGET, "book_viper_3_40_25*1");
        rig.bukkit.mode(Board.Area.STEVE, org.bukkit.GameMode.SURVIVAL);
        Ledger.Snapshot before = rig.board.snapshot();

        List<Boolean> cancelled = RaceRunner.race(CONTENDERS, contender -> rig.events.post(
            rig.bukkit.click(Board.Area.STEVE, ClickType.LEFT, TARGET, 0)).isCancelled());
        rig.threads.drain();

        assertThat(cancelled).containsOnly(true);
        Ledger.assertConserved(before, rig.board.snapshot(),
            Ledger.Outcome.none().takes("dust_success_25*1").changes("book_viper_3_40_25*1", "book_viper_3_65_25*1"));
        assertThat(rig.told.stream().filter(Rig.Told::done)).hasSize(1);
    }

    static List<TokenCase> crystals() {
        return TokenCase.all().stream().filter(token -> token.name().endsWith("crystal")).toList();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("crystals")
    void ofTwoClicksOfACrystalInOneTickOneApplies(TokenCase token) throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Rig rig = new Rig();
            rig.board.steve.set(Slots.CURSOR, token.cursor());
            rig.board.steve.set(TARGET, token.target());
            rig.bukkit.mode(Board.Area.STEVE, org.bukkit.GameMode.SURVIVAL);
            Ledger.Snapshot before = rig.board.snapshot();

            List<Boolean> cancelled = RaceRunner.race(TWO, contender -> rig.events.post(
                rig.bukkit.click(Board.Area.STEVE, ClickType.LEFT, TARGET, 0)).isCancelled());
            rig.threads.drain();

            assertThat(cancelled).containsOnly(true);
            Ledger.assertConserved(before, rig.board.snapshot(), token.applied());
            assertThat(rig.told.stream().filter(Rig.Told::done)).hasSize(1);
            assertThat(rig.guard.held(Board.STEVE)).isFalse();
            assertThat(rig.reviews.open()).isEmpty();
        }
    }

    /** A bottle of 100 points of Glintwork and of CrazyEnchantments, two of each in the main hand. */
    @ParameterizedTest
    @ValueSource(strings = {"bottle_100", "ce_bottle_100"})
    void ofTwoRightClicksOfABottleInOneTickOneDrinks(String bottle) throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Rig rig = new Rig();
            rig.board.experience = Currencies.XP_POINTS;
            rig.board.bars.bars.put(Board.STEVE, new XpBars.Bar(30, 0.5F));
            rig.board.steve.set(0, bottle + "*2");
            Ledger.Snapshot before = rig.board.snapshot();

            List<Event.Result> used = RaceRunner.race(TWO, contender -> rig.events.post(new PlayerInteractEvent(
                rig.bukkit.player(Board.Area.STEVE), Action.RIGHT_CLICK_AIR, Stacks.held(bottle + "*2"), null,
                BlockFace.SELF, EquipmentSlot.HAND)).useItemInHand());
            rig.threads.drain();

            assertThat(used).containsOnly(Event.Result.DENY);
            Ledger.assertConserved(before, rig.board.snapshot(),
                Ledger.Outcome.none().takes(bottle + "*1").earns(POINTS, "100"));
            assertThat(rig.told.stream().filter(Rig.Told::done)).hasSize(1);
            assertThat(rig.guard.held(Board.STEVE)).isFalse();
            assertThat(rig.reviews.open()).isEmpty();
        }
    }

    /** A book of viper III picked in the tinkerer of the shipped rates, which pays a bottle of 100 points. */
    @Test
    void ofTwoConfirmsOfTheTinkererInOneTickOneSells() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Rig rig = new Rig();
            rig.board.steve.set(TARGET, "book_viper_3_40_25*1");
            TinkererSelection<ItemStack> picked = TinkererSelection.<ItemStack>empty(rig.tinkererFile)
                .toggle(TARGET, Stacks.held("book_viper_3_40_25*1"), rig.tinkererFile, Rig::payout).selection();
            Ledger.Snapshot before = rig.board.snapshot();

            List<Boolean> started = RaceRunner.race(TWO, contender -> rig.sale.sell(
                Rig.holder(rig.bukkit.player(Board.Area.STEVE)), picked));
            rig.threads.drain();

            assertThat(started).containsOnlyOnce(true);
            Ledger.assertConserved(before, rig.board.snapshot(),
                Ledger.Outcome.none().takes("book_viper_3_40_25*1").gives("bottle_100*1"));
            assertThat(rig.told.stream().filter(Rig.Told::done)).hasSize(1);
            assertThat(rig.guard.held(Board.STEVE)).isFalse();
            assertThat(rig.reviews.open()).isEmpty();
        }
    }

    /**
     * A sword of glow I and a sword of viper III selected in the blacksmith, priced in levels, and confirmed with
     * the plan the menu showed: the first gets viper III for 9 levels and the second is used up.
     */
    @Test
    void ofTwoConfirmsOfTheBlacksmithInOneTickOneCombines() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Rig rig = new Rig();
            rig.board.bars.bars.put(Board.STEVE, new XpBars.Bar(30, 0.5F));
            rig.board.steve.set(TARGET, "sword+glow:1*1");
            rig.board.steve.set(SECOND, "sword+viper:3*1");
            Player player = rig.bukkit.player(Board.Area.STEVE);
            BlacksmithSelection<ItemStack> selected = BlacksmithSelection.<ItemStack>empty()
                .click(TARGET, Stacks.held("sword+glow:1*1")).click(SECOND, Stacks.held("sword+viper:3*1"));
            BlacksmithPlan shown = rig.forge.plan(selected, Applicant.of(player));
            Ledger.Snapshot before = rig.board.snapshot();

            List<Boolean> started = RaceRunner.race(TWO, contender -> rig.forge.confirm(new BlacksmithForge.Smith<>(
                Board.STEVE, "Steve", Applicant.of(player), new BukkitSlots(player)), selected, shown));
            rig.threads.drain();

            assertThat(started).containsOnlyOnce(true);
            Ledger.assertConserved(before, rig.board.snapshot(), Ledger.Outcome.none()
                .changes("sword+glow:1*1", "sword+glow:1+viper:3*1").takes("sword+viper:3*1").pays(LEVELS, "9"));
            assertThat(rig.told.stream().filter(Rig.Told::done)).hasSize(1);
            assertThat(rig.guard.held(Board.STEVE)).isFalse();
            assertThat(rig.reviews.open()).isEmpty();
        }
    }
}
