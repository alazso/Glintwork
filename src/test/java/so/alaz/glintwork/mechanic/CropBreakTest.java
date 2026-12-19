package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.DiagnosticReport;

class CropBreakTest {

    private static final String GROUPS = """
        groups:
          hoe: {materials: [diamond_hoe]}
        block-groups:
          farm_crops: {materials: [wheat, carrots, potatoes, beetroots, nether_wart]}
          hedges: {materials: [sweet_berry_bush, melon_stem, wheat]}
          beets: {materials: [beetroots]}
          timers: {materials: [sugar_cane, cactus, bamboo, melon, pumpkin, hay_block, wheat]}
          pods: {materials: [cocoa]}
          pitchers: {materials: [pitcher_crop]}
        """;
    private static final Pos ORIGIN = new Pos(0, 64, 0);

    private final AtomicReference<ItemGroups> groups = new AtomicReference<>();
    private final FakeWorld world = new FakeWorld();
    private final FakeBreaker breaker = new FakeBreaker(world);
    private final MiningStats mining = new MiningStats();
    private final FarmStats farming = new FarmStats();
    private final int[] perWindow = {64};
    private final EngineTypes types = EngineTypes.empty();
    private final Player player = Fakes.player("farmer");

    CropBreakTest() throws Exception {
        groups.set(ItemGroups.read(StrictYaml.parse(GROUPS, "groups.yml"), "groups.yml", new TestMaterials()));
        Names names = new Names(List::of, List::of, List::of, List::of, List::of, () -> groups.get().ids(),
            () -> groups.get().blockIds());
        MiningLimit limit = new MiningLimit(() -> perWindow[0], () -> 0L);
        MiningEffects.register(types, names, new BlockEffect.Context(breaker, world, groups::get, limit, mining));
        FarmEffects.register(types, names, new FarmEffect.Context(new FakePlacer(world), world, new FakeFarm(world),
            groups::get, limit, farming), new BlockEffect.Context(breaker, world, groups::get, limit,
            farming.harvests()));
    }

    private BlockEffect effect() {
        return (BlockEffect) types.effects().find(CropBreak.ID).orElseThrow();
    }

    private Options options(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        ConfigReader reader = new ConfigReader(yaml, "harvester.yml", line -> { });
        Options options = effect().options().read(reader, "");
        assertThat(reader.problems()).isEmpty();
        return options;
    }

    private Activation activation(Pos mined, BlockFace face, Budget budget) {
        Activation activation = new Activation(BuiltInTriggers.BLOCK_MINED, player, "harvester", 1, Slot.MAIN_HAND)
            .set(Keys.BLOCK, FakeWorld.block(mined.x(), mined.y(), mined.z())).set(Keys.FACE, face);
        return TestActivations.open(activation, budget);
    }

    private List<String> mine(String options, Pos mined, Budget budget) throws Exception {
        Activation activation = activation(mined, BlockFace.UP, budget);
        effect().apply(activation, options(options));
        return TestActivations.notes(activation);
    }

    private List<String> mine(String options) throws Exception {
        return mine(options, ORIGIN, new Budget(16, 64));
    }

