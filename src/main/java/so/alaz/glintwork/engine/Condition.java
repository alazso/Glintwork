package so.alaz.glintwork.engine;

/** A test an activation must pass before its effects run. Implementations hold no state of an activation. */
public interface Condition extends EngineType {

    /**
     * Whether {@code activation} passes.
     *
     * @param options the options of this use, read against {@link #options()}
     */
    boolean test(Activation activation, Options options);
}
