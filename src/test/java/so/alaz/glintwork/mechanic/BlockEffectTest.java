package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Execution;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.config.StrictYaml;

class BlockEffectTest {

    private static final String GROUPS = """
        groups:
          pickaxe: {materials: [diamond_pickaxe]}
        block-groups:
          rock: {materials: [stone, granite]}
          soft: {materials: [granite]}
          ores: {materials: [coal_ore, iron_ore]}
          logs: {materials: [oak_log]}
          canopy: {materials: [oak_leaves]}
          mixed_logs: {materials: [oak_log, spruce_log]}
        """;

    private final AtomicReference<ItemGroups> groups = new AtomicReference<>();
    private final FakeWorld world = new FakeWorld();
    private final FakeBreaker breaker = new FakeBreaker(world);
    private final MiningStats stats = new MiningStats();
    private final EngineTypes types = EngineTypes.empty();
    private final Player player = Fakes.player("miner");
    private final Names names;
    /** The questions the gate of {@link #gated} was asked, one line each. */
    private final List<String> asked = new ArrayList<>();

    BlockEffectTest() throws Exception {
        groups.set(ItemGroups.read(StrictYaml.parse(GROUPS, "groups.yml"), "groups.yml", new TestMaterials()));
        names = new Names(List::of, List::of, List::of, List::of, List::of, () -> groups.get().ids(),
            () -> groups.get().blockIds());
        MiningEffects.register(types, names, new BlockEffect.Context(breaker, world, groups::get,
            new MiningLimit(() -> 64, () -> 0L), stats));
    }

    private BlockEffect effect(String id) {
        return (BlockEffect) types.effects().find(id).orElseThrow();
    }

    /**
     * The effect {@code id} of a context whose gate notes each question in {@link #asked}, as {@code player effect
     * enchantment level at mined: blocks}, and answers {@code allow}.
     */
    private BlockEffect gated(String id, boolean allow) {
        EngineTypes own = EngineTypes.empty();
        MiningEffects.register(own, names, new BlockEffect.Context(breaker, world, groups::get,
            new MiningLimit(() -> 64, () -> 0L), stats, (miner, mined, activation, effect, plan) -> {
                asked.add(miner.getName() + " " + effect + " " + activation.enchantment() + " " + activation.level()
                    + " at " + FakeWorld.pos(mined) + ": " + plan.blocks().stream().map(Plan.Planned::pos).toList());
                return allow;
            }));
        return (BlockEffect) own.effects().find(id).orElseThrow();
    }

    private Options options(String id, String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        ConfigReader reader = new ConfigReader(yaml, "test.yml", line -> { });
        Options options = effect(id).options().read(reader, "");
        assertThat(reader.problems()).isEmpty();
        return options;
    }

    private Activation activation(LivingEntity actor, int level, Slot slot) {
        Activation activation = new Activation(BuiltInTriggers.BLOCK_MINED, actor, "test", level, slot)
            .set(Keys.BLOCK, FakeWorld.block(0, 64, 0)).set(Keys.FACE, BlockFace.UP);
        return TestActivations.open(activation, new Budget(16, 64));
    }

    private List<String> apply(String id, String options, Activation activation) throws Exception {
        effect(id).apply(activation, options(id, options));
        return TestActivations.notes(activation);
    }

    private List<String> apply(String id, String options, int level) throws Exception {
        return apply(id, options, activation(player, level, Slot.MAIN_HAND));
    }

