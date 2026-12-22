package so.alaz.glintwork.engine.bukkit;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ComplexEntityPart;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.PigZombie;
import org.bukkit.entity.Piglin;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Nearby;
import so.alaz.glintwork.engine.Relations;

/**
 * The extra arrows {@code multi_arrow} makes: the record each carries and whom it strikes. An extra arrow strikes only
 * a foe of its shooter: a player who is not a friend, a hostile mob nobody keeps other than a zombified piglin that is
 * not angry or a piglin, and a mob attacking the shooter; for a mob shooter, only players and mobs attacking it. It
 * passes through every other entity, its shooter included.
 *
 * <p>An ally a summon called stands to a player shooter as the player it fights for: the extra arrow of that player
 * passes through it, and so does that of a friend of that player. The extra arrow of any other player strikes it as
 * it strikes another mob of its kind.
 */
public final class Extras {

    private final Relations relations;
    private final Predicate<Entity> owned;
    private final Function<UUID, @Nullable UUID> summoned;

    /**
     * @param relations tells the friends of a shooter, and answers for an ally a summon called as for the player it
     *     fights for
     * @param owned whether the calling thread owns an entity
     * @param summoned the id of the player the entity with an id fights for as an ally a summon called, or
     *     {@code null} for any other entity; callable from any thread
     */
    public Extras(Relations relations, Predicate<Entity> owned, Function<UUID, @Nullable UUID> summoned) {
        this.relations = relations;
        this.owned = owned;
        this.summoned = summoned;
    }

    /**
     * Writes on {@code extra} the record of an extra arrow made beside {@code arrow}: the enchantments and levels, the
     * shot id, the launcher and the hand of {@code arrow}, marked as an extra of the shot that an enchantment made,
     * with no turns taken and not landed. Writes nothing when {@code arrow} carries no enchantments. Runs on the
     * thread that owns both.
     */
    public static void follow(AbstractArrow arrow, AbstractArrow extra) {
        ShotData.follow(arrow, extra);
    }

    /**
     * Whether the extra arrow {@code extra} strikes {@code entity} rather than pass through it. A part of an entity
     * made of parts, such as the ender dragon, counts as the entity it belongs to. Reads {@code entity} and the id and
     * type of the shooter. The friends of a player shooter are read only when the calling thread owns the shooter;
     * otherwise the extra arrow passes through every player and every ally a summon called. Runs on the thread that
     * owns {@code entity}.
     */
    public boolean strikes(AbstractArrow extra, @Nullable Entity entity) {
        Entity struck = entity instanceof ComplexEntityPart part ? part.getParent() : entity;
        if (!(struck instanceof LivingEntity found) || !(extra.getShooter() instanceof LivingEntity shooter)
            || found.getUniqueId().equals(shooter.getUniqueId())) {
            return false;
        }
        UUID leader = summoned.apply(found.getUniqueId());
        if (leader != null && shooter instanceof Player && (leader.equals(shooter.getUniqueId())
            || !owned.test(shooter) || !foe(relations.between(shooter, found)))) {
            return false;
        }
        Host.Standing standing = Nearby.standing(shooter, found);
        return switch (standing.kind()) {
            case STATUE, OWN, OTHER -> false;
            case ATTACKING -> true;
            case HOSTILE -> shooter instanceof Player && !standing.kept() && !calm(found);
            case PLAYER -> owned.test(shooter) && foe(relations.between(shooter, found));
        };
    }

    /**
     * Whether {@code found} is a zombified piglin that is not angry or a piglin. Either turns on what hurts it and
     * calls the others near it.
     */
    private static boolean calm(LivingEntity found) {
        return found instanceof PigZombie zombie && !zombie.isAngry() || found instanceof Piglin;
    }

    private static boolean foe(Relations.Relation relation) {
        return relation == Relations.Relation.NEUTRAL || relation == Relations.Relation.HOSTILE;
    }
}
