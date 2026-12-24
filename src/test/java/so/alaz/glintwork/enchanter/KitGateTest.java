package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.taffy.config.ConfigLoadException;

class KitGateTest {

    private static final UUID STEVE = new UUID(3, 4);
    private static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");
    private static final String HOURLY = KitFixtures.MINIMAL + "cooldown: 1h\n";

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final MemoryKitCooldowns cooldowns = new MemoryKitCooldowns(clock);
    private final Map<String, Kit> kits = new TreeMap<>();
    private final Set<String> held = new HashSet<>(Set.of("glintwork.kit.hourly", "glintwork.kit.free",
        "glintwork.kit.off"));
    private final KitGate gate = new KitGate(() -> kits, cooldowns, clock);
    private final KitGate.Claimer steve = new KitGate.Claimer(STEVE, held::contains);

    @BeforeEach
    void setUp() throws ConfigLoadException {
        kits.put("hourly", KitFixtures.kit("hourly", HOURLY));
        kits.put("free", KitFixtures.kit("free", KitFixtures.MINIMAL));
        kits.put("off", KitFixtures.kit("off", HOURLY + "enabled: false\n"));
    }

    private Optional<String> key(String kit) {
        return gate.refusal(steve, kit).map(Refusal::messageKey);
    }

    private void wait(String kit, Duration left) {
        cooldowns.begin(STEVE, kit, NOW.plus(left).toEpochMilli());
    }

    @Test
    void aKitThatIsInEffectSwitchedOnPermittedAndNotWaitedForIsNotRefused() {
        assertThat(gate.refusal(steve, "hourly")).isEmpty();
        assertThat(gate.refusal(steve, "free")).isEmpty();
    }

    @Test
    void theRefusalsComeInTheirOrder() {
        held.clear();
        cooldowns.failed(STEVE, "hourly");
        wait("hourly", Duration.ofMinutes(5));
        wait("off", Duration.ofMinutes(5));

        assertThat(key("nowhere")).contains("kits.refused.gone");
        assertThat(key("off")).contains("kits.refused.gone");
        assertThat(key("hourly")).contains("kits.refused.permission");

        held.add("glintwork.kit.hourly");
        assertThat(key("hourly")).contains("kits.refused.unavailable");

        cooldowns.save(STEVE, "hourly");
        assertThat(key("hourly")).contains("kits.refused.cooldown.minutes");
        assertThat(gate.refusal(steve, "hourly")).map(Refusal::reason).contains(Refusal.Reason.POLICY);
    }

    @Test
    void aRunningWaitIsRefusedWithTheTimeLeftAndTheKeyOfItsLargestUnit() {
        wait("hourly", Duration.ofSeconds(30));
        assertThat(gate.refusal(steve, "hourly")).contains(Refusal.policy("kits.refused.cooldown.seconds",
            Map.of("days", "0", "hours", "0", "minutes", "0", "seconds", "30")));

        wait("hourly", Duration.ofDays(2).plusHours(3));
        assertThat(gate.refusal(steve, "hourly")).contains(Refusal.policy("kits.refused.cooldown.days",
            Map.of("days", "2", "hours", "3", "minutes", "0", "seconds", "0")));

        wait("hourly", Duration.ofMinutes(90));
        assertThat(key("hourly")).contains("kits.refused.cooldown.hours");
    }

    @Test
    void aWaitThatEndedIsNoWait() {
        wait("hourly", Duration.ZERO);
        assertThat(gate.refusal(steve, "hourly")).isEmpty();

        wait("hourly", Duration.ofMillis(-1));
        assertThat(gate.refusal(steve, "hourly")).isEmpty();
    }

    @Test
    void theBypassSkipsTheWaitAndNothingElse() {
        wait("hourly", Duration.ofMinutes(5));
        held.add(KitGate.BYPASS);

        assertThat(gate.refusal(steve, "hourly")).isEmpty();

        cooldowns.failed(STEVE, "hourly");
        assertThat(key("hourly")).contains("kits.refused.unavailable");
        held.remove("glintwork.kit.hourly");
        assertThat(key("hourly")).contains("kits.refused.permission");
    }

    @Test
    void anOperatorWithoutTheCooldownBypassWaits() {
        KitGate.Claimer operator = new KitGate.Claimer(STEVE, permission -> !permission.equals(KitGate.BYPASS));
        wait("hourly", Duration.ofMinutes(5));

        assertThat(gate.refusal(operator, "hourly")).map(Refusal::messageKey)
            .contains("kits.refused.cooldown.minutes");
    }

