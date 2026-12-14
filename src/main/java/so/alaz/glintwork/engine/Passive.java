package so.alaz.glintwork.engine;

/** Something an enchantment gives for as long as its item is worn. Implementations hold no state. */
public interface Passive extends EngineType {

    /**
     * Adds what one worn enchantment gives.
     *
     * @param level the stored level, 1 or more
     * @param options the options of this use, read against {@link #options()}
     * @param into collects what every worn enchantment gives
     */
    void contribute(int level, Options options, WornEffects into);
}
