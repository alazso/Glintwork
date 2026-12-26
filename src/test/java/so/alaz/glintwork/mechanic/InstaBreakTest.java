package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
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
import so.alaz.glintwork.engine.DigBox;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.config.StrictYaml;

class InstaBreakTest {

    private static final String ITEMS = """
        groups:
          pickaxe: {materials: [diamond_pickaxe]}
        """;
    private static final String GROUPS = ITEMS + """
        block-groups:
          glass: {materials: [glass, tinted_glass, white_stained_glass, glass_pane, white_stained_glass_pane]}
          rock: {materials: [stone]}
        """;
    private static final Pos HIT = new Pos(3, 64, 5);

    private final AtomicReference<ItemGroups> groups = new AtomicReference<>();
    private final FakeWorld world = new FakeWorld();
    private final FakeBreaker breaker = new FakeBreaker(world);
    private final MiningLimit limit = new MiningLimit(() -> 1, () -> 0L);
    private final EngineTypes types = EngineTypes.empty();
    private final Player player = Fakes.player("builder");
    private final Budget budget = new Budget(1, 1);

    InstaBreakTest() throws Exception {
        groups.set(read(GROUPS));
        Names names = new Names(List::of, List::of, List::of, List::of, List::of, () -> groups.get().ids(),
            () -> groups.get().blockIds());
        MiningEffects.register(types, names, new BlockEffect.Context(breaker, world, groups::get, limit,
            new MiningStats()));
    }

    private static ItemGroups read(String text) throws Exception {
        return ItemGroups.read(StrictYaml.parse(text, "groups.yml"), "groups.yml", new TestMaterials());
    }

    private Effect effect() {
        return types.effects().find(InstaBreak.ID).orElseThrow();
    }

    private Options options(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        ConfigReader reader = new ConfigReader(yaml, "test.yml", line -> { });
        Options options = effect().options().read(reader, "");
        assertThat(reader.problems()).isEmpty();
        return options;
    }

    private Activation hit(LivingEntity actor, Slot slot, Pos at, DigBox dig) {
        return TestActivations.open(new Activation(BuiltInTriggers.BLOCK_DAMAGE, actor, "glass_breaker", 1, slot)
            .set(Keys.BLOCK, FakeWorld.block(at.x(), at.y(), at.z())).set(Keys.DIG, dig), budget);
    }

    /** Runs the effect on {@code activation} with {@code blocks: glass} and tells whether it changed nothing. */
    private boolean unchanged(Activation activation) throws Exception {
        Options options = options("blocks: glass");
        return TestActivations.unchanged(activation, () -> effect().apply(activation, options));
    }

    @Test
    void theEffectChangesTheHitOfBlockDamageAndNeverRunsOnAGeneratedEvent() {
        Effect effect = effect();

        assertThat(effect.triggers()).containsExactly(BuiltInTriggers.BLOCK_DAMAGE);
        assertThat(effect.stage()).isEqualTo(Effect.Stage.EVENT);
        assertThat(effect.onGenerated()).isFalse();
        assertThat(effect.everyTime()).isFalse();
        assertThat(effect.description()).isEqualTo("Makes the first hit of the holder on a block of the block"
            + " group break it at once, through the server's own break event, so protection plugins decide and the"
            + " block drops and wears the tool as a vanilla break. Works only with the tool in the main hand.");
        assertThat(effect.options().options()).singleElement().satisfies(option -> {
            assertThat(option.name()).isEqualTo("blocks");
            assertThat(option.required()).isTrue();
            assertThat(option.description()).isEqualTo("The block group whose blocks break at the first hit. The"
                + " block hit must be in it.");
        });
    }

    @Test
    void aPaneOfTheOwnGreenhouseBreaksAtTheFirstHitAndTheEffectBreaksNothingItself() throws Exception {
        world.set(HIT, "glass_pane");
        DigBox dig = new DigBox(false);
        Activation activation = hit(player, Slot.MAIN_HAND, HIT, dig);

        assertThat(unchanged(activation)).isFalse();

        assertThat(dig.asked()).isTrue();
        assertThat(TestActivations.notes(activation)).containsExactly("glass_pane breaks at the first hit, if the"
            + " server's break event lets it.");
        assertThat(world.type(HIT)).isEqualTo("glass_pane");
        assertThat(breaker.broken).isEmpty();
        assertThat(world.hand.reads).isZero();
    }

