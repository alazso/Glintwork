package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Host.Standing.Kind;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;

/**
 * Decides whom an ally may take as its target or hurt, and whom a hit makes a foe of the player an ally fights for,
 * its owner.
 *
 * <p>An ally fights only foes of its owner: the entities {@link Allies} holds as foes, and a mob whose target is the
 * owner, for as long as it is. It never fights its owner, an ally of its owner, a non-player character, an armor
 * stand or a mannequin, a tamed animal or the mount of its owner, nor an entity the relations call a friend of its
 * owner. Any target but a hostile mob also needs the answer of protection for the attack of an ally.
 *
 * <p>A hit that stands makes foes of a player that has allies: whoever hits that player, whoever but that player
 * hits one of its allies, and whatever that player hits. The last two only when the one hit or hitting is a player, a
 * hostile mob or a mob whose target is that player. An ally is never a foe of its own owner.
 *
 * <p>An ally is left alone by its owner, by a player the relations call a friend of its owner, and by the tamed
 * animals of either.
 *
 * <p>Callable from any thread. Of an entity the calling thread does not own, nothing but its id is read: such a
 * target, and every target of an owner the thread does not own, is refused, and such an attacker of an ally is made
 * no foe and leaves the ally alone only when it is its owner.
 */
public final class AllyGuard {

    /** Why an ally may not take an entity as its target, nor hurt it. */
    public enum Refusal {
        /** The owner of the ally is not on the server. */
        OWNER_GONE,
        /** The entity is the owner of the ally. */
        OWNER,
        /** The entity is an ally of the same owner, or an ally the relations call a friend of the owner. */
        ALLY,
        /** Another thread owns the owner or the entity. */
        ELSEWHERE,
        /** The entity stands for a non-player character. */
        CHARACTER,
        /** The entity is an armor stand or a mannequin. */
        STATUE,
        /** The entity is a tamed animal of the owner, carries the owner or rides a mount that carries the owner. */
        OWN,
        /** The entity is no foe of the owner. */
        NOT_A_FOE,
        /** The relations call the entity a friend of the owner. */
        FRIEND,
        /** The relations could not tell how the entity stands to the owner. */
        RELATION,
        /** Protection denies the attack. */
        PROTECTION
    }

    /**
     * Whether an ally may take an entity as its target or hurt it.
     *
     * @param refusal why not, or {@code null} when it may
     * @param reason what protection answered for {@link Refusal#PROTECTION}, as a clause that fits after a colon;
     *     empty otherwise
     */
    public record Verdict(@Nullable Refusal refusal, String reason) {

        private static final Verdict ALLOWED = new Verdict(null, "");

        /** Whether the ally may. */
        public boolean allowed() {
            return refusal == null;
        }
    }

    /**
     * A foe a hit made.
     *
     * @param owner the player it is a foe of
     * @param entity the foe
     */
    public record Foe(UUID owner, LivingEntity entity) {
    }

    private final Host host;
    private final Allies allies;
    private final Relations relations;
    private final Protection protection;
    private final Function<UUID, @Nullable Player> players;

    /**
     * @param host tells which entities the calling thread owns, which stand for a non-player character and how an
     *     entity stands to an owner
     * @param allies the allies, their owners and the foes of each owner
     * @param relations tells the friends of an owner, and answers for an ally as for its owner, as
     *     {@link AllyRelations} does
     * @param protection answers for a target that is not a hostile mob
     * @param players the player on the server with an id, or {@code null}; callable from any thread
     */
    public AllyGuard(Host host, Allies allies, Relations relations, Protection protection,
                     Function<UUID, @Nullable Player> players) {
        this.host = host;
        this.allies = allies;
        this.relations = relations;
        this.protection = protection;
        this.players = players;
    }

    /**
     * Whether an ally of {@code owner} may take {@code target} as its target, or hurt it. No target at all, which is
     * an ally forgetting its target, is always allowed.
     */
    public Verdict target(UUID owner, @Nullable LivingEntity target) {
        if (target == null) {
            return Verdict.ALLOWED;
        }
        Player player = players.apply(owner);
        return player == null ? refuse(Refusal.OWNER_GONE) : judge(player, target, true);
    }

    /**
     * Whether the allies a summon of {@code owner} calls may fight {@code target}, which the summon then makes a foe:
     * {@link #target} without the need to be a foe already.
     */
    public Verdict first(Player owner, LivingEntity target) {
        return judge(owner, target, false);
    }

