package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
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

        Files.writeString(folder.resolve("groups.yml"), Files.readString(folder.resolve("groups.yml"))
            + "  my_ores:\n    materials: [stone]\n");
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
}