    @Test
    void stainedGlassOverABeaconIsTheOnlyBlockRead() throws Exception {
        Pos beacon = HIT.offset(0, -1, 0);
        world.set(HIT, "white_stained_glass").set(beacon, "beacon");
        world.entities.add(beacon);
        world.fill(HIT.offset(-1, 0, -1), HIT.offset(1, 0, 1), "white_stained_glass");
        DigBox dig = new DigBox(false);

        assertThat(unchanged(hit(player, Slot.MAIN_HAND, HIT, dig))).isFalse();

        assertThat(dig.asked()).isTrue();
        assertThat(world.read).containsExactly(HIT);
        assertThat(world.type(beacon)).isEqualTo("beacon");
        assertThat(breaker.broken).isEmpty();
    }

    @Test
    void tintedGlassBreaksAtTheFirstHitToo() throws Exception {
        world.set(HIT, "tinted_glass");
        DigBox dig = new DigBox(false);

        assertThat(unchanged(hit(player, Slot.MAIN_HAND, HIT, dig))).isFalse();
        assertThat(dig.asked()).isTrue();
    }

    @Test
    void aBlockOutsideTheGroupDigsAtItsOwnSpeed() throws Exception {
        world.set(HIT, "stone");
        DigBox dig = new DigBox(false);
        Activation activation = hit(player, Slot.MAIN_HAND, HIT, dig);

        assertThat(unchanged(activation)).isTrue();

        assertThat(dig.asked()).isFalse();
        assertThat(TestActivations.notes(activation)).containsExactly("stone is not in the block group glass, so the"
            + " hit digs as usual.");
    }

    @Test
    void aBlockThatCannotBeBrokenNeverBreaksAtOnceEvenInTheGroup() throws Exception {
        groups.set(read(ITEMS + "block-groups:\n  glass: {materials: [glass, bedrock]}\n"));
        world.set(HIT, "bedrock");
        world.unbreakable.add(HIT);
        DigBox dig = new DigBox(false);
        Activation activation = hit(player, Slot.MAIN_HAND, HIT, dig);

        assertThat(unchanged(activation)).isTrue();

        assertThat(dig.asked()).isFalse();
        assertThat(TestActivations.notes(activation)).containsExactly("bedrock cannot be broken, so the hit digs as"
            + " usual.");
    }

    @Test
    void aBlockTheToolCannotHarvestDoesNotBreakAtOnceEvenInTheGroup() throws Exception {
        groups.set(read(ITEMS + "block-groups:\n  glass: {materials: [glass, obsidian]}\n"));
        world.set(HIT, "obsidian");
        world.wrongTool.add(HIT);
        DigBox dig = new DigBox(false);
        Activation activation = hit(player, Slot.MAIN_HAND, HIT, dig);

        assertThat(unchanged(activation)).isTrue();

        assertThat(dig.asked()).isFalse();
        assertThat(TestActivations.notes(activation)).containsExactly("The tool cannot harvest obsidian, so the hit"
            + " digs as usual.");
    }

    @Test
    void aBlockInAChunkThisThreadCannotReadIsLeftToTheServer() throws Exception {
        world.set(HIT, "glass");
        world.unowned.add(FakeWorld.chunk(HIT.chunkX(), HIT.chunkZ()));
        DigBox unowned = new DigBox(false);
        Activation other = hit(player, Slot.MAIN_HAND, HIT, unowned);
        assertThat(unchanged(other)).isTrue();

        world.unowned.clear();
        world.unloaded.add(FakeWorld.chunk(HIT.chunkX(), HIT.chunkZ()));
        DigBox unloaded = new DigBox(false);
        assertThat(unchanged(hit(player, Slot.MAIN_HAND, HIT, unloaded))).isTrue();

        DigBox outside = new DigBox(false);
        assertThat(unchanged(hit(player, Slot.MAIN_HAND, new Pos(0, FakeWorld.MAX_Y, 0), outside))).isTrue();

        assertThat(List.of(unowned, unloaded, outside)).noneMatch(DigBox::asked);
        assertThat(TestActivations.notes(other)).containsExactly("The hit block cannot be read on this thread, so the"
            + " hit digs as usual.");
        assertThat(world.read).containsExactly(HIT, HIT, new Pos(0, FakeWorld.MAX_Y, 0));
    }

