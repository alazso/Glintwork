package so.alaz.glintwork.mechanic;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.AreaDamage;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.ContextKey;
import so.alaz.glintwork.engine.DamageBox;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Scaled;

/**
 * The effect {@value #ID}: each melee hit of the holder that stands and hurts a foe builds rage by one hit, up to
 * {@code hits}, and each later hit is multiplied by one plus {@code step} for each hit built. The rage belongs to the
 * holder, not to the item, and runs out {@code idle} after the last hit that built it. Damage to the holder ends it as
 * {@code reset} says, and so do the holder's death and a change of world, which a listener outside this package
 * reports to the {@link RageStore}. It multiplies the hit when the trigger fires, in {@link #prepare}, so a cancel of
 * the hit voids it, and builds only once the hit stands, in {@link #apply}. It acts only under {@code melee_hit},
 * never on a hit an enchantment caused, and only on the damage of the hit, so it asks no protection and takes nothing
 * from the budget. A hit on an entity {@code foes} does not reach, a hit on an entity another thread runs and a hit
 * that took neither health nor absorption neither use nor build rage. It shows through a {@link RageView}, never in
 * chat.
 */
public final class Rage implements Effect {

    /** The id definition files use. */
    public static final String ID = "rage";
    /** The value of {@code display} that shows rage above the hotbar. */
    public static final String ACTION_BAR = "action_bar";
    /** The value of {@code display} that shows rage in a boss bar at the top of the screen. */
    public static final String BOSS_BAR = "boss_bar";
    /** The value of {@code display} that shows nothing. */
    public static final String NONE = "none";
    /** The value of {@code reset} under which only damage another entity deals ends rage. */
    public static final String ATTACKED = "attacked";
    /** The value of {@code reset} under which any damage ends rage. */
    public static final String ANY = "any";
    /** The most hits that may build rage. */
    public static final int MOST = 10;
    /** The {@code step} of an effect that sets none. */
    public static final Scaled STEP_DEFAULT = new Scaled(0.1, 0.05, 0, 1);

    /** What {@link #prepare} multiplied the hit of an activation by. */
    private static final ContextKey<Double> MADE = ContextKey.of("rage-multiplier");

    private static final Option<Scaled> STEP = Option.optional("step", OptionTypes.scaled(0, 1), STEP_DEFAULT,
        "What each hit that built rage adds to the multiplier of the later hits.");
    private static final Option<Scaled> HITS = Option.optional("hits", OptionTypes.scaled(1, MOST),
        Scaled.constant(5), "The most hits that build rage, rounded to a whole number.");
    private static final Option<Duration> IDLE = Option.optional("idle",
        OptionTypes.duration(Duration.ofSeconds(1), Duration.ofMinutes(1)), Duration.ofSeconds(5),
        "How long rage lasts after the last hit that built it.");
    private static final Option<String> FOES = Option.optional("foes",
        OptionTypes.choice("a reach", () -> List.of(AreaDamage.HOSTILE, AreaDamage.ALL)), AreaDamage.HOSTILE,
        "Whose hits count: hostile, players, mobs attacking the holder and, for a player holder, hostile mobs; all,"
            + " every living entity. Statues and the holder's own pets and mount never count.");
    private static final Option<String> RESET = Option.optional("reset",
        OptionTypes.choice("a reset", () -> List.of(ATTACKED, ANY)), ATTACKED,
        "Which damage to the holder ends rage, when it takes health or absorption: attacked, damage another entity"
            + " deals; any, any damage, fall, fire, poison and damage the holder causes themselves included.");
    private static final Option<String> DISPLAY = Option.optional("display",
        OptionTypes.choice("a display", () -> List.of(ACTION_BAR, BOSS_BAR, NONE)), ACTION_BAR,
        "Where rage shows: action_bar, above the hotbar; boss_bar, in a bar at the top of the screen; none, nowhere."
            + " Never in chat.");
    private static final OptionSchema SCHEMA = OptionSchema.of(STEP, HITS, IDLE, FOES, RESET, DISPLAY);

    private final Host host;
    private final RageStore rages;
    private final RageView view;
    private final Predicate<Event> harm;

    /**
     * @param host reads whether the calling thread owns the victim and how it stands to the holder
     * @param rages keeps the rage of each holder
     * @param view shows the rage of a holder after a hit built it
     * @param harm whether the event of a hit took health or absorption from the entity it struck
     */
    Rage(Host host, RageStore rages, RageView view, Predicate<Event> harm) {
        this.host = host;
        this.rages = rages;
        this.view = view;
        this.harm = harm;
    }

