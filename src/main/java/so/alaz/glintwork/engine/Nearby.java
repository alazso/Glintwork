package so.alaz.glintwork.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * Picks the entities an effect reaches around a point: the friends of the actor for an ally effect, and everyone
 * else for a harmful one. Each runs on the thread of its activation, reads a found entity only after the ownership
 * test, and notes on the activation what explain needs. Entities the actor and the server keep apart (spectators,
 * hidden or vanished players) are left out and appear in no note.
 */
public final class Nearby {

    /** The widest reach, in blocks. */
    public static final double WIDEST = BuiltInEffects.WIDEST;

    private static final String SPECTATING = "the player is in spectator mode";

    private Nearby() {
    }

    /**
     * A {@code radius} option, 1 to {@link #WIDEST} blocks, that may grow with the level.
     *
     * @param fallback the radius when a file leaves the option out
     * @throws IllegalArgumentException when {@code fallback} gives a level a radius outside 1 to {@link #WIDEST}
     */
    public static Option<Scaled> radius(Scaled fallback) {
        if (fallback.lowest() < 1 || fallback.highest() > WIDEST) {
            throw new IllegalArgumentException("the radius must stay within 1 and " + OptionTypes.plain(WIDEST));
        }
        return Option.optional("radius", OptionTypes.scaled(1, WIDEST), fallback, "How far it reaches, in blocks.");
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
     * The living entities within {@code radius} blocks of {@code center} that a harmful effect may reach, nearest
     * first, without the actor and {@code center}. Takes one target of the budget for each entity it returns and
     * stops when the budget runs out. Friends of the actor, and entities whose relation failed, are spared without
     * taking from the budget.
     *
     * @param center an entity the calling thread owns
     * @param around names {@code center} in a note, such as {@code the victim}
     * @throws IllegalArgumentException when {@code radius} is not above 0 and at most {@link #WIDEST}
     */
    public static List<LivingEntity> foes(Host host, Relations relations, Activation activation,
                                          LivingEntity center, double radius, String around) {
        check(radius);
        LivingEntity actor = activation.actor();
        if (host.spectating(actor)) {
            activation.note("The effect reached no one near " + around + ": " + SPECTATING + ".");
            return List.of();
        }
        boolean alone = relations.friendless(actor) != null;
        List<LivingEntity> foes = new ArrayList<>();
        int spared = 0;
        int failed = 0;
        boolean foreign = false;
        boolean full = false;
        for (LivingEntity found : host.near(center, radius)) {
            if (!host.owned(found)) {
                foreign = true;
                continue;
            }
            if (full || found.equals(actor) || found.equals(center) || apart(host, actor, found, false)) {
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
            if (!activation.budget().takeTarget()) {
                full = true;
                continue;
            }
            foes.add(found);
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
        if (foreign) {
            activation.note("Part of the area near " + around + " is in a part of the world another thread runs, so"
                + " the effect did not reach it.");
        }
        return foes;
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
    static String blocks(double radius) {
        return radius == Math.rint(radius) ? OptionTypes.plain(radius) : String.format(Locale.ROOT, "%.1f", radius);
    }

    private static void check(double radius) {
        if (!(radius > 0 && radius <= WIDEST)) {
            throw new IllegalArgumentException("the radius " + radius + " is not above 0 and at most "
                + OptionTypes.plain(WIDEST));
        }
    }
}
