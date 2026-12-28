package so.alaz.glintwork.engine;

/** Asks the plugins on the server whether an activation may run its effects. */
@FunctionalInterface
public interface ActivationGate {

    /** Lets every activation run. */
    ActivationGate OPEN = (activation, generated) -> true;

    /**
     * Whether {@code activation} may run its effects, asked once its chance roll passed and before any effect runs.
     * While it is asked, the binding counts as cooling down, so an activation of the same binding that the answer sets
     * off ends on the cooldown; a refusal leaves no cooldown. Runs on the thread of the activation's event.
     *
     * @param generated whether the activation answers an event another enchantment caused
     */
    boolean allows(Activation activation, boolean generated);
}
