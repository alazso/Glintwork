package so.alaz.glintwork.api;

import org.jspecify.annotations.Nullable;

/** How {@link Glintwork#apply} or {@link Glintwork#remove} ended. Implemented by Glintwork. */
public interface ChangeResult {

    /** How it ended. */
    ChangeStatus status();

    /**
     * What the rules said, or {@code null} for {@link Glintwork#remove} and for a change that ended with
     * {@link ChangeStatus#NO_ITEM}, {@link ChangeStatus#STANDBY} or {@link ChangeStatus#NEWER_DATA}.
     */
    @Nullable Verdict verdict();

    /** Whether the item changed: {@link #status()} is {@link ChangeStatus#CHANGED}. */
    default boolean changed() {
        return status() == ChangeStatus.CHANGED;
    }
}
