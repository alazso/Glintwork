package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.MaterialSource;
import so.alaz.glintwork.item.Verdict.Reason;

class EligibilityTest {

    private static final Applicant PLAYER = Applicant.of("Alex", permission -> false);
    private static final Applicant ADMIN = Applicant.of("Sam", Eligibility.BYPASS::equals);

    private final List<String> log = new ArrayList<>();
    private EnchantSettings settings = new EnchantSettings(2, false, false, false);
    private ItemGroups groups;
    private Eligibility eligibility;

    @BeforeEach
    void setUp() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("groups:\n  sword: {materials: [iron_sword]}\n  bow: {materials: [bow]}\n");
        Set<String> items = Set.of("iron_sword", "bow", "dirt");
        groups = ItemGroups.read(yaml, "groups.yml", new MaterialSource() {
            @Override
            public Set<String> items() {
                return items;
            }

            @Override
            public Optional<Set<String>> tag(String name) {
                return Optional.empty();
            }
        });
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(
            definition("viper", true, 3, "sword"), definition("wither", true, 3, "sword", "viper"),
            definition("rekt", true, 3, "sword"), definition("blindness", true, 2, "sword"),
            definition("off", false, 1, "sword"), definition("venom", true, 5, "bow")));
        eligibility = new Eligibility(() -> registry, () -> groups, () -> settings, log::add);
    }

    private static EnchantmentDefinition definition(String id, boolean enabled, int max, String group,
                                                    String... conflicts) {
        return new EnchantmentDefinition(id, enabled, max, Set.of(group), Set.of(), Set.of(), Set.of(conflicts),
            List.of(), List.of(), null);
    }

    private static ItemState holding(String held) {
        ItemState state = ItemState.EMPTY;
        if (held != null) {
            for (String id : held.split(" ")) {
                state = state.with(id, 1);
            }
        }
        return state;
    }

    private Eligibility.Request request(String id, int level, String held, String material, Applicant applicant) {
        return new Eligibility.Request(id, level, holding(held), material, 0, applicant);
    }

    @ParameterizedTest(name = "{0} {1} on {3} holding {2}: {4}")
    @CsvSource({
        "viper, 1, , iron_sword, NONE", "viper, 3, , iron_sword, NONE", "viper, 3, viper, iron_sword, NONE",
        "nothing, 1, , iron_sword, UNKNOWN", "off, 1, , iron_sword, DISABLED",
        "venom, 1, , iron_sword, ITEM", "viper, 1, , dirt, ITEM", "viper, 1, , air, ITEM",
        "wither, 1, viper, iron_sword, CONFLICT", "viper, 1, wither, iron_sword, CONFLICT",
        "viper, 4, , iron_sword, LEVEL", "viper, 0, , iron_sword, LEVEL", "viper, -1, , iron_sword, LEVEL",
        "viper, 1, rekt blindness, iron_sword, LIMIT", "viper, 2, viper rekt, iron_sword, NONE",
    })
    void eachRuleRefusesWithItsReason(String id, int level, String held, String material, Reason reason) {
        Verdict verdict = eligibility.check(request(id, level, held, material, PLAYER));

        assertThat(verdict.reason()).isEqualTo(reason);
        assertThat(verdict.allowed()).isEqualTo(reason == Reason.NONE);
        assertThat(verdict.bypassed()).isFalse();
        assertThat(log).isEmpty();
    }

    @Test
    void aVerdictCarriesTheValuesItsMessageNames() {
        assertThat(eligibility.check(request("wither", 1, "viper", "iron_sword", PLAYER)).details())
            .containsEntry("enchantment", "wither").containsEntry("other", "viper");
        assertThat(eligibility.check(request("viper", 9, null, "iron_sword", PLAYER)).details())
            .containsEntry("max", "3").containsEntry("level", "9");
        assertThat(eligibility.check(request("venom", 1, null, "iron_sword", PLAYER)).details())
            .containsEntry("groups", "bow").containsEntry("item", "iron_sword");
        assertThat(eligibility.check(request("viper", 1, "rekt blindness", "iron_sword", PLAYER)).details())
            .containsEntry("limit", "2");
        assertThat(eligibility.check(request("viper", 9, null, "iron_sword", PLAYER)).messageKey())
            .isEqualTo("policy.level");
        assertThat(Verdict.ALLOWED.details()).isEmpty();
    }

    @Test
    void thePermissionIsAskedOnlyWhenTheSettingsSaySo() {
        assertThat(eligibility.check(request("viper", 1, null, "iron_sword", PLAYER)).allowed()).isTrue();
        settings = new EnchantSettings(2, false, true, false);

        Verdict refused = eligibility.check(request("viper", 1, null, "iron_sword", PLAYER));
        assertThat(refused.reason()).isEqualTo(Reason.PERMISSION);
        assertThat(refused.details()).containsEntry("permission", "glintwork.enchant.viper");
        assertThat(eligibility.check(request("viper", 1, null, "iron_sword",
            Applicant.of("Kai", "glintwork.enchant.viper"::equals))).allowed()).isTrue();
        assertThat(eligibility.check(request("viper", 1, null, "iron_sword", Applicant.SYSTEM)).allowed()).isTrue();
        assertThat(Applicant.SYSTEM.name()).isEqualTo("the server");
    }

    @ParameterizedTest(name = "viper {0}, every enchantment {1}: {2}")
    @CsvSource({
        ", true, true", ", false, false", "true, false, true", "false, true, false", "true, true, true",
        "false, false, false",
    })
    void anEnchantmentPermissionThatIsNotSetFollowsThePermissionForEveryEnchantment(Boolean own, boolean all,
                                                                                    boolean allowed) {
        settings = new EnchantSettings(2, false, true, false);
        Map<String, Boolean> held = new java.util.HashMap<>();
        held.put(Eligibility.ENCHANT_ALL, all);
        if (own != null) {
            held.put("glintwork.enchant.viper", own);
        }
        Applicant applicant = Applicant.of("Kai",
            Eligibility.permissions(held::containsKey, permission -> held.getOrDefault(permission, false)));

        assertThat(eligibility.check(request("viper", 1, null, "iron_sword", applicant)).allowed())
            .isEqualTo(allowed);
    }

    @Test
    void onlyEnchantmentPermissionsFollowThePermissionForEveryEnchantment() {
        java.util.function.Predicate<String> permissions =
            Eligibility.permissions(permission -> false, Eligibility.ENCHANT_ALL::equals);

        assertThat(permissions.test("glintwork.enchant.viper")).isTrue();
        assertThat(permissions.test(Eligibility.BYPASS)).isFalse();
        assertThat(permissions.test("glintwork.admin.add")).isFalse();
    }

    @Test
    void theLimitStaysInRangeForTheLargestSlotValues() {
        assertThat(eligibility.limit(ItemState.EMPTY.withSlots(Integer.MAX_VALUE))).isEqualTo(Integer.MAX_VALUE);
        assertThat(eligibility.limit(ItemState.EMPTY.withSlots(Integer.MIN_VALUE))).isZero();
        assertThat(eligibility.check(new Eligibility.Request("viper", 1,
            holding("rekt blindness").withSlots(Integer.MAX_VALUE), "iron_sword", 0, PLAYER)).allowed()).isTrue();
        settings = new EnchantSettings(2, true, false, false);
        assertThat(eligibility.used(holding("rekt"), Integer.MAX_VALUE)).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void theLimitFollowsTheSlotsOfTheItemAndCountsVanillaWhenAsked() {
        ItemState full = holding("rekt blindness");
        assertThat(eligibility.limit(full)).isEqualTo(2);
        assertThat(eligibility.limit(full.withSlots(1))).isEqualTo(3);
        assertThat(eligibility.limit(full.withSlots(-5))).isZero();
        assertThat(eligibility.check(new Eligibility.Request("viper", 1, full.withSlots(1), "iron_sword", 0, PLAYER))
            .allowed()).isTrue();
        assertThat(eligibility.check(new Eligibility.Request("viper", 1, holding("rekt").withSlots(-1), "iron_sword", 0,
            PLAYER)).reason()).isEqualTo(Reason.LIMIT);

        Eligibility.Request withVanilla = new Eligibility.Request("viper", 1, holding("rekt"), "iron_sword", 3, PLAYER);
        assertThat(eligibility.check(withVanilla).allowed()).isTrue();
        assertThat(eligibility.used(holding("rekt"), 3)).isEqualTo(1);
        settings = new EnchantSettings(2, true, false, false);
        assertThat(eligibility.used(holding("rekt"), 3)).isEqualTo(4);
        assertThat(eligibility.used(holding("rekt"), -3)).isEqualTo(1);
        assertThat(eligibility.check(withVanilla).reason()).isEqualTo(Reason.LIMIT);
    }

    @Test
    void aBypassNeedsTheRouteToOfferItAndTheApplicantToHoldThePermission() {
        Eligibility.Request conflict = request("wither", 1, "viper", "iron_sword", ADMIN);

        assertThat(eligibility.check(conflict).allowed()).isFalse();
        assertThat(eligibility.check(conflict, false).allowed()).isFalse();
        assertThat(eligibility.check(request("wither", 1, "viper", "iron_sword", PLAYER), true).allowed()).isFalse();
        assertThat(log).isEmpty();

        Verdict verdict = eligibility.check(conflict, true);
        assertThat(verdict.allowed()).isTrue();
        assertThat(verdict.bypassed()).isTrue();
        assertThat(verdict.reason()).isEqualTo(Reason.CONFLICT);
        assertThat(log).isEmpty();

        eligibility.record(conflict, eligibility.check(conflict));
        assertThat(log).isEmpty();
        eligibility.record(conflict, verdict);
        assertThat(log).containsExactly(
            "Sam bypassed the enchantment policy: wither 1 on iron_sword, which the rule conflict refuses.");
    }

    @ParameterizedTest(name = "{0} on an item holding {1}")
    @CsvSource({"wither, viper", "viper, wither"})
    void theBookAndTheCommandRefuseTheSameConflictingPair(String added, String held) {
        Eligibility.Request request = request(added, 1, held, "iron_sword", PLAYER);

        Verdict command = eligibility.check(request, true);
        BookApply.Plan book = BookApply.plan(new Book(added, 1, 100, 0), 1, holding(held), 1,
            eligibility.check(request), false, so.alaz.glintwork.config.BookSettings.DEFAULTS, () -> 0);

        assertThat(command.allowed()).isFalse();
        assertThat(command.messageKey()).isEqualTo("policy.conflict");
        assertThat(book.kind()).isEqualTo(BookApply.Kind.REFUSED);
        assertThat(book.message()).isEqualTo("policy.conflict");
        assertThat(book.consumesBook()).isFalse();
        assertThat(book.details()).containsAllEntriesOf(command.details());
        assertThat(log).isEmpty();
    }

    @Test
    void aBypassIsNotLoggedWhenNoRuleStoodInTheWay() {
        Verdict verdict = eligibility.check(request("viper", 1, null, "iron_sword", ADMIN), true);
        eligibility.record(request("viper", 1, null, "iron_sword", ADMIN), verdict);

        assertThat(verdict).isEqualTo(Verdict.ALLOWED);
        assertThat(log).isEmpty();
    }

    @ParameterizedTest(name = "{0} {1} on {2}: bypassed {3}")
    @CsvSource({
        "viper, 9, iron_sword, true", "viper, 255, iron_sword, true", "off, 1, iron_sword, true",
        "venom, 1, iron_sword, true", "viper, 256, iron_sword, false", "viper, 0, iron_sword, false",
        "nothing, 1, iron_sword, false",
    })
    void aBypassStopsAtAnUnknownEnchantmentAndALevelNoItemCanHold(String id, int level, String material,
                                                                 boolean bypassed) {
        Eligibility.Request request = request(id, level, null, material, ADMIN);
        Verdict verdict = eligibility.check(request, true);
        eligibility.record(request, verdict);

        assertThat(verdict.bypassed()).isEqualTo(bypassed);
        assertThat(verdict.allowed()).isEqualTo(bypassed);
        assertThat(log).hasSize(bypassed ? 1 : 0);
    }

    @Test
    void theSameConflictingPairIsRefusedWhicheverEnchantmentComesSecond() {
        assertThat(Map.of(
            "wither on viper", eligibility.check(request("wither", 1, "viper", "iron_sword", PLAYER)).reason(),
            "viper on wither", eligibility.check(request("viper", 1, "wither", "iron_sword", PLAYER)).reason()))
            .containsOnly(Map.entry("wither on viper", Reason.CONFLICT), Map.entry("viper on wither", Reason.CONFLICT));
    }
}
