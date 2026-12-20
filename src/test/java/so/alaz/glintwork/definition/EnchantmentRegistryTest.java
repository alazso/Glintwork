package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.ShippedTypes;

class EnchantmentRegistryTest {

    private static final DefinitionParser PARSER = new DefinitionParser(ShippedTypes.of(Set.of()),
        () -> new Vocabulary(Set.of("armor", "sword"), Set.of(), Set.of("common")));

    private static EnchantmentDefinition definition(String id, String... conflicts) {
        return new EnchantmentDefinition(id, true, 1, Set.of("sword"), Set.of(), Set.of(), Set.of(conflicts), List.of(), List.of(),
            new TypeUse("test_mechanic", Options.NONE));
    }

    @Test
    void listsItsEnchantmentsInTheOrderOfTheirIds() {
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition("b"), definition("a")));

        assertThat(registry.ids()).containsExactly("a", "b");
        assertThat(registry.all()).extracting(EnchantmentDefinition::id).containsExactly("a", "b");
        assertThat(registry.size()).isEqualTo(2);
        assertThat(registry.find("a")).isPresent();
        assertThat(registry.find("c")).isEmpty();
    }

    @Test
    void appliesAConflictInBothDirections() {
        EnchantmentRegistry registry =
            EnchantmentRegistry.of(List.of(definition("a", "b", "c"), definition("b"), definition("c")));

        assertThat(registry.conflictsOf("a")).containsExactly("b", "c");
        assertThat(registry.conflictsOf("b")).containsExactly("a");
        assertThat(registry.conflict("c", "a")).isTrue();
        assertThat(registry.conflict("b", "c")).isFalse();
        assertThat(registry.conflictsOf("unknown")).isEmpty();
    }

    @Test
    void refusesAConflictOutsideTheSnapshot() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EnchantmentRegistry.of(List.of(definition("a", "missing"))))
            .withMessageContaining("a conflicts with missing");
    }

    @Test
    void hasAnEmptySnapshot() {
        assertThat(EnchantmentRegistry.EMPTY.size()).isZero();
        assertThat(EnchantmentRegistry.EMPTY.all()).isEmpty();
    }

    @Test
    void namesEverySlot() {
        assertThat(Slot.ids()).containsExactly("head", "chest", "legs", "feet", "main_hand", "off_hand");
        assertThat(Slot.find("main_hand")).contains(Slot.MAIN_HAND);
        assertThat(Slot.find("MAIN_HAND")).isEmpty();
    }

    /**
     * The definition of {@code id}, read with the built-in types, with {@code head} among its root keys and one
     * entry of {@code trigger} that holds {@code entry} and the effects {@code effects} in that order.
     */
    private static EnchantmentDefinition parsed(String id, String head, String trigger, String entry,
                                                String... effects) throws Exception {
        StringBuilder text = new StringBuilder("config-version: 1\n" + head + "max-level: 1\ngroups: [armor]\n"
            + "triggers:\n  - trigger: " + trigger + "\n" + entry + "    effects:\n");
        for (String effect : effects) {
            text.append("      - ").append(effect).append('\n');
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text.toString());
        return PARSER.parse(id, id + ".yml", yaml).entry();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "a hit halved as by Savior | damage_taken | {type: damage_reduce, percent: 50} | true",
        "a hit dodged as by Maneuver | damage_taken | {type: damage_cancel} | true",
        "a hit raised | damage_taken | {type: damage_add, amount: 1}; {type: damage_multiply, factor: 2} | true",
        "a heal and a cancel as by SystemReboot | damage_taken | {type: heal, amount: 1024}; {type: damage_cancel}"
            + " | true",
        "a heal of the wearer as by Enlightened | damage_taken | {type: heal, target: self, amount: 1} | true",
        "a heal of the attacker | damage_taken | {type: heal, target: attacker, amount: 1} | false",
        "damage to the attacker as by Cactus | damage_taken | {type: damage, target: attacker, amount: 1} | false",
        "a cut and a potion on the attacker | damage_taken | {type: damage_reduce, percent: 50};"
            + " {type: potion, target: attacker, potion: weakness, duration: 5s} | false",
        "a potion on the wearer as by Adrenaline | damage_taken | {type: potion, target: self, potion: speed,"
            + " duration: 1s} | false",
        "a fire on the attacker as by Molten | damage_taken | {type: ignite, target: attacker, duration: 2s}"
            + " | false",
        "a throw as by Shockwave | damage_taken | {type: push, target: attacker, power: 2} | false",
        "a damage_multiply of a sword | melee_hit | {type: damage_multiply, factor: 2} | false",
        "a heal on a hit as by Lifesteal | melee_hit | {type: heal, amount: 1} | false"
    })
    void aBindingDefendsOnlyUnderDamageTakenWhenEveryEffectChangesTheHitOrHealsTheWearer(String name, String trigger,
        String effects, boolean defends) throws Exception {
        TriggerBinding binding = parsed("sample", "", trigger, "", effects.split(";\\s*")).triggers().getFirst();

        assertThat(binding.defends()).isEqualTo(defends);
        assertThat(binding.onGenerated()).isFalse();
        assertThat(binding.effects()).hasSize(effects.split(";").length);
    }

    @Test
    void answersGeneratedIsTrueForDamageTakenWithADefenceAndFalseWhenItsBindingsOnlyDamage() throws Exception {
        EnchantmentDefinition cactus = parsed("cactus", "", "damage_taken", "",
            "{type: damage, target: attacker, amount: 1}");
        EnchantmentDefinition sword = parsed("sword", "", "melee_hit", "", "{type: damage_multiply, factor: 2}");
        EnchantmentDefinition asleep = parsed("asleep", "enabled: false\n", "damage_taken", "",
            "{type: damage_cancel}");
        EnchantmentDefinition savior = parsed("savior", "", "damage_taken", "", "{type: damage_reduce, percent: 50}");

        EnchantmentRegistry damaging = EnchantmentRegistry.of(List.of(cactus, sword, asleep));
        EnchantmentRegistry defended = EnchantmentRegistry.of(List.of(cactus, sword, savior));

        assertThat(asleep.triggers().getFirst().defends()).isTrue();
        assertThat(damaging.uses("damage_taken")).isTrue();
        assertThat(damaging.answersGenerated("damage_taken")).isFalse();
        assertThat(damaging.answersGenerated("melee_hit")).isFalse();
        assertThat(defended.answersGenerated("damage_taken")).isTrue();
        assertThat(defended.answersGenerated("melee_hit")).isFalse();
    }

    @Test
    void anOnGeneratedBindingAnswersGeneratedEventsOfItsTriggerWhetherItDefendsOrNot() throws Exception {
        EnchantmentDefinition chained = parsed("chained", "", "melee_hit", "    on-generated: true\n",
            "{type: heal, amount: 1}");
        EnchantmentDefinition guarded = parsed("guarded", "", "damage_taken", "    on-generated: true\n",
            "{type: damage_cancel}");

        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(chained, guarded));

        assertThat(chained.triggers().getFirst().onGenerated()).isTrue();
        assertThat(chained.triggers().getFirst().defends()).isFalse();
        assertThat(guarded.triggers().getFirst().onGenerated()).isTrue();
        assertThat(guarded.triggers().getFirst().defends()).isTrue();
        assertThat(registry.answersGenerated("melee_hit")).isTrue();
        assertThat(registry.answersGenerated("damage_taken")).isTrue();
        assertThat(registry.answersGenerated("block_break")).isFalse();
    }
}
