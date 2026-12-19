package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.mechanic.FarmRig.line;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.TestActivations;

class SeedPlantTest {

    private static final String GROUPS = """
        groups:
          hoe: {materials: [diamond_hoe]}
        block-groups:
          soil: {materials: [farmland, soul_sand]}
          farm_crops: {materials: [wheat, carrots, potatoes, beetroots, nether_wart]}
          decor: {materials: [hay_block, pumpkin, melon, torchflower, cocoa, wheat]}
          sand: {materials: [soul_sand]}
        """;
    private static final String PLANT = "blocks: soil\ncrops: farm_crops";
    private static final Pos ORIGIN = new Pos(0, 64, 0);
    private static final int OFF = FarmServer.OFF_HAND;

    private final FarmRig rig = new FarmRig(GROUPS);
    private final FakeWorld world = rig.world;
    private final FakeFarm farm = rig.farm;
    private final FakePlacer placer = rig.placer;

    SeedPlantTest() throws Exception {
        farm.selected = 0;
    }

    /** Soil of {@code type} on every place of the square of {@code radius} around the origin, with air on top. */
    private void soil(int radius, String type) {
        world.fill(ORIGIN.offset(-radius, 0, -radius), ORIGIN.offset(radius, 0, radius), type);
    }

    private List<String> plant(String options) throws Exception {
        return rig.use(SeedPlant.ID, options, ORIGIN);
    }

    private long planted(String crop) {
        return world.types.entrySet().stream().filter(entry -> entry.getKey().y() == 65)
            .filter(entry -> entry.getValue().equals(crop)).count();
    }

    @Test
    void theEffectActsOnlyUnderBlockUseAndNeverOnAGeneratedEvent() {
        Effect effect = rig.effect(SeedPlant.ID);

        assertThat(effect.triggers()).containsExactly(BuiltInTriggers.BLOCK_USE);
        assertThat(effect.onGenerated()).isFalse();
        assertThat(effect.description()).isNotBlank();
        assertThat(effect.options().names()).containsExactly("blocks", "exclude", "crops", "radius");
        assertThat(effect.options().options()).extracting(Option::description).contains("The block group of the"
            + " crops it plants. An item is used when the block it places is in it and is a crop Planter can plant.");
    }

    @Test
    void theOffHandPlantsFirstThenTheHotbarFromLeftToRightAndEachBlockTakesOneSeedFromItsSlot() throws Exception {
        soil(1, "farmland");
        farm.seeds(OFF, "wheat", 2).seeds(0, "carrots", 5).seeds(3, "carrots", 10).seeds(5, "potatoes", 4);
        farm.slots.put(1, new FakeFarm.Stack("named potatoes", "potatoes", 8, false));
        farm.slots.put(2, new FakeFarm.Stack("sweet berries", "sweet_berry_bush", 8, true));
        List<Integer> during = new ArrayList<>();
        placer.listener = pos -> during.add(farm.amount(OFF) * 100 + farm.amount(3));

        assertThat(plant(PLANT)).containsExactly("seed_plant planted 9 of 9 blocks.",
            "It took 9 seeds: 2 from the off hand and 7 from the hotbar.");

        assertThat(placer.calls).hasSize(9);
        assertThat(placer.calls.subList(0, 2)).allSatisfy(call -> {
            assertThat(call.type()).isEqualTo("wheat");
            assertThat(call.age()).isZero();
            assertThat(call.change()).isNull();
            assertThat(call.use().item()).isSameAs(farm.item(OFF));
            assertThat(call.use().hand()).isEqualTo(EquipmentSlot.OFF_HAND);
        });
        assertThat(placer.calls.subList(2, 9)).allSatisfy(call -> {
            assertThat(call.type()).isEqualTo("carrots");
            assertThat(call.use().item()).isSameAs(farm.item(3));
            assertThat(call.use().hand()).isEqualTo(EquipmentSlot.HAND);
        });
        assertThat(placer.calls).allSatisfy(call ->
            assertThat(FakeWorld.pos(call.use().against())).isEqualTo(call.pos().offset(0, -1, 0)));
        assertThat(placer.calls.getFirst().pos()).isEqualTo(new Pos(0, 65, 0));
        assertThat(during).containsExactly(210, 110, 10, 9, 8, 7, 6, 5, 4);
        assertThat(farm.amount(OFF)).isZero();
        assertThat(farm.amount(3)).isEqualTo(3);
        assertThat(farm.amount(0)).isEqualTo(5);
        assertThat(farm.amount(1)).isEqualTo(8);
        assertThat(farm.amount(2)).isEqualTo(8);
        assertThat(farm.amount(5)).isEqualTo(4);
        assertThat(planted("wheat")).isEqualTo(2);
        assertThat(planted("carrots")).isEqualTo(7);
        assertThat(farm.sounds).containsExactly(ORIGIN + " wheat");
        assertThat(farm.refreshes).isEqualTo(1);
        assertThat(rig.lines()).contains(line("Planted", "1 runs, 9 of 9 blocks planted"), line("Seeds taken",
            "9: 2 from the off hand, 7 from the hotbar; 0 blocks in creative mode, 0 planted with no seed taken"));
    }

