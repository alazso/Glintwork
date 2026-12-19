package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInConditions;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.TestActivations;

/** The shipped farming enchantment files and {@code groups.yml}, loaded through the catalog, against player builds. */
class FarmingCatalogTest {

    @TempDir
    Path folder;

    private final AtomicReference<Catalog> catalog = new AtomicReference<>();
    private final FakeWorld world = new FakeWorld();
    private final FakeBreaker breaker = new FakeBreaker(world);
    private final FakePlacer placer = new FakePlacer(world);
    private final FakeFarm farm = new FakeFarm(world);
    private final EngineTypes types = EngineTypes.empty();

    /**
     * The jar's {@code groups.yml}, {@code categories.yml} and index, and of its enchantment files only the farming
     * ones.
     */
    private static InputStream farming(String name) {
        return name.startsWith("enchantments/") && !Set.of("enchantments/index.txt", "enchantments/harvester.yml",
            "enchantments/tiller.yml", "enchantments/planter.yml", "enchantments/greenthumb.yml").contains(name)
            ? null : FarmingCatalogTest.class.getResourceAsStream("/" + name);
    }

    private void load() throws Exception {
        BuiltInTriggers.register(types.triggers());
        Names names = new Names(List::of, List::of, List::of, List::of, List::of,
            () -> Vocabulary.parsing().map(Vocabulary::groups).orElse(Set.of()),
            () -> Vocabulary.parsing().map(Vocabulary::blockGroups).orElse(Set.of()));
        Host host = (Host) Proxy.newProxyInstance(FarmingCatalogTest.class.getClassLoader(),
            new Class<?>[] {Host.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "blockIn" -> ((Collection<?>) arguments[1]).stream().anyMatch(group -> catalog.get().groups()
                    .holdsBlock((String) group, world.type((Block) arguments[0])));
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        BuiltInConditions.register(types, host, names, Relations.NONE);
        MiningLimit limit = new MiningLimit(() -> 64, () -> 0L);
        FarmStats stats = new FarmStats();
        FarmEffects.register(types, names, new FarmEffect.Context(placer, world, farm, () -> catalog.get().groups(),
            limit, stats), new BlockEffect.Context(breaker, world, () -> catalog.get().groups(), limit,
            stats.harvests()));
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        catalog.set(Catalog.load(folder, FarmingCatalogTest::farming, types, new TestMaterials(), logger));
    }

    /**
     * Mines the block at {@code pos} with the shipped {@code id}: for each binding whose conditions hold, its index
     * and then the notes of its effects.
     */
    private List<String> mine(String id, Pos pos) {
        return fire(BuiltInTriggers.BLOCK_MINED, id, pos, BlockFace.UP);
    }

    /** Uses the tool with the shipped {@code id} on the block at {@code pos} from {@code face}, as {@link #mine}. */
    private List<String> use(String id, Pos pos, BlockFace face) {
        return fire(BuiltInTriggers.BLOCK_USE, id, pos, face);
    }

    private List<String> fire(String trigger, String id, Pos pos, BlockFace face) {
        Player player = Fakes.player("farmer");
        List<TriggerBinding> bindings = catalog.get().enchantments().find(id).orElseThrow().triggers();
        List<String> lines = new ArrayList<>();
        for (int index = 0; index < bindings.size(); index++) {
            Activation activation = TestActivations.open(new Activation(trigger, player, id, 1, Slot.MAIN_HAND)
                .set(Keys.BLOCK, FakeWorld.block(pos.x(), pos.y(), pos.z())).set(Keys.FACE, face),
                new Budget(16, 64));
            TriggerBinding binding = bindings.get(index);
            if (binding.conditions().stream().allMatch(use ->
                types.conditions().find(use.type()).orElseThrow().test(activation, use.options()))) {
                lines.add("binding " + index);
                for (TypeUse use : binding.effects()) {
                    types.effects().find(use.type()).orElseThrow().apply(activation, use.options());
                }
                lines.addAll(TestActivations.notes(activation));
            }
        }
        return lines;
    }

    @Test
    void theShippedFarmingToolsLeaveBuilds() throws Exception {
        load();
        Pos wheat = new Pos(0, 64, 0);
        world.fill(new Pos(-1, 63, -1), new Pos(1, 63, 1), "farmland");
        world.crop(wheat, "wheat", 7, 7).crop(new Pos(1, 64, 0), "wheat", 7, 7).crop(new Pos(-1, 64, 0), "wheat", 4, 7);
        world.set(new Pos(0, 64, 1), "hay_block").set(new Pos(0, 64, -1), "melon").set(new Pos(1, 64, 1), "pumpkin")
            .set(new Pos(1, 64, -1), "pitcher_plant").set(new Pos(-1, 64, -1), "torchflower");
        world.crop(new Pos(-1, 64, 1), "sugar_cane", 15, 15);

        assertThat(mine("harvester", wheat))
            .containsExactly("binding 0", "crop_break broke 1 of 1 more block.", "Left in place: 1 not grown.");
        assertThat(breaker.broken).containsExactly(new Pos(1, 64, 0));
        assertThat(world.type(new Pos(0, 64, 1))).isEqualTo("hay_block");
        assertThat(world.type(new Pos(-1, 64, 1))).isEqualTo("sugar_cane");
        assertThat(world.type(new Pos(-1, 64, 0))).isEqualTo("wheat");
        assertThat(world.types.entrySet()).filteredOn(entry -> entry.getKey().y() == 63).hasSize(9);

        Pos field = new Pos(0, 64, 10);
        for (int z = 9; z <= 11; z++) {
            world.crop(new Pos(-1, 64, z), "wheat", 7, 7).crop(new Pos(0, 64, z), "wheat", 7, 7);
        }
        world.crop(new Pos(1, 64, 9), "carrots", 7, 7).crop(new Pos(1, 64, 10), "beetroots", 3, 3)
            .crop(new Pos(1, 64, 11), "potatoes", 7, 7);
        world.fill(new Pos(2, 64, 9), new Pos(2, 64, 11), "oak_fence");
        breaker.broken.clear();
        assertThat(mine("harvester", field)).containsExactly("binding 0", "crop_break broke 8 of 8 more blocks.");
        assertThat(breaker.broken).contains(new Pos(1, 64, 9), new Pos(1, 64, 10), new Pos(1, 64, 11));

        world.crop(field, "wheat", 6, 7);
        world.crop(new Pos(-1, 64, 10), "wheat", 7, 7);
        breaker.broken.clear();
        assertThat(mine("harvester", field))
            .containsExactly("binding 0", "The mined crop wheat is not grown, so nothing more broke.");
        assertThat(mine("harvester", new Pos(-1, 64, 1))).isEmpty();
        assertThat(mine("harvester", new Pos(0, 64, 1))).isEmpty();
        assertThat(breaker.broken).isEmpty();

        Pos lawn = new Pos(0, 64, 20);
        world.set(lawn, "grass_block").set(new Pos(0, 64, 21), "dirt_path").set(new Pos(-1, 64, 20), "coarse_dirt")
            .set(new Pos(1, 64, 20), "rooted_dirt").set(new Pos(0, 64, 19), "podzol")
            .set(new Pos(-1, 64, 21), "dirt").facing(new Pos(-2, 64, 21), "wall_torch", BlockFace.WEST)
            .set(new Pos(1, 64, 21), "dirt").set(new Pos(1, 65, 21), "white_carpet")
            .set(new Pos(-1, 64, 19), "grass_block").set(new Pos(1, 64, 19), "dirt");
        assertThat(use("tiller", lawn, BlockFace.UP)).containsExactly("binding 0",
            "soil_till tilled 2 of 2 more blocks.",
            "Left as they are: 1 with something on top, 1 with something hanging on a side.");
        assertThat(world.type(new Pos(-1, 64, 19))).isEqualTo("farmland");
        assertThat(world.type(new Pos(1, 64, 19))).isEqualTo("farmland");
        assertThat(world.type(new Pos(0, 64, 21))).isEqualTo("dirt_path");
        assertThat(world.type(new Pos(-1, 64, 20))).isEqualTo("coarse_dirt");
        assertThat(world.type(new Pos(1, 64, 20))).isEqualTo("rooted_dirt");
        assertThat(world.type(new Pos(0, 64, 19))).isEqualTo("podzol");
        assertThat(world.type(new Pos(-1, 64, 21))).isEqualTo("dirt");
        assertThat(world.type(new Pos(1, 64, 21))).isEqualTo("dirt");
        assertThat(world.type(lawn)).isEqualTo("grass_block");
        assertThat(use("tiller", new Pos(0, 64, 21), BlockFace.UP)).isEmpty();
        assertThat(use("tiller", new Pos(-1, 64, 20), BlockFace.UP)).isEmpty();

        Pos bed = new Pos(0, 64, 30);
        world.fill(new Pos(-1, 64, 29), new Pos(1, 64, 31), "farmland");
        world.fill(new Pos(-1, 65, 29), new Pos(1, 65, 31), "white_carpet");
        farm.seeds(FarmServer.OFF_HAND, "wheat", 16).seeds(1, "carrots", 16);
        placer.calls.clear();
        assertThat(use("planter", bed, BlockFace.NORTH))
            .containsExactly("binding 0", "Left as they are: 9 with something on top.");
        assertThat(placer.calls).isEmpty();
        assertThat(farm.amount(FarmServer.OFF_HAND)).isEqualTo(16);
        assertThat(farm.amount(1)).isEqualTo(16);
        world.fill(new Pos(-1, 65, 29), new Pos(1, 65, 31), "air");
        assertThat(use("planter", bed, BlockFace.UP)).containsExactly("binding 0", "seed_plant planted 9 of 9 blocks.",
            "It took 9 seeds: 9 from the off hand and 0 from the hotbar.");
        assertThat(farm.amount(FarmServer.OFF_HAND)).isEqualTo(7);

        Pos sapling = new Pos(0, 64, 40);
        world.set(sapling, "oak_sapling");
        world.crop(new Pos(1, 64, 40), "wheat", 2, 7).crop(new Pos(-1, 64, 40), "wheat", 7, 7);
        placer.calls.clear();
        assertThat(use("greenthumb", sapling, BlockFace.UP)).isEmpty();
        assertThat(placer.calls).isEmpty();
        assertThat(use("greenthumb", new Pos(-1, 64, 40), BlockFace.UP)).containsExactly("binding 0",
            "The crop wheat is fully grown, so nothing grew and the tool took no damage.");
        assertThat(use("greenthumb", new Pos(1, 64, 40), BlockFace.UP))
            .containsExactly("binding 0", "crop_grow grew wheat from stage 2 to 5.");
        assertThat(world.type(sapling)).isEqualTo("oak_sapling");
    }
}