    @Test
    void aBlockTheServerBreaksAtTheFirstHitAlreadyIsLeftAsItIs() throws Exception {
        world.set(HIT, "glass");
        DigBox dig = new DigBox(true);
        Activation activation = hit(player, Slot.MAIN_HAND, HIT, dig);

        assertThat(unchanged(activation)).isTrue();

        assertThat(dig.asked()).isFalse();
        assertThat(TestActivations.notes(activation)).containsExactly("glass breaks at the first hit already.");
    }

    @Test
    void onlyAPlayerWithTheToolInTheMainHandBreaksAtOnce() throws Exception {
        world.set(HIT, "glass");
        DigBox offHand = new DigBox(false);
        Activation other = hit(player, Slot.OFF_HAND, HIT, offHand);
        DigBox mob = new DigBox(false);

        assertThat(unchanged(other)).isTrue();
        assertThat(unchanged(hit(Fakes.living("zombie"), Slot.MAIN_HAND, HIT, mob))).isTrue();

        assertThat(List.of(offHand, mob)).noneMatch(DigBox::asked);
        assertThat(TestActivations.notes(other)).containsExactly("insta_break works only with the tool in the main"
            + " hand.");
        assertThat(world.read).isEmpty();
    }

    @Test
    void aGroupAReloadRemovedLeavesTheHitAsItIs() throws Exception {
        world.set(HIT, "glass");
        Options options = options("blocks: glass");
        groups.set(read(ITEMS + "block-groups:\n  rock: {materials: [stone]}\n"));
        DigBox dig = new DigBox(false);
        Activation activation = hit(player, Slot.MAIN_HAND, HIT, dig);

        assertThat(TestActivations.unchanged(activation, () -> effect().apply(activation, options))).isTrue();

        assertThat(dig.asked()).isFalse();
        assertThat(TestActivations.notes(activation)).containsExactly("The block group glass no longer exists, so the"
            + " hit digs as usual.");
        assertThat(world.read).isEmpty();
    }

    @Test
    void anActivationWithoutAHitOnABlockChangesNothing() throws Exception {
        Activation noDig = TestActivations.open(new Activation(BuiltInTriggers.BLOCK_DAMAGE, player, "glass_breaker",
            1, Slot.MAIN_HAND).set(Keys.BLOCK, FakeWorld.block(HIT.x(), HIT.y(), HIT.z())), budget);
        Activation noBlock = TestActivations.open(new Activation(BuiltInTriggers.BLOCK_DAMAGE, player,
            "glass_breaker", 1, Slot.MAIN_HAND).set(Keys.DIG, new DigBox(false)), budget);

        assertThat(unchanged(noDig)).isTrue();
        assertThat(unchanged(noBlock)).isTrue();
        assertThat(TestActivations.notes(noDig)).containsExactly("There is no hit on a block to break at once.");
        assertThat(world.read).isEmpty();
    }

    @Test
    void aBreakAtOnceTakesNothingFromTheBudgetOrTheMiningLimit() throws Exception {
        world.set(HIT, "glass");
        DigBox dig = new DigBox(false);

        assertThat(unchanged(hit(player, Slot.MAIN_HAND, HIT, dig))).isFalse();

        assertThat(dig.asked()).isTrue();
        assertThat(limit.tracked()).isZero();
        assertThat(budget.takeBlock()).isTrue();
        assertThat(budget.takeTarget()).isTrue();
        assertThat(limit.take(player.getUniqueId())).isTrue();
    }
}
