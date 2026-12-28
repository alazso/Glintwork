package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.ce.CeLore;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.MaterialSource;

class ItemEnchanterTest {

    private static final Applicant ADMIN = Applicant.of("Sam", Eligibility.BYPASS::equals);
    private static final Applicant PLAYER = Applicant.of("Alex", permission -> false);
    private static final EnchantGate.Origin ORIGIN = new EnchantGate.Origin(EnchantGate.Route.COMMAND, null, null);

    @TempDir
    Path folder;

    private final List<String> log = new ArrayList<>();
    private int asked;
    private EnchantSettings rules = EnchantSettings.DEFAULTS;
    private ItemAccess access;
    private ItemEnchanter enchanter;

    /** A diamond sword without vanilla enchantments. */
    private static final class Sword extends MemoryItem {

        @Override
        public Map<Enchantment, Integer> getEnchantments() {
            return Map.of();
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("groups:\n  sword: {materials: [diamond_sword]}\n");
        ItemGroups groups = ItemGroups.read(yaml, "groups.yml", new MaterialSource() {
            @Override
            public Set<String> items() {
                return Set.of("diamond_sword");
            }

            @Override
            public Optional<Set<String>> tag(String name) {
                return Optional.empty();
            }

            @Override
            public Set<String> blocks() {
                return Set.of();
            }

            @Override
            public Optional<Set<String>> blockTag(String name) {
                return Optional.empty();
            }

            @Override
            public Set<String> entities() {
                return Set.of();
            }

            @Override
            public Optional<Set<String>> entityTag(String name) {
                return Optional.empty();
            }
        });
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(new EnchantmentDefinition("viper", true, 3,
            Set.of("sword"), Set.of(), Set.of(), Set.of(), List.of(), List.of(), null), new EnchantmentDefinition(
            "lifesteal", true, 5, Set.of("sword"), Set.of(), Set.of(), Set.of(), List.of(), List.of(), null)));
        Eligibility eligibility = new Eligibility(() -> {
            asked++;
            return registry;
        }, () -> groups, () -> rules, log::add);
        CeAliases aliases = CeAliases.load();
        Path crazy = Files.createDirectory(folder.resolve("crazyenchantments"));
        access = new ItemAccess(new ItemData(new CeItemFormat(aliases, () -> false,
            CeLore.load(aliases, crazy, failure -> { }))), mock(Presentation.class));
        enchanter = new ItemEnchanter(access, eligibility);
    }

    @Test
    void aBypassOfARouteThatLogsItsOwnIsWrittenWithoutALogLine() {
        Sword sword = new Sword();
        assertThat(Material.DIAMOND_SWORD).isEqualTo(sword.getType());

        ItemEnchanter.Outcome outcome = enchanter.add(sword, "viper", 5, ADMIN, true, false);

        assertThat(outcome.written()).isTrue();
        assertThat(outcome.verdict().bypassed()).isTrue();
        assertThat(access.view(sword).state().enchants()).containsEntry("viper", 5);
        assertThat(log).isEmpty();
    }

    @Test
    void aBypassIsLoggedUnlessTheRouteSaysOtherwise() {
        enchanter.add(new Sword(), "viper", 5, ADMIN, true, true);
        enchanter.add(new Sword(), "viper", 4, ADMIN, true);

        assertThat(log).hasSize(2).allMatch(line -> line.startsWith("Sam bypassed the enchantment policy: viper"));
    }

    @Test
    void whatThePolicyRefusesIsNotWrittenWhateverIsLogged() {
        Sword sword = new Sword();

        ItemEnchanter.Outcome outcome = enchanter.add(sword, "viper", 5, PLAYER, true, false);

        assertThat(outcome.written()).isFalse();
        assertThat(outcome.verdict().allowed()).isFalse();
        assertThat(access.view(sword).state().enchants()).isEmpty();
        assertThat(enchanter.add(sword, "viper", 3, PLAYER, false, false).written()).isTrue();
        assertThat(log).isEmpty();
    }

