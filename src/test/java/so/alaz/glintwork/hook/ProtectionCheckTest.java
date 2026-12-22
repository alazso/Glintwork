package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import so.alaz.glintwork.config.ProtectionSettings;
import so.alaz.glintwork.config.ProtectionSettings.Fallback;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInTargets;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DamageBox;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Pending;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Protection.Action;
import so.alaz.glintwork.engine.Protection.Change;
import so.alaz.glintwork.engine.Protection.Decision;
import so.alaz.glintwork.engine.Protection.Outcome;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.platform.DiagnosticReport;
import so.alaz.taffy.platform.WorldMatcher;

@ExtendWith(InlineMocks.class)
class ProtectionCheckTest {

    private static final long SECOND = 1_000_000_000L;

    private final Player player = Fakes.player("player");
    private final Player other = Fakes.player("other");
    private final LivingEntity mob = Fakes.living("mob");
    private final long[] clock = {0};
    private final ScriptedServer server = new ScriptedServer();
    private final ScriptedRegions regions = new ScriptedRegions();
    private final List<String> errors = new ArrayList<>();
    private Relations relations = Relations.NONE;
    private ProtectionSettings settings = ProtectionSettings.DEFAULTS;
    private final ProbeCache probes = new ProbeCache(() -> clock[0]);
    private final ProtectionCheck check = new ProtectionCheck(server, regions, (actor, target) ->
        relations.between(actor, target), probes, () -> settings, (source, error) -> errors.add(source));
    private final Block block = block();
    private final BlockData data = mock(BlockData.class);

    private static Block block() {
        Block block = mock(Block.class);
        when(block.getLocation()).thenReturn(new Location(null, 1, 64, 2));
        return block;
    }

    private static ProtectionServer.BlockFacts facts(boolean replaceable, boolean blockEntity) {
        return facts(true, true, false, replaceable, blockEntity, true, true);
    }

    /** Facts of a block that is neither air nor unbreakable. */
    private static ProtectionServer.BlockFacts facts(boolean sameWorld, boolean insideBorder, boolean spawnProtected,
                                                     boolean replaceable, boolean blockEntity, boolean mayBuild,
                                                     boolean mobGriefing) {
        return new ProtectionServer.BlockFacts(sameWorld, insideBorder, spawnProtected, replaceable, blockEntity,
            mayBuild, mobGriefing, false, false);
    }

    private Decision denied(Action action, String reason) {
        return Decision.deny(action, reason);
    }

    @ParameterizedTest
    @EnumSource(value = Action.class, names = {"APPLY_EFFECT", "MOVE_ENTITY"}, mode = EnumSource.Mode.EXCLUDE)
    void onlyEffectsAndMovesAreAnsweredWithoutAnEvent(Action action) {
        assertThatIllegalArgumentException().isThrownBy(() -> check.allows(action, player, other))
            .withMessage(action + " has a real path");
    }

    @ParameterizedTest
    @EnumSource(value = Action.class, names = {"APPLY_EFFECT", "MOVE_ENTITY"})
    void theActorMayAlwaysAffectItself(Action action) {
        server.foreign.add(player);

        assertThat(check.allows(action, player, player)).isEqualTo(Decision.allow(action));
        assertThat(server.calls).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = Action.class, names = {"APPLY_EFFECT", "MOVE_ENTITY"})
    void anEntityAnotherThreadOwnsIsDeniedWithNothingElseAsked(Action action) {
        server.foreign.add(other);
        assertThat(check.allows(action, player, other)).isEqualTo(denied(action, ProtectionCheck.THREAD));
        server.foreign.clear();
        server.foreign.add(player);
        assertThat(check.allows(action, player, other)).isEqualTo(denied(action, ProtectionCheck.THREAD));

        assertThat(server.calls).isEmpty();
        assertThat(regions.asked).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = Action.class, names = {"APPLY_EFFECT", "MOVE_ENTITY"})
    void aVanillaRuleDeniesBeforeRelationsRegionsAndTheProbe(Action action) {
        server.facts = new VanillaRules.Facts(false, false, "SPECTATOR", true, true, "world", null);
        relations = (actor, target) -> {
            throw new AssertionError("relations were asked");
        };

        assertThat(check.allows(action, player, other))
            .isEqualTo(denied(action, "the target is in spectator mode"));
        assertThat(server.calls).containsExactly("facts other");
        assertThat(regions.asked).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = Action.class, names = {"APPLY_EFFECT", "MOVE_ENTITY"})
    void friendsAreDeniedAndNeutralOrHostilePairsGoOnToTheRegions(Action action) {
        relations = (actor, target) -> Relations.Relation.FRIENDLY;
        assertThat(check.allows(action, player, other)).isEqualTo(denied(action, ProtectionCheck.FRIEND));
        assertThat(regions.asked).isEmpty();

        settings = new ProtectionSettings(Fallback.ALLOW);
        for (Relations.Relation relation : List.of(Relations.Relation.NEUTRAL, Relations.Relation.HOSTILE)) {
            relations = (actor, target) -> relation;
            assertThat(check.allows(action, player, other)).isEqualTo(Decision.allow(action));
        }
        assertThat(regions.asked).containsExactly("pvp other", "pvp other");
    }

    @ParameterizedTest
    @EnumSource(value = Action.class, names = {"APPLY_EFFECT", "MOVE_ENTITY"})
    void theRegionPluginOnlyDenies(Action action) {
        regions.pvp = RegionSource.Answer.DENY;
        assertThat(check.allows(action, player, other)).isEqualTo(denied(action, "WorldGuard denies it here"));
        regions.pvp = RegionSource.Answer.FAILED;
        assertThat(check.allows(action, player, other)).isEqualTo(denied(action, "WorldGuard failed, so it is denied"));
        assertThat(server.probes).isZero();

        settings = new ProtectionSettings(Fallback.DENY);
        regions.pvp = RegionSource.Answer.ALLOW;
        assertThat(check.allows(action, player, other)).isEqualTo(denied(action,
            "no protection plugin answered and protection.unhooked-pvp-check is deny"));
        settings = ProtectionSettings.DEFAULTS;
        assertThat(check.allows(action, player, other)).isEqualTo(Decision.allow(action));
        regions.pvp = RegionSource.Answer.ABSTAIN;
        assertThat(check.allows(action, player, mob)).isEqualTo(Decision.allow(action));
        assertThat(server.probes).isEqualTo(2);
    }

    @ParameterizedTest
    @EnumSource(value = Action.class, names = {"APPLY_EFFECT", "MOVE_ENTITY"})
    void theSettingDecidesAndAChangeTakesEffectOnTheNextCall(Action action) {
        settings = new ProtectionSettings(Fallback.ALLOW);
        assertThat(check.allows(action, player, other)).isEqualTo(Decision.allow(action));
        settings = new ProtectionSettings(Fallback.DENY);
        assertThat(check.allows(action, player, other).outcome()).isEqualTo(Outcome.DENIED);
        settings = new ProtectionSettings(Fallback.PROBE);
        server.probeAnswer = false;
        assertThat(check.allows(action, player, other)).isEqualTo(denied(action, ProtectionCheck.CANCELLED_PROBE));
        assertThat(server.probes).isEqualTo(1);
    }

