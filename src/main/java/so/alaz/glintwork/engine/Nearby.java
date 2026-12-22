package so.alaz.glintwork.engine;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hoglin;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PiglinAbstract;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Zombie;
import org.bukkit.util.BoundingBox;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.Host.Standing;
import so.alaz.glintwork.engine.Host.Standing.Kind;

/**
 * Picks the entities an effect reaches around a point: the friends of the actor for an ally effect, and the foes of
 * the actor for a harmful one. Each runs on the thread of its activation, reads a found entity only after the
 * ownership test, and notes on the activation what explain needs. Entities the actor and the server keep apart
 * (spectators, hidden or vanished players) are left out and appear in no note.
 */
public final class Nearby {

    /** The widest reach, in blocks. */
    public static final double WIDEST = BuiltInEffects.WIDEST;

    private static final String SPECTATING = "the player is in spectator mode";
    /** How deep the riders of a mount are searched for the actor. */
    private static final int DEEPEST_RIDE = 8;

    private Nearby() {
    }

    /**
     * A {@code radius} option, 1 to {@link #WIDEST} blocks, that may grow with the level.
     *
     * @param fallback the radius when a file leaves the option out
     * @throws IllegalArgumentException when {@code fallback} gives a level a radius outside 1 to {@link #WIDEST}
     */
    public static Option<Scaled> radius(Scaled fallback) {
        return radius(fallback, "How far it reaches, in blocks.");
    }

    /**
     * A {@code radius} option, 1 to {@link #WIDEST} blocks, that may grow with the level.
     *
     * @param fallback the radius when a file leaves the option out
     * @param description what the option means, for the generated reference
     * @throws IllegalArgumentException when {@code fallback} gives a level a radius outside 1 to {@link #WIDEST}
     */
    public static Option<Scaled> radius(Scaled fallback, String description) {
        if (fallback.lowest() < 1 || fallback.highest() > WIDEST) {
            throw new IllegalArgumentException("the radius must stay within 1 and " + OptionTypes.plain(WIDEST));
        }
        return Option.optional("radius", OptionTypes.scaled(1, WIDEST), fallback, description);
    }

    /**
     * The players within {@code radius} blocks of the actor that are friends of the actor, nearest first, without
     * the actor. Takes nothing from the budget: a caller that acts on a friend takes one target first.
     *
     * @throws IllegalArgumentException when {@code radius} is not above 0 and at most {@link #WIDEST}
     */
    public static List<LivingEntity> friends(Host host, Relations relations, Activation activation, double radius) {
        check(radius);
        LivingEntity actor = activation.actor();
        if (host.spectating(actor)) {
            activation.note("No friend was found: " + SPECTATING + ".");
            return List.of();
        }
        String why = relations.friendless(actor);
        if (why != null) {
            activation.note("No friend was found: " + why + ".");
            return List.of();
        }
        List<LivingEntity> friends = new ArrayList<>();
        int failed = 0;
        boolean foreign = false;
        for (LivingEntity found : host.near(actor, radius)) {
            if (!host.owned(found)) {
                foreign = true;
                continue;
            }
            if (found.equals(actor) || !(found instanceof Player) || apart(host, actor, found, true)) {
                continue;
            }
            switch (relations.between(actor, found)) {
                case FRIENDLY -> friends.add(found);
                case UNKNOWN -> failed++;
                case NEUTRAL, HOSTILE -> {
                }
            }
        }
        String within = " within " + blocks(radius) + " blocks";
        if (friends.isEmpty() && failed == 0) {
            activation.note("No friend was" + within + ".");
        }
        if (failed > 0) {
            activation.note(failed == 1
                ? "The relation check failed for 1 player" + within + ", so it did not count as a friend."
                : "The relation check failed for " + failed + " players" + within
                    + ", so they did not count as friends.");
        }
        if (foreign) {
            activation.note("Part of the area" + within + " is in a part of the world another thread runs, so it"
                + " was not checked.");
        }
        return friends;
    }