    @Test
    void fitsNewCountsTheGivenVanillaEnchantmentsUnderTheLimitWhileCountVanillaIsOn() {
        rules = new EnchantSettings(2, 2, true, false, false);

        assertThat(enchanter.fitsNew(new Sword(), "viper", 1, PLAYER, 2)).isFalse();
        assertThat(enchanter.fitsNew(new Sword(), "viper", 1, PLAYER, 1)).isTrue();
        assertThat(enchanter.check(new Sword(), "viper", 1, PLAYER).allowed()).isTrue();

        rules = new EnchantSettings(2, 2, false, false, false);

        assertThat(enchanter.fitsNew(new Sword(), "viper", 1, PLAYER, 2)).isTrue();
        assertThat(enchanter.fitsNew(new Sword(), "viper", 1, PLAYER, 1)).isTrue();
    }

    @Test
    void addAlongsideNeverBypassesEvenForAnAdmin() {
        rules = new EnchantSettings(2, 2, true, false, false);
        Sword sword = new Sword();

        assertThat(enchanter.check(sword, "viper", 1, ADMIN).allowed()).isTrue();
        assertThat(enchanter.fitsNew(sword, "viper", 1, ADMIN, 2)).isFalse();
        assertThat(enchanter.addAlongside(sword, "viper", 1, ADMIN, 2)).isFalse();
        assertThat(enchanter.addAlongside(sword, "viper", 5, ADMIN, 0)).isFalse();

        assertThat(access.view(sword).state()).isEqualTo(ItemState.EMPTY);
        assertThat(sword.data().snapshot()).isEmpty();
        assertThat(log).isEmpty();
    }

    @Test
    void addAlongsideWritesTheEnchantmentAndLogsNothing() {
        Sword sword = new Sword();

        assertThat(enchanter.addAlongside(sword, "viper", 2, ADMIN, 3)).isTrue();

        assertThat(access.view(sword).state().enchants()).containsExactly(Map.entry("viper", 2));
        assertThat(log).isEmpty();
        assertThat(enchanter.addAlongside(null, "viper", 2, ADMIN, 0)).isFalse();
        assertThat(enchanter.fitsNew(null, "viper", 2, ADMIN, 0)).isFalse();
    }

    @Test
    void anEnchantmentTheItemHoldsIsNeverLoweredRaisedOrRewritten() {
        for (boolean countVanilla : new boolean[] {false, true}) {
            rules = new EnchantSettings(8, 10, countVanilla, false, false);
            Sword sword = new Sword();
            assertThat(enchanter.add(sword, "lifesteal", 3, PLAYER, false).written()).isTrue();
            Map<?, ?> written = sword.data().snapshot();

            assertThat(enchanter.fitsNew(sword, "lifesteal", 1, PLAYER, 0)).isFalse();
            for (int level : new int[] {1, 3, 5}) {
                assertThat(enchanter.check(sword, "lifesteal", level, PLAYER).allowed()).isTrue();
                assertThat(enchanter.addAlongside(sword, "lifesteal", level, PLAYER, 0)).as("level %d", level)
                    .isFalse();
            }

            assertThat(access.view(sword).state().enchants()).containsExactly(Map.entry("lifesteal", 3));
            assertThat(sword.data().snapshot()).isEqualTo(written);
            assertThat(enchanter.fitsNew(sword, "viper", 1, PLAYER, 0)).isTrue();
        }

        Sword newer = new Sword();
        newer.data().set(ItemData.SCHEMA_KEY, PersistentDataType.INTEGER, ItemData.SCHEMA + 1);

        assertThat(enchanter.addAlongside(newer, "lifesteal", 1, PLAYER, 0)).isFalse();
        assertThat(newer.data().snapshot()).containsOnlyKeys(ItemData.SCHEMA_KEY);
    }

