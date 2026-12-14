package so.alaz.glintwork.engine;

/** Something an activation does. Implementations hold no state of an activation. */
public interface Effect extends EngineType {

    /**
     * Acts for {@code activation}. Runs with the activation open, so what it causes counts as generated.
     *
     * @param options the options of this use, read against {@link #options()}
     */
    void apply(Activation activation, Options options);
}
