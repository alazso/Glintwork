package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * The farming effects over a {@link FakeWorld} that reads chunk edges as a server does, with a {@link FakeFarm} for
 * the player's items, a {@link FakePlacer} for the changes and a {@link FakeBreaker} for the breaks, and the block
 * groups a test gives.
 */
final class FarmRig {

    final FakeWorld world = new FakeWorld();
    final FakeFarm farm = new FakeFarm(world);
    final FakePlacer placer = new FakePlacer(world);
    final FakeBreaker breaker = new FakeBreaker(world);
    final FarmStats stats = new FarmStats();
    final int[] perWindow = {64};
    final EngineTypes types = EngineTypes.empty();
    boolean sneaking;
    final Player player = Fakes.player("farmer", () -> sneaking);
    final MiningLimit limit = new MiningLimit(() -> perWindow[0], () -> 0L);
    private final AtomicReference<ItemGroups> groups = new AtomicReference<>();

    /** @param groups the text of {@code groups.yml} */
    FarmRig(String groups) throws Exception {
        world.edges = true;
        this.groups.set(ItemGroups.read(StrictYaml.parse(groups, "groups.yml"), "groups.yml",
            new TestMaterials()));
        Names names = new Names(List::of, List::of, List::of, List::of, List::of, () -> this.groups.get().ids(),
            () -> this.groups.get().blockIds());
        FarmEffects.register(types, names, new FarmEffect.Context(placer, world, farm, this.groups::get, limit,
            stats), new BlockEffect.Context(breaker, world, this.groups::get, limit, stats.harvests()));
    }

    /** Replaces the block groups, as a reload does. */
    void groups(String text) throws Exception {
        groups.set(ItemGroups.read(StrictYaml.parse(text, "groups.yml"), "groups.yml", new TestMaterials()));
    }

    Effect effect(String id) {
        return types.effects().find(id).orElseThrow();
    }

    Options options(String id, String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        ConfigReader reader = new ConfigReader(yaml, id + ".yml", line -> { });
        Options options = effect(id).options().read(reader, "");
        assertThat(reader.problems()).isEmpty();
        return options;
    }

    /** An activation of {@code block_use} on the block at {@code pos} from {@code face}, by the main hand. */
    Activation activation(Pos pos, BlockFace face, Budget budget) {
        return TestActivations.open(new Activation(BuiltInTriggers.BLOCK_USE, player, "farming", 1, Slot.MAIN_HAND)
            .set(Keys.BLOCK, FakeWorld.block(pos.x(), pos.y(), pos.z())).set(Keys.FACE, face), budget);
    }

    /** Applies {@code id} with {@code options} to a use of the block at {@code pos}, returning the notes. */
    List<String> use(String id, String options, Pos pos, BlockFace face, Budget budget) throws Exception {
        Activation activation = activation(pos, face, budget);
        effect(id).apply(activation, options(id, options));
        return TestActivations.notes(activation);
    }

    List<String> use(String id, String options, Pos pos) throws Exception {
        return use(id, options, pos, BlockFace.UP, new Budget(16, 64));
    }

    /** The diagnostics lines as text. */
    List<String> lines() {
        return stats.lines().stream().map(Object::toString).toList();
    }

    /** The text of the diagnostics line {@code label} with {@code value}. */
    static String line(String label, String value) {
        return new DiagnosticReport.Line(label, value).toString();
    }
}
