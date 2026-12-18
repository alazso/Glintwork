package so.alaz.glintwork.engine;

import java.util.Set;

/** Something an activation does. Implementations hold no state of an activation. */
public interface Effect extends EngineType {

    /**
     * Acts for {@code activation}. Runs with the activation open, so what it causes counts as generated.
     *
     * @param options the options of this use, read against {@link #options()}
     */
    void apply(Activation activation, Options options);

    /** The ids of the triggers this effect may be used under, or an empty set when any trigger may use it. */
    default Set<String> triggers() {
        return Set.of();
    }

    /** Whether a trigger with {@code on-generated: true} may use this effect. */
    default boolean onGenerated() {
        return true;
    }
}
