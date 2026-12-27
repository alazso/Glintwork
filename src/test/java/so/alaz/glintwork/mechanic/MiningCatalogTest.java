package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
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

class MiningCatalogTest {

    private static final String DIGGER = """
        config-version: 1
        max-level: 3
        groups: [pickaxe]
        triggers:
          - trigger: block_mined
            effects:
              - {type: vein_break, blocks: my_ores, depth: {base: 2, per-level: 1}}
        """;

    @TempDir
    Path folder;

    private static InputStream shipped(String name) {
        return name.startsWith("enchantments/") ? null : MiningCatalogTest.class.getResourceAsStream("/" + name);
    }

    @Test
    void aBlockGroupAddedToTheGroupsFileIsKnownToValidateAndToTheNextReload() throws Exception {
        AtomicReference<Catalog> catalog = new AtomicReference<>();
        FakeWorld world = new FakeWorld();
        FakeBreaker breaker = new FakeBreaker(world);
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        Names names = new Names(List::of, List::of, List::of, List::of, List::of,
            () -> Vocabulary.parsing().map(Vocabulary::groups).orElse(Set.of()),
            () -> Vocabulary.parsing().map(Vocabulary::blockGroups).orElse(Set.of()));
        MiningEffects.register(types, names, new BlockEffect.Context(breaker, world, () -> catalog.get().groups(),
            new MiningLimit(() -> 64, () -> 0L), new MiningStats()));
        Files.createDirectories(folder.resolve("enchantments"));
        Files.writeString(folder.resolve("enchantments").resolve("digger.yml"), DIGGER);
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);

        catalog.set(Catalog.load(folder, MiningCatalogTest::shipped, types, new TestMaterials(), logger));
        assertThat(catalog.get().enchantments().ids()).isEmpty();
        assertThat(catalog.get().validate()).singleElement().asString()
            .startsWith("digger.yml: triggers[0].effects[0].blocks is \"my_ores\", which is not a block group");

        String groups = Files.readString(folder.resolve("groups.yml"));
        String entities = "\n# The mobs and other entities";
        assertThat(groups.indexOf(entities)).isPositive().isEqualTo(groups.lastIndexOf(entities));
        Files.writeString(folder.resolve("groups.yml"),
            groups.replace(entities, "  my_ores:\n    materials: [stone]\n" + entities));
        assertThat(catalog.get().validate()).isEmpty();
        assertThat(catalog.get().reload()).isTrue();
        assertThat(catalog.get().enchantments().ids()).containsExactly("digger");

        world.fill(new Pos(0, 64, 0), new Pos(3, 64, 0), "stone");
        world.set(new Pos(0, 65, 0), "coal_ore");
        TypeUse use = catalog.get().enchantments().find("digger").orElseThrow().triggers().getFirst().effects()
            .getFirst();
        Activation activation = TestActivations.open(new Activation(BuiltInTriggers.BLOCK_MINED,
            Fakes.player("miner"), "digger", 1, Slot.MAIN_HAND).set(Keys.BLOCK, FakeWorld.block(0, 64, 0))
            .set(Keys.FACE, BlockFace.UP), new Budget(16, 64));
        types.effects().find(use.type()).orElseThrow().apply(activation, use.options());