    /**
     * The living entities within {@code radius} blocks of {@code center} that a harmful effect may reach, as
     * {@link #foes(Host, Relations, Activation, Location, double, String, String, LivingEntity, Predicate)} around
     * the middle of {@code center} with every kind of standing, leaving out {@code center}.
     *
     * @param center an entity the calling thread owns
     * @param around names {@code center} in a note, such as {@code the victim}
     * @param effect the id of the effect, which the notes name
     * @throws IllegalArgumentException when {@code radius} is not above 0 and at most {@link #WIDEST}
     */
    public static List<LivingEntity> foes(Host host, Relations relations, Activation activation,
                                          LivingEntity center, double radius, String around, String effect) {
        return foes(host, relations, activation, host.middle(center), radius, around, effect, center,
            standing -> true).foes();
    }

    /**
     * The living entities within {@code radius} blocks of {@code center} that a harmful effect may reach, as
     * {@link #foes(Host, Relations, Activation, Location, double, String, String, LivingEntity, Predicate, Predicate)}
     * with every entity due.
     *
     * @param center the place the effect comes from, owned by the calling thread
     * @param around names {@code center} in a note, such as {@code the landing spot}
     * @param effect the id of the effect, which the notes name
     * @param skip an entity that is never returned, such as the one the effect already struck
     * @param kind which standings the effect reaches
     * @throws IllegalArgumentException when {@code radius} is not above 0 and at most {@link #WIDEST}
     */
    public static Reach foes(Host host, Relations relations, Activation activation, Location center, double radius,
                             String around, String effect, @Nullable LivingEntity skip, Predicate<Standing> kind) {
        return foes(host, relations, activation, center, radius, around, effect, skip, kind, found -> true);
    }

    /**
     * The living entities within {@code radius} blocks of {@code center} that a harmful effect may reach, nearest
     * first. Leaves out, without a note, the actor, {@code skip}, entities {@code due} refuses, statues, the actor's
     * own pets and mounts and those who ride with it, players kept apart from the actor, and standings {@code kind}
     * refuses. Leaves out with a note kept mobs that do not attack the actor, friends of the actor, entities whose
     * relation failed, and entities that no clear line joins to {@code center}, and counts them. Takes one target of
     * the budget for each entity it returns and stops when the budget runs out; what it leaves out takes nothing.
     *
     * @param center the place the effect comes from, owned by the calling thread
     * @param around names {@code center} in a note, such as {@code the landing spot}
     * @param effect the id of the effect, which the notes name
     * @param skip an entity that is never returned, such as the one the effect already struck
     * @param kind which standings the effect reaches
     * @param due whether the effect would change an entity; tested on the thread that owns it, before its standing is
     *     read, a line of sight is cast to it or the budget is taken, and never once the budget ran out
     * @throws IllegalArgumentException when {@code radius} is not above 0 and at most {@link #WIDEST}
     */
    public static Reach foes(Host host, Relations relations, Activation activation, Location center, double radius,
                             String around, String effect, @Nullable LivingEntity skip, Predicate<Standing> kind,
                             Predicate<LivingEntity> due) {
        check(radius);
        LivingEntity actor = activation.actor();
        if (host.spectating(actor)) {
            activation.note("The effect reached no one near " + around + ": " + SPECTATING + ".");
            return Reach.NONE;
        }
        boolean alone = relations.friendless(actor) != null;
        List<LivingEntity> foes = new ArrayList<>();
        int kept = 0;
        int spared = 0;
        int failed = 0;
        int behind = 0;
        boolean foreign = false;
        boolean full = false;
        for (LivingEntity found : host.near(center, radius)) {
            if (!host.owned(found)) {
                foreign = true;
                continue;
            }
            if (full || found.equals(actor) || found.equals(skip) || !due.test(found)) {
                continue;
            }
            Standing standing = host.standing(actor, found);
            if (standing.kind() == Kind.STATUE || standing.kind() == Kind.OWN || apart(host, actor, found, false)
                || !kind.test(standing)) {
                continue;
            }
            if (standing.kept() && standing.kind() != Kind.ATTACKING) {
                kept++;
                continue;
            }
            if (!alone) {
                Relations.Relation relation = relations.between(actor, found);
                if (relation == Relations.Relation.FRIENDLY) {
                    spared++;
                    continue;
                }
                if (relation == Relations.Relation.UNKNOWN) {
                    failed++;
                    continue;
                }
            }
            if (!host.clear(center, found)) {
                behind++;
                continue;
            }
            if (!activation.budget().takeTarget()) {
                full = true;
                continue;
            }
            foes.add(found);
        }
        if (kept > 0) {
            activation.note(effect + " left " + (kept == 1 ? "1 mob near " + around + " that is"
                : kept + " mobs near " + around + " that are")
                + " named, leashed, in a boat or minecart, converting or kept from despawning.");
        }
        if (spared > 0) {
            activation.note(spared == 1 ? "1 friend near " + around + " was spared."
                : spared + " friends near " + around + " were spared.");
        }
        if (failed > 0) {
            activation.note(failed == 1
                ? "The relation check failed for 1 entity near " + around + ", so it was spared."
                : "The relation check failed for " + failed + " entities near " + around + ", so they were spared.");
        }
        if (behind > 0) {
            activation.note(behind == 1
                ? "1 entity near " + around + " was behind a block, so " + effect + " did not reach it."
                : behind + " entities near " + around + " were behind a block, so " + effect + " did not reach them.");
        }
        if (foreign) {
            activation.note("Part of the area near " + around + " is in a part of the world another thread runs, so"
                + " the effect did not reach it.");
        }
        return new Reach(foes, kept, spared + failed, behind, foreign);
    }