    @Test
    void addAlongsideAnswersTrueOnlyForAWriteThatChangedTheItem() {
        Sword sword = new Sword();
        access.standDown(() -> true);

        assertThat(enchanter.fitsNew(sword, "viper", 1, PLAYER, 0)).isTrue();
        assertThat(enchanter.addAlongside(sword, "viper", 1, PLAYER, 0)).isFalse();
        assertThat(sword.data().snapshot()).isEmpty();

        access.standDown(() -> false);

        assertThat(enchanter.addAlongside(sword, "viper", 1, PLAYER, 0)).isTrue();
        assertThat(enchanter.addAlongside(sword, "viper", 1, PLAYER, 0)).isFalse();
    }

    /** A sword whose data is of a newer layout than this version reads. */
    private static Sword newer() {
        Sword newer = new Sword();
        newer.data().set(ItemData.SCHEMA_KEY, PersistentDataType.INTEGER, ItemData.SCHEMA + 1);
        return newer;
    }

    @Test
    void changePutsANewEnchantmentOnAndSetsTheLevelOfAHeldOne() {
        Sword sword = new Sword();

        ItemEnchanter.Result added = enchanter.change(ORIGIN, sword, "viper", 2, PLAYER, false);

        assertThat(added.status()).isEqualTo(ItemEnchanter.Status.CHANGED);
        assertThat(added.verdict()).isEqualTo(Verdict.ALLOWED);
        assertThat(access.view(sword).state().enchants()).containsExactly(Map.entry("viper", 2));

        assertThat(enchanter.change(ORIGIN, sword, "viper", 3, PLAYER, false).status())
            .isEqualTo(ItemEnchanter.Status.CHANGED);
        assertThat(access.view(sword).state().enchants()).containsExactly(Map.entry("viper", 3));

        assertThat(enchanter.change(ORIGIN, sword, "viper", 1, PLAYER, false).status())
            .isEqualTo(ItemEnchanter.Status.CHANGED);
        assertThat(access.view(sword).state().enchants()).containsExactly(Map.entry("viper", 1));

        assertThat(enchanter.change(ORIGIN, sword, "lifesteal", 4, PLAYER, false).status())
            .isEqualTo(ItemEnchanter.Status.CHANGED);
        assertThat(access.view(sword).state().enchants()).containsOnly(Map.entry("viper", 1),
            Map.entry("lifesteal", 4));
        assertThat(log).isEmpty();
    }

    @Test
    void changeOfTheLevelTheItemHoldsIsUnchanged() {
        Sword sword = new Sword();
        enchanter.change(ORIGIN, sword, "viper", 2, PLAYER, false);
        Map<?, ?> written = sword.data().snapshot();

        ItemEnchanter.Result again = enchanter.change(ORIGIN, sword, "viper", 2, PLAYER, false);

        assertThat(again.status()).isEqualTo(ItemEnchanter.Status.UNCHANGED);
        assertThat(again.verdict()).isEqualTo(Verdict.ALLOWED);
        assertThat(sword.data().snapshot()).isEqualTo(written);
    }

    @Test
    void aRefusedChangeKeepsTheItemAndGivesTheVerdict() {
        Sword sword = new Sword();

        ItemEnchanter.Result refused = enchanter.change(ORIGIN, sword, "viper", 5, ADMIN, false);

        assertThat(refused.status()).isEqualTo(ItemEnchanter.Status.REFUSED);
        assertThat(refused.verdict()).isNotNull();
        assertThat(refused.verdict().reason()).isEqualTo(Verdict.Reason.LEVEL);
        assertThat(refused.verdict().bypassed()).isFalse();
        assertThat(enchanter.change(ORIGIN, sword, "viper", 5, PLAYER, true).status())
            .isEqualTo(ItemEnchanter.Status.REFUSED);
        assertThat(enchanter.change(ORIGIN, sword, "viper", 0, ADMIN, true).status())
            .isEqualTo(ItemEnchanter.Status.REFUSED);
        assertThat(enchanter.change(ORIGIN, sword, "viper", Eligibility.HIGHEST_LEVEL + 1, ADMIN, true)
            .status()).isEqualTo(ItemEnchanter.Status.REFUSED);
        assertThat(enchanter.change(ORIGIN, sword, "ghost", 1, ADMIN, true).status())
            .isEqualTo(ItemEnchanter.Status.REFUSED);
        assertThat(sword.data().snapshot()).isEmpty();
        assertThat(log).isEmpty();
    }

