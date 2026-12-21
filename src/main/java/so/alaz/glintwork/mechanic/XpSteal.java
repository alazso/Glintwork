package so.alaz.glintwork.mechanic;

import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.hook.XpBars;
import so.alaz.glintwork.hook.XpMath;

/**
 * The effect {@value #ID}: moves {@code points} experience points from the player a hit struck to the holder, who
 * must be a player in survival or adventure mode and no non-player character. A player with fewer points gives what
 * they have, and a holder near the most points {@link XpMath} counts takes only what fits, so the holder gains
 * exactly what the victim loses. It writes the level and the bar of both players, so Mending repairs nothing with
 * the points. It follows the rules of {@link PvpEffect} for an effect that moves no item, so it also moves points of a
 * player with a container open and on a hit that would kill.
 */
public final class XpSteal extends PvpEffect {

    /** The id definition files use. */
    public static final String ID = "xp_steal";
    private static final String CHANGED = "The experience changed before the move, so no points moved.";

    private final Option<Scaled> points;
    private final PvpEffects.Context context;

    private XpSteal(Option<Scaled> points, PvpEffects.Context context) {
        super(ID, "Moves experience points from the player a hit struck to the holder, onto the bar and never into"
            + " Mending; a player with fewer points gives what they have.", OptionSchema.of(points), context.server(),
            false);
        this.points = points;
        this.context = context;
    }

    /** The effect. */
    static XpSteal create(PvpEffects.Context context) {
        return new XpSteal(Option.optional("points", OptionTypes.scaled(1, 1000), Scaled.constant(5),
            "The experience points it moves, rounded to a whole number."), context);
    }

    @Override
    protected void leftAlone() {
        context.stats().stealLeftAlone();
    }

    @Override
    protected void run(Hit hit) {
        Activation activation = hit.activation();
        LivingEntity victim = hit.victim();
        LivingEntity holder = activation.actor();
        XpBars.Bar to = gaining(holder) ? server.xp(holder) : null;
        if (to == null) {
            activation.note("The holder is not a player in survival or adventure mode, so no points moved.");
            leftAlone();
            return;
        }
        XpBars.Bar from = server.xp(victim);
        if (from == null) {
            activation.note("The victim has no experience points.");
            context.stats().noPoints();
            return;
        }
        long amount = Math.round(hit.options().get(points).at(activation.level()));
        switch (XpMove.plan(from, to, amount)) {
            case XpMove.Moved moved -> write(activation, victim, holder, from, to, moved);
            case XpMove.Refused refused -> refuse(activation, refused.reason());
        }
    }

    /** Whether {@code holder} is a player this thread owns who may gain points: in survival or adventure mode. */
    private boolean gaining(LivingEntity holder) {
        if (!server.owned(holder)) {
            return false;
        }
        PvpServer.Person person = server.person(holder);
        return person.player() && !person.character()
            && (person.mode() == GameMode.SURVIVAL || person.mode() == GameMode.ADVENTURE);
    }

    /**
     * Writes the bar of the victim, then that of the holder. When the second write fails or throws, the victim's bar
     * goes back to {@code from}, so no point is made or lost.
     */
    private void write(Activation activation, LivingEntity victim, LivingEntity holder, XpBars.Bar from,
        XpBars.Bar to, XpMove.Moved moved) {
        if (!server.xp(victim, from, moved.from())) {
            activation.note(CHANGED);
            return;
        }
        boolean given;
        try {
            given = server.xp(holder, to, moved.to());
        } catch (RuntimeException failure) {
            server.xp(victim, moved.from(), from);
            throw failure;
        }
        if (!given) {
            server.xp(victim, moved.from(), from);
            activation.note(CHANGED);
            return;
        }
        context.stats().stolen(moved.points());
    }

    private void refuse(Activation activation, XpMove.Reason reason) {
        switch (reason) {
            case NO_POINTS -> {
                activation.note("The victim has no experience points.");
                context.stats().noPoints();
            }
            case FULL -> activation.note("The holder cannot hold more points.");
            case TOO_HIGH -> activation.note("A level above " + XpMath.MAX_LEVEL + " is not counted, so no points"
                + " moved.");
        }
    }
}