    /**
     * Records the foes a hit of {@code attacker} on {@code victim} makes. Call it only for a hit that stands.
     *
     * @return each foe recorded, new or not, for the idle allies of its owner to turn on
     */
    public List<Foe> struck(LivingEntity attacker, LivingEntity victim) {
        UUID striker = attacker.getUniqueId();
        UUID hurt = victim.getUniqueId();
        List<Foe> made = new ArrayList<>(2);
        if (striker.equals(hurt)) {
            return made;
        }
        if (allies.leads(hurt)) {
            remember(hurt, attacker, made);
        }
        UUID leader = allies.owner(hurt);
        if (leader != null && !leader.equals(striker)) {
            Player owner = players.apply(leader);
            if (owner != null && fights(owner, attacker)) {
                remember(leader, attacker, made);
            }
        }
        if (allies.leads(striker) && fights(attacker, victim)) {
            remember(striker, victim, made);
        }
        return made;
    }

    /**
     * Whether {@code attacker} is to leave {@code ally} alone, so that a hit it deals to {@code ally} is stopped and,
     * for a tamed animal, {@code ally} is no target: {@code ally} is an ally, and {@code attacker} is its owner, a
     * player the relations call a friend of it, or an animal either of them tamed. A relation that could not be told
     * spares nothing.
     */
    public boolean spares(LivingEntity attacker, LivingEntity ally) {
        UUID owner = allies.owner(ally.getUniqueId());
        if (owner == null) {
            return false;
        }
        if (owner.equals(attacker.getUniqueId())) {
            return true;
        }
        if (!host.owned(attacker)) {
            return false;
        }
        if (!(attacker instanceof Tameable pet)) {
            return attacker instanceof Player && friendly(attacker, ally);
        }
        UUID tamer = pet.getOwnerUniqueId();
        if (owner.equals(tamer)) {
            return true;
        }
        Player player = tamer == null ? null : players.apply(tamer);
        return player != null && host.owned(player) && friendly(player, ally);
    }

    private boolean friendly(LivingEntity player, LivingEntity ally) {
        return relations.between(player, ally) == Relations.Relation.FRIENDLY;
    }

    /** The first rule that keeps an ally of {@code owner} off {@code target}; {@code foes} asks for a foe. */
    private Verdict judge(Player owner, LivingEntity target, boolean foes) {
        UUID id = owner.getUniqueId();
        UUID other = target.getUniqueId();
        if (id.equals(other)) {
            return refuse(Refusal.OWNER);
        }
        UUID leader = allies.owner(other);
        if (id.equals(leader)) {
            return refuse(Refusal.ALLY);
        }
        if (!host.owned(owner) || !host.owned(target)) {
            return refuse(Refusal.ELSEWHERE);
        }
        if (host.character(target)) {
            return refuse(Refusal.CHARACTER);
        }
        Kind kind = host.standing(owner, target).kind();
        if (kind == Kind.STATUE) {
            return refuse(Refusal.STATUE);
        }
        if (kind == Kind.OWN) {
            return refuse(Refusal.OWN);
        }
        if (foes && kind != Kind.ATTACKING && !allies.isFoe(id, other)) {
            return refuse(Refusal.NOT_A_FOE);
        }
        Relations.Relation relation = relations.between(owner, target);
        if (relation == Relations.Relation.FRIENDLY) {
            return refuse(leader == null ? Refusal.FRIEND : Refusal.ALLY);
        }
        if (relation == Relations.Relation.UNKNOWN) {
            return refuse(Refusal.RELATION);
        }
        if (!(target instanceof Enemy)) {
            Protection.Decision decision = protection.allyAttack(owner, target);
            if (!decision.allowed()) {
                return new Verdict(Refusal.PROTECTION, decision.reason());
            }
        }
        return Verdict.ALLOWED;
    }

    /**
     * Whether a hit between {@code owner} and {@code other} makes {@code other} a foe: this thread owns it, and it is
     * a player, a hostile mob or a mob whose target is {@code owner}.
     */
    private boolean fights(LivingEntity owner, LivingEntity other) {
        if (!host.owned(other)) {
            return false;
        }
        Kind kind = host.standing(owner, other).kind();
        return kind == Kind.PLAYER || kind == Kind.HOSTILE || kind == Kind.ATTACKING;
    }

    /** Records {@code foe} as a foe of {@code owner}, in {@code made} too, unless it is an ally of that owner. */
    private void remember(UUID owner, LivingEntity foe, List<Foe> made) {
        if (!owner.equals(allies.owner(foe.getUniqueId()))) {
            allies.foe(owner, foe.getUniqueId());
            made.add(new Foe(owner, foe));
        }
    }

    private static Verdict refuse(Refusal refusal) {
        return new Verdict(refusal, "");
    }
}
