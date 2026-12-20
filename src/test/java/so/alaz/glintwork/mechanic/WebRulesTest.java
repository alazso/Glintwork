package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.mechanic.WebLedger.Replaced;

/** Where a web may go, against the blocks players build around the spot an arrow struck. */
class WebRulesTest {

    private static final Pos SPOT = new Pos(5, 64, 5);
    private static final List<Pos> DIAGONALS = List.of(SPOT.offset(1, 0, 1), SPOT.offset(-1, 0, 1),
        SPOT.offset(1, 0, -1), SPOT.offset(-1, 0, -1), SPOT.offset(1, 1, 0), SPOT.offset(0, -1, 1));

    private final FakeWebs world = new FakeWebs();

    private FakeWebs lawn() {
        for (int x = 3; x <= 7; x++) {
            for (int z = 3; z <= 7; z++) {
                world.set(new Pos(x, 63, z), "grass_block");
            }
        }
        return world;
    }

    private WebRules.Verdict judge() {
        return WebRules.judge(world.view(world.block(SPOT)));
    }

    private static Pos side(BlockFace face) {
        return SPOT.offset(face.getModX(), face.getModY(), face.getModZ());
    }

    @Test
    void airAndCaveAirTakeAWeb() {
        lawn();
        assertThat(judge()).isEqualTo(new WebRules.Verdict(Replaced.AIR, ""));
        assertThat(judge().allowed()).isTrue();

        world.set(SPOT, "cave_air");
        assertThat(judge()).isEqualTo(new WebRules.Verdict(Replaced.CAVE_AIR, ""));
    }

    @Test
    void shortGrassFernShortDryGrassAndOneSnowLayerTakeAWebAndArePutBack() {
        lawn();
        Map<String, Replaced> plants = Map.of("short_grass", Replaced.SHORT_GRASS, "fern", Replaced.FERN,
            "short_dry_grass", Replaced.SHORT_DRY_GRASS);
        plants.forEach((type, replaced) -> {
            world.set(SPOT, type);
            assertThat(judge().replaced()).as(type).isEqualTo(replaced);
        });

        world.snow(SPOT, 1);
        assertThat(judge().replaced()).isEqualTo(Replaced.SNOW);
        assertThat(Replaced.SNOW.type()).isEqualTo("snow");
    }

    @ParameterizedTest
    @ValueSource(strings = {"wheat", "carrots", "poppy", "dandelion", "tall_grass", "large_fern", "water", "lava",
        "light", "cobweb", "torch", "rail", "redstone_wire", "sweet_berry_bush", "sugar_cane", "bubble_column",
        "stone", "chest"})
    void aWebNeverReplacesACropAFlowerTallGrassThickSnowWaterLavaOrALight(String type) {
        lawn().set(SPOT, type);

        assertThat(judge()).isEqualTo(new WebRules.Verdict(null, "the spot holds " + type
            + ", which a web never replaces"));
        assertThat(judge().allowed()).isFalse();
    }

    @Test
    void snowOfMoreThanOneLayerTakesNoWeb() {
        lawn().snow(SPOT, 2);
        assertThat(judge().reason()).isEqualTo("the spot holds snow of 2 layers, which a web never replaces");

        world.snow(SPOT, 8);
        assertThat(judge().reason()).isEqualTo("the spot holds snow of 8 layers, which a web never replaces");
        world.set(SPOT, "snow_block");
        assertThat(judge().reason()).isEqualTo("the spot holds snow_block, which a web never replaces");
    }

