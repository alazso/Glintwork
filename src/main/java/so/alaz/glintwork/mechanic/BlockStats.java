package so.alaz.glintwork.mechanic;

/** Counts the runs of a {@link BlockEffect}. An implementation is safe to use from any thread. */
public interface BlockStats {

    /** Counts one run of {@code plan} that ended as {@code result}. */
    void record(Plan plan, MultiBreak.Result result);
}
