package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.MemorySlots;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.taffy.config.ConfigLoadException;

/** What a claim does before its exchange runs: the exchanges of these tests are written down and not run. */
class KitClaimTest {

    private static final UUID STEVE = new UUID(3, 4);
    private static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");
    private static final ExchangeResult SUCCESS =
        new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());
    private static final String SCOUT = """
        config-version: 1
        cooldown: 1h
        auto-equip: true
        items:
          - material: iron_helmet
            enchantments:
              glowing: 1
              minecraft:protection:
                min: 0
                max: 2
          - material: iron_boots
            enchantments:
              gears:
                min: 1
                max: 3
              dormant: 2
          - material: bread
            amount: 70
          - material: iron_boots
        commands:
          - say hello
        """;

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final MemoryKitCooldowns cooldowns = new MemoryKitCooldowns(clock);
    private final Map<String, Kit> kits = new TreeMap<>();
    private final Set<String> held = new HashSet<>(Set.of("glintwork.kit.scout", "glintwork.kit.snack"));
    private final List<Exchange> exchanges = new ArrayList<>();
    private final List<ShopNotice> notices = new ArrayList<>();
    private final List<ShopNotice> ended = new ArrayList<>();
    private final List<KitClaim.Claimed> claimed = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final List<String> built = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final MemorySlots slots = new MemorySlots(Kit.STORAGE);
    private EnchantmentRegistry enchantments = KitFixtures.registry();
    private RandomGenerator random = ShopFixtures.highest();
    private CompletableFuture<ExchangeResult> ending = CompletableFuture.completedFuture(SUCCESS);
    private boolean standby;
    private boolean enabled = true;
    private boolean dead;
    private @Nullable RuntimeException buildFailure;
    private @Nullable RuntimeException afterFailure;
    private @Nullable String unbuildable;
    private KitClaim<String> claim;

    @BeforeEach
    void setUp() throws ConfigLoadException {
        kits.put("scout", KitFixtures.kit("scout", SCOUT));
        kits.put("snack", KitFixtures.kit("snack", KitFixtures.MINIMAL));
        claim = new KitClaim<>(() -> kits, cooldowns, clock, () -> enchantments, this::stacks,
            new RandomGenerator() {
                @Override
                public long nextLong() {
                    return random.nextLong();
                }

                @Override
                public int nextInt(int bound) {
                    return random.nextInt(bound);
                }
            }, () -> standby, () -> enabled, exchange -> {
                exchanges.add(exchange);
                return ending;
            }, guard, (player, notice) -> {
                notices.add(notice);
                return CompletableFuture.completedFuture(true);
            }, done -> {
                claimed.add(done);
                if (afterFailure != null) {
                    throw afterFailure;
                }
            }, (source, error) -> errors.add(source));
    }

    /** One text for each stack of the entry: the material, each level as {@code +key:level}, and the amount. */
    private Optional<List<String>> stacks(KitItem item, List<KitClaim.Level> levels) {
        if (buildFailure != null) {
            throw buildFailure;
        }
        if (item.material().equals(unbuildable)) {
            return Optional.empty();
        }
        String name = item.material() + levels.stream()
            .map(level -> "+" + (level.vanilla() ? "v:" : "") + level.key() + ":" + level.level())
            .collect(Collectors.joining());
        built.add(name);
        List<String> stacks = new ArrayList<>();
        for (int left = item.amount(); left > 0; left -= item.stackSize()) {
            stacks.add(name + "*" + Math.min(left, item.stackSize()));
        }
        return Optional.of(stacks);
    }

    private KitClaim.Receiver<String> steve() {
        return new KitClaim.Receiver<>(STEVE, "Steve", slots, held::contains, () -> dead);
    }

    private String key() {
        assertThat(notices).hasSize(1);
        return notices.getFirst().key();
    }

    @Test
    void aClaimRunsOneExchangeOfItemsWithTheGateAsItsRule() {
        assertThat(claim.claim(steve(), "scout")).isTrue();

        assertThat(exchanges).hasSize(1);
        Exchange exchange = exchanges.getFirst();
        assertThat(exchange.player()).isEqualTo(STEVE);
        assertThat(exchange.playerName()).isEqualTo("Steve");
        assertThat(exchange.kind()).isEqualTo("kit");
        assertThat(exchange.payment()).isNull();
        assertThat(exchange.policy().get()).isEmpty();
        assertThat(exchange.goods().check()).isEmpty();
        assertThat(exchange.goods().describe()).isEqualTo("kit scout until " + NOW.plus(Duration.ofHours(1))
            + ": equip iron_helmet+glowing:1+v:minecraft:protection:2*1@39; equip iron_boots+gears:3*1@36; "
            + "give bread*64; give bread*6; equip iron_boots*1@36");
        assertThat(key()).isEqualTo("kits.claimed");
        assertThat(claimed).containsExactly(new KitClaim.Claimed(STEVE, "Steve", kits.get("scout")));
        assertThat(guard.held(STEVE)).isFalse();
        assertThat(errors).isEmpty();
    }

    @Test
    void theRuleOfTheExchangeIsTheGateAskedAgain() {
        claim.claim(steve(), "scout");
        Exchange exchange = exchanges.getFirst();

        held.clear();

        assertThat(exchange.policy().get()).map(Refusal::messageKey).contains("kits.refused.permission");
        assertThat(exchange.goods().check()).map(Refusal::messageKey).contains("kits.refused.permission");
    }

    @Test
    void theRefusalsComeInTheirOrderAndStartNoExchange() {
        standby = true;
        enabled = false;
        held.clear();

        claim.claim(steve(), "nowhere");
        standby = false;
        claim.claim(steve(), "nowhere");
        enabled = true;
        claim.claim(steve(), "nowhere");
        claim.claim(steve(), "scout");
        held.add("glintwork.kit.scout");
        cooldowns.begin(STEVE, "scout", NOW.plusSeconds(90).toEpochMilli());
        claim.claim(steve(), "scout");

        assertThat(notices).extracting(ShopNotice::key).containsExactly("exchange.refused.standby", "kits.disabled",
            "kits.refused.gone", "kits.refused.permission", "kits.refused.cooldown.minutes");
        assertThat(notices.getLast().tags()).containsEntry("minutes", "2").containsEntry("kit", "Scout");
        assertThat(exchanges).isEmpty();
        assertThat(built).isEmpty();
        assertThat(claimed).isEmpty();
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void standbyRefusesBeforeAnItemIsBuilt() {
        standby = true;

        assertThat(claim.claim(steve(), "scout")).isTrue();
        assertThat(claim.give(steve(), "scout", ended::add)).isTrue();

        assertThat(notices).extracting(ShopNotice::key).containsExactly("exchange.refused.standby");
        assertThat(ended).extracting(ShopNotice::key).containsExactly("exchange.refused.standby");
        assertThat(built).isEmpty();
        assertThat(exchanges).isEmpty();
    }

    @Test
    void aRefusedPlayerCostsNoRoll() {
        random = ShopFixtures.scripted();
        held.clear();

        claim.claim(steve(), "scout");

        assertThat(key()).isEqualTo("kits.refused.permission");
        assertThat(errors).isEmpty();
    }

    @Test
    void eachEnchantmentIsRolledOnceInsideItsRangeInFileOrder() {
        random = ShopFixtures.scripted(0, 1, 2, 0);

        claim.claim(steve(), "scout");

        assertThat(built).containsExactly("iron_helmet+glowing:1+v:minecraft:protection:1", "iron_boots+gears:3",
            "bread", "iron_boots");
        assertThat(errors).isEmpty();
    }

    @Test
    void aRollOfZeroAddsNothing() {
        random = ShopFixtures.scripted(0, 0, 0, 0);

        claim.claim(steve(), "scout");

        assertThat(built).startsWith("iron_helmet+glowing:1", "iron_boots+gears:1");
    }

    @Test
    void aSwitchedOffEnchantmentIsLeftOut() {
        enchantments = EnchantmentRegistry.of(List.of(KitFixtures.definition("glowing", false, 1, "helmet"),
            KitFixtures.definition("gears", true, 3, "boots"), KitFixtures.definition("dormant", true, 3, "armor")));

        claim.claim(steve(), "scout");

        assertThat(built).startsWith("iron_helmet+v:minecraft:protection:2", "iron_boots+gears:3+dormant:2");
    }

    @Test
    void anEnchantmentThatIsGoneIsLeftToTheBuilderToRefuse() {
        enchantments = EnchantmentRegistry.EMPTY;

        claim.claim(steve(), "scout");

        assertThat(built).startsWith("iron_helmet+glowing:1+v:minecraft:protection:2");
    }

    @Test
    void anItemThatCannotBePutTogetherEndsTheClaimBeforeAnythingIsTouched() {
        unbuildable = "bread";

        assertThat(claim.claim(steve(), "scout")).isTrue();

        assertThat(notices).containsExactly(KitNotices.broken("scout"));
        assertThat(exchanges).isEmpty();
        assertThat(cooldowns.size()).isZero();
        assertThat(claimed).isEmpty();
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aBuilderThatThrowsEndsTheClaimAsBrokenAndIsReported() {
        buildFailure = new IllegalStateException("no such item");

        claim.claim(steve(), "scout");

        assertThat(key()).isEqualTo("kits.refused.broken");
        assertThat(errors).containsExactly("kit:build");
        assertThat(exchanges).isEmpty();
    }

    @Test
    void aBuilderThatGivesNoStackForAnEntryEndsTheClaimAsBroken() {
        claim = new KitClaim<>(() -> kits, cooldowns, clock, () -> enchantments,
            (item, levels) -> Optional.of(List.of()), random, () -> false, () -> true, exchange -> ending, guard,
            (player, notice) -> {
                notices.add(notice);
                return CompletableFuture.completedFuture(true);
            }, claimed::add, (source, error) -> errors.add(source));

        claim.claim(steve(), "scout");

        assertThat(key()).isEqualTo("kits.refused.broken");
    }

    @Test
    void withoutAutoEquipEveryPieceIsGiven() throws ConfigLoadException {
        kits.put("scout", KitFixtures.kit("scout", SCOUT.replace("auto-equip: true", "auto-equip: false")));

        claim.claim(steve(), "scout");

        assertThat(exchanges.getFirst().goods().describe()).doesNotContain("equip").contains("give iron_boots*1");
    }

    @Test
    void onlyASinglePieceOfArmorIsPutOn() throws ConfigLoadException {
        kits.put("pair", KitFixtures.kit("pair", """
            config-version: 1
            auto-equip: true
            items:
              - material: player_head
              - material: iron_helmet
                amount: 2
            """));
        held.add("glintwork.kit.pair");

        claim.claim(steve(), "pair");

        assertThat(exchanges.getFirst().goods().describe())
            .isEqualTo("kit pair: give player_head*1; give iron_helmet*1; give iron_helmet*1");
    }

    @Test
    void aClaimThatDidNotGoThroughRunsNothingAfterIt() {
        ending = CompletableFuture.completedFuture(new ExchangeResult(ExchangeOutcome.REFUSED,
            Refusal.of(Refusal.Reason.CAPACITY), "", null, Map.of()));

        claim.claim(steve(), "scout");

        assertThat(key()).isEqualTo("kits.refused.capacity");
        assertThat(claimed).isEmpty();
    }

    @Test
    void whatRunsAfterAClaimCannotKeepTheNoticeBack() {
        afterFailure = new IllegalStateException("no console");

        claim.claim(steve(), "scout");

        assertThat(key()).isEqualTo("kits.claimed");
        assertThat(errors).containsExactly("kit:after");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aPlayerWithAnExchangeInFlightStartsNoClaim() {
        ending = new CompletableFuture<>();

        assertThat(claim.claim(steve(), "scout")).isTrue();
        assertThat(claim.claim(steve(), "scout")).isFalse();
        assertThat(claim.give(steve(), "scout", ended::add)).isFalse();

        assertThat(exchanges).hasSize(1);
        assertThat(notices).isEmpty();
        ending.complete(SUCCESS);
        assertThat(guard.held(STEVE)).isFalse();
        assertThat(claim.claim(steve(), "snack")).isTrue();
    }

    @Test
    void aGiveAsksNoPermissionNoWaitAndNoSwitch() {
        held.clear();
        enabled = false;
        cooldowns.begin(STEVE, "scout", NOW.plusSeconds(90).toEpochMilli());
        cooldowns.failed(STEVE, "scout");

        assertThat(claim.give(steve(), "scout", ended::add)).isTrue();

        Exchange exchange = exchanges.getFirst();
        assertThat(exchange.kind()).isEqualTo("kit-give");
        assertThat(exchange.policy().get()).isEmpty();
        assertThat(exchange.goods().check()).isEmpty();
        assertThat(exchange.goods().describe()).startsWith("kit scout: equip iron_helmet");
        assertThat(key()).isEqualTo("kits.received");
        assertThat(ended).isEqualTo(notices);
        assertThat(claimed).hasSize(1);
    }

    @Test
    void aGiveOfAKitThatIsGoneOrSwitchedOffIsRefused() throws ConfigLoadException {
        kits.put("off", KitFixtures.kit("off", KitFixtures.MINIMAL + "enabled: false\n"));

        claim.give(steve(), "nowhere", ended::add);
        claim.give(steve(), "off", ended::add);

        assertThat(ended).extracting(ShopNotice::key).containsExactly("kits.refused.gone", "kits.refused.gone");
        assertThat(notices).isEmpty();
        assertThat(exchanges).isEmpty();
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aDeadReceiverIsRefusedByTheGoodsOfAClaimAndOfAGive() {
        claim.claim(steve(), "scout");
        claim.give(steve(), "scout", ended::add);

        dead = true;

        assertThat(exchanges).hasSize(2).allSatisfy(exchange -> assertThat(exchange.goods().check())
            .map(Refusal::messageKey).contains("kits.refused.dead"));
    }

    @Test
    void aClaimOfTheKitAMenuShowedRefusesAKitThatChangedOrWentSinceAndBuildsNothing() throws ConfigLoadException {
        Kit shown = kits.get("scout");
        Kit snack = kits.get("snack");
        kits.put("scout", KitFixtures.kit("scout", SCOUT.replace("cooldown: 1h", "cooldown: 2h")));
        kits.remove("snack");

        assertThat(claim.claim(steve(), shown, ended::add)).isTrue();
        assertThat(claim.claim(steve(), snack, ended::add)).isTrue();

        assertThat(ended).extracting(ShopNotice::key).containsExactly("kits.refused.changed", "kits.refused.gone");
        assertThat(notices).extracting(ShopNotice::key).containsExactly("kits.refused.changed", "kits.refused.gone");
        assertThat(exchanges).isEmpty();
        assertThat(built).isEmpty();
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aReloadWhileTheGateOfAMenuClaimIsAskedLeavesTheKitAsShownAndItsRuleRefusesIt() throws ConfigLoadException {
        Kit shown = kits.get("scout");
        Kit edited = KitFixtures.kit("scout", SCOUT.replace("cooldown: 1h", "cooldown: 2h"));
        KitClaim.Receiver<String> steve = new KitClaim.Receiver<>(STEVE, "Steve", slots, permission -> {
            kits.put("scout", edited);
            return held.contains(permission);
        }, () -> dead);

        assertThat(claim.claim(steve, shown, ended::add)).isTrue();

        assertThat(exchanges).singleElement().satisfies(exchange -> {
            assertThat(exchange.goods().describe()).startsWith("kit scout until " + NOW.plus(Duration.ofHours(1)));
            assertThat(exchange.policy().get()).map(Refusal::messageKey).contains("kits.refused.changed");
        });
    }

    @Test
    void aClaimOfTheKitAMenuShowedThatIsStillInEffectRunsAsAClaimByItsId() {
        assertThat(claim.claim(steve(), kits.get("scout"), ended::add)).isTrue();

        assertThat(exchanges).hasSize(1);
        assertThat(exchanges.getFirst().kind()).isEqualTo("kit");
        assertThat(ended).extracting(ShopNotice::key).containsExactly("kits.claimed");

        held.clear();
        assertThat(exchanges.getFirst().policy().get()).map(Refusal::messageKey).contains("kits.refused.permission");
    }

    @Test
    void theGateOfTheClaimIsThereForAMenu() {
        assertThat(claim.gate().refusal(new KitGate.Claimer(STEVE, held::contains), "scout")).isEmpty();
    }
}
