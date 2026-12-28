package so.alaz.glintwork.api.relation;

import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/**
 * Tells Glintwork who is friendly, such as the members of a party, a faction or a claim. A harmful effect spares a
 * friend and an ally effect reaches one, as with scoreboard teams. Add one with
 * {@link so.alaz.glintwork.api.Glintwork#registerRelationSource}.
 *
 * <p>Glintwork asks every source that is {@link SourceState#ON}, scoreboard teams first. A source that answers
 * {@link Relation#FRIENDLY} makes the pair friendly. Otherwise a source that is {@link SourceState#FAILED}, throws or
 * answers {@code null} makes the relation unknown, so a harmful effect stops and no ally effect reaches; otherwise one
 * that answers {@link Relation#HOSTILE} makes it hostile; otherwise it is neutral. A throw and a {@code null} answer
 * are counted in {@code /glintwork diagnostics}, and the first of each kind is logged as a warning that names the
 * plugin of the source. A {@link SourceState#FAILED} state is not counted: it shows in the status line of the source
 * in the Relations section of {@code /glintwork diagnostics}.
 *
 * <p>A plugin implements this interface. A method added to it in a later release has a default.
 */
public interface RelationSource {

    /** The name in {@code /glintwork diagnostics} and the log, such as {@code Parties}. Read once, at registration. */
    String name();

    /** Whether Glintwork asks the source now. Called often and from any thread, so it reads a field. */
    default SourceState state() {
        return SourceState.ON;
    }

    /**
     * How {@code actor} stands to {@code other}. Runs on the thread that owns both, on paths that run for many
     * entities each tick, so it must not block or load data. A source with no view of the pair answers
     * {@link Relation#NEUTRAL}. It may throw; Glintwork then counts a failure and treats the pair as unknown. A
     * {@link VirtualMachineError}, such as {@link OutOfMemoryError}, is not caught.
     */
    Relation relation(LivingEntity actor, LivingEntity other);

    /**
     * Why {@code actor} has no friend from this source, as a short clause such as {@code Steve is in no party}, or
     * {@code null} when {@code actor} may have one. When every source gives a reason, Glintwork skips the search for
     * friends of {@code actor} and {@code /glintwork explain} shows the reasons. Runs on the thread that owns
     * {@code actor}. The default, {@code null}, is always correct.
     */
    default @Nullable String friendlessReason(LivingEntity actor) {
        return null;
    }
}