    /**
     * The living entities of {@code found} whose bounding box comes within {@code radius} blocks of {@code place}:
     * those {@code owned} holds for first, alive and nearest first by the nearest point of their box, then the others
     * in the order found, of which nothing is read. Entities that are not living, such as items, experience orbs,
     * item frames, paintings, end crystals, boats and minecarts, are left out.
     *
     * @param found the entities in a box around {@code place}, all in its world
     * @param owned whether the calling thread owns an entity
     */
    public static List<LivingEntity> within(Location place, double radius, Collection<? extends Entity> found,
                                            Predicate<? super Entity> owned) {
        double widest = radius * radius;
        List<Found> close = new ArrayList<>();
        List<LivingEntity> foreign = new ArrayList<>();
        for (Entity entity : found) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (!owned.test(living)) {
                foreign.add(living);
            } else if (!living.isDead()) {
                double distance = squared(place, living.getBoundingBox());
                if (distance <= widest) {
                    close.add(new Found(living, distance));
                }
            }
        }
        close.sort(Comparator.comparingDouble(Found::distance));
        List<LivingEntity> near = new ArrayList<>(close.size() + foreign.size());
        for (Found entity : close) {
            near.add(entity.entity());
        }
        near.addAll(foreign);
        return near;
    }

    /** The squared distance from {@code place} to the nearest point of {@code box}; 0 inside it. */
    static double squared(Location place, BoundingBox box) {
        double dx = Math.max(0, Math.max(box.getMinX() - place.getX(), place.getX() - box.getMaxX()));
        double dy = Math.max(0, Math.max(box.getMinY() - place.getY(), place.getY() - box.getMaxY()));
        double dz = Math.max(0, Math.max(box.getMinZ() - place.getZ(), place.getZ() - box.getMaxZ()));
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * How {@code found} stands to {@code actor}, read from {@code found}, the entities it rides or carries, and the
     * id of {@code actor}. Runs on the thread that owns {@code found}.
     */
    public static Standing standing(LivingEntity actor, LivingEntity found) {
        UUID id = actor.getUniqueId();
        if (found instanceof ArmorStand || found instanceof Mannequin) {
            return new Standing(Kind.STATUE, false);
        }
        boolean kept = !(found instanceof Player) && kept(found);
        if (own(id, found)) {
            return new Standing(Kind.OWN, kept);
        }
        if (found instanceof Player) {
            return new Standing(Kind.PLAYER, false);
        }
        LivingEntity target = found instanceof Mob mob ? mob.getTarget() : null;
        if (target != null && id.equals(target.getUniqueId())) {
            return new Standing(Kind.ATTACKING, kept);
        }
        return new Standing(found instanceof Enemy ? Kind.HOSTILE : Kind.OTHER, kept);
    }

    /**
     * Whether someone keeps {@code found}: it has a custom name, is on a leash, rides a boat or a minecart, is
     * converting into another mob (a zombie, husk or zombie villager, a skeleton freezing into a stray, or a piglin,
     * piglin brute or hoglin zombifying), or is a hostile mob that will not despawn. {@code getRemoveWhenFarAway} is
     * deprecated from 26.3 on in favour of {@code Mob.isPersistenceRequired}, which 26.1.2 lacks.
     */
    @SuppressWarnings("deprecation")
    private static boolean kept(LivingEntity found) {
        Entity vehicle = found.getVehicle();
        return found.customName() != null || found.isLeashed() || vehicle instanceof Boat
            || vehicle instanceof Minecart || converting(found)
            || found instanceof Enemy && !found.getRemoveWhenFarAway();
    }

    /** Whether {@code found} is in the process of converting into another mob. */
    private static boolean converting(LivingEntity found) {
        return found instanceof Zombie zombie && zombie.isConverting()
            || found instanceof Skeleton skeleton && skeleton.isConverting()
            || found instanceof PiglinAbstract piglin && piglin.isConverting()
            || found instanceof Hoglin hoglin && hoglin.isConverting();
    }

    /**
     * Whether {@code found} is a tamed animal of the actor with the id {@code id}, carries the actor at any depth, or
     * rides a mount that carries the actor.
     */
    private static boolean own(UUID id, LivingEntity found) {
        if (found instanceof Tameable pet && id.equals(pet.getOwnerUniqueId())) {
            return true;
        }
        Entity vehicle = found.getVehicle();
        return carries(found, id, 0) || vehicle != null && carries(vehicle, id, 0);
    }

    /** Whether the entity with the id {@code id} rides {@code mount} or one of its riders, at any depth. */
    private static boolean carries(Entity mount, UUID id, int depth) {
        for (Entity rider : mount.getPassengers()) {
            if (id.equals(rider.getUniqueId()) || depth < DEEPEST_RIDE && carries(rider, id, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the actor and {@code found} are kept apart: {@code found} is a player in spectator mode, the actor
     * cannot see {@code found}, {@code found} cannot see the actor while {@code mutual} holds or the actor is a player
     * marked vanished, or the actor is not a player and {@code found} is a player marked vanished.
     *
     * @param mutual whether {@code found} not seeing the actor is enough on its own
     */
    static boolean apart(Host host, LivingEntity actor, LivingEntity found, boolean mutual) {
        return host.spectating(found) || host.hidden(actor, found)
            || ((mutual || host.vanished(actor)) && host.hidden(found, actor))
            || (!(actor instanceof Player) && host.vanished(found));
    }

    /** {@code radius} without decimals when it is whole, and with one otherwise. */
    public static String blocks(double radius) {
        return radius == Math.rint(radius) ? OptionTypes.plain(radius) : String.format(Locale.ROOT, "%.1f", radius);
    }

    /**
     * The entities a harmful effect reaches around a place, and how many it left out for the reasons a note names.
     *
     * @param foes the entities reached, nearest first, each of which took one target of the budget
     * @param kept the kept mobs left because they do not attack the actor
     * @param spared the friends of the actor and the entities whose relation could not be told
     * @param behind the entities that no clear line joins to the place
     * @param foreign whether part of the area is in a part of the world another thread runs, which was not searched
     */
    public record Reach(List<LivingEntity> foes, int kept, int spared, int behind, boolean foreign) {

        /** No entity reached and none left out. */
        public static final Reach NONE = new Reach(List.of(), 0, 0, 0, false);

        /** Copies the list. */
        public Reach {
            foes = List.copyOf(foes);
        }
    }

    /** An entity found nearby and its squared distance from the place. */
    private record Found(LivingEntity entity, double distance) {
    }

    private static void check(double radius) {
        if (!(radius > 0 && radius <= WIDEST)) {
            throw new IllegalArgumentException("the radius " + radius + " is not above 0 and at most "
                + OptionTypes.plain(WIDEST));
        }
    }
}