    @Test
    void changeOfAnEmptyItemInStandbyOrOfANewerItemAsksNoRule() {
        MemoryItem air = new MemoryItem(Material.AIR, 0, new MemoryData()) {
            @Override
            public boolean isEmpty() {
                return true;
            }
        };
        Sword newer = newer();
        Sword sword = new Sword();

        ItemEnchanter.Result absent = enchanter.change(ORIGIN, null, "viper", 5, ADMIN, true);
        ItemEnchanter.Result empty = enchanter.change(ORIGIN, air, "viper", 5, ADMIN, true);
        ItemEnchanter.Result old = enchanter.change(ORIGIN, newer, "viper", 5, ADMIN, true);
        access.standDown(() -> true);
        ItemEnchanter.Result standing = enchanter.change(ORIGIN, sword, "viper", 5, ADMIN, true);

        assertThat(List.of(absent, empty, standing, old)).extracting(ItemEnchanter.Result::status).containsExactly(
            ItemEnchanter.Status.NO_ITEM, ItemEnchanter.Status.NO_ITEM, ItemEnchanter.Status.STANDBY,
            ItemEnchanter.Status.NEWER);
        assertThat(List.of(absent, empty, standing, old)).allSatisfy(result -> assertThat(result.verdict()).isNull());
        assertThat(asked).isZero();
        assertThat(sword.data().snapshot()).isEmpty();
        assertThat(newer.data().snapshot()).containsOnlyKeys(ItemData.SCHEMA_KEY);
        assertThat(log).isEmpty();
    }

    @Test
    void aWriteRefusedAfterTheRulesEndsWithItsCauseAndNoVerdict() {
        for (Applicant applicant : List.of(PLAYER, ADMIN)) {
            AtomicInteger reads = new AtomicInteger();
            access.standDown(() -> reads.getAndIncrement() > 0);
            Sword sword = new Sword();
            int level = applicant == ADMIN ? 5 : 2;

            ItemEnchanter.Result result = enchanter.change(ORIGIN, sword, "viper", level, applicant,
                applicant == ADMIN);

            assertThat(result.status()).as(applicant.name()).isEqualTo(ItemEnchanter.Status.STANDBY);
            assertThat(result.verdict()).as(applicant.name()).isNull();
            assertThat(asked).as(applicant.name()).isPositive();
            assertThat(sword.data().snapshot()).isEmpty();
        }
        assertThat(log).isEmpty();
    }

    @Test
    void changeLogsABypassUnderTheApplicantNameOnlyWhenTheItemChanged() {
        Sword sword = new Sword();

        ItemEnchanter.Result bypassed = enchanter.change(ORIGIN, sword, "viper", 5, ADMIN, true);
        ItemEnchanter.Result again = enchanter.change(ORIGIN, sword, "viper", 5, ADMIN, true);

        assertThat(bypassed.status()).isEqualTo(ItemEnchanter.Status.CHANGED);
        assertThat(bypassed.verdict()).isNotNull();
        assertThat(bypassed.verdict().bypassed()).isTrue();
        assertThat(bypassed.verdict().reason()).isEqualTo(Verdict.Reason.LEVEL);
        assertThat(again.status()).isEqualTo(ItemEnchanter.Status.UNCHANGED);
        assertThat(again.verdict().bypassed()).isTrue();
        assertThat(access.view(sword).state().enchants()).containsExactly(Map.entry("viper", 5));
        assertThat(log).containsExactly(
            "Sam bypassed the enchantment policy: viper 5 on diamond_sword, which the rule level refuses.");
    }

