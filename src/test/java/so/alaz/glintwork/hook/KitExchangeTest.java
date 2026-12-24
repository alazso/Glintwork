package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.hook.KitRig.CHEST;
import static so.alaz.glintwork.hook.KitRig.FEET;
import static so.alaz.glintwork.hook.KitRig.HEAD;
import static so.alaz.glintwork.hook.KitRig.HOUR;
import static so.alaz.glintwork.hook.KitRig.LEGS;
import static so.alaz.glintwork.hook.KitRig.NOW;
import static so.alaz.glintwork.hook.KitRig.item;
import static so.alaz.glintwork.hook.KitRig.kit;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitClaim;
import so.alaz.glintwork.enchanter.KitCooldowns;
import so.alaz.glintwork.enchanter.KitGate;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.platform.ThreadTag;

/**
 * Claims and gives of kits run through the coordinator, with an inventory and a cooldown store held in memory. The
 * inventory is the one of a survival player: 36 storage slots, the four armor slots, the off hand and the cursor.
 */
class KitExchangeTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final int STORAGE = 36;
    private static final int OFF_HAND = 40;
    private static final long END = NOW.plus(HOUR).toEpochMilli();

    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final KitRig.Store cooldowns = new KitRig.Store();
    private final Map<String, Kit> kits = new TreeMap<>();
    private final Set<String> held = new HashSet<>();
    private final List<String> appended = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final List<ShopNotice> notices = new ArrayList<>();
    private final List<ShopNotice> ended = new ArrayList<>();
    private final List<KitClaim.Claimed> claimed = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final SteppedThreads threads = new SteppedThreads();
    private boolean standby;
    private boolean dead;
    private boolean deafSink;
    private final ReviewList reviews = new ReviewList(List.of(), appended::add, line -> { }, () -> NOW,
        () -> "REF001");
    private final Detected<EconomyProvider> detected =
        new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), new ScriptedEconomy());
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(
        new Currencies(new MemoryBars(), () -> detected), threads, reviews, () -> standby,
        (source, error) -> errors.add(source));
    private final KitClaim<String> claim = new KitClaim<>(() -> kits, cooldowns, KitRig.CLOCK,
        () -> EnchantmentRegistry.EMPTY, KitRig::stacks, ShopFixtures.highest(), () -> standby, () -> true,
        coordinator::run, guard, (player, notice) -> {
            notices.add(notice);
            return CompletableFuture.completedFuture(true);
        }, claimed::add, (source, error) -> {
            errors.add(source);
            if (deafSink) {
                throw new IllegalStateException("the log is closed");
            }
        });

    @BeforeEach
    void setUp() {
        kits.put("scout", kit("scout", HOUR, true, List.of("say hi"), KitRig.armor()));
        kits.put("snack", kit("snack", HOUR, false, List.of(), item("bread", 70), item("iron_sword", 1)));
        kits.put("free", kit("free", Duration.ZERO, false, List.of(), item("bread", 4)));
        kits.put("perk", kit("perk", HOUR, false, List.of("fly <player>")));
        kits.keySet().forEach(id -> held.add(KitGate.PERMISSION + id));
    }

    private KitClaim.Receiver<String> player() {
        return new KitClaim.Receiver<>(PLAYER, "Steve", slots, held::contains, () -> dead);
    }

    private String claim(String id) {
        notices.clear();
        assertThat(claim.claim(player(), id)).isTrue();
        threads.drain();
        assertThat(notices).hasSize(1);
        assertThat(guard.held(PLAYER)).isFalse();
        return notices.getFirst().key();
    }

    /** Gives the kit and returns the key its caller got. The receiver reads of a give that went through only. */
    private String give(String id) {
        notices.clear();
        ended.clear();
        assertThat(claim.give(player(), id, ended::add)).isTrue();
        threads.drain();
        assertThat(ended).hasSize(1);
        assertThat(notices).isEqualTo(ended.getFirst().bought() ? ended : List.of());
        assertThat(guard.held(PLAYER)).isFalse();
        return ended.getFirst().key();
    }

    private void fill(String item) {
        for (int slot = 0; slot < STORAGE; slot++) {
            slots.set(slot, item);
        }
    }

    private void wear() {
        slots.set(HEAD, "carved_pumpkin*1");
        slots.set(CHEST, "elytra*1");
        slots.set(LEGS, "leather_leggings*1");
        slots.set(FEET, "golden_boots*1");
    }

    private void assertNothingStarted() {
        assertThat(cooldowns.memory.size()).isZero();
        assertThat(cooldowns.saves).isEmpty();
        assertThat(cooldowns.failed).isEmpty();
        assertThat(claimed).isEmpty();
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aClaimOnAFullInventoryIsRefusedAndSetsNoCooldown() {
        kits.put("scout", kit("scout", HOUR, false, List.of("say hi"), KitRig.armor()));
        fill("dirt*64");
        slots.set(OFF_HAND, "shield*1");
        slots.set(Slots.CURSOR, "gem*3");
        String[] before = slots.slots.clone();

        assertThat(claim("scout")).isEqualTo("kits.refused.capacity");

        assertThat(notices.getFirst().bought()).isFalse();
        assertThat(notices.getFirst().tags()).containsEntry("slots", "4").containsEntry("kit", "Scout");
        assertThat(slots.slots).containsExactly(before);
        assertThat(slots.cursor).isEqualTo("gem*3");
        assertThat(cooldowns.endsAt(PLAYER, "scout")).isEmpty();
        assertNothingStarted();
        assertThat(errors).isEmpty();
    }

    @Test
    void aPartialFitIsRefusedWhole() {
        fill("dirt*64");
        slots.set(4, "bread*60");
        slots.set(9, null);
        String[] before = slots.slots.clone();

        assertThat(claim("snack")).isEqualTo("kits.refused.capacity");

        assertThat(notices.getFirst().tags()).containsEntry("slots", "3");
        assertThat(slots.slots).containsExactly(before);
        assertNothingStarted();
    }

    @Test
    void aKitThatFitsOnlyOntoPartialStacksIsGiven() {
        fill("dirt*64");
        slots.set(4, "bread*60");

        assertThat(claim("free")).isEqualTo("kits.claimed");

        assertThat(slots.get(4)).isEqualTo("bread*64");
        assertThat(cooldowns.memory.size()).isZero();
        assertThat(cooldowns.saves).isEmpty();
        assertThat(claimed).extracting(done -> done.kit().id()).containsExactly("free");
    }

    @Test
    void aClaimWithRoomGivesEveryStackAndStartsTheWaitOnce() {
        slots.set(0, "bread*60");

        assertThat(claim("snack")).isEqualTo("kits.claimed");

        assertThat(slots.slots).startsWith("bread*64", "bread*64", "bread*2", "iron_sword*1", null);
        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END));
        assertThat(cooldowns.saves).containsExactly(new KitCooldowns.Key(PLAYER, "snack"));
        assertThat(cooldowns.ready()).isTrue();
        assertThat(notices.getFirst().bought()).isTrue();
        assertThat(claimed).containsExactly(new KitClaim.Claimed(PLAYER, "Steve", kits.get("snack")));
    }

    @Test
    void aSecondClaimWaitsAndGivesNothing() {
        claim("snack");
        String[] after = slots.slots.clone();

        assertThat(claim("snack")).isEqualTo("kits.refused.cooldown.hours");

        assertThat(notices.getFirst().tags()).containsEntry("hours", "1").containsEntry("minutes", "0");
        assertThat(slots.slots).containsExactly(after);
        assertThat(cooldowns.saves).hasSize(1);
        assertThat(claimed).hasSize(1);
    }

    @Test
    void aFullInventoryWithEmptyArmorTakesAnArmorKit() {
        fill("dirt*64");

        assertThat(claim("scout")).isEqualTo("kits.claimed");

        assertThat(slots.slots).startsWith("dirt*64").endsWith("iron_boots*1", "iron_leggings*1", "iron_chestplate*1",
            "iron_helmet*1", null);
        assertThat(cooldowns.endsAt(PLAYER, "scout")).isEqualTo(OptionalLong.of(END));
    }

    @Test
    void wornArmorStaysAndAKitWithoutRoomForItsPiecesIsRefusedWhole() {
        fill("dirt*64");
        wear();
        slots.set(HEAD, null);
        slots.set(0, null);
        slots.set(1, null);
        String[] before = slots.slots.clone();

        assertThat(claim("scout")).isEqualTo("kits.refused.capacity");

        assertThat(slots.slots).containsExactly(before);
        assertNothingStarted();
    }

    @Test
    void wornArmorStaysAndTheKitPiecesGoToTheStorageWhenThereIsRoom() {
        fill("dirt*64");
        wear();
        slots.set(HEAD, null);
        slots.set(0, null);
        slots.set(1, null);
        slots.set(2, null);

        assertThat(claim("scout")).isEqualTo("kits.claimed");

        assertThat(slots.slots).startsWith("iron_chestplate*1", "iron_leggings*1", "iron_boots*1", "dirt*64")
            .endsWith("golden_boots*1", "leather_leggings*1", "elytra*1", "iron_helmet*1", null);
    }

    @Test
    void withoutAutoEquipArmorNeedsRoomAndIsNeverPutOn() {
        kits.put("scout", kit("scout", HOUR, false, List.of(), KitRig.armor()));
        fill("dirt*64");
        for (int slot = 0; slot < 4; slot++) {
            slots.set(slot, null);
        }

        assertThat(claim("scout")).isEqualTo("kits.claimed");

        assertThat(slots.slots).startsWith("iron_helmet*1", "iron_chestplate*1", "iron_leggings*1", "iron_boots*1")
            .endsWith("dirt*64", null, null, null, null, null);
    }

    @Test
    void theCursorAndTheOffHandAreNeverTouched() {
        fill("dirt*64");
        slots.set(0, null);
        slots.set(OFF_HAND, "bread*10");
        slots.set(Slots.CURSOR, "bread*10");

        assertThat(claim("free")).isEqualTo("kits.claimed");

        assertThat(slots.get(OFF_HAND)).isEqualTo("bread*10");
        assertThat(slots.cursor).isEqualTo("bread*10");
        assertThat(slots.get(0)).isEqualTo("bread*4");

        slots.set(0, "dirt*64");
        assertThat(claim("free")).isEqualTo("kits.refused.capacity");
        assertThat(slots.get(OFF_HAND)).isEqualTo("bread*10");
        assertThat(slots.cursor).isEqualTo("bread*10");
    }

    @Test
    void aFailedGrantRemovesTheCooldownAgain() {
        slots.set(LEGS, "leather_leggings*1");
        slots.set(3, "dirt*1");
        String[] before = slots.slots.clone();
        slots.addFailure = new IllegalStateException("the slot is gone");

        assertThat(claim("scout")).isEqualTo("kits.reverted");

        assertThat(slots.slots).containsExactly(before);
        assertThat(cooldowns.endsAt(PLAYER, "scout")).isEmpty();
        assertThat(cooldowns.memory.size()).isZero();
        assertThat(cooldowns.saves).isEmpty();
        assertThat(cooldowns.failed).isEmpty();
        assertThat(claimed).isEmpty();
        assertThat(reviews.open()).isEmpty();
        assertThat(errors).containsExactly("exchange:give");

        slots.addFailure = null;
        assertThat(claim("scout")).isEqualTo("kits.claimed");
    }

    @Test
    void aFailedGrantPutsBackTheWaitThatWasHeldBefore() {
        long ended = NOW.minusSeconds(60).toEpochMilli();
        cooldowns.begin(PLAYER, "snack", ended);
        slots.addFailure = new IllegalStateException("the slot is gone");

        assertThat(claim("snack")).isEqualTo("kits.reverted");

        assertThat(cooldowns.saves).isEmpty();
        assertThat(cooldowns.begin(PLAYER, "snack", END)).isEqualTo(OptionalLong.of(ended));
    }

    @Test
    void aFailedSaveKeepsTheCooldownAndTheItems() {
        cooldowns.saveFailure = new IllegalStateException("the database is closed");

        assertThat(claim("snack")).isEqualTo("kits.claimed");

        assertThat(slots.slots).startsWith("bread*64", "bread*6", "iron_sword*1");
        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END));
        assertThat(cooldowns.failed).containsExactly(new KitCooldowns.Key(PLAYER, "snack"));
        assertThat(cooldowns.memory.unsaved()).isEqualTo(1);
        assertThat(cooldowns.ready()).isFalse();
        assertThat(errors).containsExactly("kit:save");
        assertThat(claimed).hasSize(1);
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void anErrorOfTheSaveKeepsTheCooldownAndTheItemsToo() {
        cooldowns.saveFailure = new NoClassDefFoundError("the driver");

        assertThat(claim("snack")).isEqualTo("kits.claimed");

        assertThat(slots.slots).startsWith("bread*64", "bread*6", "iron_sword*1");
        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END));
        assertThat(cooldowns.ready()).isFalse();
    }

    @Test
    void aFailedSaveWhoseReportFailsKeepsTheCooldownAndTheItems() {
        cooldowns.saveFailure = new IllegalStateException("the database is closed");
        deafSink = true;

        assertThat(claim("snack")).isEqualTo("kits.claimed");

        assertThat(slots.slots).startsWith("bread*64", "bread*6", "iron_sword*1");
        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END));
        assertThat(cooldowns.failed).containsExactly(new KitCooldowns.Key(PLAYER, "snack"));
        assertThat(errors).containsExactly("kit:save");
        assertThat(claimed).hasSize(1);
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void whileASaveFailedKitsWithACooldownAreRefusedAndTheOthersAreNot() {
        cooldowns.saveFailure = new IllegalStateException("the database is closed");
        claim("snack");
        cooldowns.saveFailure = null;
        String[] after = slots.slots.clone();

        assertThat(claim("scout")).isEqualTo("kits.refused.unavailable");
        assertThat(slots.slots).containsExactly(after);
        assertThat(cooldowns.endsAt(PLAYER, "scout")).isEmpty();
        assertThat(claim("free")).isEqualTo("kits.claimed");
        assertThat(give("scout")).isEqualTo("kits.received");

        cooldowns.save(PLAYER, "snack");
        kits.put("scout", kit("scout", HOUR, false, List.of(), KitRig.armor()));
        assertThat(claim("scout")).isEqualTo("kits.claimed");
    }

    @Test
    void aFailedRestoreKeepsAndSavesTheCooldown() {
        slots.addFailure = new IllegalStateException("the slot is gone");
        slots.restoreFailure = new IllegalStateException("the inventory is gone");

        assertThat(claim("snack")).isEqualTo("exchange.needs-review");

        assertThat(notices.getFirst().tags()).containsEntry("reference", "REF001");
        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END));
        assertThat(cooldowns.saves).containsExactly(new KitCooldowns.Key(PLAYER, "snack"));
        assertThat(reviews.open()).hasSize(1);
        assertThat(reviews.open().getFirst().kind()).isEqualTo("kit");
        assertThat(appended).hasSize(1).first().asString().contains("kit snack until " + NOW.plus(HOUR))
            .contains("give bread*64");
        assertThat(claimed).isEmpty();
    }

    @Test
    void aFailedRestoreWhoseSaveFailsMarksThePair() {
        slots.addFailure = new IllegalStateException("the slot is gone");
        slots.restoreFailure = new IllegalStateException("the inventory is gone");
        cooldowns.saveFailure = new IllegalStateException("the database is closed");

        assertThat(claim("snack")).isEqualTo("exchange.needs-review");

        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END));
        assertThat(cooldowns.failed).containsExactly(new KitCooldowns.Key(PLAYER, "snack"));
    }

    @Test
    void aLogoutBeforeTheGiveSetsNoCooldown() {
        SteppedThreads stepped = stepped();

        assertThat(claim.claim(player(), "snack")).isTrue();
        assertThat(stepped.step()).isTrue();
        assertThat(notices).isEmpty();
        slots.connected = false;
        stepped.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("exchange.refused.offline");
        assertThat(slots.slots).containsOnlyNulls();
        assertNothingStarted();
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void aGiveTaskThatNeverRunsSetsNoCooldown() {
        SteppedThreads stepped = stepped();

        claim.claim(player(), "snack");
        stepped.step();
        stepped.leave(PLAYER);
        stepped.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("exchange.refused.offline");
        assertThat(slots.slots).containsOnlyNulls();
        assertNothingStarted();
    }

    @Test
    void aLogoutBeforeTheFirstCheckStartsNothing() {
        slots.connected = false;

        assertThat(claim("snack")).isEqualTo("exchange.refused.offline");

        assertNothingStarted();
    }

    @Test
    void aDeathBetweenTheCheckAndTheGiveSetsNoCooldown() {
        SteppedThreads stepped = stepped();

        claim.claim(player(), "snack");
        stepped.step();
        dead = true;
        stepped.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("kits.refused.dead");
        assertThat(slots.slots).containsOnlyNulls();
        assertNothingStarted();
    }

    @Test
    void aWaitThatBeginsBetweenTheCheckAndTheGiveRefusesTheGive() {
        SteppedThreads stepped = stepped();

        claim.claim(player(), "snack");
        stepped.step();
        cooldowns.begin(PLAYER, "snack", END + 5);
        stepped.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("kits.refused.cooldown.hours");
        assertThat(slots.slots).containsOnlyNulls();
        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END + 5));
        assertThat(cooldowns.saves).isEmpty();
    }

    @Test
    void aKitChangedBetweenTheCheckAndTheGiveIsNotGivenAndSaysSo() {
        SteppedThreads stepped = stepped();

        claim.claim(player(), "snack");
        stepped.step();
        kits.put("snack", kit("snack", HOUR, false, List.of(), item("bread", 1)));
        stepped.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("kits.refused.changed");
        assertThat(slots.slots).containsOnlyNulls();
        assertNothingStarted();
        assertThat(claim("snack")).isEqualTo("kits.claimed");
    }

    @Test
    void aKitWithdrawnBetweenTheCheckAndTheGiveIsNotGiven() {
        SteppedThreads stepped = stepped();

        claim.claim(player(), "snack");
        stepped.step();
        kits.remove("snack");
        stepped.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("kits.refused.gone");
        assertThat(slots.slots).containsOnlyNulls();
        assertNothingStarted();
    }

    @Test
    void aGiveOfAKitChangedBetweenTheCheckAndTheGiveTellsItsCallerOnly() {
        SteppedThreads stepped = stepped();

        claim.give(player(), "snack", ended::add);
        stepped.step();
        kits.put("snack", kit("snack", HOUR, false, List.of(), item("bread", 1)));
        stepped.drain();

        assertThat(ended).extracting(ShopNotice::key).containsExactly("kits.refused.changed");
        assertThat(notices).isEmpty();
        assertThat(slots.slots).containsOnlyNulls();
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void aClaimerWhoIsDeadIsRefusedAndAGiveToADeadPlayerIsRefused() {
        dead = true;

        assertThat(claim("snack")).isEqualTo("kits.refused.dead");
        assertThat(give("snack")).isEqualTo("kits.refused.dead");

        assertThat(slots.slots).containsOnlyNulls();
        assertNothingStarted();
    }

    @Test
    void standbyRefusesTheClaimAndTheGive() {
        standby = true;

        assertThat(claim("snack")).isEqualTo("exchange.refused.standby");
        assertThat(give("snack")).isEqualTo("exchange.refused.standby");

        assertThat(slots.slots).containsOnlyNulls();
        assertNothingStarted();
    }

    @Test
    void aKitWithoutACooldownIgnoresARunningEntryAndSetsNone() {
        cooldowns.begin(PLAYER, "free", END);

        assertThat(claim("free")).isEqualTo("kits.claimed");
        assertThat(claim("free")).isEqualTo("kits.claimed");

        assertThat(slots.get(0)).isEqualTo("bread*8");
        assertThat(cooldowns.endsAt(PLAYER, "free")).isEqualTo(OptionalLong.of(END));
        assertThat(cooldowns.saves).isEmpty();
    }

    @Test
    void theBypassSkipsTheWaitAndTheClaimStillRecordsIt() {
        cooldowns.begin(PLAYER, "snack", END + 5);
        held.add(KitGate.BYPASS);

        assertThat(claim("snack")).isEqualTo("kits.claimed");

        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END));
        assertThat(cooldowns.saves).hasSize(1);
    }

    @Test
    void anOperatorWithoutTheCooldownBypassWaits() {
        KitClaim.Receiver<String> operator = new KitClaim.Receiver<>(PLAYER, "Steve", slots,
            permission -> !permission.equals(KitGate.BYPASS), () -> false);
        claim.claim(operator, "snack");
        threads.drain();
        notices.clear();

        claim.claim(operator, "snack");
        threads.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("kits.refused.cooldown.hours");
    }

    @Test
    void anOperatorWithAFullInventoryIsRefusedLikeAnyone() {
        KitClaim.Receiver<String> operator = new KitClaim.Receiver<>(PLAYER, "Steve", slots, permission -> true,
            () -> false);
        fill("dirt*64");

        claim.claim(operator, "snack");
        threads.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("kits.refused.capacity");
        assertNothingStarted();
    }

    @Test
    void aClaimWithoutTheKitPermissionIsRefused() {
        held.remove(KitGate.PERMISSION + "snack");

        assertThat(claim("snack")).isEqualTo("kits.refused.permission");

        assertThat(slots.slots).containsOnlyNulls();
        assertNothingStarted();
    }

    @Test
    void aKitOfCommandsOnlyNeedsNoRoomAndStartsItsWait() {
        fill("dirt*64");

        assertThat(claim("perk")).isEqualTo("kits.claimed");

        assertThat(cooldowns.endsAt(PLAYER, "perk")).isEqualTo(OptionalLong.of(END));
        assertThat(claimed).extracting(done -> done.kit().commands()).containsExactly(List.of("fly <player>"));

        slots.connected = false;
        assertThat(give("perk")).isEqualTo("exchange.refused.offline");
        assertThat(claimed).hasSize(1);
    }

    @Test
    void anAdminGiveSetsAndAsksNoCooldown() {
        held.clear();
        cooldowns.begin(PLAYER, "snack", END + 5);

        assertThat(give("snack")).isEqualTo("kits.received");

        assertThat(slots.slots).startsWith("bread*64", "bread*6", "iron_sword*1");
        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END + 5));
        assertThat(cooldowns.saves).isEmpty();
        assertThat(claimed).hasSize(1);
    }

    @Test
    void anAdminGiveOnAFullInventoryIsRefused() {
        fill("dirt*64");
        String[] before = slots.slots.clone();

        assertThat(give("snack")).isEqualTo("kits.refused.capacity");

        assertThat(ended.getFirst().tags()).containsEntry("slots", "3");
        assertThat(notices).isEmpty();
        assertThat(slots.slots).containsExactly(before);
        assertNothingStarted();
    }

    @Test
    void aCallerOfAGiveThatFailsToTakeTheEndChangesNothing() {
        assertThat(claim.give(player(), "snack", notice -> {
            throw new IllegalStateException("the sender is gone");
        })).isTrue();
        threads.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("kits.received");
        assertThat(slots.slots).startsWith("bread*64", "bread*6", "iron_sword*1");
        assertThat(errors).containsExactly("kit:ended");
        assertThat(guard.held(PLAYER)).isFalse();

        fill("dirt*64");
        notices.clear();
        claim.give(player(), "snack", notice -> {
            throw new IllegalStateException("the sender is gone");
        });
        threads.drain();

        assertThat(notices).isEmpty();
        assertThat(errors).containsExactly("kit:ended", "kit:ended");
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void anAdminGivePutsArmorOnOnlyWhereTheSlotIsEmpty() {
        slots.set(CHEST, "elytra*1");

        assertThat(give("scout")).isEqualTo("kits.received");

        assertThat(slots.slots).startsWith("iron_chestplate*1", null).endsWith("iron_boots*1", "iron_leggings*1",
            "elytra*1", "iron_helmet*1", null);
    }

    @Test
    void aClaimAndAGiveAtOnceShareTheHoldOfThePlayer() {
        SteppedThreads stepped = stepped();

        assertThat(claim.claim(player(), "snack")).isTrue();
        assertThat(claim.give(player(), "scout", ended::add)).isFalse();
        stepped.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("kits.claimed");
        assertThat(ended).isEmpty();
        assertThat(slots.get(HEAD)).isNull();
        assertThat(claim.give(player(), "scout", ended::add)).isTrue();
        stepped.drain();
        assertThat(slots.get(HEAD)).isEqualTo("iron_helmet*1");
    }

    @Test
    void onFoliaTheCheckAndTheGiveOfAClaimFromAnotherRegionRunAsTasksOfThePlayer() {
        threads.folia(ThreadTag.GLOBAL);

        assertThat(claim.claim(player(), "snack")).isTrue();
        assertThat(notices).isEmpty();
        assertThat(cooldowns.memory.size()).isZero();
        threads.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("kits.claimed");
        assertThat(threads.ran).containsOnly(ThreadTag.entity(PLAYER));
        assertThat(cooldowns.saves).hasSize(1);
    }

    /** The threads, which hold every task until the test steps it. */
    private SteppedThreads stepped() {
        return threads;
    }

    @Test
    void aClaimTellsItsCallerHowItEndedAndTheReceiverAsWell() {
        assertThat(claim.claim(player(), "snack", ended::add)).isTrue();
        threads.drain();
        fill("dirt*64");
        cooldowns.reset(PLAYER, "snack");
        assertThat(claim.claim(player(), "snack", ended::add)).isTrue();
        threads.drain();

        assertThat(ended).extracting(ShopNotice::key).containsExactly("kits.claimed", "kits.refused.capacity");
        assertThat(notices).isEqualTo(ended);
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void aCallerOfAClaimThatFailsToTakeTheEndChangesNothing() {
        assertThat(claim.claim(player(), "snack", notice -> {
            throw new IllegalStateException("the sender is gone");
        })).isTrue();
        threads.drain();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("kits.claimed");
        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END));
        assertThat(errors).containsExactly("kit:ended");
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void aClaimOfAPlayerWithAnExchangeInFlightTellsItsCallerNothing() {
        guard.enter(PLAYER);

        assertThat(claim.claim(player(), "snack", ended::add)).isFalse();
        threads.drain();

        assertThat(ended).isEmpty();
        assertThat(notices).isEmpty();
    }
}