        assertThat(breaker.broken).containsExactly(new Pos(1, 64, 0), new Pos(2, 64, 0));
        assertThat(world.type(new Pos(0, 65, 0))).isEqualTo("coal_ore");
    }

    /** The jar's {@code groups.yml}, {@code categories.yml} and index, and of its enchantment files only TreeFeller. */
    private static InputStream treeFeller(String name) {
        return name.startsWith("enchantments/") && !name.equals("enchantments/index.txt")
            && !name.equals("enchantments/treefeller.yml") ? null
            : MiningCatalogTest.class.getResourceAsStream("/" + name);
    }

    /**
     * Chops the log at {@code pos} with the shipped TreeFeller at {@code level}: for each binding whose conditions
     * hold, its index and then the notes of its effects.
     */
    private static List<String> chop(EngineTypes types, Catalog catalog, Pos pos, int level) {
        Player player = Fakes.player("chopper");
        List<TriggerBinding> bindings = catalog.enchantments().find("treefeller").orElseThrow().triggers();
        List<String> lines = new ArrayList<>();
        for (int index = 0; index < bindings.size(); index++) {
            Activation activation = TestActivations.open(new Activation(BuiltInTriggers.BLOCK_MINED, player,
                "treefeller", level, Slot.MAIN_HAND).set(Keys.BLOCK, FakeWorld.block(pos.x(), pos.y(), pos.z()))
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
    void theShippedTreeFellerFellsTreesAndFungiButNotBuilds() throws Exception {
        AtomicReference<Catalog> catalog = new AtomicReference<>();
        FakeWorld world = new FakeWorld();
        FakeBreaker breaker = new FakeBreaker(world);
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        Names names = new Names(List::of, List::of, List::of, List::of, List::of,
            () -> Vocabulary.parsing().map(Vocabulary::groups).orElse(Set.of()),
            () -> Vocabulary.parsing().map(Vocabulary::blockGroups).orElse(Set.of()));
        Host host = (Host) Proxy.newProxyInstance(MiningCatalogTest.class.getClassLoader(),
            new Class<?>[] {Host.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "blockIn" -> ((Collection<?>) arguments[1]).stream().anyMatch(group -> catalog.get().groups()
                    .holdsBlock((String) group, world.type((Block) arguments[0])));
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        BuiltInConditions.register(types, host, names, Relations.NONE);
        MiningEffects.register(types, names, new BlockEffect.Context(breaker, world, () -> catalog.get().groups(),
            new MiningLimit(() -> 64, () -> 0L), new MiningStats()));
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        catalog.set(Catalog.load(folder, MiningCatalogTest::treeFeller, types, new TestMaterials(), logger));
        String build = "No log above the mined one has a natural canopy on top of it, so the logs are taken for a"
            + " build and only the mined log broke.";

        world.fill(new Pos(0, 64, 0), new Pos(4, 66, 0), "oak_log");
        world.set(new Pos(2, 65, 1), "shroomlight").set(new Pos(1, 67, 0), "nether_wart_block");
        assertThat(chop(types, catalog.get(), new Pos(0, 64, 0), 5)).containsExactly("binding 0", build);
        assertThat(breaker.broken).isEmpty();

        world.fill(new Pos(0, 64, 10), new Pos(0, 67, 10), "oak_log").set(new Pos(0, 68, 10), "oak_leaves");
        assertThat(chop(types, catalog.get(), new Pos(0, 64, 10), 5))
            .containsExactly("binding 0", "tree_break broke 3 of 3 more blocks.");

        breaker.broken.clear();
        world.fill(new Pos(0, 65, 10), new Pos(0, 67, 10), "oak_log");
        world.fill(new Pos(1, 66, 9), new Pos(3, 66, 11), "spruce_log");
        world.fill(new Pos(-1, 64, 9), new Pos(1, 64, 11), "oak_log");
        assertThat(chop(types, catalog.get(), new Pos(0, 64, 10), 5))
            .containsExactly("binding 0", "tree_break broke 3 of 3 more blocks.");
        assertThat(breaker.broken).containsExactly(new Pos(0, 65, 10), new Pos(0, 66, 10), new Pos(0, 67, 10));
        assertThat(world.type(new Pos(3, 66, 11))).isEqualTo("spruce_log");
        assertThat(world.type(new Pos(1, 64, 11))).isEqualTo("oak_log");

        breaker.broken.clear();
        world.fill(new Pos(20, 64, 0), new Pos(20, 67, 0), "crimson_stem");
        world.fill(new Pos(19, 68, -1), new Pos(21, 68, 1), "nether_wart_block");
        assertThat(chop(types, catalog.get(), new Pos(20, 64, 0), 5))
            .containsExactly("binding 1", "tree_break broke 3 of 3 more blocks.");
        world.fill(new Pos(20, 65, 0), new Pos(20, 67, 0), "crimson_stem");
        world.fill(new Pos(19, 68, -1), new Pos(21, 68, 1), "shroomlight");
        assertThat(chop(types, catalog.get(), new Pos(20, 64, 0), 5)).containsExactly("binding 1", build);
        assertThat(world.type(new Pos(20, 65, 0))).isEqualTo("crimson_stem");

        world.set(new Pos(30, 64, 0), "stripped_oak_log").set(new Pos(31, 64, 0), "oak_wood");
        assertThat(chop(types, catalog.get(), new Pos(30, 64, 0), 5)).isEmpty();
        assertThat(chop(types, catalog.get(), new Pos(31, 64, 0), 5)).isEmpty();
    }
}