    @Test
    void aKitPermissionThatIsNegatedRefusesWhoeverHoldsEveryOther() {
        KitGate.Claimer operator = new KitGate.Claimer(STEVE, permission -> !permission.equals("glintwork.kit.free"));

        assertThat(gate.refusal(operator, "free")).map(Refusal::messageKey).contains("kits.refused.permission");
        assertThat(gate.refusal(operator, "hourly")).isEmpty();
    }

    @Test
    void aKitWithoutACooldownIgnoresARunningEntryAndAStoreThatCannotSave() {
        wait("free", Duration.ofMinutes(5));
        cooldowns.failed(STEVE, "free");

        assertThat(gate.refusal(steve, "free")).isEmpty();
    }

    @Test
    void aKitThatIsNoLongerTheOneAClaimWasBuiltFromIsChangedOrGone() throws ConfigLoadException {
        Kit built = kits.get("hourly");
        assertThat(gate.refusal(steve, built)).isEmpty();
        assertThat(gate.replaced(built)).isEmpty();

        kits.put("hourly", KitFixtures.kit("hourly", HOURLY));
        assertThat(gate.refusal(steve, built)).isEmpty();

        kits.put("hourly", KitFixtures.kit("hourly", HOURLY + "order: 4\n"));
        held.clear();
        assertThat(gate.refusal(steve, built)).contains(Refusal.policy("kits.refused.changed", Map.of()));
        assertThat(gate.replaced(built)).contains(Refusal.policy("kits.refused.changed", Map.of()));

        kits.put("hourly", KitFixtures.kit("hourly", HOURLY + "enabled: false\n"));
        assertThat(gate.refusal(steve, built)).map(Refusal::messageKey).contains("kits.refused.gone");
        assertThat(gate.replaced(built)).map(Refusal::messageKey).contains("kits.refused.gone");

        kits.remove("hourly");
        assertThat(gate.refusal(steve, built)).map(Refusal::messageKey).contains("kits.refused.gone");
        assertThat(gate.replaced(built)).map(Refusal::messageKey).contains("kits.refused.gone");
    }

    @Test
    void theTimeLeftOfAKitIsThereForAMenu() {
        assertThat(gate.left(STEVE, kits.get("hourly"))).isEmpty();

        wait("hourly", Duration.ofMinutes(5));
        wait("free", Duration.ofMinutes(5));

        assertThat(gate.left(STEVE, kits.get("hourly"))).contains(TimeLeft.of(Duration.ofMinutes(5).toMillis()));
        assertThat(gate.left(STEVE, kits.get("free"))).isEmpty();
    }

    @Test
    void aKitPermissionThatIsSetDecidesAndTheOneForEveryKitAnswersForTheRest() {
        Set<String> set = new HashSet<>();
        Set<String> granted = new HashSet<>();
        java.util.function.Predicate<String> permissions = KitGate.permissions(set::contains, granted::contains);

        assertThat(permissions.test("glintwork.kit.hourly")).isFalse();

        granted.add(KitGate.ALL);
        assertThat(permissions.test("glintwork.kit.hourly")).isTrue();
        assertThat(permissions.test(KitGate.ALL)).isTrue();

        set.add("glintwork.kit.hourly");
        assertThat(permissions.test("glintwork.kit.hourly")).isFalse();
        assertThat(permissions.test("glintwork.kit.free")).isTrue();

        granted.clear();
        granted.add("glintwork.kit.hourly");
        assertThat(permissions.test("glintwork.kit.hourly")).isTrue();
        assertThat(permissions.test("glintwork.kit.free")).isFalse();
    }

    @Test
    void anOperatorHoldsNoCooldownBypassThroughThePermissionOfEveryKit() {
        Set<String> granted = Set.of(KitGate.ALL);
        java.util.function.Predicate<String> operator = KitGate.permissions(permission -> false, granted::contains);
        KitGate.Claimer claimer = new KitGate.Claimer(STEVE, operator);
        wait("hourly", Duration.ofMinutes(5));

        assertThat(operator.test(KitGate.BYPASS)).isFalse();
        assertThat(gate.refusal(claimer, "hourly").map(Refusal::messageKey))
            .contains("kits.refused.cooldown.minutes");
        assertThat(gate.refusal(claimer, "free")).isEmpty();
    }
}
