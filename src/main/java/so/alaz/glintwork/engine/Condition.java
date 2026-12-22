package so.alaz.glintwork.engine;

import java.util.Set;

/** A test an activation must pass before its effects run. Implementations hold no state of an activation. */
public interface Condition extends EngineType {

    /**
     * Whether {@code activation} passes.
     *
     * @param options the options of this use, read against {@link #options()}
     */
    boolean test(Activation activation, Options options);

    /** The ids of the triggers this condition may be used under, or an empty set when any trigger may use it. */
    default Set<String> triggers() {
        return Set.of();
    }
}