    /** {@code multiplier} as explain and the rage line show it: to two decimals, without a trailing {@code .0}. */
    public static String times(double multiplier) {
        return OptionTypes.plain(Math.round(multiplier * 100) / 100.0);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String description() {
        return "Each melee hit that stands and hurts a foe builds rage, and each later hit deals more damage, up to"
            + " the most hits. Rage belongs to the holder and ends after the idle time, when damage to the holder ends"
            + " it as reset says, and when the holder dies or changes world. It shows above the hotbar or in a boss"
            + " bar, never in chat.";
    }

    @Override
    public OptionSchema options() {
        return SCHEMA;
    }

    @Override
    public Set<String> triggers() {
        return Set.of(BuiltInTriggers.MELEE_HIT);
    }

    @Override
    public boolean onGenerated() {
        return false;
    }

    /**
     * Multiplies the hit of a foe by the rage of the holder, when it has any and the hit takes health or absorption,
     * so a hit a shield or full resistance stops is never made stronger.
     */
    @Override
    public void prepare(Activation activation, Options options) {
        LivingEntity victim = BuiltInEffects.direct(activation).orElse(null);
        DamageBox hit = activation.get(Keys.DAMAGE).orElse(null);
        if (victim != null && hit != null && !hit.settled() && host.owned(victim) && foe(activation, options, victim)
            && harmed(activation, hit)) {
            boost(activation, options, hit);
        }
    }

    /**
     * Builds the rage of the holder for a hit on a foe that stood and took health or absorption, and shows it. A hit
     * that took health or absorption is multiplied here only while it is not settled, which is the case where the
     * trigger holds nothing.
     */
    @Override
    public void apply(Activation activation, Options options) {
        LivingEntity victim = BuiltInEffects.direct(activation).orElse(null);
        if (victim == null) {
            activation.note(ID + " acts only on the entity a hit that stands struck.");
            return;
        }
        if (!host.owned(victim)) {
            activation.note("The victim is in a part of the world another thread runs, so " + ID
                + " left the hit alone.");
            return;
        }
        if (victim.equals(activation.actor())) {
            activation.note("The hit struck the holder, so the hit neither used nor built rage.");
            rages.leftAlone();
            return;
        }
        if (!foe(activation, options, victim)) {
            activation.note("Rage counts only hits on foes, and the entity struck is not one with foes: "
                + options.get(FOES) + ", so the hit neither used nor built rage.");
            rages.leftAlone();
            return;
        }
        DamageBox hit = activation.get(Keys.DAMAGE).orElse(null);
        if (!harmed(activation, hit)) {
            activation.note("The hit took neither health nor absorption, as when a shield or full resistance stops it,"
                + " so rage did not rise.");
            rages.unharmed();
            return;
        }
        if (hit != null && !hit.settled()) {
            boost(activation, options, hit);
        }
        if (activation.get(MADE).isPresent()) {
            rages.stronger();
        }
        LivingEntity holder = activation.actor();
        int most = most(activation, options);
        String display = options.get(DISPLAY);
        int hits = Math.min(rages.raise(holder.getUniqueId(), most, options.get(IDLE), display, options.get(RESET))
            .hits(), most);
        double next = multiplier(activation, options, hits);
        activation.note("Rage is at " + hits + " of " + most + " hits; the next hit deals " + times(next)
            + " times the damage.");
        view.shown(holder, new RageView.Shown(display, next, hits, most));
    }

    /** Multiplies {@code hit} by the rage of the holder of {@code activation} and notes it, when it has any. */
    private void boost(Activation activation, Options options, DamageBox hit) {
        int hits = Math.min(rages.hits(activation.actor().getUniqueId()), most(activation, options));
        double multiplier = multiplier(activation, options, hits);
        if (multiplier > 1) {
            hit.multiply(multiplier);
            activation.set(MADE, multiplier);
            activation.note("Rage made the hit " + times(multiplier) + " times as strong (" + hits
                + (hits == 1 ? " hit)." : " hits)."));
        }
    }

    /**
     * Whether the hit takes health or absorption: as {@code harm} reads the event of the trigger, or, without one,
     * whether the hit deals damage.
     */
    private boolean harmed(Activation activation, @Nullable DamageBox hit) {
        Event event = activation.get(Keys.EVENT).orElse(null);
        if (event != null) {
            return harm.test(event);
        }
        return hit == null || hit.result() > 0;
    }

    /**
     * Whether {@code foes} reaches {@code victim}, as {@code area_damage} reaches the entity a hit struck. The holder
     * is never its own foe.
     */
    private boolean foe(Activation activation, Options options, LivingEntity victim) {
        LivingEntity actor = activation.actor();
        return !victim.equals(actor) && AreaDamage.reach(options.get(FOES), actor).test(host.standing(actor, victim));
    }

    /** The most hits that build rage at the level of {@code activation}. */
    private static int most(Activation activation, Options options) {
        return (int) Math.round(options.get(HITS).at(activation.level()));
    }

    /** What a hit after {@code hits} hits that built rage is multiplied by, at the level of {@code activation}. */
    private static double multiplier(Activation activation, Options options, int hits) {
        return 1 + options.get(STEP).at(activation.level()) * hits;
    }
}
