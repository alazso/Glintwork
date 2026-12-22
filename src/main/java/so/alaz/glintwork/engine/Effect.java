package so.alaz.glintwork.engine;

import java.util.Set;

/** Something an activation does. Implementations hold no state of an activation. */
public interface Effect extends EngineType {

    /** When an effect runs on a trigger that holds effects until its event stands. */
    enum Stage {
        /**
         * When the trigger fires: the effect changes the event, such as the damage of a hit. A later cancel voids
         * it.
         */
        EVENT,
        /** Once the event stands, and not at all when it ends cancelled. */
        OUTCOME
    }

    /**
     * Acts for {@code activation}. Runs with the activation open, so what it causes counts as generated. On a trigger
     * that holds effects, an OUTCOME effect runs at the end of the event's dispatch, with the activation open as at
     * the trigger.
     *
     * @param options the options of this use, read against {@link #options()}
     */
    void apply(Activation activation, Options options);

    /**
     * Changes the event for {@code activation} when a trigger that holds effects fires, before this OUTCOME effect is
     * held: a later cancel voids the change, as it voids an EVENT effect. Runs with the activation open, and
     * {@link #apply} runs once the event stands. Where the trigger holds nothing, only {@link #apply} runs. Does
     * nothing unless an effect overrides it.
     *
     * @param options the options of this use, read against {@link #options()}
     */
    default void prepare(Activation activation, Options options) {
    }

    /** The ids of the triggers this effect may be used under, or an empty set when any trigger may use it. */
    default Set<String> triggers() {
        return Set.of();
    }

    /** Whether a trigger with {@code on-generated: true} may use this effect. */
    default boolean onGenerated() {
        return true;
    }

    /**
     * Whether this effect must run at each activation of its trigger: a trigger that holds it takes no conditions,
     * chance or cooldown, and an enchantment holds it at most once.
     */
    default boolean everyTime() {
        return false;
    }

    /** When this effect runs on a trigger that holds effects until its event stands. */
    default Stage stage() {
        return Stage.OUTCOME;
    }
}
