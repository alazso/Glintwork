package so.alaz.glintwork.engine;

import java.time.Duration;

/** The effect and the condition that let an enchantment remember something for a time. */
public final class BuiltInState {

    /** The longest a mark lasts. */
    public static final Duration LONGEST = Duration.ofHours(1);

    private static final Option<String> NAME = Option.required("name", OptionTypes.text(),
        "The name of the mark. Enchantments that use the same name share the mark.");
    private static final Option<Duration> TIME = Option.required("duration", OptionTypes.duration(LONGEST),
        "How long the mark stays.");

    private BuiltInState() {
    }

    /**
     * Registers the effect {@code mark} and the condition {@code marked}, which read and write {@code marks}.
     *
     * @param host answers whether the calling thread owns a target
     */
    public static void register(EngineTypes types, Marks marks, Host host) {
        Option<String> self = BuiltInTargets.option(types.targets(), "self");
        types.effects().register(Types.effect("mark",
            "Puts a named mark on the target for a time. The condition marked asks for it.",
            OptionSchema.of(self, NAME, TIME), (activation, options) -> {
                var target = BuiltInTargets.resolve(host, types.targets(), self, activation, options);
                if (target != null) {
                    marks.set(target.getUniqueId(), options.get(NAME), options.get(TIME));
                }
            }));
        types.conditions().register(Types.condition("marked", "Holds while the target has the named mark.",
            OptionSchema.of(self, NAME), (activation, options) -> {
                var target = BuiltInTargets.resolve(host, types.targets(), self, activation, options);
                return target != null && marks.has(target.getUniqueId(), options.get(NAME));
            }));
    }
}
