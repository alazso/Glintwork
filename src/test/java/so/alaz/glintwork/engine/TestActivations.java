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

    /**
     * Runs {@code effect} as the one effect of {@code activation}, as the pipeline runs it, and tells whether it
     * reported that it changed nothing.
     */
    public static boolean unchanged(Activation activation, Runnable effect) {
        activation.effectStarted();
        effect.run();
        activation.effectEnded(false);
        return activation.changedNothing();
    }

    /** The notes of {@code activation}, in order. */
    public static List<String> notes(Activation activation) {
        return List.copyOf(activation.notes());
    }
}
