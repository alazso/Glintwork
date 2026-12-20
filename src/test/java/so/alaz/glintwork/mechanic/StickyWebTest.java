package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.ProjectileLines;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.glintwork.mechanic.WebLedger.Replaced;
import so.alaz.glintwork.mechanic.WebLedger.Web;
import so.alaz.taffy.config.ConfigReader;

/** The effect cobweb, placing through a protection over a world of maps. */
class StickyWebTest {

    private static final Pos WALL = new Pos(10, 65, 10);
    private static final Pos GROUND = new Pos(5, 64, 5);

    private final FakeWebs world = new FakeWebs();
    private final ProjectileStats stats = new ProjectileStats();
    private final WebLedger ledger = world.ledger(stats);
    private final EngineTypes types = EngineTypes.empty();
    private final Player steve = mock(Player.class);

    StickyWebTest() {
        ProjectileEffects.register(types, new ProjectileEffects.Context(new FakeVolleys(), world.placer(), world,
            ledger, stats));
        world.set(WALL, "stone").set(GROUND, "grass_block").set(GROUND.offset(1, 0, 0), "grass_block")
            .set(GROUND.offset(0, 0, 1), "grass_block");
    }

    private Effect effect() {
        return types.effects().find(StickyWeb.ID).orElseThrow();
    }

    private Options options(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        ConfigReader reader = new ConfigReader(yaml, "sticky_shot.yml", line -> { });
        Options options = effect().options().read(reader, "");
        assertThat(reader.problems()).isEmpty();
        return options;
    }

    /** A landing on the face {@code face} of the block at {@code hit}. */
    private Activation landed(Pos hit, BlockFace face, Budget budget) {
        return TestActivations.open(new Activation(BuiltInTriggers.PROJECTILE_HIT, steve, "sticky_shot", 1, null)
            .set(Keys.BLOCK, world.block(hit)).set(Keys.FACE, face), budget);
    }

    /** A hit of a zombie standing at {@code feet}. */
    private Activation struck(Pos feet) {
        Zombie zombie = mock(Zombie.class);
        when(zombie.getLocation()).thenReturn(world.feet(feet));
        return TestActivations.open(new Activation(BuiltInTriggers.PROJECTILE_HIT, steve, "sticky_shot", 1, null)
            .set(Keys.VICTIM, zombie), new Budget(16, 64));
    }

    private List<String> run(Activation activation) throws Exception {
        effect().apply(activation, options("duration: 5s"));
        return TestActivations.notes(activation);
    }

    @Test
    void aBlockLandingPutsTheWebInFrontOfTheFaceHitPlacedAgainstThatBlock() throws Exception {
        assertThat(run(landed(WALL, BlockFace.NORTH, new Budget(16, 64)))).isEmpty();
        assertThat(run(landed(GROUND, BlockFace.UP, new Budget(16, 64)))).isEmpty();

        assertThat(world.places()).containsExactly(
            "place cobweb at 10 65 9 against 10 65 10 from HAND with the cobweb",
            "place cobweb at 5 65 5 against 5 64 5 from HAND with the cobweb");
        assertThat(world.type(WALL)).isEqualTo("stone");
        assertThat(world.type(new Pos(10, 65, 9))).isEqualTo("cobweb");
        assertThat(ledger.recorded(FakeWebs.spot(new Pos(10, 65, 9)))).isTrue();
        assertThat(world.places).allSatisfy(place -> assertThat(place.use().hand()).isEqualTo(EquipmentSlot.HAND));
    }

    @Test
    void anEntityHitPutsTheWebAtItsFeetPlacedAgainstTheBlockBelow() throws Exception {
        Pos feet = GROUND.offset(0, 1, 1);

        assertThat(run(struck(feet))).isEmpty();

        assertThat(world.places()).containsExactly("place cobweb at 5 65 6 against 5 64 6 from HAND with the cobweb");
        assertThat(world.type(feet)).isEqualTo("cobweb");
    }

    @Test
    void aWebTakesOneBlockOfTheBudgetAndAnEmptyBudgetPlacesNone() throws Exception {
        Budget budget = new Budget(16, 2);
        Activation first = landed(GROUND, BlockFace.UP, budget);
        run(first);
        assertThat(budget.takeBlock()).isTrue();
        assertThat(budget.takeBlock()).isFalse();

        Budget empty = new Budget(16, 0);
        assertThat(run(landed(GROUND.offset(1, 0, 0), BlockFace.UP, empty))).isEmpty();
        assertThat(empty.exhausted()).isTrue();
        assertThat(world.places).hasSize(1);
        assertThat(ProjectileLines.value(stats, "Webs")).startsWith("1 placed, 1 refused");
    }

    @Test
    void aRefusalOfProtectionLeavesTheSpotAndGivesTheBlockBack() throws Exception {
        Pos spot = GROUND.offset(0, 1, 0);
        world.refusals.put(spot, "WorldGuard denies building here");
        Budget budget = new Budget(16, 1);

        assertThat(run(landed(GROUND, BlockFace.UP, budget)))
            .containsExactly("Protection stopped cobweb at the landing spot: WorldGuard denies building here.");
        assertThat(budget.takeBlock()).isTrue();
        assertThat(world.type(spot)).isEqualTo("air");
        assertThat(ledger.waiting()).isZero();

        world.refusals.put(spot, "a plugin cancelled the place event");
        assertThat(run(struck(spot)))
            .containsExactly("Protection stopped cobweb at the feet of the entity struck: a plugin cancelled the place"
                + " event.");
    }

