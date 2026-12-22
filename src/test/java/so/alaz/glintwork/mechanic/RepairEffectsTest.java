package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Condition;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class RepairEffectsTest {

    private static final String ID = "hellforged";

    private final List<String> calls = new ArrayList<>();
    private final FakeRepair repair = new FakeRepair(calls);
    private final EngineTypes types = EngineTypes.empty();
    private final List<String> errors = new ArrayList<>();
    private final DefinitionParser parser;
    private final Player self = Fakes.player("self");

    RepairEffectsTest() {
        BuiltInTriggers.register(types.triggers());
        RepairEffects.register(types, new RepairEffects.Context(repair, new RepairStats()));
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("armor"), Set.of(), Set.of("common")));
    }

    private static YamlConfiguration yaml(String trigger, String conditions, String effects) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("config-version: 1\nmax-level: 4\ngroups: [armor]\ntriggers:\n  - trigger: " + trigger
            + "\n" + (conditions.isEmpty() ? "" : "    conditions: [" + conditions + "]\n") + "    effects: ["
            + effects + "]\n");
        return yaml;
    }

    private List<ConfigProblem> problems(String trigger, String effects) throws Exception {
        YamlConfiguration yaml = yaml(trigger, "", effects);
        ConfigLoadException failure =
            catchThrowableOfType(ConfigLoadException.class, () -> parser.parse(ID, ID + ".yml", yaml));
        assertThat(failure).as("the file should fail").isNotNull();
        return failure.problems();
    }

    @Test
    void theEffectActsOnlyUnderIntervalAndTheConditionUnderAnyTrigger() {
        Effect effect = types.effects().find(Repair.ID).orElseThrow();
        Condition condition = types.conditions().find(Repair.REPAIRABLE).orElseThrow();

        assertThat(effect.triggers()).containsExactly(BuiltInTriggers.INTERVAL);
        assertThat(effect.stage()).isEqualTo(Effect.Stage.OUTCOME);
        assertThat(effect.options().names()).containsExactly("amount");
        assertThat(effect.description()).contains("each worn or held item that carries the enchantment")
            .endsWith("It acts only under the trigger interval.");
        assertThat(condition.triggers()).isEmpty();
        assertThat(condition.options().names()).isEmpty();
        assertThat(condition.description()).startsWith("Holds when an item that carries the enchantment");
    }

    @Test
    void repairUnderMeleeHitIsAnError() throws Exception {
        assertThat(problems(BuiltInTriggers.MELEE_HIT, "{type: repair, amount: 1}")).singleElement()
            .extracting(ConfigProblem::message).isEqualTo("triggers[0].effects[0].type is repair, which acts only"
                + " under the trigger interval; move it under trigger: interval.");
        assertThat(problems("equip_change", "{type: repair, amount: 1}")).singleElement()
            .extracting(ConfigProblem::path).isEqualTo("triggers[0].effects[0].type");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "{type: repair} | triggers[0].effects[0].amount",
        "{type: repair, amount: 0} | triggers[0].effects[0].amount",
        "{type: repair, amount: 1001} | triggers[0].effects[0].amount",
        "{type: repair, amount: {base: 1, per-level: 1, max: 1001}} | triggers[0].effects[0].amount.max",
    })
    void anAmountOutsideItsRangeOrMissingIsALoadError(String effect, String path) throws Exception {
        assertThat(problems(BuiltInTriggers.INTERVAL, effect)).extracting(ConfigProblem::path).containsExactly(path);
    }

    @Test
    void repairableHoldsOnlyWithADamagedCarrier() throws Exception {
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(parser.parse(ID, ID + ".yml",
            yaml(BuiltInTriggers.INTERVAL, "{type: repairable}", "{type: repair, amount: 2}")).entry()));
        Pipeline pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> false,
            () -> new Budget(8, 8), (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        List<Held> held = List.of(new Held(Slot.CHEST, StoredEnchant.of(ItemState.EMPTY.with(ID, 1), registry)),
            new Held(Slot.LEGS, StoredEnchant.of(ItemState.EMPTY.with(ID, 1), registry)),
            new Held(Slot.FEET, StoredEnchant.of(ItemState.EMPTY.with("savior", 1), registry)));
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(0, ID))
            .put("self", Slot.LEGS, FakeRepair.Item.unbreakable(9, ID))
            .put("self", Slot.FEET, FakeRepair.Item.of(40, "savior"));

        Attempt undamaged = check(pipeline, held);
        assertThat(undamaged.outcome()).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(undamaged.detail()).isEqualTo(Repair.REPAIRABLE);
        assertThat(undamaged.notes()).containsExactly("On 2 items; it counts once, at its highest level, 1.",
            "No item that carries hellforged has lost durability it can regain.");

        repair.put("self", Slot.CHEST, FakeRepair.Item.of(5, ID));
        repair.idle.add("self");

        Attempt creative = check(pipeline, held);
        assertThat(creative.outcome()).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(creative.notes()).endsWith("Only a connected player in survival or adventure mode has items"
            + " repaired.");
        assertThat(calls).isEmpty();

        repair.idle.clear();

        assertThat(check(pipeline, held).outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(calls).containsExactly("repair self chest 2");
        assertThat(repair.lost("self", Slot.FEET)).isEqualTo(40);
        assertThat(errors).isEmpty();
    }

    @Test
    void repairableHoldsUnderAnyTriggerThatGivesItsItems() {
        Condition condition = types.conditions().find(Repair.REPAIRABLE).orElseThrow();
        repair.put("self", Slot.MAIN_HAND, FakeRepair.Item.of(3, ID));
        Held sword = new Held(Slot.MAIN_HAND, List.of(new StoredEnchant(ID, 2, null, null)));

        Activation hit = new Activation(BuiltInTriggers.MELEE_HIT, self, ID, 2, Slot.MAIN_HAND)
            .set(Keys.HELD, List.of(sword));
        assertThat(condition.test(hit, Options.NONE)).isTrue();
        assertThat(TestActivations.notes(hit)).isEmpty();

        Activation bare = new Activation(BuiltInTriggers.MELEE_HIT, self, ID, 2, Slot.MAIN_HAND);
        assertThat(condition.test(bare, Options.NONE)).isFalse();
        assertThat(TestActivations.notes(bare)).containsExactly("No item carries hellforged in a slot where it"
            + " counts.");
    }

    /** One check of the interval trigger on {@code held}; gives the attempt. */
    private Attempt check(Pipeline pipeline, List<Held> held) {
        pipeline.fire(BuiltInTriggers.INTERVAL, self, held, activation -> { });
        return pipeline.trace().checks(self.getUniqueId()).getLast().latest();
    }
}