    @Test
    void aSpotOutsideTheBuildHeightTakesNoWeb() {
        for (int y : new int[] {FakeWebs.MIN_Y - 1, FakeWebs.MAX_Y, FakeWebs.MAX_Y + 40}) {
            assertThat(WebRules.judge(world.view(world.block(0, y, 0))).reason())
                .isEqualTo("the spot is outside the build height");
        }
        assertThat(WebRules.judge(world.view(world.block(0, FakeWebs.MAX_Y - 1, 0))).allowed()).isTrue();
        assertThat(WebRules.judge(world.view(world.block(0, FakeWebs.MIN_Y, 0))).allowed()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"farmland", "dirt_path"})
    void aWebNeverTurnsFarmlandOrAPathToDirt(String soil) {
        lawn().set(SPOT.offset(0, -1, 0), soil);

        assertThat(judge().reason()).isEqualTo("the block below is " + soil + ", which turns to dirt under a web");
        world.set(SPOT, "short_grass");
        assertThat(judge().allowed()).isFalse();
    }

    @Test
    void aWebOverGrassIsFine() {
        lawn();
        for (String ground : List.of("grass_block", "dirt", "stone", "oak_slab", "snow_block", "sand", "glass")) {
            world.set(SPOT.offset(0, -1, 0), ground);
            assertThat(judge().allowed()).as(ground).isTrue();
        }
        world.set(SPOT.offset(1, -1, 0), "farmland").set(SPOT.offset(0, -2, 0), "farmland");
        assertThat(judge().allowed()).isTrue();
    }

    @Test
    void aWebNeverBreaksACactusBesideIt() {
        for (BlockFace side : WebView.SIDES) {
            world.cells.clear();
            lawn().set(side(side), "cactus");
            assertThat(judge().reason()).as(side.name()).isEqualTo("a cactus beside the spot would break");
        }
        world.cells.clear();
        lawn();
        DIAGONALS.forEach(pos -> world.set(pos, "cactus"));
        world.set(SPOT.offset(0, -1, 0), "sand").set(SPOT.offset(0, -2, 0), "sand");
        assertThat(judge().allowed()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"chorus_plant", "chorus_flower"})
    void aWebNeverGoesOnAnyFaceOfAChorusPlantOrFlower(String type) {
        for (BlockFace face : WebView.FACES) {
            world.cells.clear();
            lawn().set(side(face), type);
            assertThat(judge().reason()).as(face.name()).isEqualTo("a " + type + " beside the spot could break");
        }
        world.cells.clear();
        lawn();
        DIAGONALS.forEach(pos -> world.set(pos, type));
        assertThat(judge().allowed()).isTrue();
    }

    @Test
    void aWebNeverGoesAboveTheStemOfAChorusTreeNorUnderOrBesideItsBranchesAndFlowers() {
        world.set(SPOT.offset(0, -3, 0), "end_stone").fill(SPOT.offset(0, -2, 0), SPOT.offset(0, -1, 0),
            "chorus_plant").set(SPOT.offset(1, -1, 0), "chorus_plant").set(SPOT.offset(1, 0, 0), "chorus_flower");

        assertThat(judge().reason()).isEqualTo("a chorus_plant beside the spot could break");
        assertThat(WebRules.judge(world.view(world.block(SPOT.offset(1, -2, 0)))).reason())
            .isEqualTo("a chorus_plant beside the spot could break");
        assertThat(WebRules.judge(world.view(world.block(SPOT.offset(2, 0, 0)))).reason())
            .isEqualTo("a chorus_flower beside the spot could break");
        assertThat(WebRules.judge(world.view(world.block(SPOT.offset(-1, 1, 0)))).allowed()).isTrue();
    }

