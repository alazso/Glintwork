package so.alaz.glintwork.mechanic;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Relations;

/**
 * The relations with the allies of summons in them: an ally stands to everyone as the player it fights for, its
 * owner. An ally and its owner are friends, and so are two allies of one owner. Any other pair with an ally in it
 * gets the answer the relations give with the owner in the place of the ally. When such an owner is not on the
 * server the pair is neutral, and otherwise, when another thread owns one of the two asked about, unknown: the
 * relations are not asked then. A pair without an ally, and an entity with itself, get the answer of the relations.
 *
 * <p>Whether an entity can have a friend is left to the relations, so a player they give no friend has none among
 * the allies of others either. Each method runs on the thread that owns the entities it is given.
 */
public final class AllyRelations implements Relations {

    private final Relations relations;
    private final Allies allies;
    private final Function<UUID, @Nullable Player> players;
    private final Predicate<LivingEntity> owned;

    /**
     * @param relations how two entities stand to each other when neither is an ally
     * @param allies the allies and their owners
     * @param players the player on the server with an id, or {@code null}; callable from any thread
     * @param owned whether the calling thread owns an entity; callable from any thread
     */
    public AllyRelations(Relations relations, Allies allies, Function<UUID, @Nullable Player> players,
                         Predicate<LivingEntity> owned) {
        this.relations = relations;
        this.allies = allies;
        this.players = players;
        this.owned = owned;
    }

    @Override
    public Relation between(LivingEntity actor, LivingEntity other) {
        UUID actorId = actor.getUniqueId();
        UUID otherId = other.getUniqueId();
        UUID mine = allies.owner(actorId);
        UUID theirs = allies.owner(otherId);
        if (mine == null && theirs == null || actorId.equals(otherId)) {
            return relations.between(actor, other);
        }
        if ((mine == null ? actorId : mine).equals(theirs == null ? otherId : theirs)) {
            return Relation.FRIENDLY;
        }
        LivingEntity first = mine == null ? actor : players.apply(mine);
        LivingEntity second = theirs == null ? other : players.apply(theirs);
        if (first == null || second == null) {
            return Relation.NEUTRAL;
        }
        if (!owned.test(first) || !owned.test(second)) {
            return Relation.UNKNOWN;
        }
        return relations.between(first, second);
    }

    @Override
    public @Nullable String friendless(LivingEntity actor) {
        return relations.friendless(actor);
    }
}