    /** A player who looks with {@code pitch} and {@code yaw}. */
    private static Player looking(float pitch, float yaw) {
        UUID id = UUID.nameUUIDFromBytes("looker".getBytes(StandardCharsets.UTF_8));
        return (Player) Proxy.newProxyInstance(BlockEffectTest.class.getClassLoader(), new Class<?>[] {Player.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "getUniqueId" -> id;
                case "getName" -> "looker";
                case "getLocation" -> new Location(null, 0, 65, 0, yaw, pitch);
                case "hashCode" -> id.hashCode();
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }

    @Test
    void theEffectsActOnlyUnderBlockMinedAndNeverOnAGeneratedEvent() {
        for (String id : List.of(AreaBreak.ID, VeinBreak.ID, TreeBreak.ID)) {
            BlockEffect effect = effect(id);
            assertThat(effect.triggers()).containsExactly(BuiltInTriggers.BLOCK_MINED);
            assertThat(effect.onGenerated()).isFalse();
            assertThat(effect.description()).isNotBlank();
            assertThat(effect.options().names()).contains("blocks", "exclude", "max-blocks", "durability");
        }
        assertThat(effect(AreaBreak.ID).options().names()).contains("radius", "depth");
        assertThat(effect(VeinBreak.ID).options().names()).contains("depth", "match");
        assertThat(effect(TreeBreak.ID).options().names()).contains("through", "match");
    }

    @Test
    void anAreaBreaksTheBoxOfItsLevel() throws Exception {
        world.fill(new Pos(-2, 60, -2), new Pos(2, 64, 2), "stone");

        assertThat(apply(AreaBreak.ID, "blocks: rock", 1)).containsExactly("area_break broke 8 of 8 more blocks.");
        world.fill(new Pos(-2, 60, -2), new Pos(2, 64, 2), "stone");
        assertThat(apply(AreaBreak.ID, "blocks: rock", 2)).containsExactly("area_break broke 17 of 17 more blocks.");
        assertThat(world.type(new Pos(0, 63, 0))).isEqualTo("air");
        assertThat(world.type(new Pos(0, 62, 0))).isEqualTo("stone");
        assertThat(stats.lines()).anySatisfy(line -> assertThat(line.toString()).contains("25 of 25 broken"));
    }

    @Test
    void anAreaStopsAtMaxBlocksAndLeavesTheExcludedGroup() throws Exception {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "stone");
        world.set(new Pos(1, 64, 0), "granite");

        assertThat(apply(AreaBreak.ID, "blocks: rock\nexclude: [soft]\nmax-blocks: 4", 1)).containsExactly(
            "area_break broke 3 of 3 more blocks.", "The plan reached max-blocks, 4.");
        assertThat(world.type(new Pos(1, 64, 0))).isEqualTo("granite");
    }

    @Test
    void anAreaWithoutTheDugFaceUsesWhereThePlayerLooks() throws Exception {
        world.fill(new Pos(-1, 63, -1), new Pos(1, 65, 1), "stone");
        Player looker = looking(0, 0);
        Activation activation = TestActivations.open(new Activation(BuiltInTriggers.BLOCK_MINED, looker, "test", 1,
            Slot.MAIN_HAND).set(Keys.BLOCK, FakeWorld.block(0, 64, 0)), new Budget(16, 64));

        apply(AreaBreak.ID, "blocks: rock\nradius: 1", activation);

        assertThat(breaker.broken).hasSize(8).allSatisfy(pos -> assertThat(pos.z()).isZero());
    }

    @Test
    void aVeinBreaksTheConnectedOresOfItsGroupOrOfTheMinedType() throws Exception {
        world.set(new Pos(0, 64, 0), "coal_ore");
        world.fill(new Pos(1, 64, 0), new Pos(3, 64, 0), "coal_ore");
        world.set(new Pos(0, 65, 0), "iron_ore");

        assertThat(apply(VeinBreak.ID, "blocks: ores\nmatch: type", 2))
            .containsExactly("vein_break broke 2 of 2 more blocks.");
        assertThat(world.type(new Pos(0, 65, 0))).isEqualTo("iron_ore");
        world.fill(new Pos(1, 64, 0), new Pos(3, 64, 0), "coal_ore");
        assertThat(apply(VeinBreak.ID, "blocks: ores", 1)).containsExactly("vein_break broke 2 of 2 more blocks.");
    }

    @Test
    void aTreeFallsOnlyUnderItsCanopy() throws Exception {
        world.fill(new Pos(0, 64, 0), new Pos(0, 68, 0), "oak_log");
        world.set(new Pos(0, 69, 0), "oak_leaves");
        world.fill(new Pos(5, 64, 0), new Pos(5, 68, 0), "oak_log");
        world.set(new Pos(6, 68, 0), "oak_leaves");

        assertThat(apply(TreeBreak.ID, "blocks: logs\nthrough: canopy", 1))
            .containsExactly("tree_break broke 4 of 4 more blocks.");

        Activation cabin = activation(player, 1, Slot.MAIN_HAND).set(Keys.BLOCK, FakeWorld.block(5, 64, 0));
        assertThat(apply(TreeBreak.ID, "blocks: logs\nthrough: canopy", cabin)).containsExactly(
            "No log above the mined one has a natural canopy on top of it, so the logs are taken for a build and"
                + " only the mined log broke.");
        assertThat(world.type(new Pos(5, 65, 0))).isEqualTo("oak_log");
    }

    @Test
    void aTreeOfMatchTypeLeavesTheLogsOfAnotherKind() throws Exception {
        world.fill(new Pos(0, 64, 0), new Pos(0, 68, 0), "oak_log");
        world.set(new Pos(0, 69, 0), "oak_leaves");
        world.fill(new Pos(1, 66, -1), new Pos(3, 66, 1), "spruce_log");

        assertThat(apply(TreeBreak.ID, "blocks: mixed_logs\nthrough: canopy\nmatch: type", 2))
            .containsExactly("tree_break broke 4 of 4 more blocks.");
        assertThat(breaker.broken).containsExactly(new Pos(0, 65, 0), new Pos(0, 66, 0), new Pos(0, 67, 0),
            new Pos(0, 68, 0));

        world.fill(new Pos(0, 65, 0), new Pos(0, 68, 0), "oak_log");
        assertThat(apply(TreeBreak.ID, "blocks: mixed_logs\nthrough: canopy", 3))
            .containsExactly("tree_break broke 13 of 13 more blocks.");
        assertThat(world.type(new Pos(3, 66, 1))).isEqualTo("air");
    }

    @Test
    void anEffectThatCannotRunSaysWhy() throws Exception {
        world.set(new Pos(0, 64, 0), "stone");
        Activation[] inner = new Activation[1];
        Execution.run(new Execution.Frame("other", 1, new Budget(1, 1)), () -> {
            inner[0] = activation(player, 1, Slot.MAIN_HAND);
            effect(AreaBreak.ID).apply(inner[0], Options.NONE);
        });

        assertThat(TestActivations.notes(inner[0]))
            .containsExactly("area_break does not run on a break an enchantment caused.");
        assertThat(apply(AreaBreak.ID, "blocks: rock", activation(player, 1, Slot.OFF_HAND)))
            .containsExactly("area_break works only with the tool in the main hand.");
        assertThat(apply(AreaBreak.ID, "blocks: rock", activation(Fakes.living("mob"), 1, Slot.MAIN_HAND)))
            .containsExactly("area_break works only with the tool in the main hand.");
        Activation blockless = TestActivations.open(new Activation(BuiltInTriggers.BLOCK_MINED, player, "test", 1,
            Slot.MAIN_HAND), new Budget(16, 64));
        assertThat(apply(AreaBreak.ID, "blocks: rock", blockless)).isEmpty();
        assertThat(apply(VeinBreak.ID, "blocks: ores", 1))
            .containsExactly("The mined block stone is not in the block group ores, so nothing more broke.");
        assertThat(apply(AreaBreak.ID, "blocks: rock\nexclude: [rock]", 1))
            .containsExactly("The mined block stone is excluded, so nothing more broke.");
        assertThat(breaker.broken).isEmpty();
    }

    @Test
    void aBlockGroupGoneAfterAReloadBreaksNothingMore() throws Exception {
        world.set(new Pos(0, 64, 0), "oak_log");
        Options area = options(AreaBreak.ID, "blocks: rock");
        Options tree = options(TreeBreak.ID, "blocks: logs\nthrough: canopy");
        groups.set(ItemGroups.read(StrictYaml.parse(GROUPS.replace("  rock: {materials: [stone, granite]}\n", "")
            .replace("  canopy: {materials: [oak_leaves]}\n", ""), "groups.yml"), "groups.yml", new TestMaterials()));

        Activation first = activation(player, 1, Slot.MAIN_HAND);
        effect(AreaBreak.ID).apply(first, area);
        Activation second = activation(player, 1, Slot.MAIN_HAND);
        effect(TreeBreak.ID).apply(second, tree);

        assertThat(TestActivations.notes(first))
            .containsExactly("The block group rock no longer exists, so nothing more broke.");
        assertThat(TestActivations.notes(second))
            .containsExactly("The block group canopy no longer exists, so nothing more broke.");
    }

    @Test
    void theNotesSayWhatWasLeftAndWhyTheRunStopped() {
        BlockEffect effect = effect(AreaBreak.ID);
        Plan plan = new Plan(List.of(), Map.of(Skip.BLOCK_ENTITY, 1, Skip.SUPPORTS_BLOCK_ENTITY, 2,
            Skip.HOLDS_HANGING, 5, Skip.UNBREAKABLE, 3, Skip.WRONG_TOOL, 4), 2, 1, false, true, false,
            new Pos(0, 64, 0), true, false);

        assertThat(effect.notes(plan, new MultiBreak.Result(1, 0, 2, "WorldGuard denies building here", 1, 1, 1,
            MultiBreak.Stop.CANCELLED), 9)).containsExactly(
                "area_break broke 0 of 1 more block.",
                "Protection stopped 2 of them; the first: WorldGuard denies building here.",
                "The break of one of them was refused (" + Protection.BREAK_CANCELLED
                    + "), so the rest was left.",
                "1 changed before its turn and was left.",
                "1 lay beyond a block that did not break and was left.",
                "Left in place: 1 holding a block entity, 2 next to a block entity, 5 holding up an item frame or"
                    + " painting, 3 that cannot be broken, 4 the tool cannot harvest.",
                "2 chunks were not loaded and 1 chunk belongs to another region, so the blocks there were left.",
                "The search stopped after 4096 blocks read.");
        Plan quiet = new Plan(List.of(), Map.of(), 1, 2, false, false, false, new Pos(0, 64, 0), false, false);
        assertThat(effect.notes(quiet, new MultiBreak.Result(0, 0, 0, "", 0, 2, 3, MultiBreak.Stop.PLAYER_LIMIT),
            9)).containsExactly("2 changed before their turn and were left.",
                "3 lay beyond a block that did not break and were left.",
                "1 chunk was not loaded and 2 chunks belong to another region, so the blocks there were left.",
                "The player's mining limit for this moment ran out, so the rest was left.");
        assertThat(effect.notes(quiet, new MultiBreak.Result(0, 0, 0, "", 0, 0, 0, MultiBreak.Stop.TOOL_WORN), 9))
            .endsWith("It stopped so the tool keeps the durability to break the mined block.");
        assertThat(effect.notes(quiet, new MultiBreak.Result(0, 0, 0, "", 0, 0, 0, MultiBreak.Stop.TOOL_GONE), 9))
            .endsWith("It stopped because the enchanted tool left the main hand, changed or broke.");
        assertThat(effect.notes(new Plan(List.of(), Map.of(), 0, 0, false, false, false, new Pos(0, 64, 0), true,
            false), new MultiBreak.Result(0, 0, 0, "", 0, 0, 0, MultiBreak.Stop.BUDGET), 9)).isEmpty();
        MultiBreak.Result none = new MultiBreak.Result(0, 0, 0, "", 0, 0, 0, MultiBreak.Stop.NONE);
        assertThat(effect.notes(new Plan(List.of(), Map.of(Skip.HOLDS_HANGING, 1), 0, 0, false, false, false,
            new Pos(0, 64, 0), false, false), none, 9))
            .containsExactly("Left in place: 1 holding up an item frame or painting.");
        assertThat(effect.notes(new Plan(List.of(), Map.of(), 0, 0, false, false, true, new Pos(0, 64, 0), true,
            false), none, 9)).containsExactly("No log above the mined one has a natural canopy on top of it, so the"
                + " logs are taken for a build and only the mined log broke.");
        assertThat(effect.notes(new Plan(List.of(), Map.of(), 0, 0, false, true, true, new Pos(0, 64, 0), true,
            false), none, 9)).containsExactly("The search stopped after 4096 blocks read.",
                "No log above the mined one with a natural canopy on top of it was found before the search stopped,"
                    + " so only the mined log broke.");
    }

    @Test
    void theStatsCountEveryRun() {
        Plan plan = new Plan(List.of(), Map.of(Skip.WRONG_TOOL, 2), 1, 1, false, false, false, new Pos(0, 64, 0),
            true, false);
        stats.record(plan, new MultiBreak.Result(5, 3, 1, "x", 1, 0, 2, MultiBreak.Stop.CANCELLED));
        stats.record(plan, new MultiBreak.Result(2, 1, 0, "", 0, 1, 1, MultiBreak.Stop.TOOL_WORN));

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(
            new so.alaz.taffy.platform.DiagnosticReport.Line("Runs", "2").toString(),
            new so.alaz.taffy.platform.DiagnosticReport.Line("Blocks", "4 of 7 broken").toString(),
            new so.alaz.taffy.platform.DiagnosticReport.Line("Refused", "1 by protection, 1 cancelled by a plugin")
                .toString(),
            new so.alaz.taffy.platform.DiagnosticReport.Line("Changed before their turn", "1").toString(),
            new so.alaz.taffy.platform.DiagnosticReport.Line("Beyond a block that did not break", "3").toString(),
            new so.alaz.taffy.platform.DiagnosticReport.Line("Left", "4").toString(),
            new so.alaz.taffy.platform.DiagnosticReport.Line("Chunks passed over", "4").toString(),
            new so.alaz.taffy.platform.DiagnosticReport.Line("Stops", "budget 0, player limit 0, tool 1, cancelled 1")
                .toString());
    }

    @Test
    void aCancelledMassBreakBreaksNoMoreBlocksAndGivesTheCooldownBack() throws Exception {
        world.fill(new Pos(-2, 60, -2), new Pos(2, 64, 2), "stone");
        BlockEffect area = gated(AreaBreak.ID, false);
        Options options = options(AreaBreak.ID, "blocks: rock");
        Activation activation = activation(player, 1, Slot.MAIN_HAND);
        Hand.State tool = world.hand.state;

        boolean unchanged = TestActivations.unchanged(activation, () -> area.apply(activation, options));

        assertThat(unchanged).isTrue();
        assertThat(asked).hasSize(1);
        assertThat(asked.getFirst()).startsWith("miner area_break test 1 at " + new Pos(0, 64, 0) + ": [")
            .contains(new Pos(1, 64, 0).toString());
        assertThat(breaker.broken).isEmpty();
        assertThat(world.type(new Pos(1, 64, 0))).isEqualTo("stone");
        assertThat(world.hand.state).isEqualTo(tool);
        assertThat(world.hand.reads).isZero();
        assertThat(activation.budget().exhausted()).isFalse();
        assertThat(TestActivations.notes(activation))
            .containsExactly("A plugin stopped the extra blocks of area_break.");
        assertThat(stats.lines().getFirst().toString())
            .isEqualTo(new so.alaz.taffy.platform.DiagnosticReport.Line("Runs", "0").toString());
    }

    @Test
    void aPlanWithoutBlocksAsksNothing() throws Exception {
        world.set(new Pos(0, 64, 0), "stone");
        BlockEffect refusing = gated(AreaBreak.ID, false);
        Options rock = options(AreaBreak.ID, "blocks: rock");
        Activation alone = activation(player, 1, Slot.MAIN_HAND);

        boolean unchanged = TestActivations.unchanged(alone, () -> refusing.apply(alone, rock));

        assertThat(asked).isEmpty();
        assertThat(unchanged).isFalse();
        assertThat(TestActivations.notes(alone)).isEmpty();
        assertThat(stats.lines().getFirst().toString())
            .isEqualTo(new so.alaz.taffy.platform.DiagnosticReport.Line("Runs", "1").toString());

        world.set(new Pos(0, 64, 0), "coal_ore");
        world.fill(new Pos(1, 64, 0), new Pos(3, 64, 0), "coal_ore");
        gated(VeinBreak.ID, true).apply(activation(player, 1, Slot.MAIN_HAND), options(VeinBreak.ID, "blocks: ores"));

        assertThat(breaker.broken).isNotEmpty();
        assertThat(asked).containsExactly("miner vein_break test 1 at " + new Pos(0, 64, 0) + ": " + breaker.broken);
    }

    @Test
    void theContextWithoutAGateLetsEveryPlanBreak() throws Exception {
        BlockEffect.Context context = new BlockEffect.Context(breaker, world, groups::get,
            new MiningLimit(() -> 64, () -> 0L), stats);
        world.fill(new Pos(-2, 60, -2), new Pos(2, 64, 2), "stone");

        assertThat(context.gate()).isSameAs(MassBreakGate.OPEN);
        assertThat(MassBreakGate.OPEN.allows(player, FakeWorld.block(0, 64, 0), activation(player, 1, Slot.MAIN_HAND),
            AreaBreak.ID, new Plan(List.of(new Plan.Planned(new Pos(0, 63, 0), "stone")), Map.of(), 0, 0, false, false,
                false, new Pos(0, 64, 0), true, false))).isTrue();
        assertThat(apply(AreaBreak.ID, "blocks: rock", 1)).containsExactly("area_break broke 8 of 8 more blocks.");
        assertThatThrownBy(() -> new BlockEffect.Context(breaker, world, groups::get,
            new MiningLimit(() -> 64, () -> 0L), stats, null)).isInstanceOf(NullPointerException.class)
            .hasMessage("gate");
    }
}
