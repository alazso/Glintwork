package so.alaz.glintwork.drop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.CatchBox;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigReader;

class CatchEffectsTest {

    /** The items of the shipped Double Catch. */
    private static final String FISH = "items: [cod, salmon, pufferfish, tropical_fish]";

    private final EngineTypes types = EngineTypes.empty();
    private final Player angler = Fakes.player("angler");
    private final Budget budget = new Budget(1, 1);

    CatchEffectsTest() {
        BuiltInTriggers.register(types.triggers());
        CatchEffects.register(types, new Names(List::of, List::of, List::of, List::of, List::of, List::of, List::of,
            List::of, () -> new TestMaterials().items()));
    }

    private Effect effect() {
        return types.effects().find(CatchEffects.DOUBLE).orElseThrow();
    }

    private Options options(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        ConfigReader reader = new ConfigReader(yaml, "test.yml", line -> { });
        Options options = effect().options().read(reader, "");
        assertThat(reader.problems()).isEmpty();
        return options;
    }

    /** A fish activation of the angler whose reel caught {@code box} from the water, or nothing from it. */
    private Activation reel(@Nullable CatchBox box) {
        Activation activation = TestActivations.open(new Activation(BuiltInTriggers.FISH, angler, "double_catch", 1,
            Slot.MAIN_HAND), budget);
        return box == null ? activation : activation.set(Keys.CATCH, box);
    }

    /** Whether the effect, run with the items of the shipped file on {@code activation}, changed nothing. */
    private boolean unchanged(Activation activation) throws Exception {
        Options options = options(FISH);
        return TestActivations.unchanged(activation, () -> effect().apply(activation, options));
    }

    @Test
    void theEffectChangesTheCatchOfFishWhenTheTriggerFires() {
        Effect effect = effect();

        assertThat(effect.triggers()).containsExactly(BuiltInTriggers.FISH);
        assertThat(effect.stage()).isEqualTo(Effect.Stage.EVENT);
        assertThat(effect.onGenerated()).isTrue();
        assertThat(effect.everyTime()).isFalse();
        assertThat(effect.description()).isEqualTo("Makes the item a reel caught from the water come up as two"
            + " when its type is listed under items, it carries no name, enchantments or other data, and it is not a"
            + " full stack. The second item is part of the caught item, so the experience of the catch stays as it is"
            + " and a reel that a plugin cancels brings up neither.");
        assertThat(effect.options().options()).singleElement().satisfies(option -> {
            assertThat(option.name()).isEqualTo("items");
            assertThat(option.required()).isTrue();
            assertThat(option.description()).isEqualTo("The items that may come up as two, such as cod.");
        });
    }

    @Test
    void aPlainCodOfOneComesUpAsTwo() throws Exception {
        CatchBox box = new CatchBox("cod", 1, 64, true);
        Activation activation = reel(box);

        assertThat(unchanged(activation)).isFalse();

        assertThat(box.asked()).isTrue();
        assertThat(TestActivations.notes(activation)).containsExactly("The caught cod comes up as 2, unless a plugin"
            + " cancels the reel.");
    }