    @Test
    void aWebNeverPulsesAnObserverThatWatchesTheSpot() {
        for (BlockFace face : WebView.FACES) {
            world.cells.clear();
            lawn().facing(side(face), "observer", face.getOppositeFace());
            assertThat(judge().reason()).as(face.name()).isEqualTo("an observer watches the spot");

            world.facing(side(face), "observer", face);
            assertThat(judge().allowed()).as("facing away " + face.name()).isTrue();
            for (BlockFace other : WebView.FACES) {
                if (other != face && other != face.getOppositeFace()) {
                    world.facing(side(face), "observer", other);
                    assertThat(judge().allowed()).as(face.name() + " facing " + other.name()).isTrue();
                }
            }
        }
        world.cells.clear();
        lawn();
        world.facing(SPOT.offset(1, 0, 1), "observer", BlockFace.WEST).facing(SPOT.offset(-1, 1, 0), "observer",
            BlockFace.DOWN);
        assertThat(judge().allowed()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"piston", "sticky_piston", "piston_head", "moving_piston", "dispenser", "dropper"})
    void aWebNeverGoesBesideAPistonItsHeadAMovingPistonADispenserOrADropper(String type) {
        for (BlockFace face : WebView.FACES) {
            world.cells.clear();
            lawn().facing(side(face), type, face);
            assertThat(judge().reason()).as(face.name()).isEqualTo("a " + type + " beside the spot could fire");
            world.facing(side(face), type, face.getOppositeFace());
            assertThat(judge().allowed()).as(face.name()).isFalse();
        }
        world.cells.clear();
        lawn();
        DIAGONALS.forEach(pos -> world.facing(pos, type, BlockFace.UP));
        assertThat(judge().allowed()).isTrue();
    }

    @Test
    void aBlockBesideTheSpotInAChunkThatIsNotReadTakesNoWeb() {
        Pos edge = new Pos(15, 64, 5);
        world.set(edge.offset(0, -1, 0), "grass_block");
        assertThat(WebRules.judge(world.view(world.block(edge))).allowed()).isTrue();

        world.unload(1, 0);
        assertThat(WebRules.judge(world.view(world.block(edge))).reason()).isEqualTo("the spot or a block beside it"
            + " is in a chunk that is not loaded or that another thread runs");
        assertThat(WebRules.judge(world.view(world.block(16, 64, 5))).reason()).isEqualTo("the spot or a block"
            + " beside it is in a chunk that is not loaded or that another thread runs");
        world.load(1, 0);
        world.unowned.add(1L << 32);
        assertThat(WebRules.judge(world.view(world.block(edge))).allowed()).isFalse();
        assertThat(WebRules.judge(world.view(world.block(14, 64, 5))).allowed()).isTrue();
    }

    @Test
    void theRulesRunInOrderAndTheFirstRefusalNamesItsReason() {
        lawn().set(SPOT, "poppy").set(SPOT.offset(0, -1, 0), "farmland").set(side(BlockFace.EAST), "cactus")
            .facing(side(BlockFace.WEST), "piston", BlockFace.UP).set(side(BlockFace.UP), "chorus_flower");
        assertThat(judge().reason()).isEqualTo("the spot holds poppy, which a web never replaces");
        world.set(SPOT, "air");
        assertThat(judge().reason()).isEqualTo("the block below is farmland, which turns to dirt under a web");
        world.set(SPOT.offset(0, -1, 0), "dirt");
        assertThat(judge().reason()).isEqualTo("a cactus beside the spot would break");
        world.set(side(BlockFace.EAST), "observer");
        assertThat(judge().reason()).isEqualTo("a chorus_flower beside the spot could break");
        world.set(side(BlockFace.UP), "air");
        assertThat(judge().reason()).isEqualTo("a piston beside the spot could fire");
        world.facing(side(BlockFace.EAST), "observer", BlockFace.WEST);
        assertThat(judge().reason()).isEqualTo("an observer watches the spot");
    }

    @Test
    void aViewNeedsTheSixFaces() {
        Map<BlockFace, WebView.Cell> five = new HashMap<>();
        WebView.FACES.subList(0, 5).forEach(face -> five.put(face, WebView.Cell.of("air")));

        assertThatThrownBy(() -> new WebView(WebView.Cell.of("air"), five)).isInstanceOf(NullPointerException.class)
            .hasMessage("WEST");
        assertThatThrownBy(() -> new WebView.Cell(true, null, 0, null)).isInstanceOf(NullPointerException.class);
        assertThat(WebView.SIDES).containsExactly(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);
        assertThat(WebView.Cell.UNREAD.read()).isFalse();
    }
}