    @Test
    void buildNothingButACropIsEverPlacedEvenWhenTheGroupHoldsIt() throws Exception {
        soil(1, "farmland");
        world.fill(new Pos(2, 65, -1), new Pos(2, 65, 1), "jungle_log");
        farm.slots.put(OFF, new FakeFarm.Stack("hay bale", "hay_block", 16, true));
        farm.slots.put(1, new FakeFarm.Stack("pumpkin", "pumpkin", 16, true));
        farm.slots.put(2, new FakeFarm.Stack("melon", "melon", 16, true));
        farm.slots.put(3, new FakeFarm.Stack("torchflower", "torchflower", 16, true));
        farm.slots.put(4, new FakeFarm.Stack("cocoa beans", "cocoa", 16, true));
        farm.slots.put(5, new FakeFarm.Stack("wheat", null, 16, true));

        assertThat(plant("blocks: soil\ncrops: decor")).containsExactly(
            "No plain seed of a crop in decor is in the off hand or the hotbar, so nothing was planted.");

        assertThat(placer.calls).isEmpty();
        assertThat(farm.amount(OFF)).isEqualTo(16);
        assertThat(farm.amount(4)).isEqualTo(16);
        assertThat(farm.sounds).isEmpty();
        assertThat(farm.refreshes).isZero();
    }

    @Test
    void buildSoilUnderACarpetWaterOrAFlowerPotIsNotPlanted() throws Exception {
        world.set(ORIGIN, "farmland").set(ORIGIN.offset(0, 1, 0), "white_carpet");
        world.set(new Pos(1, 64, 0), "soul_sand").set(new Pos(1, 65, 0), "water");
        world.set(new Pos(-1, 64, 0), "farmland").set(new Pos(-1, 65, 0), "flower_pot");
        farm.seeds(OFF, "wheat", 8).seeds(1, "nether_wart", 8);

        assertThat(plant(PLANT)).containsExactly("Left as they are: 3 with something on top.");

        assertThat(placer.calls).isEmpty();
        assertThat(farm.amount(OFF)).isEqualTo(8);
        assertThat(farm.amount(1)).isEqualTo(8);
        assertThat(farm.sounds).isEmpty();
        assertThat(farm.refreshes).isZero();
        assertThat(rig.lines()).contains(line("Left", "3"));
    }

