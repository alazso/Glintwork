package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.function.Predicate;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.AreaDamage;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Host.Standing;
import so.alaz.glintwork.engine.Nearby;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.Scaled;

/**
 * An aura: an effect the items of the wearer give off on the entities near the wearer that {@code foes} reaches, with
 * no hit or event of its own. Under {@code players}, the default, it reaches players only, and every other entity is
 * passed over before anything but its ownership and its class is read. Non-player characters, players with
 * {@value #BYPASS} and entities that already have what it gives, or cannot take it, are left out before their
 * standing is read, a line of sight is cast to them or the budget is taken for them, so they never use up the budget
 * of others.
 * {@link Nearby#foes(Host, Relations, Activation, org.bukkit.Location, double, String, String, LivingEntity,
 * Predicate, Predicate)} then leaves out, with its notes, statues, the wearer's own pets and mount, players kept apart
 * from the wearer, kept mobs that do not attack the wearer, friends, entities whose relation failed and entities no
 * clear line joins to the middle of the wearer, and takes one target of the budget for each entity it returns. Each of
 * those asks protection, and an entity the aura did not change gives its target back. When no entity was changed the
 * aura reports that it changed nothing, which gives back the cooldown of the attempt.
 */
public abstract class Aura implements Effect {

    /** The permission that keeps a player out of reach of every aura. */
    public static final String BYPASS = "glintwork.bypass.aura";
    /** The value of {@code foes} that reaches players only. */
    public static final String PLAYERS = "players";

    /** How the notes name the entity the aura comes from. */
    static final String WEARER = "the wearer";
    static final Option<Scaled> RADIUS = Nearby.radius(Scaled.constant(3),
        "How far from the wearer the aura reaches, in blocks.");
    static final Option<String> FOES = Option.optional("foes",
        OptionTypes.choice("a reach", () -> List.of(PLAYERS, AreaDamage.HOSTILE, AreaDamage.ALL)), PLAYERS,
        "Who is reached: players, players only; hostile, players, mobs attacking the wearer and, for a player wearer,"
            + " hostile mobs; all, every living entity. The wearer, statues, the wearer's own pets and mount, kept mobs"
            + " that do not attack the wearer, friends, entities behind a block, non-player characters and players"
            + " with " + BYPASS + " are never reached.");

    private final String id;
    private final String description;
    private final OptionSchema schema;
    private final Host host;
    private final Relations relations;
    private final AuraStats stats;

    /**
     * @param id the id definition files use
     * @param description what the effect does, for the generated reference
     * @param schema the options of the effect
     * @param context what auras work with
     */
    Aura(String id, String description, OptionSchema schema, AuraEffects.Context context) {
        this.id = id;
        this.description = description;
        this.schema = schema;
        this.host = context.host();
        this.relations = context.relations();
        this.stats = context.stats();
    }

    /** What one run of an aura gives, read from the options at the level of its activation. */
    interface Gift {

        /**
         * Whether {@code target} already has at least what the run gives, or cannot take it. Runs on the thread that
         * owns {@code target}.
         */
        boolean has(LivingEntity target);

        /**
         * Gives {@code foe} what the run gives, after asking protection.
         *
         * @return allowed when {@code foe} changed, denied with the reason when protection stopped it, and no effect
         *     when the server or a plugin refused it
         */
        Protection.Decision give(LivingEntity actor, LivingEntity foe);
    }

    /** What the run of {@code activation} with {@code options} gives. */
    abstract Gift gift(Activation activation, Options options);

    /**
     * The note for the entities {@link Gift#has} left out.
     *
     * @param who how many there were and where, such as {@code 2 players near the wearer}
     */
    abstract String covered(String who);

    @Override
    public final String id() {
        return id;
    }

    @Override
    public final String description() {
        return description;
    }

    @Override
    public final OptionSchema options() {
        return schema;
    }

    @Override
    public final boolean onGenerated() {
        return false;
    }

    @Override
    public final void apply(Activation activation, Options options) {
        LivingEntity actor = activation.actor();
        double radius = options.get(RADIUS).at(activation.level());
        String foes = options.get(FOES);
        boolean players = PLAYERS.equals(foes);
        Gift gift = gift(activation, options);
        Tally tally = new Tally();
        Predicate<LivingEntity> due = found -> {
            if (players && !(found instanceof Player)) {
                return false;
            }
            if (host.character(found) || host.permitted(found, BYPASS)) {
                tally.spared++;
                return false;
            }
            if (gift.has(found)) {
                tally.covered++;
                return false;
            }
            return true;
        };
        Predicate<Standing> kind = players ? standing -> standing.kind() == Standing.Kind.PLAYER
            : AreaDamage.reach(foes, actor);
        List<LivingEntity> found = Nearby.foes(host, relations, activation, host.middle(actor), radius, WEARER, id,
            null, kind, due).foes();
        int reached = 0;
        int stopped = 0;
        int refused = 0;
        String first = "";
        for (LivingEntity foe : found) {
            Protection.Decision decision = gift.give(actor, foe);
            if (decision.allowed()) {
                reached++;
                continue;
            }
            activation.budget().returnTarget();
            if (decision.outcome() == Protection.Outcome.DENIED) {
                if (stopped++ == 0) {
                    first = decision.reason();
                }
            } else {
                refused++;
            }
        }
        stats.run(reached, tally.covered, stopped, refused, tally.spared);
        String near = " near " + WEARER;
        if (tally.spared > 0) {
            activation.note(count(tally.spared, players) + near + (tally.spared == 1
                ? " was spared: a non-player character or a player with " + BYPASS + "."
                : " were spared: non-player characters or players with " + BYPASS + "."));
        }
        if (tally.covered > 0) {
            activation.note(covered(count(tally.covered, players) + near));
        }
        String of = " of " + count(found.size(), players) + near;
        if (stopped > 0) {
            activation.note("Protection stopped " + id + " on " + stopped + of + "; the first: " + first + ".");
        }
        if (refused > 0) {
            activation.note("The server or a plugin refused what " + id + " gives to " + refused + of + ".");
        }
        if (found.isEmpty()) {
            activation.note("No " + (players ? "player" : "entity") + " within " + Nearby.blocks(radius)
                + " blocks of " + WEARER + " was reached.");
        }
        if (reached == 0) {
            activation.unchanged();
        }
    }

    /** {@code number} players, or entities when {@code players} is false, such as {@code 1 player}. */
    private static String count(int number, boolean players) {
        String noun = players ? number == 1 ? "player" : "players" : number == 1 ? "entity" : "entities";
        return number + " " + noun;
    }

    /** The entities a search left out before it read their standing. */
    private static final class Tally {

        /** Non-player characters and players with {@value Aura#BYPASS}. */
        private int spared;
        /** Entities that already had what the aura gives, or could not take it. */
        private int covered;
    }
}
