package so.alaz.glintwork.engine;

import java.util.List;

/** Reaches the parts of an activation that the pipeline sets, for tests of other packages. */
public final class TestActivations {

    private TestActivations() {
    }

    /** {@code activation} with {@code budget} set, as the pipeline sets it before the effects run. */
    public static Activation open(Activation activation, Budget budget) {
        activation.budget(budget);
        return activation;
    }

    /**
     * {@code activation} with its own cancel of the event standing, as the pipeline records it when the event of an
     * activation that claims the cancel ends cancelled.
     */
    public static Activation cancelStood(Activation activation) {
        activation.claimCancel();
        activation.cancelStood();
        return activation;
    }

    /** The notes of {@code activation}, in order. */
    public static List<String> notes(Activation activation) {
        return List.copyOf(activation.notes());
    }
}
