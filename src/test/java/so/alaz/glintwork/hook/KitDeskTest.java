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
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.command.KitDesk;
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

/**
 * The kit commands as a sender reads them, run through the coordinator over the inventory of a survival player: 36
 * storage slots, the four armor slots, the off hand and the cursor.
 */
class KitDeskTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final UUID ALEX = new UUID(8, 1);
    private static final int STORAGE = 36;
    private static final long END = NOW.plus(HOUR).toEpochMilli();

    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final KitRig.Store cooldowns = new KitRig.Store();
    private final Map<String, Kit> kits = new TreeMap<>();
    private final Set<String> set = new HashSet<>();
    private final Set<String> granted = new HashSet<>();
    private final List<String> errors = new ArrayList<>();
    private final List<ShopNotice> told = new ArrayList<>();
    private final List<ShopNotice> answers = new ArrayList<>();
    private final List<KitClaim.Claimed> claimed = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final SteppedThreads threads = new SteppedThreads();
    private boolean standby;
    private boolean enabled = true;
    private boolean dead;
    private final ReviewList reviews = new ReviewList(List.of(), line -> { }, line -> { }, () -> NOW, () -> "REF001");
    private final Detected<EconomyProvider> detected =
        new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), new ScriptedEconomy());
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(
        new Currencies(new MemoryBars(), () -> detected), threads, reviews, () -> standby,
        (source, error) -> errors.add(source));
    private final KitClaim<String> claim = new KitClaim<>(() -> kits, cooldowns, KitRig.CLOCK,
        () -> EnchantmentRegistry.EMPTY, KitRig::stacks, ShopFixtures.highest(), () -> standby, () -> enabled,
        coordinator::run, guard, (player, notice) -> {
            told.add(notice);
            return CompletableFuture.completedFuture(true);
        }, claimed::add, (source, error) -> errors.add(source));
    private final KitDesk<KitClaim.Receiver<String>, String> desk = new KitDesk<>(() -> kits, claim, cooldowns,
        Function.identity(), name -> name.equals("Alex") ? Optional.of(new KitDesk.Person(ALEX, "Alex"))
            : name.equals("Steve") ? Optional.of(new KitDesk.Person(PLAYER, "Steve")) : Optional.empty());

    @BeforeEach
    void setUp() {
        kits.put("scout", kit("scout", HOUR, true, List.of("say hi"), KitRig.armor()));
        kits.put("snack", kit("snack", HOUR, false, List.of(), item("bread", 70), item("iron_sword", 1)));
        kits.put("free", kit("free", Duration.ZERO, false, List.of(), item("bread", 4)));
        Kit off = kit("off", HOUR, false, List.of(), item("bread", 1));
        kits.put("off", new Kit("off", false, 0, off.cooldown(), false, off.icon(), off.items(), List.of(), List.of(),
            List.of()));
    }

    /** A survival player without operator rights: only what is granted or set counts. */
    private KitClaim.Receiver<String> player() {
        return new KitClaim.Receiver<>(PLAYER, "Steve", slots,
            KitGate.permissions(set::contains, granted::contains), () -> dead);
    }

    /** Gives the player {@code permission}, which is then set for the player as on a server. */
    private void grant(String permission) {
        set.add(permission);
        granted.add(permission);
    }

    /** The key the sender reads for a give, or empty when the sender reads nothing. */
    private Optional<String> give(String kit, boolean own) {
        answers.clear();
        told.clear();
        desk.give(player(), kit, own, answers::add);
        threads.drain();
        assertThat(answers).hasSizeLessThan(2);
        assertThat(guard.held(PLAYER)).isFalse();
        return answers.stream().findFirst().map(ShopNotice::key);
    }

    private Optional<String> claim(String kit, boolean own) {
        answers.clear();
        told.clear();
        desk.claim(player(), kit, own, answers::add);
        threads.drain();
        assertThat(answers).hasSizeLessThan(2);
        assertThat(guard.held(PLAYER)).isFalse();
        return answers.stream().findFirst().map(ShopNotice::key);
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
        assertThat(claimed).isEmpty();
    }

    @Test
    void theDeskKnowsTheKitsInEffectAndListsThemSorted() {
        assertThat(desk.ids()).containsExactly("free", "off", "scout", "snack");
        assertThat(desk.known("scout")).isTrue();
        assertThat(desk.known("off")).isTrue();
        assertThat(desk.known("Scout")).isFalse();
        assertThat(KitDesk.unknown("hero").key()).isEqualTo("command.kits.unknown");
        assertThat(KitDesk.unknown("hero").tags()).containsEntry("kit", "hero");
        assertThat(KitDesk.unknown("hero").named()).isEmpty();
    }

    @Test
    void aGiveToAPlayerWithoutTheKitPermissionGoesThroughAndStartsNoWait() {
        assertThat(give("snack", false)).contains("command.kits.given");

        assertThat(answers.getFirst().bought()).isTrue();
        assertThat(answers.getFirst().tags()).containsEntry("player", "Steve").containsEntry("kit", "Snack");
        assertThat(answers.getFirst().named()).containsEntry("kit", "kit.snack.name");
        assertThat(told).extracting(ShopNotice::key).containsExactly("kits.received");
        assertThat(slots.slots).startsWith("bread*64", "bread*6", "iron_sword*1");
        assertThat(cooldowns.memory.size()).isZero();
        assertThat(claimed).hasSize(1);
    }

    @Test
    void aGiveWorksWhileKitsAreSwitchedOffAndAClaimDoesNot() {
        enabled = false;
        granted.add(KitGate.ALL);

        assertThat(claim("free", false)).contains("command.kits.claim.disabled");
        assertThat(told).extracting(ShopNotice::key).containsExactly("kits.disabled");
        assertThat(slots.slots).containsOnlyNulls();
        assertThat(give("free", false)).contains("command.kits.given");
    }

    @Test
    void aClaimForAPlayerWithoutTheKitPermissionIsRefusedAndBothAreTold() {
        assertThat(claim("snack", false)).contains("command.kits.claim.permission");

        assertThat(answers.getFirst().bought()).isFalse();
        assertThat(answers.getFirst().tags()).containsEntry("player", "Steve").containsEntry("kit", "Snack");
        assertThat(told).extracting(ShopNotice::key).containsExactly("kits.refused.permission");
        assertThat(slots.slots).containsOnlyNulls();
        assertNothingStarted();
    }

    @Test
    void aClaimForAPlayerWithTheKitPermissionGivesTheKitAndStartsTheWait() {
        grant("glintwork.kit.snack");

        assertThat(claim("snack", false)).contains("command.kits.claim.done");

        assertThat(told).extracting(ShopNotice::key).containsExactly("kits.claimed");
        assertThat(slots.slots).startsWith("bread*64", "bread*6", "iron_sword*1");
        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END));
        assertThat(cooldowns.saves).containsExactly(new KitCooldowns.Key(PLAYER, "snack"));

        assertThat(claim("snack", false)).contains("command.kits.claim.cooldown.hours");
        assertThat(answers.getFirst().tags()).containsEntry("hours", "1").containsEntry("minutes", "0")
            .containsEntry("player", "Steve");
        assertThat(told).extracting(ShopNotice::key).containsExactly("kits.refused.cooldown.hours");
        assertThat(claimed).hasSize(1);
    }

    @Test
    void anOperatorWaitsLikeAnyoneAndAKitPermissionSetToFalseStopsOne() {
        granted.add(KitGate.ALL);
        assertThat(claim("snack", false)).contains("command.kits.claim.done");
        assertThat(claim("snack", false)).contains("command.kits.claim.cooldown.hours");

        set.add("glintwork.kit.free");
        assertThat(claim("free", false)).contains("command.kits.claim.permission");

        granted.add(KitGate.BYPASS);
        assertThat(claim("snack", false)).contains("command.kits.claim.done");
    }

    @Test
    void aFullInventoryRefusesAGiveAndAClaimWholeAndStartsNoWait() {
        granted.add(KitGate.ALL);
        fill("dirt*64");
        String[] before = slots.slots.clone();

        assertThat(give("snack", false)).contains("command.kits.capacity");
        assertThat(answers.getFirst().tags()).containsEntry("slots", "3").containsEntry("player", "Steve");
        assertThat(told).isEmpty();
        assertThat(claim("snack", false)).contains("command.kits.capacity");
        assertThat(told).extracting(ShopNotice::key).containsExactly("kits.refused.capacity");

        assertThat(slots.slots).containsExactly(before);
        assertNothingStarted();
    }

    @Test
    void wornArmorIsNeverReplacedByAGiveOrAClaimWithAutoEquip() {
        granted.add(KitGate.ALL);
        wear();

        assertThat(give("scout", false)).contains("command.kits.given");
        assertThat(slots.get(HEAD)).isEqualTo("carved_pumpkin*1");
        assertThat(slots.get(CHEST)).isEqualTo("elytra*1");
        assertThat(slots.get(LEGS)).isEqualTo("leather_leggings*1");
        assertThat(slots.get(FEET)).isEqualTo("golden_boots*1");
        assertThat(slots.slots).startsWith("iron_helmet*1", "iron_chestplate*1", "iron_leggings*1", "iron_boots*1");

        fill("dirt*64");
        assertThat(claim("scout", false)).contains("command.kits.capacity");
        assertThat(answers.getFirst().tags()).containsEntry("slots", "4");
        assertThat(slots.get(HEAD)).isEqualTo("carved_pumpkin*1");
        assertThat(slots.get(FEET)).isEqualTo("golden_boots*1");
        assertThat(cooldowns.memory.size()).isZero();
    }

    @Test
    void emptyArmorSlotsTakeThePiecesOfAGiveOnAFullInventory() {
        fill("dirt*64");
        slots.set(CHEST, "elytra*1");
        slots.set(0, null);

        assertThat(give("scout", false)).contains("command.kits.given");

        assertThat(slots.get(HEAD)).isEqualTo("iron_helmet*1");
        assertThat(slots.get(CHEST)).isEqualTo("elytra*1");
        assertThat(slots.get(LEGS)).isEqualTo("iron_leggings*1");
        assertThat(slots.get(FEET)).isEqualTo("iron_boots*1");
        assertThat(slots.get(0)).isEqualTo("iron_chestplate*1");
    }

    @Test
    void aReceiverWhoLeftOrIsDeadGetsNothing() {
        granted.add(KitGate.ALL);
        slots.connected = false;
        assertThat(give("snack", false)).contains("command.kits.offline");
        assertThat(claim("snack", false)).contains("command.kits.offline");

        slots.connected = true;
        dead = true;
        assertThat(give("snack", false)).contains("command.kits.dead");
        assertThat(told).isEmpty();
        assertThat(claim("snack", false)).contains("command.kits.dead");
        assertThat(told).extracting(ShopNotice::key).containsExactly("kits.refused.dead");

        assertThat(slots.slots).containsOnlyNulls();
        assertNothingStarted();
    }

    @Test
    void aReceiverInTheMiddleOfAnotherExchangeIsLeftAlone() {
        granted.add(KitGate.ALL);
        long token = guard.enter(PLAYER).orElseThrow();

        desk.give(player(), "snack", false, answers::add);
        desk.claim(player(), "snack", true, answers::add);
        threads.drain();

        assertThat(answers).extracting(ShopNotice::key).containsExactly("command.kits.busy", "command.kits.busy");
        assertThat(answers.getFirst().tags()).containsEntry("player", "Steve").containsEntry("kit", "Snack");
        assertThat(told).isEmpty();
        assertThat(slots.slots).containsOnlyNulls();
        guard.leave(PLAYER, token);
    }

    @Test
    void aKitThatIsSwitchedOffOrGoneIsNotGiven() {
        granted.add(KitGate.ALL);

        assertThat(give("off", false)).contains("command.kits.gone");
        assertThat(claim("off", false)).contains("command.kits.gone");
        kits.remove("snack");
        assertThat(give("snack", false)).contains("command.kits.gone");
        assertThat(answers.getFirst().tags()).containsEntry("kit", "Snack");

        assertThat(slots.slots).containsOnlyNulls();
    }

    @Test
    void standbyRefusesAGiveAndAClaim() {
        granted.add(KitGate.ALL);
        standby = true;

        assertThat(give("snack", false)).contains("command.status.standby");
        assertThat(claim("snack", false)).contains("command.status.standby");

        assertThat(slots.slots).containsOnlyNulls();
        assertNothingStarted();
    }

    @Test
    void aGiveThatFailsHalfwayLeavesTheItemsAsTheyWereAndSaysSo() {
        slots.set(5, "dirt*3");
        slots.addFailure = new IllegalStateException("the inventory is gone");

        assertThat(give("snack", false)).contains("command.kits.reverted");

        assertThat(told).isEmpty();
        assertThat(slots.get(5)).isEqualTo("dirt*3");
        assertThat(slots.get(0)).isNull();
        assertThat(claimed).isEmpty();
    }

    @Test
    void aGiveWhoseItemsCouldNotBePutBackNamesItsReference() {
        slots.addFailure = new IllegalStateException("the inventory is gone");
        slots.restoreFailure = new IllegalStateException("still gone");

        assertThat(give("snack", false)).contains("command.kits.needs-review");

        assertThat(answers.getFirst().tags()).containsEntry("reference", "REF001").containsEntry("player", "Steve");
    }

    @Test
    void anEndTheDeskHasNoWordsForIsAFailure() {
        ShopNotice odd = new ShopNotice(false, "exchange.refused.error", Map.of("kit", "Snack Pack"),
            Map.of("kit", "kit.snack.name"));

        assertThat(KitDesk.answer(odd, "snack", "Steve", true).key()).isEqualTo("command.kits.failed");
        assertThat(KitDesk.answer(odd, "snack", "Steve", false).tags()).containsEntry("player", "Steve")
            .containsEntry("kit", "Snack Pack");
    }

    @Test
    void anExchangeThatFailsUnexpectedlyStillNamesTheKitForTheSender() {
        KitClaim<String> failing = new KitClaim<>(() -> kits, cooldowns, KitRig.CLOCK,
            () -> EnchantmentRegistry.EMPTY, KitRig::stacks, ShopFixtures.highest(), () -> standby, () -> enabled,
            exchange -> CompletableFuture.failedFuture(new IllegalStateException("the exchange is gone")), guard,
            (player, notice) -> CompletableFuture.completedFuture(true), claimed::add,
            (source, error) -> errors.add(source));
        KitDesk<KitClaim.Receiver<String>, String> broken = new KitDesk<>(() -> kits, failing, cooldowns,
            Function.identity(), name -> Optional.empty());
        granted.add(KitGate.ALL);

        broken.give(player(), "snack", false, answers::add);
        broken.claim(player(), "snack", false, answers::add);
        threads.drain();

        assertThat(answers).extracting(ShopNotice::key)
            .containsExactly("command.kits.failed", "command.kits.failed");
        assertThat(answers).allSatisfy(answer -> {
            assertThat(answer.tags()).containsEntry("kit", "Snack").containsEntry("player", "Steve");
            assertThat(answer.named()).containsEntry("kit", "kit.snack.name");
        });
        assertThat(guard.held(PLAYER)).isFalse();
        assertNothingStarted();
    }

    @Test
    void aReceiverWhoseThreadTookNoWorkIsReportedAsLeft() {
        ShopNotice retired = new ShopNotice(false, Refusal.Reason.UNAVAILABLE.key(), Map.of(), Map.of());

        assertThat(KitDesk.answer(retired, "snack", "Steve", false).key()).isEqualTo("command.kits.offline");
        assertThat(KitDesk.answer(retired, "snack", "Steve", true).key()).isEqualTo("command.kits.offline");
        assertThat(KitDesk.answer(retired, "snack", "Steve", true).tags()).containsEntry("kit", "Snack");
    }

    @Test
    void aSenderWhoIsTheReceiverReadsOnlyWhatTheReceiverIsNotTold() {
        grant("glintwork.kit.snack");

        assertThat(claim("snack", true)).isEmpty();
        assertThat(told).extracting(ShopNotice::key).containsExactly("kits.claimed");
        assertThat(claim("snack", true)).isEmpty();
        assertThat(told).extracting(ShopNotice::key).containsExactly("kits.refused.cooldown.hours");

        assertThat(give("free", true)).isEmpty();
        assertThat(told).extracting(ShopNotice::key).containsExactly("kits.received");
        fill("dirt*64");
        assertThat(give("free", true)).contains("command.kits.capacity");
        assertThat(told).isEmpty();
    }

    @Test
    void aResetEndsARunningWaitAndQueuesItsWrite() {
        cooldowns.begin(PLAYER, "snack", END);

        ShopNotice answer = desk.reset("snack", "Steve");

        assertThat(answer.key()).isEqualTo("command.kits.reset");
        assertThat(answer.bought()).isTrue();
        assertThat(answer.tags()).containsEntry("player", "Steve").containsEntry("kit", "Snack");
        assertThat(answer.named()).containsEntry("kit", "kit.snack.name");
        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEmpty();
        granted.add(KitGate.ALL);
        assertThat(claim("snack", false)).contains("command.kits.claim.done");
    }

    @Test
    void aResetOfAPlayerWhoIsOfflineGoesByTheNameTheServerKnowsOrByTheId() {
        cooldowns.begin(ALEX, "snack", END);
        cooldowns.begin(ALEX, "off", END);

        assertThat(desk.reset("snack", "Alex").key()).isEqualTo("command.kits.reset");
        ShopNotice byId = desk.reset("off", ALEX.toString());

        assertThat(byId.key()).isEqualTo("command.kits.reset");
        assertThat(byId.tags()).containsEntry("player", ALEX.toString());
        assertThat(cooldowns.memory.size()).isZero();
    }

    @Test
    void aResetWithoutAWaitOrOfAnUnknownPlayerChangesNothing() {
        cooldowns.begin(PLAYER, "snack", END);

        assertThat(desk.reset("scout", "Steve").key()).isEqualTo("command.kits.no-cooldown");
        assertThat(desk.reset("scout", "Steve").bought()).isFalse();
        ShopNotice stranger = desk.reset("snack", "Herobrine");
        assertThat(stranger.key()).isEqualTo("command.kits.unknown-player");
        assertThat(stranger.tags()).containsEntry("player", "Herobrine");
        assertThat(desk.reset("snack", "not-a-uuid-but-36-characters-long!!!").key())
            .isEqualTo("command.kits.unknown-player");

        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END));
    }

    @Test
    void aResetIsRefusedWhileTheWaitsCannotBeKept() {
        cooldowns.begin(PLAYER, "snack", END);
        cooldowns.failed(ALEX, "scout");

        ShopNotice answer = desk.reset("snack", "Steve");

        assertThat(answer.key()).isEqualTo("command.kits.unavailable");
        assertThat(answer.bought()).isFalse();
        assertThat(cooldowns.endsAt(PLAYER, "snack")).isEqualTo(OptionalLong.of(END));
        granted.add(KitGate.ALL);
        assertThat(claim("snack", false)).contains("command.kits.unavailable");
    }

    @Test
    void everyAnswerOfTheDeskIsOneOfItsKeys() {
        assertThat(KitDesk.KEYS).doesNotHaveDuplicates().contains("command.kits.given", "command.kits.claim.done",
            "command.kits.reset", "command.kits.busy", "command.kits.claim.cooldown.days")
            .allMatch(key -> key.startsWith("command.kits."));
    }
}