    @Test
    void aBlockAListenerLeftInPlaceOfTheWebIsNotRecorded() throws Exception {
        Pos spot = GROUND.offset(0, 1, 0);
        world.leaves.put(spot, "stone");

        assertThat(run(landed(GROUND, BlockFace.UP, new Budget(16, 64))))
            .containsExactly("A plugin left stone in place of the web, so nothing will remove it.");
        assertThat(world.chunks).isEmpty();
        assertThat(ledger.waiting()).isZero();
        assertThat(world.tasks).isEmpty();
        assertThat(ProjectileLines.value(stats, "Webs")).startsWith("0 placed, 1 refused");
    }

    @Test
    void theBlockAWebReplacedIsRecordedAndComesBack() throws Exception {
        Pos spot = GROUND.offset(0, 1, 0);
        world.set(spot, "short_grass");

        run(landed(GROUND, BlockFace.UP, new Budget(16, 64)));

        assertThat(WebLedger.read(FakeWebs.WORLD, world.recordsAt(spot)))
            .containsExactly(new Web(FakeWebs.spot(spot), world.now + 5_000, Replaced.SHORT_GRASS));
        world.pass(Duration.ofSeconds(5));
        assertThat(world.type(spot)).isEqualTo("short_grass");
    }

    @Test
    void aSpotTheRulesRefuseNamesItsReason() throws Exception {
        world.set(GROUND.offset(0, 1, 0), "poppy");
        world.set(GROUND.offset(1, 0, 0), "farmland");

        assertThat(run(landed(GROUND, BlockFace.UP, new Budget(16, 64))))
            .containsExactly("No web was placed: the spot holds poppy, which a web never replaces.");
        assertThat(run(landed(GROUND.offset(1, 0, 0), BlockFace.UP, new Budget(16, 64))))
            .containsExactly("No web was placed: the block below is farmland, which turns to dirt under a web.");
        assertThat(run(landed(new Pos(0, FakeWebs.MAX_Y - 1, 0), BlockFace.UP, new Budget(16, 64))))
            .containsExactly("No web was placed: the spot is outside the build height.");
        assertThat(world.places).isEmpty();
    }

    @Test
    void aFullLedgerPlacesNoNewWeb() throws Exception {
        for (int index = 0; index < WebLedger.MOST; index++) {
            Pos pos = new Pos(100 + index % 64, 64, index / 64);
            world.set(pos, WebLedger.COBWEB);
            ledger.placed(FakeWebs.spot(pos), Duration.ofSeconds(5), Replaced.AIR);
        }

        assertThat(run(landed(GROUND, BlockFace.UP, new Budget(16, 64))))
            .containsExactly("No web was placed: 512 webs are already waiting to be removed.");
        assertThat(world.places).isEmpty();
    }

    @Test
    void aLandingWithoutAFaceOrAHitWithoutAVictimPlacesNothing() throws Exception {
        Activation faceless = TestActivations.open(new Activation(BuiltInTriggers.PROJECTILE_HIT, steve,
            "sticky_shot", 1, null).set(Keys.BLOCK, world.block(GROUND)), new Budget(16, 64));
        Activation empty = TestActivations.open(new Activation(BuiltInTriggers.PROJECTILE_HIT, steve,
            "sticky_shot", 1, null), new Budget(16, 64));

        assertThat(run(faceless)).containsExactly("No web was placed: the landing names no face of the block hit.");
        assertThat(run(empty)).containsExactly("The trigger projectile_hit has no block hit or victim, so cobweb did"
            + " nothing.");
        assertThat(ProjectileLines.value(stats, "Webs")).startsWith("0 placed, 2 refused");
    }

    @Test
    void theDurationIsOneToSixtySeconds() throws Exception {
        Block block = world.block(GROUND);
        effect().apply(landed(GROUND, BlockFace.UP, new Budget(16, 64)), options("{}"));
        effect().apply(landed(GROUND.offset(1, 0, 0), BlockFace.UP, new Budget(16, 64)), options("duration: 200ms"));
        effect().apply(landed(GROUND.offset(0, 0, 1), BlockFace.UP, new Budget(16, 64)), options("duration: 60s"));

        assertThat(world.tasks).extracting(task -> task.at() - world.now).containsExactly(5_000L, 1_000L, 60_000L);
        assertThat(block.getRelative(BlockFace.UP)).isEqualTo(world.block(GROUND.offset(0, 1, 0)));

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("duration: 61s");
        ConfigReader reader = new ConfigReader(yaml, "sticky_shot.yml", line -> { });
        effect().options().read(reader, "");
        assertThat(reader.problems()).isNotEmpty();
    }

    @Test
    void theEffectActsOnlyUnderProjectileHitAndNeverOnAGeneratedEvent() {
        Effect effect = effect();

        assertThat(effect.triggers()).containsExactly(BuiltInTriggers.PROJECTILE_HIT);
        assertThat(effect.onGenerated()).isFalse();
        assertThat(effect.stage()).isEqualTo(Effect.Stage.OUTCOME);
        assertThat(effect.description()).isEqualTo("Places a cobweb where the projectile struck, in air or short"
            + " grass, for a while, through the server's place event. The web is always removed, also after a"
            + " restart, and never drops string.");
        assertThat(effect.options().options()).singleElement().satisfies(option -> {
            assertThat(option.name()).isEqualTo("duration");
            assertThat(option.required()).isFalse();
            assertThat(option.fallback()).isEqualTo(Duration.ofSeconds(5));
            assertThat(option.description()).isEqualTo("How long the web stays before it is removed. A value below"
                + " 1s counts as 1s.");
        });
        assertThat(effect.options().options()).extracting(Option::name).containsExactly("duration");
    }
}
