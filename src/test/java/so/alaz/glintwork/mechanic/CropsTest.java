package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CropsTest {

    private static Crops.Crop crop(String type, int age, int maximum) {
        return new Crops.Crop(type, age, maximum, false);
    }

    @ParameterizedTest
    @CsvSource({
        "wheat, 7, 7, 7",
        "carrots, 7, 7, 7",
        "potatoes, 7, 7, 7",
        "beetroots, 3, 3, 3",
        "nether_wart, 3, 3, 3",
        "melon_stem, 7, -1, 7",
        "pumpkin_stem, 7, -1, 7",
        "cocoa, 2, 2, 2",
        "sweet_berry_bush, 3, -1, 3",
        "torchflower_crop, 1, -1, 1",
        "pitcher_crop, 4, 4, 2"})
    void eachCropIsGrownAndGrowsAsItsRowSays(String type, int maximum, int ripe, int last) {
        for (int age = 0; age <= maximum; age++) {
            Crops.Crop crop = crop(type, age, maximum);
            assertThat(Crops.grown(crop)).as("%s at %d", type, age).isEqualTo(ripe >= 0 && age >= ripe);
            for (int stages : new int[] {1, 3, 7}) {
                OptionalInt next = Crops.next(crop, stages);
                if (age >= last) {
                    assertThat(next).as("%s at %d by %d", type, age, stages).isEmpty();
                } else {
                    assertThat(next).as("%s at %d by %d", type, age, stages).hasValue(Math.min(last, age + stages));
                }
            }
        }
    }

    @Test
    void onlyTheCropsWithARipeStageRipen() {
        List<String> blocks = List.of("wheat", "carrots", "potatoes", "beetroots", "nether_wart", "melon_stem",
            "pumpkin_stem", "sweet_berry_bush", "torchflower_crop", "pitcher_crop", "cocoa", "hay_block", "pumpkin",
            "melon", "carved_pumpkin", "attached_melon_stem", "torchflower", "pitcher_plant", "sugar_cane", "cactus",
            "bamboo", "kelp", "stone", "");

        assertThat(blocks.stream().filter(Crops::ripens)).containsExactly("wheat", "carrots", "potatoes",
            "beetroots", "nether_wart", "pitcher_crop", "cocoa");
    }

    @Test
    void aStepNeverGoesPastTheLastStage() {
        assertThat(Crops.next(crop("wheat", 2, 7), 3)).hasValue(5);
        assertThat(Crops.next(crop("wheat", 2, 7), 7)).hasValue(7);
        assertThat(Crops.next(crop("wheat", 6, 7), 3)).hasValue(7);
        assertThat(Crops.next(crop("wheat", 7, 7), 3)).isEmpty();
        assertThat(Crops.next(crop("beetroots", 1, 3), 3)).hasValue(3);
        assertThat(Crops.next(crop("melon_stem", 5, 7), 3)).hasValue(7);
        assertThat(Crops.next(crop("cocoa", 0, 2), 1)).hasValue(1);
        assertThat(Crops.next(crop("sweet_berry_bush", 1, 3), 7)).hasValue(3);
        assertThat(Crops.next(crop("wheat", 3, 5), 7)).hasValue(5);
        assertThat(Crops.next(crop("wheat", 2, 7), 0)).isEmpty();
        assertThat(Crops.next(crop("wheat", 2, 7), Integer.MAX_VALUE)).hasValue(7);
    }

    @Test
    void theTorchflowerAndPitcherCropsGrowOnlyWhileTheyStayOneBlock() {
        assertThat(Crops.next(crop("torchflower_crop", 0, 1), 3)).hasValue(1);
        assertThat(Crops.next(crop("torchflower_crop", 1, 1), 3)).isEmpty();
        assertThat(Crops.next(crop("pitcher_crop", 0, 4), 1)).hasValue(1);
        assertThat(Crops.next(crop("pitcher_crop", 1, 4), 7)).hasValue(2);
        assertThat(Crops.next(crop("pitcher_crop", 2, 4), 7)).isEmpty();
        assertThat(Crops.next(new Crops.Crop("pitcher_crop", 1, 4, true), 1)).isEmpty();
    }

    @Test
    void onlyTheLowerHalfOfAGrownPitcherCropIsGrown() {
        assertThat(Crops.grown(new Crops.Crop("pitcher_crop", 4, 4, false))).isTrue();
        assertThat(Crops.grown(new Crops.Crop("pitcher_crop", 4, 4, true))).isFalse();
        assertThat(Crops.grown(new Crops.Crop("pitcher_crop", 3, 4, false))).isFalse();
    }

    @Test
    void aBlockWhoseAgeIsAGrowthTimerIsNeverGrownNorGrown() {
        List<Crops.Crop> timers = List.of(crop("sugar_cane", 15, 15), crop("cactus", 15, 15), crop("bamboo", 1, 1),
            crop("kelp", 25, 25), crop("cave_vines", 25, 25), crop("weeping_vines", 25, 25),
            crop("twisting_vines", 25, 25), crop("chorus_flower", 5, 5), crop("mangrove_propagule", 4, 4),
            crop("fire", 15, 15), crop("sugar_cane", 0, 15), crop("cactus", 3, 15));

        assertThat(timers).allSatisfy(timer -> {
            assertThat(Crops.grown(timer)).as(timer.toString()).isFalse();
            assertThat(Crops.next(timer, 7)).as(timer.toString()).isEmpty();
        });
        assertThat(Crops.grown(null)).isFalse();
    }

    @Test
    void exactlyTheTenCropsGrownFromASeedArePlanted() {
        List<String> blocks = List.of("wheat", "carrots", "potatoes", "beetroots", "nether_wart", "melon_stem",
            "pumpkin_stem", "sweet_berry_bush", "torchflower_crop", "pitcher_crop", "cocoa", "hay_block", "pumpkin",
            "melon", "carved_pumpkin", "jack_o_lantern", "attached_melon_stem", "attached_pumpkin_stem",
            "torchflower", "pitcher_plant", "oak_sapling", "sugar_cane", "cactus", "bamboo", "kelp", "stone",
            "wheat_seeds", "pitcher_pod", "torchflower_seeds", "");

        assertThat(blocks.stream().filter(Crops::plantable)).containsExactly("wheat", "carrots", "potatoes",
            "beetroots", "nether_wart", "melon_stem", "pumpkin_stem", "sweet_berry_bush", "torchflower_crop",
            "pitcher_crop");
    }
}
