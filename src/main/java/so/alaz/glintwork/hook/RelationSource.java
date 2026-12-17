package so.alaz.glintwork.hook;

import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.Relations;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/** One place that knows who is friendly: scoreboard teams, or a party, faction or claim plugin. */
public interface RelationSource {

    /** The name shown in diagnostics and the log, such as {@code Scoreboard teams}. */
    String name();

    /**
     * The state of the source; only a source that is {@link HookState#ON} is asked, and one that is
     * {@link HookState#FAILED}, {@link HookState#API_MISSING} or {@link HookState#NOT_VISIBLE} makes the relation
     * unknown. Callable from any thread.
     */
    HookStatus status();

    /**
     * How {@code actor} stands to {@code other}: FRIENDLY, NEUTRAL or HOSTILE. Runs on the thread that owns both.
     * It may throw; the provider counts that as a failure.
     */
    Relations.Relation between(LivingEntity actor, LivingEntity other);

    /**
     * Why {@code actor} has no friend from this source, as a clause after a colon, or {@code null}. Runs on the
     * thread that owns {@code actor}. It may throw; the provider counts that as a failure.
     */
    default @Nullable String friendless(LivingEntity actor) {
        return null;
    }
}
