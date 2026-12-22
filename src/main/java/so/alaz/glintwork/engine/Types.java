package so.alaz.glintwork.engine;

import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Function;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/** Makes conditions, effects and targets from an id, a description, a schema and a function. */
public final class Types {

    private Types() {
    }

    /** An effect that runs {@code apply}. */
    public static Effect effect(String id, String description, OptionSchema options,
                                BiConsumer<Activation, Options> apply) {
        return effect(id, description, options, Set.of(), apply);
    }

    /**
     * An effect that runs {@code apply} and may be used only under the triggers {@code triggers}, or under any
     * trigger when {@code triggers} is empty.
     */
    public static Effect effect(String id, String description, OptionSchema options, Set<String> triggers,
                                BiConsumer<Activation, Options> apply) {
        return effect(id, description, options, triggers, Effect.Stage.OUTCOME, apply);
    }

    /**
     * An effect that changes the event of its trigger and so runs when the trigger fires; see
     * {@link Effect.Stage#EVENT}. It may be used only under {@code triggers}, or under any trigger when the set is
     * empty.
     */
    public static Effect eventEffect(String id, String description, OptionSchema options, Set<String> triggers,
                                     BiConsumer<Activation, Options> apply) {
        return effect(id, description, options, triggers, Effect.Stage.EVENT, apply);
    }

    private static Effect effect(String id, String description, OptionSchema options, Set<String> triggers,
                                 Effect.Stage stage, BiConsumer<Activation, Options> apply) {
        TypeSpec spec = new TypeSpec(id, description, options);
        Set<String> allowed = Set.copyOf(triggers);
        return new Effect() {
            @Override
            public String id() {
                return spec.id();
            }

            @Override
            public String description() {
                return spec.description();
            }

            @Override
            public OptionSchema options() {
                return spec.options();
            }

            @Override
            public void apply(Activation activation, Options values) {
                apply.accept(activation, values);
            }

            @Override
            public Set<String> triggers() {
                return allowed;
            }

            @Override
            public Stage stage() {
                return stage;
            }
        };
    }

    /** A condition that holds when {@code test} does. */
    public static Condition condition(String id, String description, OptionSchema options,
                                      BiPredicate<Activation, Options> test) {
        return condition(id, description, options, Set.of(), test);
    }

    /**
     * A condition that holds when {@code test} does and may be used only under the triggers {@code triggers}, or
     * under any trigger when {@code triggers} is empty.
     */
    public static Condition condition(String id, String description, OptionSchema options, Set<String> triggers,
                                      BiPredicate<Activation, Options> test) {
        TypeSpec spec = new TypeSpec(id, description, options);
        Set<String> allowed = Set.copyOf(triggers);
        return new Condition() {
            @Override
            public String id() {
                return spec.id();
            }

            @Override
            public String description() {
                return spec.description();
            }

            @Override
            public OptionSchema options() {
                return spec.options();
            }

            @Override
            public boolean test(Activation activation, Options values) {
                return test.test(activation, values);
            }

            @Override
            public Set<String> triggers() {
                return allowed;
            }
        };
    }

    /** A target that {@code resolve} picks, of which no trigger carries the entity type. */
    public static Target target(String id, String description, Function<Activation, @Nullable LivingEntity> resolve) {
        return target(id, description, resolve, activation -> null);
    }

    /** A target that {@code resolve} picks, whose entity type as the trigger carried it {@code type} reads. */
    public static Target target(String id, String description, Function<Activation, @Nullable LivingEntity> resolve,
                                Function<Activation, @Nullable String> type) {
        TypeSpec spec = TypeSpec.of(id, description);
        return new Target() {
            @Override
            public String id() {
                return spec.id();
            }

            @Override
            public String description() {
                return spec.description();
            }

            @Override
            public OptionSchema options() {
                return spec.options();
            }

            @Override
            public @Nullable LivingEntity resolve(Activation activation) {
                return resolve.apply(activation);
            }

            @Override
            public @Nullable String type(Activation activation) {
                return type.apply(activation);
            }
        };
    }
}