    @Test
    void aStackOfFishComesUpDoubledAtMostAFullStack() throws Exception {
        CatchBox box = new CatchBox("tropical_fish", 40, 64, true);
        Activation activation = reel(box);

        assertThat(unchanged(activation)).isFalse();

        assertThat(box.asked()).isTrue();
        assertThat(TestActivations.notes(activation)).containsExactly("The caught tropical_fish comes up as 64,"
            + " unless a plugin cancels the reel.");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"name_tag", "enchanted_book", "ink_sac", "saddle", "bow"})
    void treasureAndJunkComeUpAsOne(String type) throws Exception {
        CatchBox box = new CatchBox(type, 1, 64, true);
        Activation activation = reel(box);

        assertThat(unchanged(activation)).isTrue();

        assertThat(box.asked()).isFalse();
        assertThat(TestActivations.notes(activation)).containsExactly("The caught " + type + " is not one of the"
            + " items of double_catch.");
    }

    @Test
    void aFishWithANameEnchantmentsOrAPluginsDataComesUpAsOne() throws Exception {
        CatchBox box = new CatchBox("cod", 1, 64, false);
        Activation activation = reel(box);

        assertThat(unchanged(activation)).isTrue();

        assertThat(box.asked()).isFalse();
        assertThat(TestActivations.notes(activation)).containsExactly("The caught cod carries a name, enchantments or"
            + " other data, so it does not come up as two.");
    }

    @Test
    void aFullStackStaysAsItIs() throws Exception {
        CatchBox box = new CatchBox("salmon", 64, 64, true);
        Activation activation = reel(box);

        assertThat(unchanged(activation)).isTrue();

        assertThat(box.asked()).isFalse();
        assertThat(TestActivations.notes(activation)).containsExactly("The caught salmon is a full stack already.");
    }

    @Test
    void aReelWithoutACatchFromTheWaterChangesNothing() throws Exception {
        Activation activation = reel(null);

        assertThat(unchanged(activation)).isTrue();

        assertThat(TestActivations.notes(activation)).containsExactly("Only a catch from the water comes up as two,"
            + " and this reel brought up none.");
    }

    @Test
    void aCatchAnotherEnchantmentAskedForIsNotAskedAgain() throws Exception {
        CatchBox box = new CatchBox("pufferfish", 1, 64, true);
        assertThat(unchanged(reel(box))).isFalse();
        Activation again = reel(box);

        assertThat(unchanged(again)).isTrue();

        assertThat(box.asked()).isTrue();
        assertThat(box.doubled()).isEqualTo(2);
        assertThat(TestActivations.notes(again)).containsExactly("Another enchantment already makes this catch come"
            + " up as two.");
    }

    @Test
    void aDoubledCatchTakesNothingFromTheBudget() throws Exception {
        assertThat(unchanged(reel(new CatchBox("cod", 1, 64, true)))).isFalse();

        assertThat(budget.takeBlock()).isTrue();
        assertThat(budget.takeTarget()).isTrue();
    }

    private static YamlConfiguration file(String trigger, String effect) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("config-version: 1\nmax-level: 3\ngroups: [fishing_rod]\ntriggers:\n  - trigger: " + trigger
            + "\n    effects: [" + effect + "]\n");
        return yaml;
    }

    private DefinitionParser parser() {
        return new DefinitionParser(types, () -> new Vocabulary(Set.of("fishing_rod"), Set.of(), Set.of("common")));
    }

    /** The one problem a file with the effect {@code effect} under {@code trigger} fails to load with. */
    private ConfigProblem problem(String trigger, String effect) {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser().parse("sample", "sample.yml", file(trigger, effect)));
        assertThat(failure).as(effect).isNotNull();
        assertThat(failure.problems()).as(effect).hasSize(1);
        return failure.problems().getFirst();
    }

    @Test
    void theItemsOfTheShippedFileLoadUnderFish() throws Exception {
        assertThat(parser().parse("sample", "sample.yml", file(BuiltInTriggers.FISH, "{type: double_catch, " + FISH
            + "}")).entry().triggers()).hasSize(1);
    }

    @Test
    void anItemThatIsNotOneIsALoadErrorWithAFix() {
        ConfigProblem problem = problem(BuiltInTriggers.FISH, "{type: double_catch, items: [cod, codd]}");

        assertThat(problem.path()).isEqualTo("triggers[0].effects[0].items[1]");
        assertThat(problem.message()).isEqualTo("triggers[0].effects[0].items[1] is \"codd\", which is not an item;"
            + " use cod.");
        assertThat(problem.fix()).isEqualTo("use cod");
    }

    @Test
    void itemsMissingOrEmptyIsALoadError() {
        assertThat(problem(BuiltInTriggers.FISH, "{type: double_catch}").path())
            .isEqualTo("triggers[0].effects[0].items");
        ConfigProblem empty = problem(BuiltInTriggers.FISH, "{type: double_catch, items: []}");
        assertThat(empty.path()).isEqualTo("triggers[0].effects[0].items");
        assertThat(empty.message()).isEqualTo("triggers[0].effects[0].items has no entry; add an item.");
    }

    @Test
    void underAnotherTriggerTheEffectIsALoadError() {
        ConfigProblem problem = problem(BuiltInTriggers.MELEE_HIT, "{type: double_catch, items: [cod]}");

        assertThat(problem.path()).isEqualTo("triggers[0].effects[0].type");
        assertThat(problem.message()).contains("acts only under the trigger fish");
    }
}