    @Test
    void changeAsksTheGateAfterTheRulesAndBeforeTheWrite() {
        GateLog gate = new GateLog();
        enchanter.gate(gate);
        Sword sword = new Sword();

        assertThat(enchanter.change(ORIGIN, sword, "viper", 5, PLAYER, false).status())
            .isEqualTo(ItemEnchanter.Status.REFUSED);
        assertThat(gate.calls()).isEmpty();

        assertThat(enchanter.change(ORIGIN, sword, "viper", 2, PLAYER, false).status())
            .isEqualTo(ItemEnchanter.Status.CHANGED);
        assertThat(enchanter.change(ORIGIN, sword, "viper", 2, PLAYER, false).status())
            .isEqualTo(ItemEnchanter.Status.UNCHANGED);
        assertThat(enchanter.change(ORIGIN, sword, "viper", 3, PLAYER, false).status())
            .isEqualTo(ItemEnchanter.Status.CHANGED);

        assertThat(gate.calls()).extracting(GateLog.Call::kind, GateLog.Call::enchantment, GateLog.Call::from,
            GateLog.Call::level, GateLog.Call::bypassed).containsExactly(
                tuple("apply", "viper", 0, 2, false),
                tuple("upgrade", "viper", 2, 3, false));
        assertThat(gate.calls()).allSatisfy(call -> {
            assertThat(call.origin()).isSameAs(ORIGIN);
            assertThat(call.applicant()).isSameAs(PLAYER);
            assertThat(call.item()).isSameAs(sword);
        });

        gate.answer(call -> false);
        Map<?, ?> written = sword.data().snapshot();

        ItemEnchanter.Result raise = enchanter.change(ORIGIN, sword, "viper", 1, PLAYER, false);
        ItemEnchanter.Result bypass = enchanter.change(ORIGIN, sword, "lifesteal", 9, ADMIN, true);

        assertThat(raise.status()).isEqualTo(ItemEnchanter.Status.CANCELLED);
        assertThat(raise.verdict()).isEqualTo(Verdict.ALLOWED);
        assertThat(bypass.status()).isEqualTo(ItemEnchanter.Status.CANCELLED);
        assertThat(bypass.verdict().bypassed()).isTrue();
        assertThat(gate.calls().getLast().bypassed()).isTrue();
        assertThat(sword.data().snapshot()).isEqualTo(written);
        assertThat(access.view(sword).state().enchants()).containsExactly(Map.entry("viper", 3));
        assertThat(log).isEmpty();
    }

    @Test
    void cancelledAsksOnlyForAnItemGlintworkMayWrite() {
        GateLog gate = new GateLog();
        enchanter.gate(gate);
        Sword held = new Sword();
        enchanter.change(ORIGIN, held, "viper", 2, PLAYER, false);
        gate.answer(call -> false);
        Sword sword = new Sword();
        Sword newer = newer();

        assertThat(enchanter.cancelled(ORIGIN, null, "viper", 1, PLAYER)).isFalse();
        assertThat(enchanter.cancelled(ORIGIN, newer, "viper", 1, PLAYER)).isFalse();
        assertThat(enchanter.cancelled(ORIGIN, held, "viper", 1, PLAYER)).isFalse();
        access.standDown(() -> true);
        assertThat(enchanter.cancelled(ORIGIN, sword, "viper", 1, PLAYER)).isFalse();
        assertThat(gate.calls()).hasSize(1);

        access.standDown(() -> false);

        assertThat(enchanter.cancelled(ORIGIN, sword, "viper", 1, ADMIN)).isTrue();
        gate.answer(call -> true);
        assertThat(enchanter.cancelled(ORIGIN, sword, "viper", 1, ADMIN)).isFalse();
        assertThat(gate.calls()).hasSize(3).last().satisfies(call -> {
            assertThat(call.kind()).isEqualTo("apply");
            assertThat(call.bypassed()).isFalse();
            assertThat(call.level()).isEqualTo(1);
        });
        assertThat(sword.data().snapshot()).isEmpty();
    }
}
