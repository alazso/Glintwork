package so.alaz.glintwork.engine;

import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/** The passive types that ship with the plugin. */
public final class BuiltInPassives {

    /** The potion effect of the {@code potion} passive. */
    public static final Option<String> POTION_TYPE = potionOption(List::of);
    /** The level of the potion effect, 1 for the first. */
    public static final Option<Scaled> POTION_LEVEL = Option.optional("level", OptionTypes.scaled(1, 256),
        new Scaled(1, 1, 1, 256), "The level of the effect. Without it the effect has the level of the enchantment.");
    /** The amount the {@code attribute} passive changes its attribute by. */
    public static final Option<Scaled> AMOUNT = Option.required("amount", OptionTypes.scaled(-1024, 1024),
        "How much the attribute changes.");
    /** How the amount is applied. */
    public static final Option<String> OPERATION = Option.optional("operation",
        OptionTypes.choice("an operation", () -> List.of("add", "multiply_base", "multiply_total")), "add",
        "add puts the amount on top, multiply_base adds that share of the base value, multiply_total multiplies"
            + " the final value by one plus the amount.");

    private BuiltInPassives() {
    }

    private static Option<String> potionOption(Supplier<? extends Collection<String>> potions) {
        return Option.required("potion", OptionTypes.choice("a potion effect", potions),
            "The potion effect, such as night_vision.");
    }

    private static Option<String> attributeOption(Supplier<? extends Collection<String>> attributes) {
        return Option.required("attribute", OptionTypes.choice("an attribute", attributes),
            "The attribute, such as max_health.");
    }

    /**
     * Registers {@code potion} and {@code attribute}.
     *
     * @param potions gives the ids of the server's potion effect types
     * @param attributes gives the ids of the server's attributes
     */
    public static void register(TypeRegistry<Passive> passives, Supplier<? extends Collection<String>> potions,
                                Supplier<? extends Collection<String>> attributes) {
        Option<String> potion = potionOption(potions);
        passives.register(new Simple("potion", "Gives a potion effect while the item is worn.",
            OptionSchema.of(potion, POTION_LEVEL), (level, options, into) ->
                into.potion(options.get(potion), (int) Math.round(options.get(POTION_LEVEL).at(level)) - 1)));
        Option<String> attribute = attributeOption(attributes);
        passives.register(new Simple("attribute", "Changes an attribute while the item is worn.",
            OptionSchema.of(attribute, AMOUNT, OPERATION), (level, options, into) ->
                into.attribute(options.get(attribute), options.get(OPERATION), options.get(AMOUNT).at(level))));
    }

    private interface Contribution {
        void contribute(int level, Options options, WornEffects into);
    }

    private record Simple(String id, String description, OptionSchema options, Contribution contribution)
        implements Passive {

        @Override
        public void contribute(int level, Options values, WornEffects into) {
            contribution.contribute(level, values, into);
        }
    }
}