    @Test
    void aPairIsProbedOnceASecondWhileItsProbeIsAllowed() {
        Action action = Action.APPLY_EFFECT;
        assertThat(check.allows(action, player, other).allowed()).isTrue();
        clock[0] = SECOND - 1;
        assertThat(check.allows(Action.MOVE_ENTITY, player, other).allowed()).isTrue();
        assertThat(server.probes).isEqualTo(1);
        clock[0] = SECOND;
        assertThat(check.allows(action, player, other).allowed()).isTrue();
        assertThat(server.probes).isEqualTo(2);
        assertThat(check.allows(action, other, player).allowed()).isTrue();
        assertThat(server.probes).isEqualTo(3);
    }

    @Test
    void aCancelledProbeIsHeldForFiveSeconds() {
        server.probeAnswer = false;
        assertThat(check.allows(Action.APPLY_EFFECT, player, other).outcome()).isEqualTo(Outcome.DENIED);
        server.probeAnswer = true;
        clock[0] = 5 * SECOND - 1;
        assertThat(check.allows(Action.APPLY_EFFECT, player, other))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.CANCELLED_PROBE));
        assertThat(server.probes).isEqualTo(1);
        clock[0] = 5 * SECOND;
        assertThat(check.allows(Action.APPLY_EFFECT, player, other).allowed()).isTrue();
        assertThat(server.probes).isEqualTo(2);
    }

    @Test
    void aProbeThatThrowsIsDeniedReportedOnceAndHeldAsCancelled() {
        server.probeFailure = new IllegalStateException("broken listener");

        assertThat(check.allows(Action.APPLY_EFFECT, player, other))
            .isEqualTo(denied(Action.APPLY_EFFECT, "the probe failed"));
        assertThat(probes.held(player.getUniqueId(), other.getUniqueId(), false)).isEqualTo(ProbeCache.State.DENIED);
        clock[0] = 5 * SECOND;
        assertThat(check.allows(Action.APPLY_EFFECT, player, other).outcome()).isEqualTo(Outcome.DENIED);
        assertThat(server.probes).isEqualTo(2);
        assertThat(errors).containsExactly("protection.probe");
    }

    @Test
    void aQuestionAboutThePairWhileItsProbeRunsFindsItPendingAndFiresNoSecondProbe() {
        List<Decision> inner = new ArrayList<>();
        server.duringProbe = () -> inner.add(check.allows(Action.MOVE_ENTITY, player, other));

        assertThat(check.allows(Action.APPLY_EFFECT, player, other).allowed()).isTrue();
        assertThat(inner).containsExactly(denied(Action.MOVE_ENTITY, "a probe for this pair is still running"));
        assertThat(server.probes).isEqualTo(1);
    }

    @Test
    void aFullCacheDeniesWithoutProbing() {
        for (int index = 0; index < ProbeCache.MOST; index++) {
            assertThat(probes.reserve(new UUID(1, index), new UUID(2, index), false)).isTrue();
        }

        String full = "more pairs were probed in the last seconds than the check holds";
        assertThat(check.allows(Action.APPLY_EFFECT, player, other)).isEqualTo(denied(Action.APPLY_EFFECT, full));
        assertThat(check.allows(Action.APPLY_EFFECT, player, other)).isEqualTo(denied(Action.APPLY_EFFECT, full));
        assertThat(check.aura(player, other)).isEqualTo(denied(Action.APPLY_EFFECT, full));
        assertThat(server.probes).isZero();
    }

    @Test
    void fireGoesThroughTheRulesAndTheCombustEventButNeverTheProbe() {
        assertThat(check.ignite(player, other, 0)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.calls).isEmpty();

        assertThat(check.ignite(player, player, 40)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.calls).containsExactly("ignite player 40");

        server.calls.clear();
        settings = new ProtectionSettings(Fallback.DENY);
        assertThat(check.ignite(player, other, 40)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.calls).containsExactly("facts other", "ignite other 40");
        assertThat(server.probes).isZero();

        server.igniteAnswer = false;
        assertThat(check.ignite(player, other, 40))
            .isEqualTo(denied(Action.APPLY_EFFECT, "a plugin cancelled the fire"));

        server.calls.clear();
        server.facts = new VanillaRules.Facts(false, false, null, true, false, "spawn", null);
        assertThat(check.ignite(player, other, 40))
            .isEqualTo(denied(Action.APPLY_EFFECT, "PvP is off in the world spawn"));
        server.facts = VanillaRules.Facts.clear("world");
        relations = (actor, target) -> Relations.Relation.FRIENDLY;
        assertThat(check.ignite(player, other, 40)).isEqualTo(denied(Action.APPLY_EFFECT, "they are friends"));
        relations = Relations.NONE;
        regions.pvp = RegionSource.Answer.DENY;
        assertThat(check.ignite(player, other, 40))
            .isEqualTo(denied(Action.APPLY_EFFECT, "WorldGuard denies it here"));
        assertThat(server.calls).containsExactly("facts other", "facts other", "facts other");
    }

    @Test
    void anAuraOnATeammateIsDenied() {
        server.facts = new VanillaRules.Facts(false, false, null, true, true, "world",
            new VanillaRules.Team("red", false, true));
        assertThat(check.aura(player, other)).isEqualTo(denied(Action.APPLY_EFFECT,
            "both are on the team red, which has friendly fire off"));

        server.facts = VanillaRules.Facts.clear("world");
        relations = (actor, target) -> Relations.Relation.FRIENDLY;
        assertThat(check.aura(player, other)).isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.FRIEND));
        assertThat(regions.asked).isEmpty();
        assertThat(server.probes).isZero();
    }

    @Test
    void anAuraWherePvpIsOffInTheWorldIsDenied() {
        server.facts = new VanillaRules.Facts(false, false, null, true, false, "spawn", null);

        String off = "PvP is off in the world spawn";
        assertThat(check.aura(player, other)).isEqualTo(denied(Action.APPLY_EFFECT, off));
        assertThat(check.burn(player, other, 40)).isEqualTo(denied(Action.APPLY_EFFECT, off));
        assertThat(server.calls).containsExactly("facts other", "facts other");
        assertThat(regions.asked).isEmpty();
        assertThat(server.probes).isZero();
    }

    @Test
    void anAuraWhereTheRegionPluginDeniesPvpIsDenied() {
        regions.pvp = RegionSource.Answer.DENY;
        assertThat(check.aura(player, other)).isEqualTo(denied(Action.APPLY_EFFECT, "WorldGuard denies it here"));
        regions.pvp = RegionSource.Answer.FAILED;
        assertThat(check.aura(player, other))
            .isEqualTo(denied(Action.APPLY_EFFECT, "WorldGuard failed, so it is denied"));
        assertThat(regions.asked).containsExactly("pvp other", "pvp other");
        assertThat(server.probes).isZero();
    }

    @Test
    void anAuraFromAWearerInsideANoPvpRegionIsDenied() {
        server.inNoPvpRegion.add(player);

        assertThat(check.aura(player, other))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.CANCELLED_PROBE));
        assertThat(check.burn(player, mob, 40))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.CANCELLED_PROBE));
        assertThat(check.aura(other, player))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.CANCELLED_PROBE));
        assertThat(check.aura(other, mob)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.probed).containsExactly("player hits other", "player hits mob", "other hits player",
            "other hits mob");
        assertThat(server.calls).noneMatch(call -> call.startsWith("ignite"));
    }

    @Test
    void aCancelledAuraProbeDeniesAndIsHeldThirtySeconds() {
        server.probeAnswer = false;
        assertThat(check.aura(player, other))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.CANCELLED_PROBE));
        server.probeAnswer = true;
        clock[0] = 30 * SECOND - 1;
        assertThat(check.aura(player, other))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.CANCELLED_PROBE));
        assertThat(check.burn(player, other, 40))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.CANCELLED_PROBE));
        assertThat(server.probes).isEqualTo(1);

        clock[0] = 30 * SECOND;
        assertThat(check.aura(player, other)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.probes).isEqualTo(2);
        assertThat(server.calls).noneMatch(call -> call.startsWith("ignite"));
        assertThat(line("apply_effect")).isEqualTo("allowed 1, denied 3, dealt nothing 0");
    }

    @Test
    void anAuraDenialLeavesOtherActionsOfThePairAlone() {
        server.probeAnswer = false;
        assertThat(check.aura(player, other).outcome()).isEqualTo(Outcome.DENIED);
        server.probeAnswer = true;
        clock[0] = SECOND;
        assertThat(check.allows(Action.APPLY_EFFECT, player, other)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(check.allows(Action.MOVE_ENTITY, player, other)).isEqualTo(Decision.allow(Action.MOVE_ENTITY));
        assertThat(server.probes).isEqualTo(2);
        clock[0] = 6 * SECOND;
        assertThat(check.allows(Action.APPLY_EFFECT, player, other)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.probes).isEqualTo(3);
        assertThat(check.aura(player, other))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.CANCELLED_PROBE));
        assertThat(server.probes).isEqualTo(3);

        server.probeAnswer = false;
        assertThat(check.allows(Action.MOVE_ENTITY, other, player).outcome()).isEqualTo(Outcome.DENIED);
        server.probeAnswer = true;
        assertThat(check.aura(other, player)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.probes).isEqualTo(5);
    }

    @Test
    void anAllowedAuraProbeIsHeldOneSecond() {
        assertThat(check.aura(player, other)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        server.probeAnswer = false;
        clock[0] = SECOND - 1;
        assertThat(check.aura(player, other)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.probes).isEqualTo(1);

        clock[0] = SECOND;
        assertThat(check.aura(player, other))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.CANCELLED_PROBE));
        assertThat(server.probes).isEqualTo(2);
    }

    @Test
    void denyModeDeniesEveryAura() {
        settings = new ProtectionSettings(Fallback.DENY);

        String deny = "no protection plugin answered and protection.unhooked-pvp-check is deny";
        assertThat(check.aura(player, other)).isEqualTo(denied(Action.APPLY_EFFECT, deny));
        assertThat(check.aura(player, mob)).isEqualTo(denied(Action.APPLY_EFFECT, deny));
        assertThat(check.burn(player, other, 40)).isEqualTo(denied(Action.APPLY_EFFECT, deny));
        assertThat(server.calls).noneMatch(call -> call.startsWith("ignite"));
        assertThat(server.probes).isZero();

        settings = new ProtectionSettings(Fallback.ALLOW);
        assertThat(check.aura(player, other)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.probes).isZero();
    }

    @Test
    void burnAsksTheRulesThenTheProbeThenTheFireEvent() {
        server.duringProbe = () -> server.calls.add("probe");

        assertThat(check.burn(player, other, 40)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.calls).containsExactly("facts other", "probe", "ignite other 40");
        assertThat(regions.asked).containsExactly("pvp other");

        server.calls.clear();
        server.igniteAnswer = false;
        clock[0] = SECOND;
        assertThat(check.burn(player, other, 40))
            .isEqualTo(denied(Action.APPLY_EFFECT, "a plugin cancelled the fire"));
        assertThat(server.calls).containsExactly("facts other", "probe", "ignite other 40");

        server.calls.clear();
        server.igniteAnswer = true;
        assertThat(check.burn(player, other, 0)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(check.burn(player, player, 40)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.calls).containsExactly("ignite player 40");
        assertThat(line("apply_effect")).isEqualTo("allowed 3, denied 1, dealt nothing 0");
    }

    @Test
    void aDeniedBurnFiresNoFireEvent() {
        relations = (actor, target) -> Relations.Relation.FRIENDLY;
        assertThat(check.burn(player, other, 40)).isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.FRIEND));
        relations = Relations.NONE;
        regions.pvp = RegionSource.Answer.DENY;
        assertThat(check.burn(player, other, 40)).isEqualTo(denied(Action.APPLY_EFFECT, "WorldGuard denies it here"));
        regions.pvp = RegionSource.Answer.ABSTAIN;
        server.probeAnswer = false;
        assertThat(check.burn(player, other, 40))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.CANCELLED_PROBE));
        server.foreign.add(other);
        assertThat(check.burn(player, other, 40)).isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.THREAD));

        assertThat(server.calls).noneMatch(call -> call.startsWith("ignite"));
        assertThat(server.probes).isEqualTo(1);
    }

    @Test
    void allyAttackSharesTheAuraHold() {
        server.probeAnswer = false;
        assertThat(check.allyAttack(player, other))
            .isEqualTo(denied(Action.DAMAGE_ENTITY, ProtectionCheck.CANCELLED_PROBE));
        assertThat(check.allows(Action.MOVE_ENTITY, player, other).outcome()).isEqualTo(Outcome.DENIED);
        assertThat(server.probes).isEqualTo(2);
        server.probeAnswer = true;

        clock[0] = 5 * SECOND;
        assertThat(check.allows(Action.MOVE_ENTITY, player, other)).isEqualTo(Decision.allow(Action.MOVE_ENTITY));
        assertThat(check.damage(player, other, 3)).isEqualTo(Decision.allow(Action.DAMAGE_ENTITY));
        assertThat(server.probes).isEqualTo(3);
        clock[0] = 30 * SECOND - 1;
        assertThat(check.allyAttack(player, other))
            .isEqualTo(denied(Action.DAMAGE_ENTITY, ProtectionCheck.CANCELLED_PROBE));
        assertThat(check.aura(player, other))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.CANCELLED_PROBE));
        assertThat(server.probes).isEqualTo(3);

        clock[0] = 30 * SECOND;
        assertThat(check.allyAttack(player, other)).isEqualTo(Decision.allow(Action.DAMAGE_ENTITY));
        assertThat(server.probes).isEqualTo(4);
        clock[0] = 31 * SECOND - 1;
        assertThat(check.aura(player, other)).isEqualTo(Decision.allow(Action.APPLY_EFFECT));
        assertThat(server.probes).isEqualTo(4);
        assertThat(server.calls).filteredOn(call -> call.startsWith("damage")).containsExactly("damage other 3.0");
    }

    @Test
    void allyAttackFollowsTheRegionPvp() {
        regions.pvp = RegionSource.Answer.DENY;
        assertThat(check.allyAttack(player, other))
            .isEqualTo(denied(Action.DAMAGE_ENTITY, "WorldGuard denies it here"));
        regions.pvp = RegionSource.Answer.FAILED;
        assertThat(check.allyAttack(player, other))
            .isEqualTo(denied(Action.DAMAGE_ENTITY, "WorldGuard failed, so it is denied"));
        assertThat(regions.asked).containsExactly("pvp other", "pvp other");
        assertThat(server.probes).isZero();

        regions.pvp = RegionSource.Answer.ABSTAIN;
        server.inNoPvpRegion.add(other);
        assertThat(check.allyAttack(player, other))
            .isEqualTo(denied(Action.DAMAGE_ENTITY, ProtectionCheck.CANCELLED_PROBE));
        assertThat(check.allyAttack(other, player))
            .isEqualTo(denied(Action.DAMAGE_ENTITY, ProtectionCheck.CANCELLED_PROBE));
        assertThat(server.probed).containsExactly("player hits other", "other hits player");

        Player third = Fakes.player("third");
        server.facts = new VanillaRules.Facts(false, false, null, true, false, "spawn", null);
        assertThat(check.allyAttack(player, third))
            .isEqualTo(denied(Action.DAMAGE_ENTITY, "PvP is off in the world spawn"));
        relations = (actor, target) -> Relations.Relation.FRIENDLY;
        server.facts = VanillaRules.Facts.clear("world");
        assertThat(check.allyAttack(player, third)).isEqualTo(denied(Action.DAMAGE_ENTITY, ProtectionCheck.FRIEND));
        relations = Relations.NONE;
        server.foreign.add(player);
        assertThat(check.allyAttack(player, third)).isEqualTo(denied(Action.DAMAGE_ENTITY, ProtectionCheck.THREAD));
        assertThat(server.probes).isEqualTo(2);
    }

    @Test
    void allyAttackCountsAsDamage() {
        assertThat(check.allyAttack(player, other)).isEqualTo(Decision.allow(Action.DAMAGE_ENTITY));
        server.probeAnswer = false;
        assertThat(check.allyAttack(player, mob))
            .isEqualTo(denied(Action.DAMAGE_ENTITY, ProtectionCheck.CANCELLED_PROBE));

        assertThat(line("damage_entity")).isEqualTo("allowed 1, denied 1, dealt nothing 0");
        assertThat(line("apply_effect")).isEqualTo("allowed 0, denied 0, dealt nothing 0");
        assertThat(server.calls).noneMatch(call -> call.startsWith("damage"));
    }

    @Test
    void allyAttackProbesAPet() {
        LivingEntity pet = Fakes.living("pet");

        assertThat(check.allyAttack(player, pet)).isEqualTo(Decision.allow(Action.DAMAGE_ENTITY));
        assertThat(server.probed).containsExactly("player hits pet");
        assertThat(regions.asked).containsExactly("pvp pet");

        LivingEntity claimed = Fakes.living("claimed pet");
        server.inNoPvpRegion.add(claimed);
        assertThat(check.allyAttack(player, claimed))
            .isEqualTo(denied(Action.DAMAGE_ENTITY, ProtectionCheck.CANCELLED_PROBE));
        assertThat(server.probed).containsExactly("player hits pet", "player hits claimed pet");

        settings = new ProtectionSettings(Fallback.DENY);
        assertThat(check.allyAttack(player, Fakes.living("other pet"))).isEqualTo(denied(Action.DAMAGE_ENTITY,
            "no protection plugin answered and protection.unhooked-pvp-check is deny"));
        settings = new ProtectionSettings(Fallback.ALLOW);
        assertThat(check.allyAttack(player, claimed)).isEqualTo(Decision.allow(Action.DAMAGE_ENTITY));
        assertThat(server.probes).isEqualTo(2);
    }

    @Test
    void damageIsAllowedWhenDealtDeniedWhenCancelledAndNothingWhenRefused() {
        Action action = Action.DAMAGE_ENTITY;
        assertThat(check.damage(player, other, 3)).isEqualTo(Decision.allow(action));
        assertThat(server.calls).containsExactly("damage other 3.0");
        server.dealt = ProtectionServer.Dealt.CANCELLED;
        assertThat(check.damage(player, other, 3)).isEqualTo(denied(action, "a plugin cancelled the damage"));
        server.dealt = ProtectionServer.Dealt.REFUSED;
        assertThat(check.damage(player, mob, 3)).isEqualTo(Decision.noEffect(action, ProtectionCheck.REFUSED));

        server.calls.clear();
        assertThat(check.damage(player, other, 0)).isEqualTo(Decision.allow(action));
        server.gone.add(other);
        assertThat(check.damage(player, other, 3)).isEqualTo(Decision.noEffect(action, "the target is dead or gone"));
        server.foreign.add(other);
        assertThat(check.damage(player, other, 3)).isEqualTo(denied(action, ProtectionCheck.THREAD));
        assertThat(server.calls).isEmpty();
        assertThat(line("damage_entity")).isEqualTo("allowed 2, denied 2, dealt nothing 2");
    }

    @Test
    void damageFromAPlaceIsDealtByTheServerFromThatPlaceAfterTheSameChecks() {
        Location centre = new Location(null, 7, 64, 0);
        Action action = Action.DAMAGE_ENTITY;
        assertThat(check.damage(player, other, 3, centre)).isEqualTo(Decision.allow(action));
        assertThat(server.calls).containsExactly("damage other 3.0 from 7.0");
        server.dealt = ProtectionServer.Dealt.CANCELLED;
        assertThat(check.damage(player, other, 3, centre)).isEqualTo(denied(action, "a plugin cancelled the damage"));
        server.foreign.add(other);
        assertThat(check.damage(player, other, 3, centre)).isEqualTo(denied(action, ProtectionCheck.THREAD));
        assertThat(server.calls).hasSize(2);
    }

    /**
     * What the listener does for {@code target} wearing Maneuver, whose {@code damage_taken} cancels the hit with
     * {@code damage_cancel}, inside a damage the server deals: it fires the trigger into a held hit and settles the
     * hit with the cancel it left.
     */
    private static Runnable maneuver(LivingEntity target) throws Exception {
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, mock(Host.class), new Names(List::of, List::of, List::of, List::of, List::of,
            List::of, List::of), mock(Protection.class), Relations.NONE, new ProjectileStats());
        YamlConfiguration file = new YamlConfiguration();
        file.loadFromString("config-version: 1\nmax-level: 3\ngroups: [armor]\ntriggers:\n"
            + "  - trigger: damage_taken\n    effects: [{type: damage_cancel}]\n");
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(new DefinitionParser(types,
            () -> new Vocabulary(Set.of("armor"), Set.of(), Set.of("common"))).parse("maneuver", "maneuver.yml", file)
            .entry()));
        Pipeline pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> false,
            () -> new Budget(8, 4), (source, error) -> {
                throw new AssertionError(source, error);
            }, new ProjectileStats());
        Held worn = new Held(Slot.CHEST, StoredEnchant.of(ItemState.EMPTY.with("maneuver", 1), registry));
        return () -> {
            DamageBox hit = new DamageBox(3);
            Pending pending = pipeline.pending("hit");
            pipeline.fire("damage_taken", target, List.of(worn), pending, activation -> activation
                .set(Keys.DAMAGE, hit).set(Keys.CAUSE, "entity_attack"));
            hit.settle(hit.result());
            pending.settle(hit.cancelled());
        };
    }

    @Test
    void damageTheTargetsOwnEnchantmentCancelledDealtNothingAndIsNoDenial() throws Exception {
        Action action = Action.DAMAGE_ENTITY;
        Location centre = new Location(null, 7, 64, 0);
        server.dealt = ProtectionServer.Dealt.CANCELLED;
        server.duringDamage = maneuver(other);

        assertThat(check.damage(player, other, 3, centre))
            .isEqualTo(Decision.noEffect(action, "the damage was cancelled by maneuver"));
        server.duringDamage = null;
        assertThat(check.damage(player, other, 3, centre)).isEqualTo(denied(action, "a plugin cancelled the damage"));
        server.dealt = ProtectionServer.Dealt.DEALT;
        server.duringDamage = maneuver(other);
        assertThat(check.damage(player, other, 3)).isEqualTo(Decision.allow(action));
        assertThat(line("damage_entity")).isEqualTo("allowed 1, denied 1, dealt nothing 1");
    }

    @Test
    void damageSparesAFriendAndDeniesAnUnknownRelationBeforeAnyEvent() {
        Action action = Action.DAMAGE_ENTITY;
        List<String> asked = new ArrayList<>();
        Relations.Relation[] answer = {Relations.Relation.FRIENDLY};
        relations = (actor, target) -> {
            asked.add(target.getName());
            return answer[0];
        };
        assertThat(check.damage(player, other, 3)).isEqualTo(denied(action, ProtectionCheck.FRIEND));
        answer[0] = Relations.Relation.UNKNOWN;
        assertThat(check.damage(player, mob, 3)).isEqualTo(denied(action, ProtectionCheck.RELATION_FAILED));
        assertThat(server.calls).isEmpty();
        assertThat(line("Relation check failures")).isEqualTo("1");

        answer[0] = Relations.Relation.NEUTRAL;
        assertThat(check.damage(player, other, 3)).isEqualTo(Decision.allow(action));
        answer[0] = Relations.Relation.HOSTILE;
        assertThat(check.damage(player, other, 3)).isEqualTo(Decision.allow(action));
        assertThat(server.calls).containsExactly("damage other 3.0", "damage other 3.0");

        asked.clear();
        assertThat(check.damage(player, other, 0)).isEqualTo(Decision.allow(action));
        server.gone.add(other);
        assertThat(check.damage(player, other, 3).outcome()).isEqualTo(Outcome.NO_EFFECT);
        server.foreign.add(other);
        assertThat(check.damage(player, other, 3)).isEqualTo(denied(action, ProtectionCheck.THREAD));
        assertThat(asked).isEmpty();
        assertThat(errors).isEmpty();
    }

    @Test
    void anUnknownRelationDeniesAnEffectAndFireAndIsCountedWithoutAReport() {
        relations = (actor, target) -> Relations.Relation.UNKNOWN;

        assertThat(check.allows(Action.MOVE_ENTITY, player, other))
            .isEqualTo(denied(Action.MOVE_ENTITY, ProtectionCheck.RELATION_FAILED));
        assertThat(check.ignite(player, mob, 40))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.RELATION_FAILED));
        assertThat(line("Relation check failures")).isEqualTo("2");
        assertThat(errors).isEmpty();
        assertThat(regions.asked).isEmpty();
        assertThat(server.calls).containsExactly("facts other", "facts mob");
    }

    @Test
    void betweenTwoTeammatesTheVanillaTeamRuleAnswersBeforeTheRelation() {
        server.facts = new VanillaRules.Facts(false, false, null, true, true, "world",
            new VanillaRules.Team("red", false, true));
        relations = (actor, target) -> {
            throw new AssertionError("relations were asked");
        };

        assertThat(check.allows(Action.APPLY_EFFECT, player, other)).isEqualTo(denied(Action.APPLY_EFFECT,
            "both are on the team red, which has friendly fire off"));
        assertThat(check.ignite(player, other, 40)).isEqualTo(denied(Action.APPLY_EFFECT,
            "both are on the team red, which has friendly fire off"));
    }

    @Test
    void onlyAPlayerBreaksABlockItsThreadOwnsInsideTheBorderAndAwayFromSpawn() {
        Action action = Action.BREAK_BLOCK;
        assertThat(check.breakBlock(mob, block)).isEqualTo(denied(action, "only a player breaks blocks"));
        server.blockOwned = false;
        assertThat(check.breakBlock(player, block)).isEqualTo(denied(action, ProtectionCheck.THREAD));
        server.blockOwned = true;
        server.blockFacts = facts(false, true, false, true, false, true, true);
        assertThat(check.breakBlock(player, block)).isEqualTo(denied(action, "the block is in another world"));
        server.blockFacts = facts(true, false, false, true, false, true, true);
        assertThat(check.breakBlock(player, block)).isEqualTo(denied(action, "the block is outside the world border"));
        server.blockFacts = facts(true, true, true, true, false, true, true);
        assertThat(check.breakBlock(player, block)).isEqualTo(denied(action, "the block is under spawn protection"));
        assertThat(server.calls).containsExactly("block player", "block player", "block player");

        server.blockFacts = facts(false, false);
        assertThat(check.breakBlock(player, block)).isEqualTo(Decision.allow(action));
        server.changes = false;
        assertThat(check.breakBlock(player, block)).isEqualTo(denied(action, Protection.BREAK_CANCELLED));
        assertThat(server.calls).endsWith("block player", "break player", "block player", "break player");
    }

    @Test
    void aBreakIsRefusedBeforeItsEventInAnUnloadedChunkAndForABlockThatCannotBreak() {
        Action action = Action.BREAK_BLOCK;
        server.loaded = false;
        assertThat(check.breakBlock(player, block))
            .isEqualTo(denied(action, "the chunk of the block, or one next to it, is not loaded"));
        assertThat(server.calls).isEmpty();
        server.loaded = true;
        server.blockFacts = new ProtectionServer.BlockFacts(true, true, false, true, false, true, true, true, false);
        assertThat(check.breakBlock(player, block)).isEqualTo(denied(action, "there is no block"));
        server.blockFacts = new ProtectionServer.BlockFacts(true, true, false, false, false, true, true, false, true);
        assertThat(check.breakBlock(player, block)).isEqualTo(denied(action, "the block cannot be broken"));
        server.blockFacts = facts(false, true);
        assertThat(check.breakBlock(player, block)).isEqualTo(denied(action, "the block holds a block entity"));
        server.blockFacts = facts(true, true, false, false, false, false, true);
        assertThat(check.breakBlock(player, block))
            .isEqualTo(denied(action, "the player cannot build in this game mode"));
        server.blockFacts = facts(false, false);
        regions.build = RegionSource.Answer.DENY;
        assertThat(check.breakBlock(player, block)).isEqualTo(denied(action, "WorldGuard denies building here"));
        assertThat(regions.asked).containsExactly("build player");
        assertThat(server.calls).noneMatch(call -> call.startsWith("break"));
    }

    @Test
    void aPlaceNeedsAReplaceableBlockWithoutABlockEntity() {
        Action action = Action.PLACE_BLOCK;
        server.blockFacts = facts(true, true);
        assertThat(check.placeBlock(player, block, data)).isEqualTo(denied(action, "the block holds a block entity"));
        server.blockFacts = facts(false, false);
        assertThat(check.placeBlock(player, block, data)).isEqualTo(denied(action, "the block is not replaceable"));
        server.blockFacts = facts(true, false, false, true, false, true, true);
        assertThat(check.placeBlock(player, block, data))
            .isEqualTo(denied(action, "the block is outside the world border"));
        assertThat(regions.asked).isEmpty();
        assertThat(server.calls).containsExactly("block player", "block player", "block player");

        server.blockFacts = facts(true, false);
        assertThat(check.placeBlock(player, block, data)).isEqualTo(Decision.allow(action));
        assertThat(server.calls).endsWith("place player true");
        server.changes = false;
        assertThat(check.placeBlock(player, block, data))
            .isEqualTo(denied(action, "a plugin cancelled the place event"));
        assertThat(check.placeBlock(mob, block, data)).isEqualTo(denied(action, "a plugin cancelled the block change"));
    }

    @Test
    void aChangeNeedsNoReplaceableBlockButNoBlockEntity() {
        Action action = Action.MODIFY_BLOCK;
        server.blockFacts = facts(false, true);
        assertThat(check.modifyBlock(player, block, data, Change.ITEM_USE))
            .isEqualTo(denied(action, "the block holds a block entity"));
        server.blockFacts = facts(false, false);
        assertThat(check.modifyBlock(player, block, data, Change.ITEM_USE)).isEqualTo(Decision.allow(action));
        assertThat(check.modifyBlock(player, block, data, Change.GROWTH)).isEqualTo(Decision.allow(action));
        assertThat(check.modifyBlock(mob, block, data, Change.GROWTH)).isEqualTo(Decision.allow(action));
        assertThat(server.calls).containsSubsequence("modify player ITEM_USE true", "modify player GROWTH true",
            "modify mob GROWTH true");

        server.changes = false;
        assertThat(check.modifyBlock(player, block, data, Change.ITEM_USE))
            .isEqualTo(denied(action, "a plugin cancelled the place event"));
        assertThat(check.modifyBlock(player, block, data, Change.GROWTH))
            .isEqualTo(denied(action, "a plugin cancelled the growth"));
        assertThat(check.modifyBlock(mob, block, data, Change.ITEM_USE))
            .isEqualTo(denied(action, "a plugin cancelled the block change"));
    }

    @Test
    void aPlayerWhoseGameModeForbidsBuildingNeitherPlacesNorChanges() {
        server.blockFacts = facts(true, true, false, true, false, false, true);
        String reason = "the player cannot build in this game mode";

        assertThat(check.placeBlock(player, block, data)).isEqualTo(denied(Action.PLACE_BLOCK, reason));
        for (Change change : Change.values()) {
            assertThat(check.modifyBlock(player, block, data, change)).isEqualTo(denied(Action.MODIFY_BLOCK, reason));
        }
        assertThat(regions.asked).isEmpty();
        assertThat(server.calls).containsOnly("block player");
    }

    @Test
    void aMobNeitherPlacesNorChangesWhileMobGriefingIsOff() {
        server.blockFacts = facts(true, true, false, true, false, true, false);
        String reason = "mob griefing is off in this world";

        assertThat(check.placeBlock(mob, block, data)).isEqualTo(denied(Action.PLACE_BLOCK, reason));
        for (Change change : Change.values()) {
            assertThat(check.modifyBlock(mob, block, data, change)).isEqualTo(denied(Action.MODIFY_BLOCK, reason));
        }
        assertThat(check.placeBlock(player, block, data)).isEqualTo(Decision.allow(Action.PLACE_BLOCK));
        assertThat(regions.asked).containsExactly("build player");
    }

    @Test
    void aRelationCheckThatThrowsDeniesIsReportedOnceAndCounted() {
        relations = (actor, target) -> {
            throw new IllegalStateException("broken provider");
        };

        assertThat(check.allows(Action.APPLY_EFFECT, player, other))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.RELATION_FAILED));
        assertThat(check.ignite(player, other, 40))
            .isEqualTo(denied(Action.APPLY_EFFECT, ProtectionCheck.RELATION_FAILED));
        relations = (actor, target) -> {
            throw new NoClassDefFoundError("so/alaz/Party");
        };
        assertThat(check.allows(Action.MOVE_ENTITY, player, mob))
            .isEqualTo(denied(Action.MOVE_ENTITY, ProtectionCheck.RELATION_FAILED));

        assertThat(errors).containsExactly("protection.relations");
        assertThat(line("Relation check failures")).isEqualTo("3");
        assertThat(server.probes).isZero();
        assertThat(regions.asked).isEmpty();
        assertThat(server.calls).doesNotContain("ignite other 40");
    }

    @Test
    void spawnProtectionReachesThePlaceEventAndStopsGrowth() {
        server.blockFacts = facts(true, true, true, true, false, true, true);

        assertThat(check.placeBlock(player, block, data)).isEqualTo(Decision.allow(Action.PLACE_BLOCK));
        assertThat(check.modifyBlock(player, block, data, Change.ITEM_USE)).isEqualTo(
            Decision.allow(Action.MODIFY_BLOCK));
        assertThat(server.calls).containsSubsequence("place player false", "modify player ITEM_USE false");
        assertThat(check.modifyBlock(player, block, data, Change.GROWTH))
            .isEqualTo(denied(Action.MODIFY_BLOCK, "the block is under spawn protection"));
    }

    @Test
    void aPlaceEventLeftUnbuildableWithoutACancelIsARefusalForSpawnProtection() {
        server.blockFacts = facts(true, true, true, true, false, true, true);
        server.outcome = ProtectionServer.Outcome.NOT_BUILDABLE;

        assertThat(check.placeBlock(player, block, data))
            .isEqualTo(denied(Action.PLACE_BLOCK, Protection.SPAWN_PROTECTED));
        assertThat(check.modifyBlock(player, block, data, Change.ITEM_USE))
            .isEqualTo(denied(Action.MODIFY_BLOCK, Protection.SPAWN_PROTECTED));
        assertThat(server.calls).containsSubsequence("place player false", "modify player ITEM_USE false");

        server.outcome = ProtectionServer.Outcome.CANCELLED;
        assertThat(check.placeBlock(player, block, data))
            .isEqualTo(denied(Action.PLACE_BLOCK, Protection.PLACE_CANCELLED));
        assertThat(check.modifyBlock(player, block, data, Change.ITEM_USE))
            .isEqualTo(denied(Action.MODIFY_BLOCK, Protection.PLACE_CANCELLED));
        assertThat(line("place_block")).isEqualTo("allowed 0, denied 2, dealt nothing 0");
    }

    @Test
    void aPlaceEventAPluginCancelsOrMakesUnbuildableIsCancelledAwayFromSpawn() {
        server.blockFacts = facts(true, false);
        server.outcome = ProtectionServer.Outcome.CANCELLED;

        assertThat(check.placeBlock(player, block, data))
            .isEqualTo(denied(Action.PLACE_BLOCK, Protection.PLACE_CANCELLED));
        assertThat(check.modifyBlock(player, block, data, Change.ITEM_USE))
            .isEqualTo(denied(Action.MODIFY_BLOCK, Protection.PLACE_CANCELLED));
        assertThat(check.modifyBlock(player, block, data, Change.GROWTH))
            .isEqualTo(denied(Action.MODIFY_BLOCK, Protection.GROWTH_CANCELLED));
        assertThat(check.placeBlock(mob, block, data))
            .isEqualTo(denied(Action.PLACE_BLOCK, "a plugin cancelled the block change"));
        assertThat(server.calls).containsSubsequence("place player true", "modify player ITEM_USE true",
            "modify player GROWTH true", "place mob true");
    }

    @Test
    void aUseReachesTheServerAndWithoutOneTheServerNamesItsDefaults() {
        server.blockFacts = facts(true, false);
        Protection.Use seed = new Protection.Use(mock(ItemStack.class), EquipmentSlot.OFF_HAND, mock(Block.class));
        Protection.Use hoe = new Protection.Use(mock(ItemStack.class), EquipmentSlot.HAND, block);

        assertThat(check.placeBlock(player, block, data, seed)).isEqualTo(Decision.allow(Action.PLACE_BLOCK));
        assertThat(check.modifyBlock(player, block, data, Change.ITEM_USE, hoe))
            .isEqualTo(Decision.allow(Action.MODIFY_BLOCK));
        assertThat(check.placeBlock(player, block, data)).isEqualTo(Decision.allow(Action.PLACE_BLOCK));
        assertThat(check.modifyBlock(player, block, data, Change.ITEM_USE))
            .isEqualTo(Decision.allow(Action.MODIFY_BLOCK));
        assertThat(check.modifyBlock(player, block, data, Change.GROWTH))
            .isEqualTo(Decision.allow(Action.MODIFY_BLOCK));

        assertThat(server.uses).containsExactly(seed, hoe, null, null, null);
    }

    @Test
    void aUseNeedsEveryPart() {
        ItemStack item = mock(ItemStack.class);

        assertThatNullPointerException().isThrownBy(() -> new Protection.Use(null, EquipmentSlot.HAND, block))
            .withMessage("item");
        assertThatNullPointerException().isThrownBy(() -> new Protection.Use(item, null, block))
            .withMessage("hand");
        assertThatNullPointerException().isThrownBy(() -> new Protection.Use(item, EquipmentSlot.HAND, null))
            .withMessage("against");
    }

    @Test
    void theReasonsOfAPlaceAGrowthAndSpawnProtectionAreTheWordsExplainShows() {
        assertThat(Protection.PLACE_CANCELLED).isEqualTo("a plugin cancelled the place event");
        assertThat(Protection.GROWTH_CANCELLED).isEqualTo("a plugin cancelled the growth");
        assertThat(Protection.SPAWN_PROTECTED).isEqualTo("the block is under spawn protection");
    }

    @Test
    void aPlayerIsAskedAboutBuildingAndAnyRegionStopsAMob() {
        server.blockFacts = facts(true, false);
        regions.build = RegionSource.Answer.DENY;
        assertThat(check.placeBlock(player, block, data))
            .isEqualTo(denied(Action.PLACE_BLOCK, "WorldGuard denies building here"));
        regions.build = RegionSource.Answer.FAILED;
        assertThat(check.modifyBlock(player, block, data, Change.GROWTH))
            .isEqualTo(denied(Action.MODIFY_BLOCK, "WorldGuard failed, so it is denied"));
        assertThat(server.calls).noneMatch(call -> call.startsWith("place") || call.startsWith("modify"));

        regions.build = RegionSource.Answer.ALLOW;
        assertThat(check.placeBlock(player, block, data).allowed()).isTrue();
        regions.build = RegionSource.Answer.ABSTAIN;
        assertThat(check.placeBlock(player, block, data).allowed()).isTrue();

        regions.here = List.of("spawn");
        assertThat(check.placeBlock(mob, block, data))
            .isEqualTo(denied(Action.PLACE_BLOCK, "only a player is asked about building inside a region"));
        regions.here = null;
        assertThat(check.placeBlock(mob, block, data))
            .isEqualTo(denied(Action.PLACE_BLOCK, "WorldGuard failed, so it is denied"));
        regions.here = List.of();
        assertThat(check.placeBlock(mob, block, data).allowed()).isTrue();
        assertThat(regions.asked).containsExactly("build player", "build player", "build player", "build player",
            "regions", "regions", "regions");
    }

    @Test
    void aBlockOrActorAnotherThreadOwnsIsNotChanged() {
        server.blockOwned = false;
        assertThat(check.placeBlock(player, block, data)).isEqualTo(denied(Action.PLACE_BLOCK, ProtectionCheck.THREAD));
        server.blockOwned = true;
        server.foreign.add(player);
        assertThat(check.modifyBlock(player, block, data, Change.ITEM_USE))
            .isEqualTo(denied(Action.MODIFY_BLOCK, ProtectionCheck.THREAD));
        assertThat(check.breakBlock(player, block)).isEqualTo(denied(Action.BREAK_BLOCK, ProtectionCheck.THREAD));
        assertThat(server.calls).isEmpty();
    }

    @Test
    void aSpawnPassesTheThreadAndRegionRulesAndTheSpawnEvent() {
        Location place = new Location(null, 0, 64, 0);
        Consumer<LivingEntity> setup = entity -> { };
        server.placeOwned = false;
        assertThat(check.spawn(player, place, LivingEntity.class, setup))
            .isEqualTo(new Protection.Spawned<>(denied(Action.SPAWN_ENTITY, ProtectionCheck.THREAD), null));
        server.placeOwned = true;
        regions.build = RegionSource.Answer.DENY;
        assertThat(check.spawn(player, place, LivingEntity.class, setup).decision())
            .isEqualTo(denied(Action.SPAWN_ENTITY, "WorldGuard denies building here"));
        regions.build = RegionSource.Answer.ABSTAIN;
        regions.here = List.of("arena");
        assertThat(check.spawn(mob, place, LivingEntity.class, setup).decision().outcome())
            .isEqualTo(Outcome.DENIED);
        regions.here = List.of();

        assertThat(check.spawn(player, place, LivingEntity.class, setup))
            .isEqualTo(new Protection.Spawned<>(denied(Action.SPAWN_ENTITY, "a plugin cancelled the spawn"), null));
        server.spawned = mob;
        assertThat(check.spawn(player, place, LivingEntity.class, setup))
            .isEqualTo(new Protection.Spawned<>(Decision.allow(Action.SPAWN_ENTITY), mob));
        assertThat(server.calls).containsExactly("spawn", "spawn");
    }

    @Test
    void flightIsAllowedInTheGivenWorldsAndRegions() {
        Location place = new Location(null, 0, 64, 0);
        Action action = Action.ALLOW_FLIGHT;
        Protection.FlightArea area = new Protection.FlightArea(WorldMatcher.of(List.of("sky*")), List.of("Island"));

        assertThat(check.allowsFlight(mob, place, area)).isEqualTo(denied(action, "only a player flies"));
        server.foreign.add(player);
        assertThat(check.allowsFlight(player, place, area)).isEqualTo(denied(action, ProtectionCheck.THREAD));
        server.foreign.clear();
        server.world = "skyblock";
        assertThat(check.allowsFlight(player, place, area)).isEqualTo(Decision.allow(action));
        assertThat(regions.asked).isEmpty();

        server.world = "world";
        regions.here = List.of("spawn", "ısland");
        assertThat(check.allowsFlight(player, place, area)).isEqualTo(Decision.allow(action));
        regions.here = List.of("ISLAND");
        assertThat(check.allowsFlight(player, place, area)).isEqualTo(Decision.allow(action));
        regions.here = List.of("spawn");
        assertThat(check.allowsFlight(player, place, area))
            .isEqualTo(denied(action, "flight is not allowed in the world world or the regions here"));
        regions.here = null;
        assertThat(check.allowsFlight(player, place, area))
            .isEqualTo(denied(action, "WorldGuard failed, so it is denied"));
        assertThat(check.allowsFlight(player, place, new Protection.FlightArea(null, List.of())))
            .isEqualTo(denied(action, "flight is not allowed in the world world or the regions here"));
    }

    @Test
    void aFlightRegionWithAWorldCountsOnlyInThatWorld() {
        Location place = new Location(null, 0, 64, 0);
        Action action = Action.ALLOW_FLIGHT;
        Protection.FlightArea area = new Protection.FlightArea(null, List.of("Lobby:spawn"));
        regions.here = List.of("SPAWN");

        server.world = "lobby";
        assertThat(check.allowsFlight(player, place, area)).isEqualTo(Decision.allow(action));
        server.world = "world";
        assertThat(check.allowsFlight(player, place, area))
            .isEqualTo(denied(action, "flight is not allowed in the world world or the regions here"));
        assertThat(ProtectionCheck.names("spawn", "nether", "Spawn")).isTrue();
        assertThat(ProtectionCheck.names("world:spawn", "WORLD", "spawn")).isTrue();
        assertThat(ProtectionCheck.names("world:spawn", "world_nether", "spawn")).isFalse();
        assertThat(ProtectionCheck.names("world:", "world", "spawn")).isFalse();
    }

    @Test
    void theDiagnosticsLinesNameTheStateTheCheckAndTheCounters() {
        server.probeAnswer = false;
        check.allows(Action.APPLY_EFFECT, player, other);
        check.allows(Action.MOVE_ENTITY, player, player);

        assertThat(lines()).containsExactly("Regions: WorldGuard on", "Region check failures: 0",
            "Relation check failures: 0", "Unhooked PvP check: probe",
            "Damage listeners at HIGH: WorldGuard before Glintwork", "Probe pairs held: 1",
            "break_block: allowed 0, denied 0, dealt nothing 0",
            "place_block: allowed 0, denied 0, dealt nothing 0", "modify_block: allowed 0, denied 0, dealt nothing 0",
            "damage_entity: allowed 0, denied 0, dealt nothing 0", "apply_effect: allowed 0, denied 1, dealt nothing 0",
            "move_entity: allowed 1, denied 0, dealt nothing 0", "spawn_entity: allowed 0, denied 0, dealt nothing 0",
            "allow_flight: allowed 0, denied 0, dealt nothing 0");

        settings = new ProtectionSettings(Fallback.ALLOW);
        regions.failures = 3;
        regions.last = "IllegalStateException at 2026-12-17T10:00:00Z";
        server.listeners = List.of("Glintwork", "WorldGuard");
        assertThat(check.allowIgnoresRegions()).isTrue();
        assertThat(lines()).contains("Region check failures: 3, last IllegalStateException at 2026-12-17T10:00:00Z",
            "Unhooked PvP check: allow (WorldGuard pvp flags are not read)",
            "Damage listeners at HIGH: Glintwork before WorldGuard");

        regions.status = new HookStatus("WorldGuard", HookState.NOT_INSTALLED, null, null);
        assertThat(check.allowIgnoresRegions()).isFalse();
        assertThat(lines()).contains("Regions: WorldGuard not installed", "Unhooked PvP check: allow");
        settings = new ProtectionSettings(Fallback.DENY);
        regions.status = new HookStatus("WorldGuard", HookState.ON, "7.0.13", null);
        assertThat(check.allowIgnoresRegions()).isFalse();
    }

    private List<String> lines() {
        return check.lines().stream().map(DiagnosticReport.Line::plain).toList();
    }

    private String line(String label) {
        return check.lines().stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow().value();
    }

    /** A server that writes down what it was asked and answers what a test set. */
    private static final class ScriptedServer implements ProtectionServer {

        final List<String> calls = new ArrayList<>();
        final Set<Entity> foreign = new HashSet<>();
        final Set<LivingEntity> gone = new HashSet<>();
        final Set<LivingEntity> inNoPvpRegion = new HashSet<>();
        final List<String> probed = new ArrayList<>();
        boolean blockOwned = true;
        boolean loaded = true;
        boolean placeOwned = true;
        VanillaRules.Facts facts = VanillaRules.Facts.clear("world");
        boolean probeAnswer = true;
        @Nullable RuntimeException probeFailure;
        @Nullable Runnable duringProbe;
        int probes;
        Dealt dealt = Dealt.DEALT;
        @Nullable Runnable duringDamage;
        boolean igniteAnswer = true;
        BlockFacts blockFacts = ProtectionCheckTest.facts(true, false);
        boolean changes = true;
        ProtectionServer.@Nullable Outcome outcome;
        final List<Protection.@Nullable Use> uses = new ArrayList<>();
        @Nullable LivingEntity spawned;
        String world = "world";
        List<String> listeners = List.of("WorldGuard", "Other", "Glintwork");

        @Override
        public boolean owned(Entity entity) {
            return !foreign.contains(entity);
        }

        @Override
        public boolean owned(Block block) {
            return blockOwned;
        }

        @Override
        public boolean owned(Location place) {
            return placeOwned;
        }

        @Override
        public boolean loaded(Block block) {
            return loaded;
        }

        @Override
        public boolean gone(LivingEntity entity) {
            return gone.contains(entity);
        }

        @Override
        public VanillaRules.Facts facts(LivingEntity actor, LivingEntity target) {
            calls.add("facts " + target.getName());
            return facts;
        }

        @Override
        public boolean probe(LivingEntity actor, LivingEntity target) {
            probes++;
            probed.add(actor.getName() + " hits " + target.getName());
            if (duringProbe != null) {
                duringProbe.run();
            }
            if (probeFailure != null) {
                throw probeFailure;
            }
            return probeAnswer && !inNoPvpRegion.contains(actor) && !inNoPvpRegion.contains(target);
        }

        @Override
        public Dealt damage(LivingEntity actor, LivingEntity target, double amount, @Nullable Location from) {
            calls.add("damage " + target.getName() + " " + amount + (from == null ? "" : " from " + from.getX()));
            if (duringDamage != null) {
                duringDamage.run();
            }
            return dealt;
        }

        @Override
        public boolean ignite(LivingEntity actor, LivingEntity target, int ticks) {
            calls.add("ignite " + target.getName() + " " + ticks);
            return igniteAnswer;
        }

        @Override
        public BlockFacts block(Block block, @Nullable Player player) {
            calls.add("block " + (player == null ? "nobody" : player.getName()));
            return blockFacts;
        }

        @Override
        public boolean breakBlock(Player player, Block block) {
            calls.add("break " + player.getName());
            return changes;
        }

        @Override
        public ProtectionServer.Outcome placeBlock(LivingEntity actor, Block block, BlockData data,
                                                   Protection.@Nullable Use use, boolean canBuild) {
            calls.add("place " + actor.getName() + " " + canBuild);
            uses.add(use);
            return changed();
        }

        @Override
        public ProtectionServer.Outcome modifyBlock(LivingEntity actor, Block block, BlockData data, Change change,
                                                    Protection.@Nullable Use use, boolean canBuild) {
            calls.add("modify " + actor.getName() + " " + change + " " + canBuild);
            uses.add(use);
            return changed();
        }

        /** The outcome a test set, or a change that stood or was cancelled as {@link #changes} says. */
        private ProtectionServer.Outcome changed() {
            if (outcome != null) {
                return outcome;
            }
            return changes ? ProtectionServer.Outcome.CHANGED : ProtectionServer.Outcome.CANCELLED;
        }

        @Override
        public <T extends LivingEntity> @Nullable T spawn(Location place, Class<T> type, Consumer<? super T> setup) {
            calls.add("spawn");
            return spawned == null ? null : type.cast(spawned);
        }

        @Override
        public String worldName(Location place) {
            return world;
        }

        @Override
        public List<String> damageListenersAtHigh() {
            return listeners;
        }
    }

    /** A region plugin that writes down what it was asked and answers what a test set. */
    private static final class ScriptedRegions implements RegionSource {

        final List<String> asked = new ArrayList<>();
        HookStatus status = new HookStatus("WorldGuard", HookState.ON, "7.0.13", null);
        Answer build = Answer.ABSTAIN;
        Answer pvp = Answer.ABSTAIN;
        @Nullable List<String> here = List.of();
        long failures;
        @Nullable String last;

        @Override
        public String name() {
            return "WorldGuard";
        }

        @Override
        public HookStatus status() {
            return status;
        }

        @Override
        public long failures() {
            return failures;
        }

        @Override
        public @Nullable String lastFailure() {
            return last;
        }

        @Override
        public Answer build(Player player, Location place) {
            asked.add("build " + player.getName());
            return build;
        }

        @Override
        public Answer pvp(LivingEntity actor, LivingEntity target) {
            asked.add("pvp " + target.getName());
            return pvp;
        }

        @Override
        public @Nullable List<String> regionsAt(Location place) {
            asked.add("regions");
            return here;
        }
    }
}
