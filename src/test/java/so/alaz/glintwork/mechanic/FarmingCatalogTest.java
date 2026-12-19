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
    private final EngineTypes types = EngineTypes.empty();

    /** The jar's {@code groups.yml}, {@code categories.yml} and index, and of its enchantment files only Harvester. */
    private static InputStream harvester(String name) {
        return name.startsWith("enchantments/") && !name.equals("enchantments/index.txt")
            && !name.equals("enchantments/harvester.yml") ? null
            : FarmingCatalogTest.class.getResourceAsStream("/" + name);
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
        FarmEffects.register(types, names, new BlockEffect.Context(breaker, world, () -> catalog.get().groups(),
            new MiningLimit(() -> 64, () -> 0L), new FarmStats().harvests()));
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        catalog.set(Catalog.load(folder, FarmingCatalogTest::harvester, types, new TestMaterials(), logger));
    }

    /**
     * Mines the block at {@code pos} with the shipped {@code id}: for each binding whose conditions hold, its index
     * and then the notes of its effects.
     */
    private List<String> mine(String id, Pos pos) {
        Player player = Fakes.player("farmer");
        List<TriggerBinding> bindings = catalog.get().enchantments().find(id).orElseThrow().triggers();
        List<String> lines = new ArrayList<>();
        for (int index = 0; index < bindings.size(); index++) {
            Activation activation = TestActivations.open(new Activation(BuiltInTriggers.BLOCK_MINED, player, id, 1,
                Slot.MAIN_HAND).set(Keys.BLOCK, FakeWorld.block(pos.x(), pos.y(), pos.z()))
                .set(Keys.FACE, BlockFace.UP), new Budget(16, 64));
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
    }
}