    @Test
    void eachPlaceTakesTheFirstSeedThatGrowsThereOverMixedSoil() throws Exception {
        soil(1, "farmland");
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, -1), "soul_sand");
        farm.seeds(OFF, "nether_wart", 9).seeds(1, "wheat", 9);

        assertThat(plant(PLANT)).containsExactly("seed_plant planted 9 of 9 blocks.",
            "It took 9 seeds: 3 from the off hand and 6 from the hotbar.");

        for (int x = -1; x <= 1; x++) {
            assertThat(world.type(new Pos(x, 65, -1))).isEqualTo("nether_wart");
            assertThat(world.type(new Pos(x, 65, 0))).isEqualTo("wheat");
            assertThat(world.type(new Pos(x, 65, 1))).isEqualTo("wheat");
        }
        assertThat(farm.amount(OFF)).isEqualTo(6);
        assertThat(farm.amount(1)).isEqualTo(3);
    }

    @Test
    void aPlaceWhereNoHeldSeedGrowsIsPassedOver() throws Exception {
        soil(1, "farmland");
        farm.dark.add(new Pos(1, 65, 0));
        world.set(new Pos(-1, 64, 0), "soul_sand");
        farm.seeds(OFF, "wheat", 16);

        assertThat(plant(PLANT)).containsExactly("seed_plant planted 7 of 9 blocks.",
            "It took 7 seeds: 7 from the off hand and 0 from the hotbar.",
            "Left as they are: 2 where no held seed can grow.");
        assertThat(world.type(new Pos(1, 65, 0))).isEqualTo("air");
        assertThat(world.type(new Pos(-1, 65, 0))).isEqualTo("air");
        assertThat(rig.lines()).contains(line("Left", "2"));
    }

    @Test
    void aRefusedOrUnbuildablePlaceTakesNothingAndTheRunGoesOn() throws Exception {
        soil(1, "farmland");
        farm.seeds(OFF, "wheat", 16);
        placer.refusals.put(new Pos(0, 65, 0), "WorldGuard denies building here");
        placer.unbuildable.add(new Pos(-1, 65, 0));

        assertThat(plant(PLANT)).containsExactly("seed_plant planted 7 of 9 blocks.",
            "It took 7 seeds: 7 from the off hand and 0 from the hotbar.",
            "Protection stopped 2 of them; the first: WorldGuard denies building here.");
        assertThat(farm.amount(OFF)).isEqualTo(9);
        assertThat(world.type(new Pos(0, 65, 0))).isEqualTo("air");
        assertThat(world.type(new Pos(-1, 65, 0))).isEqualTo("air");
    }

    @Test
    void aCancelledPlaceTakesNothingAndEndsTheRun() throws Exception {
        soil(1, "farmland");
        farm.seeds(OFF, "wheat", 16);
        placer.cancels.add(new Pos(0, 65, 1));

        assertThat(plant(PLANT)).containsExactly("seed_plant planted 1 of 9 blocks.",
            "It took 1 seed: 1 from the off hand and 0 from the hotbar.",
            "The place event of one of them was cancelled (" + Protection.PLACE_CANCELLED
                + "), so the rest was left.");
        assertThat(farm.amount(OFF)).isEqualTo(15);
        assertThat(rig.lines()).contains(line("Refused", "0 by protection, 1 cancelled by a plugin"));
    }

    @Test
    void runningOutOfSeedsLeavesTheRest() throws Exception {
        soil(1, "farmland");
        farm.seeds(OFF, "wheat", 2).seeds(4, "carrots", 1);

        assertThat(plant(PLANT)).containsExactly("seed_plant planted 3 of 9 blocks.",
            "It took 3 seeds: 2 from the off hand and 1 from the hotbar.",
            "It ran out of seeds, so 6 blocks were left.");
        assertThat(farm.slots).isEmpty();
        assertThat(rig.lines()).contains(
            line("Stops", "budget 0, player limit 0, tool 0, cancelled 0, out of seeds 1, seeds changed 0"));
    }

    @Test
    void creativeModePlantsEveryBlockAndTakesNothing() throws Exception {
        soil(1, "farmland");
        farm.seeds(OFF, "wheat", 1);
        farm.creative = true;

        assertThat(plant(PLANT)).containsExactly("seed_plant planted 9 of 9 blocks.",
            "The player is in creative mode, so no seed was taken.");
        assertThat(farm.amount(OFF)).isEqualTo(1);
        assertThat(planted("wheat")).isEqualTo(9);
        assertThat(rig.lines()).contains(line("Seeds taken",
            "0: 0 from the off hand, 0 from the hotbar; 9 blocks in creative mode, 0 planted with no seed taken"));
    }

    @Test
    void aListenerThatTakesASeedItselfMakesThatBlockFreeAndEndsTheRun() throws Exception {
        soil(1, "farmland");
        farm.seeds(OFF, "wheat", 5);
        placer.listener = pos -> farm.seeds(OFF, "wheat", farm.amount(OFF) - 1);

        assertThat(plant(PLANT)).containsExactly("seed_plant planted 1 of 9 blocks.",
            "A plugin changed the seed stack while a block was planted, so 1 block was planted without taking a seed"
                + " and the rest was left.");
        assertThat(farm.amount(OFF)).isEqualTo(4);
        assertThat(rig.lines()).contains(line("Seeds taken",
            "0: 0 from the off hand, 0 from the hotbar; 0 blocks in creative mode, 1 planted with no seed taken"),
            line("Stops", "budget 0, player limit 0, tool 0, cancelled 0, out of seeds 0, seeds changed 1"));
    }

    @Test
    void aListenerThatEmptiesOrRenamesTheStackCostsNothingMore() throws Exception {
        soil(1, "farmland");
        farm.seeds(OFF, "wheat", 1).seeds(1, "carrots", 5);
        placer.listener = pos -> farm.slots.remove(OFF);

        assertThat(plant(PLANT)).hasSize(2).first().isEqualTo("seed_plant planted 1 of 9 blocks.");
        assertThat(farm.slots).doesNotContainKey(OFF);
        assertThat(farm.amount(1)).isEqualTo(5);

        soil(1, "farmland");
        world.types.keySet().removeIf(pos -> pos.y() == 65);
        farm.seeds(OFF, "wheat", 3);
        placer.listener = pos -> farm.slots.put(OFF, new FakeFarm.Stack("named seeds", "wheat", 3, true));
        assertThat(plant(PLANT)).hasSize(2).first().isEqualTo("seed_plant planted 1 of 9 blocks.");
        assertThat(farm.slots.get(OFF).item()).isEqualTo("named seeds");
        assertThat(farm.amount(OFF)).isEqualTo(3);
        assertThat(farm.amount(1)).isEqualTo(5);
    }

    @Test
    void aClickThatCannotPlantSaysWhy() throws Exception {
        soil(1, "farmland");
        assertThat(plant(PLANT)).containsExactly(
            "No plain seed of a crop in farm_crops is in the off hand or the hotbar, so nothing was planted.");
        farm.seeds(OFF, "wheat", 8);
        assertThat(rig.use(SeedPlant.ID, PLANT, ORIGIN, BlockFace.DOWN, new Budget(16, 64)))
            .containsExactly("The block was used from below, so nothing was planted.");
        assertThat(plant("blocks: sand\ncrops: farm_crops")).containsExactly(
            "The clicked block farmland is not in the block group sand, so nothing was planted.");
        assertThat(plant("blocks: soil\nexclude: [sand, decor]\ncrops: farm_crops")).containsExactly(
            "seed_plant planted 8 of 9 blocks.", "It took 8 seeds: 8 from the off hand and 0 from the hotbar.",
            "It ran out of seeds, so 1 block was left.");
        world.set(ORIGIN, "soul_sand");
        world.types.keySet().removeIf(pos -> pos.y() == 65);
        assertThat(plant("blocks: soil\nexclude: [sand]\ncrops: farm_crops"))
            .containsExactly("The clicked block soul_sand is excluded, so nothing was planted.");
        assertThat(farm.sounds).hasSize(1);
    }

    @Test
    void theCropsGroupIsResolvedAtEachUse() throws Exception {
        soil(1, "farmland");
        farm.seeds(OFF, "wheat", 8);
        Options options = rig.options(SeedPlant.ID, PLANT);
        rig.groups("groups:\n  hoe: {materials: [diamond_hoe]}\nblock-groups:\n  soil: {materials: [farmland]}\n");
        Activation activation = rig.activation(ORIGIN, BlockFace.UP, new Budget(16, 64));

        rig.effect(SeedPlant.ID).apply(activation, options);

        assertThat(TestActivations.notes(activation))
            .containsExactly("The block group farm_crops no longer exists, so nothing changed.");
        assertThat(placer.calls).isEmpty();
    }

    @Test
    void aSideClickPlantsAndAToolThatLeavesTheHandEndsTheRun() throws Exception {
        soil(1, "farmland");
        farm.seeds(OFF, "wheat", 16);
        placer.listener = pos -> {
            if (pos.equals(new Pos(1, 65, 0))) {
                world.hand.state = new Hand.State(false, false, false, 0, 0, 0);
            }
        };

        assertThat(rig.use(SeedPlant.ID, PLANT, ORIGIN, BlockFace.NORTH, new Budget(16, 64))).containsExactly(
            "seed_plant planted 4 of 9 blocks.", "It took 4 seeds: 4 from the off hand and 0 from the hotbar.",
            "It stopped because the enchanted tool left the main hand, changed or broke.");
    }

    @Test
    void aPlaceThatChangedBeforeItsTurnAndThePlayersLimitAreCounted() throws Exception {
        soil(1, "farmland");
        farm.seeds(OFF, "wheat", 16);
        placer.listener = pos -> world.set(new Pos(-1, 65, 0), "torch");
        rig.perWindow[0] = 3;

        assertThat(plant(PLANT)).containsExactly("seed_plant planted 3 of 9 blocks.",
            "It took 3 seeds: 3 from the off hand and 0 from the hotbar.", "1 changed before its turn and was left.",
            "The player's mining limit for this moment ran out, so the rest was left.");
        assertThat(rig.lines()).contains(line("Changed before their turn", "1"));
    }
}
