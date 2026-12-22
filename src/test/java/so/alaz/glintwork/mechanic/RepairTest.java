package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

class RepairTest {

    private static final String ID = "hellforged";
    private static final String REPAIR = "{type: repair, amount: {base: 1, per-level: 1}}";
    private static final String CHANGED = "An item that carried hellforged changed before the repair, so it was left"
        + " alone.";
    private static final String NOTHING_LOST = "No item that carries hellforged has lost durability it can regain.";

    private final List<String> calls = new ArrayList<>();
    private final FakeRepair repair = new FakeRepair(calls);
    private final RepairStats stats = new RepairStats();
    private final EngineTypes types = EngineTypes.empty();
    private final List<String> errors = new ArrayList<>();
    private final DefinitionParser parser;
    private final Player self = Fakes.player("self");
    private EnchantmentDefinition definition;
    private EnchantmentRegistry registry;
    private Pipeline pipeline;
    private Attempt last;

    RepairTest() throws Exception {
        BuiltInTriggers.register(types.triggers());
        RepairEffects.register(types, new RepairEffects.Context(repair, stats));
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("armor"), Set.of(), Set.of("common")));
        load("", REPAIR);
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    /** Makes the pipeline for {@value #ID}, whose interval trigger has {@code extra} and runs {@code effects}. */
    private void load(String extra, String effects) throws Exception {
        definition = parser.parse(ID, ID + ".yml", yaml("config-version: 1\nmax-level: 4\ngroups: [armor]\n"
            + "triggers:\n  - trigger: interval\n" + extra + "    effects: [" + effects + "]\n")).entry();
        registry = EnchantmentRegistry.of(List.of(definition));
        pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> false, () -> new Budget(8, 8),
            (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
    }

    /** An item in {@code slot} with {@value #ID} at {@code level}, as the trigger reads it. */
    private Held carrier(Slot slot, int level) {
        return new Held(slot, StoredEnchant.of(ItemState.EMPTY.with(ID, level), registry));
    }

    /** An item in {@code slot} with another active enchantment only. */
    private static Held other(Slot slot) {
        return new Held(slot, List.of(new StoredEnchant("savior", 2, null, null)));
    }

    /** One check of the interval trigger on {@code held}; gives how the attempt ended. */
    private Attempt.Outcome check(Held... held) {
        pipeline.fire(BuiltInTriggers.INTERVAL, self, List.of(held), activation -> { });
        assertThat(errors).isEmpty();
        last = pipeline.trace().checks(self.getUniqueId()).getLast().latest();
        return last.outcome();
    }

    /** The value of the line on repairs. */
    private String line() {
        return stats.lines().getFirst().value();
    }

    @Test
    void mixedArmorRepairsEachCarrierAndNothingElse() {
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(100, ID))
            .put("self", Slot.MAIN_HAND, FakeRepair.Item.of(10, ID))
            .put("self", Slot.FEET, FakeRepair.Item.of(50, "savior"));

        assertThat(check(carrier(Slot.CHEST, 4), other(Slot.FEET), carrier(Slot.MAIN_HAND, 1)))
            .isEqualTo(Attempt.Outcome.FIRED);

        assertThat(last.notes()).containsExactly("On 2 items; it counts once, at its highest level, 4.");
        assertThat(calls).containsExactly("repair self chest 4", "repair self main_hand 1");
        assertThat(repair.lost("self", Slot.CHEST)).isEqualTo(96);
        assertThat(repair.lost("self", Slot.MAIN_HAND)).isEqualTo(9);
        assertThat(repair.lost("self", Slot.FEET)).isEqualTo(50);
        assertThat(line()).isEqualTo("2 items, 5 points, 0 skipped");
    }

    @Test
    void eachCarrierUsesItsOwnLevel() throws Exception {
        load("", "{type: repair, amount: {base: 1, per-level: 2}}");
        for (Slot slot : List.of(Slot.HEAD, Slot.CHEST, Slot.LEGS, Slot.FEET)) {
            repair.put("self", slot, FakeRepair.Item.of(50, ID));
        }

        check(carrier(Slot.HEAD, 2), carrier(Slot.CHEST, 1), carrier(Slot.LEGS, 4), carrier(Slot.FEET, 3));

        assertThat(calls).containsExactly("repair self head 3", "repair self chest 1", "repair self legs 7",
            "repair self feet 5");
        assertThat(line()).isEqualTo("4 items, 16 points, 0 skipped");
    }

    @Test
    void theAmountIsRoundedToWholePoints() throws Exception {
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(50, ID));
        load("", "{type: repair, amount: 2.5}");
        check(carrier(Slot.CHEST, 1));
        load("", "{type: repair, amount: 2.4}");
        check(carrier(Slot.CHEST, 1));

        assertThat(calls).containsExactly("repair self chest 3", "repair self chest 2");
    }

    @Test
    void anUnbreakableOrUndamagedItemIsSkipped() {
        repair.put("self", Slot.CHEST, FakeRepair.Item.unbreakable(30, ID))
            .put("self", Slot.LEGS, FakeRepair.Item.of(0, ID))
            .put("self", Slot.FEET, FakeRepair.Item.of(5, ID));

        assertThat(check(carrier(Slot.CHEST, 4), carrier(Slot.LEGS, 4), carrier(Slot.FEET, 4)))
            .isEqualTo(Attempt.Outcome.FIRED);

        assertThat(calls).containsExactly("repair self feet 4");
        assertThat(repair.lost("self", Slot.CHEST)).isEqualTo(30);
        assertThat(repair.lost("self", Slot.FEET)).isEqualTo(1);
        assertThat(line()).isEqualTo("1 items, 4 points, 2 skipped");

        repair.put("self", Slot.FEET, FakeRepair.Item.of(0, ID));

        assertThat(check(carrier(Slot.CHEST, 4), carrier(Slot.LEGS, 4), carrier(Slot.FEET, 4)))
            .isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(last.notes()).endsWith(NOTHING_LOST);
        assertThat(calls).hasSize(1);
        assertThat(line()).isEqualTo("1 items, 4 points, 5 skipped");
    }

    @Test
    void anItemSwappedBeforeTheWriteIsNotRepaired() {
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(20, ID));
        repair.meanwhile = () -> repair.put("self", Slot.CHEST, FakeRepair.Item.of(20));

        assertThat(check(carrier(Slot.CHEST, 4))).isEqualTo(Attempt.Outcome.UNCHANGED);

        assertThat(last.notes()).containsExactly(CHANGED);
        assertThat(calls).containsExactly("repair self chest 4");
        assertThat(repair.lost("self", Slot.CHEST)).isEqualTo(20);
        assertThat(line()).isEqualTo("0 items, 0 points, 1 skipped");
    }

    @Test
    void anItemThatNoLongerCarriesItWhenReadIsLeftAlone() {
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(20, "savior"))
            .put("self", Slot.LEGS, FakeRepair.Item.of(0, ID));

        assertThat(check(carrier(Slot.CHEST, 4), carrier(Slot.LEGS, 4))).isEqualTo(Attempt.Outcome.UNCHANGED);

        assertThat(last.notes()).endsWith(CHANGED);
        assertThat(calls).isEmpty();
        assertThat(repair.lost("self", Slot.CHEST)).isEqualTo(20);
        assertThat(line()).isEqualTo("0 items, 0 points, 2 skipped");
    }

    @Test
    void aCreativePlayerIsNotRepairedAndTheAttemptIsUnchanged() throws Exception {
        load("    cooldown: 10s\n", REPAIR);
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(20, ID)).put("self", Slot.LEGS, FakeRepair.Item.of(20, ID));
        repair.idle.add("self");

        assertThat(check(carrier(Slot.CHEST, 4), carrier(Slot.LEGS, 2))).isEqualTo(Attempt.Outcome.UNCHANGED);

        assertThat(last.notes()).endsWith("Only a connected player in survival or adventure mode has items"
            + " repaired.", "The cooldown was given back.");
        assertThat(calls).isEmpty();
        assertThat(repair.lost("self", Slot.CHEST)).isEqualTo(20);
        assertThat(line()).isEqualTo("0 items, 0 points, 2 skipped");

        repair.idle.clear();

        assertThat(check(carrier(Slot.CHEST, 4), carrier(Slot.LEGS, 2))).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(calls).containsExactly("repair self chest 4", "repair self legs 2");
        assertThat(check(carrier(Slot.CHEST, 4), carrier(Slot.LEGS, 2))).isEqualTo(Attempt.Outcome.COOLDOWN);
    }

    @Test
    void damageNeverGoesBelowZero() {
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(3, ID));

        assertThat(check(carrier(Slot.CHEST, 4))).isEqualTo(Attempt.Outcome.FIRED);

        assertThat(calls).containsExactly("repair self chest 3");
        assertThat(repair.lost("self", Slot.CHEST)).isZero();
        assertThat(line()).isEqualTo("1 items, 3 points, 0 skipped");
    }

    @Test
    void nothingRepairedIsUnchanged() throws Exception {
        load("    cooldown: 10s\n", REPAIR);
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(0, ID));

        assertThat(check(carrier(Slot.CHEST, 4))).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(last.notes()).containsExactly(NOTHING_LOST, "The cooldown was given back.");

        repair.put("self", Slot.CHEST, FakeRepair.Item.of(8, ID));

        assertThat(check(carrier(Slot.CHEST, 4))).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(repair.lost("self", Slot.CHEST)).isEqualTo(4);
    }

    @Test
    void withoutAnItemInASlotThatCarriesItNothingIsRepaired() throws Exception {
        TypeUse use = definition.bindings(BuiltInTriggers.INTERVAL).getFirst().effects().getFirst();
        StoredEnchant disabled = new StoredEnchant(ID, 4, definition, StoredEnchant.Inactive.DISABLED);
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(20, ID)).put("self", Slot.LEGS, FakeRepair.Item.of(20, ID));

        Held shot = new Held(null, StoredEnchant.of(ItemState.EMPTY.with(ID, 4), registry));
        for (List<Held> held : List.of(List.<Held>of(), List.of(shot), List.of(new Held(Slot.CHEST,
            List.of(disabled))))) {
            Activation activation = new Activation(BuiltInTriggers.INTERVAL, self, ID, 4, Slot.CHEST)
                .set(Keys.HELD, held);
            types.effects().find(Repair.ID).orElseThrow().apply(activation, use.options());
            assertThat(TestActivations.notes(activation)).as(held.toString())
                .containsExactly("No item carries hellforged in a slot where it counts.");
        }
        assertThat(check(shot)).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(last.notes()).containsExactly("No item carries hellforged in a slot where it counts.");

        Activation activation = new Activation(BuiltInTriggers.INTERVAL, self, ID, 4, Slot.CHEST)
            .set(Keys.HELD, List.of(new Held(Slot.CHEST, List.of(disabled)), carrier(Slot.LEGS, 2)));
        types.effects().find(Repair.ID).orElseThrow().apply(activation, use.options());
        assertThat(TestActivations.notes(activation)).isEmpty();
        assertThat(calls).containsExactly("repair self legs 2");
    }
}
