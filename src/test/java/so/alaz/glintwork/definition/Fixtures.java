package so.alaz.glintwork.definition;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInPassives;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.TypeSpec;
import so.alaz.glintwork.engine.Types;

/** Engine types and definition files the tests of this package share. */
final class Fixtures {

    static final Option<String> POTION = Option.required("potion", OptionTypes.text(), "The potion effect.");
    static final Option<Duration> DURATION = Option.required("duration", OptionTypes.duration(), "How long it lasts.");
    static final Option<Integer> AMPLIFIER =
        Option.optional("amplifier", OptionTypes.integer(0, 255), 0, "The strength above level one.");
    static final Option<Scaled> AMOUNT = Option.required("amount", OptionTypes.scaled(0, 100), "The health given.");
    static final Option<List<String>> VALUES = Option.required("values", OptionTypes.texts(), "The accepted causes.");
    static final Option<Scaled> MAX_BLOCKS =
        Option.required("max-blocks", OptionTypes.scaled(1, 64), "The most blocks one break takes.");
    static final Option<String> DURABILITY =
        Option.absent("durability", OptionTypes.text(), "How the tool loses durability.");

    static final String VALID = """
        config-version: 1
        id: stormguard
        max-level: 3
        groups: [armor]
        slots: [chest]
        categories: [rare, legendary]
        triggers:
          - trigger: damage_taken
            chance: {base: 10, per-level: 5, max: 30}
            cooldown: 4s
            conditions:
              - {type: damage_cause, values: [melee]}
            effects:
              - {type: potion, target: self, potion: resistance, duration: 2s}
              - {type: heal, amount: 2}
        """;

    private Fixtures() {
    }

    static EngineTypes types() {
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        BuiltInPassives.register(types.passives(), () -> List.of("night_vision", "speed"),
            () -> List.of("max_health", "movement_speed"));
        types.targets().register(Types.target("self", "The player with the enchantment.", Activation::actor));
        types.targets().register(Types.target("attacker", "Whoever dealt the damage.", activation -> null));
        Option<String> target = Option.optional("target", OptionTypes.choice("a target", types.targets()::ids), "self",
            "Whom it acts on.");
        types.effects().register(Types.effect("potion", "Gives a potion effect.",
            OptionSchema.of(target, POTION, DURATION, AMPLIFIER), (activation, options) -> { }));
        types.effects().register(Types.effect("heal", "Restores health.", OptionSchema.of(target, AMOUNT),
            (activation, options) -> { }));
        types.conditions().register(Types.condition("damage_cause", "The damage has one of the causes.",
            OptionSchema.of(VALUES), (activation, options) -> true));
        types.mechanics().register(new TypeSpec("test_mechanic", "Breaks connected blocks.",
            OptionSchema.of(MAX_BLOCKS, DURABILITY)));
        return types;
    }

    static DefinitionParser parser() {
        return new DefinitionParser(types(), Fixtures::vocabulary);
    }

    static Vocabulary vocabulary() {
        return new Vocabulary(Set.of("armor", "sword", "pickaxe", "mace"), Set.of(),
            Set.of("common", "rare", "legendary", "mythical"));
    }

    static String minimal(String extra) {
        return """
            config-version: 1
            max-level: 1
            groups: [sword]
            triggers:
              - trigger: melee_hit
                effects:
                  - {type: heal, amount: 1}
            """ + extra;
    }
}