    /** Wheat of {@code age} on every place of the square of {@code radius} around {@code center}, on farmland. */
    private void field(Pos center, int radius, int age) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                world.crop(center.offset(x, 0, z), "wheat", age, 7);
                world.set(center.offset(x, -1, z), "farmland");
            }
        }
    }

    /** Pitcher plants of {@code age}, 3 or 4, two blocks tall on every place of the 3 by 3 around {@code center}. */
    private void pitchers(Pos center, int age) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                pitcher(center.offset(x, 0, z), age);
                world.set(center.offset(x, -1, z), "farmland");
            }
        }
    }

    /** A pitcher plant of {@code age}, 3 or 4, with its lower half at {@code lower} and its upper half above. */
    private void pitcher(Pos lower, int age) {
        world.crop(lower, "pitcher_crop", age, 4);
        world.crop(lower.offset(0, 1, 0), "pitcher_crop", age, 4, true);
    }

    private static List<String> text(List<DiagnosticReport.Line> lines) {
        return lines.stream().map(Object::toString).toList();
    }

    private static String line(String label, String value) {
        return new DiagnosticReport.Line(label, value).toString();
    }

    @Test
    void theEffectActsOnlyUnderBlockMinedAndNeverOnAGeneratedEvent() {
        BlockEffect effect = effect();

        assertThat(effect.triggers()).containsExactly(BuiltInTriggers.BLOCK_MINED);
        assertThat(effect.onGenerated()).isFalse();
        assertThat(effect.description()).isNotBlank();
        assertThat(effect.options().names()).containsExactly("blocks", "exclude", "radius", "max-blocks",
            "durability");
        assertThat(effect.options().options()).filteredOn(option -> option.name().equals("durability"))
            .singleElement().extracting(Option::description).asString()
            .endsWith("once: only the mined block does. Crops of hardness 0 wear the tool by nothing either way.");
        assertThat(effect.options().options()).filteredOn(option -> option.name().equals("radius"))
            .singleElement().extracting(Option::description).asString()
            .contains("1 is 3 by 3", "joined or not");
    }

    @Test
    void aGrownCropBreaksTheGrownCropsAroundItAndLeavesTheYoungOnesAndTheSoil() throws Exception {
        field(ORIGIN, 2, 7);
        world.crop(new Pos(1, 64, 0), "wheat", 6, 7);
        world.crop(new Pos(-1, 64, -1), "wheat", 0, 7);

        assertThat(mine("blocks: farm_crops")).containsExactly("crop_break broke 6 of 6 more blocks.",
            "Left in place: 2 not grown.");

        assertThat(breaker.broken).containsExactly(new Pos(0, 64, 1), new Pos(-1, 64, 0), new Pos(0, 64, -1),
            new Pos(-1, 64, 1), new Pos(1, 64, 1), new Pos(1, 64, -1));
        assertThat(world.type(ORIGIN)).isEqualTo("wheat");
        assertThat(world.type(new Pos(1, 64, 0))).isEqualTo("wheat");
        assertThat(world.type(new Pos(-1, 64, -1))).isEqualTo("wheat");
        assertThat(world.type(new Pos(2, 64, 0))).isEqualTo("wheat");
        assertThat(world.types.entrySet()).filteredOn(entry -> entry.getKey().y() == 63)
            .hasSize(25).allSatisfy(entry -> assertThat(entry.getValue()).isEqualTo("farmland"));
    }

    @Test
    void aGrownFieldBreaksItsEightGrownNeighboursWhateverFaceWasHit() throws Exception {
        field(ORIGIN.offset(0, 1, 0), 1, 7);
        field(ORIGIN, 1, 7);
        Activation side = activation(ORIGIN, BlockFace.NORTH, new Budget(16, 64));

        effect().apply(side, options("blocks: farm_crops"));

        assertThat(TestActivations.notes(side)).containsExactly("crop_break broke 8 of 8 more blocks.");
        assertThat(breaker.broken).hasSize(8).allSatisfy(pos -> assertThat(pos.y()).isEqualTo(64));
        assertThat(breaker.spared).containsOnly(false);
    }

    @Test
    void buildARipeBerryBushOrAFullGrownStemInTheGroupIsNeverHarvestedAndStartsNothing() throws Exception {
        world.crop(ORIGIN, "sweet_berry_bush", 3, 3);
        world.crop(new Pos(1, 64, 0), "sweet_berry_bush", 3, 3);
        world.crop(new Pos(-1, 64, 0), "wheat", 7, 7);
        world.crop(new Pos(0, 64, 10), "melon_stem", 7, 7);
        world.crop(new Pos(1, 64, 10), "wheat", 7, 7);

        assertThat(mine("blocks: hedges"))
            .containsExactly("The mined block sweet_berry_bush is never harvested, so nothing more broke.");
        assertThat(mine("blocks: hedges", new Pos(0, 64, 10), new Budget(16, 64)))
            .containsExactly("The mined block melon_stem is never harvested, so nothing more broke.");
        assertThat(breaker.broken).isEmpty();
        assertThat(world.type(new Pos(1, 64, 0))).isEqualTo("sweet_berry_bush");
        assertThat(world.type(new Pos(-1, 64, 0))).isEqualTo("wheat");
    }

    @Test
    void aMinedCropThatIsNotGrownStartsNothing() throws Exception {
        field(ORIGIN, 1, 7);
        world.crop(ORIGIN, "wheat", 6, 7);

        assertThat(mine("blocks: farm_crops"))
            .containsExactly("The mined crop wheat is not grown, so nothing more broke.");
        assertThat(breaker.broken).isEmpty();
        assertThat(text(farming.lines())).contains(line("Harvested", "0 runs, 0 of 0 crops broken, 0 not grown left"));
    }

    @Test
    void aRipePitcherPlantMinedByItsUpperHalfHarvestsTheRipePlantsAroundItsLowerHalf() throws Exception {
        pitchers(ORIGIN, 4);
        pitcher(new Pos(1, 64, 0), 3);

        assertThat(mine("blocks: pitchers", ORIGIN.offset(0, 1, 0), new Budget(16, 64)))
            .containsExactly("crop_break broke 7 of 7 more blocks.", "Left in place: 1 not grown.");

        assertThat(breaker.broken).hasSize(7).allSatisfy(pos -> assertThat(pos.y()).isEqualTo(64))
            .doesNotContain(ORIGIN, new Pos(1, 64, 0));
        assertThat(world.type(ORIGIN)).isEqualTo("pitcher_crop");
        assertThat(world.type(new Pos(1, 64, 0))).isEqualTo("pitcher_crop");
    }

    @Test
    void anUpperHalfOfAPitcherPlantThatIsNotGrownStartsNothing() throws Exception {
        pitchers(ORIGIN, 4);
        pitcher(ORIGIN, 3);

        assertThat(mine("blocks: pitchers", ORIGIN.offset(0, 1, 0), new Budget(16, 64))).containsExactly(
            "The mined crop pitcher_crop is the upper half of a plant that is not grown, so nothing more broke.");
        assertThat(breaker.broken).isEmpty();
    }

    @Test
    void buildABlockWithoutARipeStageStartsNothingEvenInTheGroup() throws Exception {
        world.crop(ORIGIN, "sugar_cane", 15, 15);
        field(new Pos(0, 64, 10), 1, 7);
        world.set(new Pos(0, 64, 10), "melon");
        world.set(new Pos(0, 64, 20), "hay_block");
        world.crop(new Pos(1, 64, 20), "wheat", 7, 7);

        assertThat(mine("blocks: timers"))
            .containsExactly("The mined block sugar_cane is never harvested, so nothing more broke.");
        assertThat(mine("blocks: timers", new Pos(0, 64, 10), new Budget(16, 64)))
            .containsExactly("The mined block melon is never harvested, so nothing more broke.");
        assertThat(mine("blocks: timers", new Pos(0, 64, 20), new Budget(16, 64)))
            .containsExactly("The mined block hay_block is never harvested, so nothing more broke.");
        assertThat(breaker.broken).isEmpty();
    }

    @Test
    void buildHayAPumpkinAndSugarCaneInTheGroupAroundAGrownCropAreLeftAsNeverHarvested() throws Exception {
        field(ORIGIN, 1, 7);
        world.crop(new Pos(1, 64, 0), "wheat", 6, 7);
        world.set(new Pos(0, 64, 1), "hay_block");
        world.set(new Pos(-1, 64, 0), "pumpkin");
        world.crop(new Pos(0, 64, -1), "sugar_cane", 15, 15);

        assertThat(mine("blocks: timers")).containsExactly("crop_break broke 4 of 4 more blocks.",
            "Left in place: 1 not grown, 3 never harvested.");

        assertThat(breaker.broken).containsExactlyInAnyOrder(new Pos(-1, 64, -1), new Pos(-1, 64, 1),
            new Pos(1, 64, -1), new Pos(1, 64, 1));
        assertThat(world.type(new Pos(0, 64, 1))).isEqualTo("hay_block");
        assertThat(world.type(new Pos(-1, 64, 0))).isEqualTo("pumpkin");
        assertThat(world.type(new Pos(0, 64, -1))).isEqualTo("sugar_cane");
        assertThat(text(farming.lines())).contains(line("Harvested", "1 runs, 4 of 4 crops broken, 1 not grown left"),
            line("Left", "4"));
    }

    @Test
    void buildARipeDisplayBedInTheSquareOfAMinedCropIsHarvested() throws Exception {
        field(ORIGIN, 1, 7);
        world.crop(new Pos(1, 64, -1), "carrots", 7, 7);
        world.crop(new Pos(1, 64, 0), "beetroots", 3, 3);
        world.crop(new Pos(1, 64, 1), "potatoes", 7, 7);
        world.fill(new Pos(2, 64, -1), new Pos(2, 64, 1), "oak_fence");

        assertThat(mine("blocks: farm_crops")).containsExactly("crop_break broke 8 of 8 more blocks.");

        assertThat(breaker.broken).contains(new Pos(1, 64, -1), new Pos(1, 64, 0), new Pos(1, 64, 1));
        assertThat(world.type(new Pos(2, 64, 0))).isEqualTo("oak_fence");
    }

    @Test
    void aCropTheGroupExcludesOrDoesNotHoldStartsNothing() throws Exception {
        field(ORIGIN, 1, 7);

        assertThat(mine("blocks: beets"))
            .containsExactly("The mined block wheat is not in the block group beets, so nothing more broke.");
        assertThat(mine("blocks: farm_crops\nexclude: [timers]"))
            .containsExactly("The mined block wheat is excluded, so nothing more broke.");
        world.crop(new Pos(1, 64, 0), "beetroots", 3, 3);
        world.crop(new Pos(0, 64, 1), "carrots", 7, 7);
        assertThat(mine("blocks: farm_crops\nexclude: [beets]"))
            .containsExactly("crop_break broke 7 of 7 more blocks.");
        assertThat(world.type(new Pos(1, 64, 0))).isEqualTo("beetroots");
        assertThat(world.type(new Pos(0, 64, 1))).isEqualTo("air");
    }

    @Test
    void aCropProtectionRefusesIsPassedOverAndGivesItsBlockBack() throws Exception {
        field(ORIGIN, 1, 7);
        breaker.refusals.put(new Pos(0, 64, 1), "WorldGuard denies building here");
        perWindow[0] = 7;

        assertThat(mine("blocks: farm_crops", ORIGIN, new Budget(16, 7))).containsExactly(
            "crop_break broke 7 of 8 more blocks.",
            "Protection stopped 1 of them; the first: WorldGuard denies building here.");

        assertThat(world.type(new Pos(0, 64, 1))).isEqualTo("wheat");
        assertThat(breaker.broken).hasSize(7);
        assertThat(text(farming.lines())).contains(line("Refused", "1 by protection, 0 cancelled by a plugin"));
    }

    @Test
    void aBreakAPluginCancelledEndsTheRun() throws Exception {
        field(ORIGIN, 1, 7);
        breaker.refusals.put(new Pos(-1, 64, 0), Protection.BREAK_CANCELLED);

        assertThat(mine("blocks: farm_crops")).containsExactly("crop_break broke 1 of 8 more blocks.",
            "The break of one of them was refused (" + Protection.BREAK_CANCELLED + "), so the rest was left.");

        assertThat(breaker.broken).containsExactly(new Pos(0, 64, 1));
        assertThat(text(farming.lines())).contains(
            line("Stops", "budget 0, player limit 0, tool 0, cancelled 1, out of seeds 0, seeds changed 0"));
    }

    @Test
    void theBudgetAndThePlayersLimitEndTheRun() throws Exception {
        field(ORIGIN, 1, 7);

        assertThat(mine("blocks: farm_crops", ORIGIN, new Budget(16, 3)))
            .containsExactly("crop_break broke 3 of 8 more blocks.");
        field(ORIGIN, 1, 7);
        perWindow[0] = 5;
        assertThat(mine("blocks: farm_crops")).containsExactly("crop_break broke 2 of 8 more blocks.",
            "The player's mining limit for this moment ran out, so the rest was left.");
        assertThat(text(farming.lines())).contains(
            line("Stops", "budget 1, player limit 1, tool 0, cancelled 0, out of seeds 0, seeds changed 0"));
    }

    @Test
    void maxBlocksAndTheRadiusSetTheSizeOfTheHarvest() throws Exception {
        field(ORIGIN, 3, 7);

        assertThat(mine("blocks: farm_crops\nmax-blocks: 4"))
            .containsExactly("crop_break broke 3 of 3 more blocks.", "The plan reached max-blocks, 4.");
        field(ORIGIN, 3, 7);
        breaker.broken.clear();
        assertThat(mine("blocks: farm_crops\nradius: 2")).containsExactly("crop_break broke 24 of 24 more blocks.");
        field(ORIGIN, 3, 7);
        breaker.broken.clear();
        assertThat(mine("blocks: farm_crops\nradius: 0")).isEmpty();
        assertThat(breaker.broken).isEmpty();
    }

    @Test
    void aHoeWithOneDurabilityLeftHarvestsWheatButNotACocoaPodUnlessTheRuleSparesIt() throws Exception {
        field(ORIGIN, 1, 7);
        world.hand.state = new Hand.State(true, true, false, 1, 1, 5);

        assertThat(mine("blocks: farm_crops")).containsExactly("crop_break broke 8 of 8 more blocks.");

        Pos pods = new Pos(0, 64, 10);
        for (int x = -1; x <= 1; x++) {
            world.crop(pods.offset(x, 0, 0), "cocoa", 2, 2);
            world.set(pods.offset(x, 0, 1), "jungle_log");
        }
        breaker.broken.clear();
        breaker.spared.clear();
        assertThat(mine("blocks: pods", pods, new Budget(16, 64))).containsExactly(
            "crop_break broke 0 of 2 more blocks.",
            "It stopped so the tool keeps the durability to break the mined block.");
        assertThat(mine("blocks: pods\ndurability: once", pods, new Budget(16, 64)))
            .containsExactly("crop_break broke 2 of 2 more blocks.");
        assertThat(breaker.spared).containsExactly(true, true);
        assertThat(text(farming.lines())).contains(
            line("Stops", "budget 0, player limit 0, tool 1, cancelled 0, out of seeds 0, seeds changed 0"));
    }

    @Test
    void aMinedCropBesideAChunkThatCannotBeReadStartsNothing() throws Exception {
        field(ORIGIN, 1, 7);
        world.unowned.add(FakeWorld.chunk(0, 0));

        assertThat(mine("blocks: farm_crops")).containsExactly("A chunk next to the mined crop wheat is not loaded"
            + " or belongs to another region, so nothing more broke.");
        assertThat(breaker.broken).isEmpty();
    }

    @Test
    void theRunsCountInTheFarmingSectionAndNotInTheMiningSection() throws Exception {
        field(ORIGIN, 1, 7);
        world.crop(new Pos(1, 64, 0), "wheat", 2, 7);

        mine("blocks: farm_crops");

        assertThat(text(farming.lines())).contains(line("Harvested", "1 runs, 7 of 7 crops broken, 1 not grown left"),
            line("Left", "1"));
        assertThat(text(mining.lines())).contains(line("Runs", "0"), line("Blocks", "0 of 0 broken"));
    }
}
