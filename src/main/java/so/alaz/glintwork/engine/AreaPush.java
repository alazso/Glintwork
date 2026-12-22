package so.alaz.glintwork.engine;

import java.util.List;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.Host.Standing;

/**
 * The effect {@value #ID}: pushes the foes around a target away from it. The entity the trigger struck is pushed as
 * the direct target of its hit, without asking protection and without taking from the budget, when {@code foes}
 * reaches its kind and it is not the holder. Every other entity
 * {@link Nearby#foes(Host, Relations, Activation, Location, double, String, String, LivingEntity, Predicate)} picks
 * is pushed when protection allows moving it. The entity at the centre is pushed away from the holder, every other one
 * away from the centre. A push sets the horizontal speed on the next tick of the entity, so it replaces the horizontal
 * knockback of a hit, and knockback resistance does not lessen it.
 */
public final class AreaPush implements Effect {

    /** The id definition files use. */
    public static final String ID = "area_push";

    private static final Option<Scaled> RADIUS = Nearby.radius(Scaled.constant(3),
        "How far from the centre the push reaches, in blocks.");
    private static final Option<Scaled> POWER = Option.optional("power",
        OptionTypes.scaled(0, BuiltInEffects.MOST_SPEED), Scaled.constant(0.7),
        "The speed away from the centre, in blocks a tick. 0.7 is about a hit with Knockback I.");
    private static final Option<Scaled> LIFT = Option.optional("lift",
        OptionTypes.scaled(0, BuiltInEffects.MOST_SPEED), Scaled.constant(0.4),
        "The upward speed that comes with it, in blocks a tick.");
    private static final Option<String> FOES = Option.optional("foes",
        OptionTypes.choice("a reach", () -> List.of(AreaDamage.HOSTILE, AreaDamage.ALL)), AreaDamage.HOSTILE,
        "Who is pushed: hostile, players, mobs attacking the holder and, for a player holder, hostile mobs; all, every"
            + " living entity. Around the centre, the holder, statues, the holder's own pets and mount, kept mobs that"
            + " do not attack the holder, friends and entities behind a block stay where they are. The entity a hit"
            + " struck is pushed when its kind is reached, also when it is kept or a friend, unless it is the holder, a"
            + " statue or the holder's own pet or mount.");

    private final Host host;
    private final Protection protection;
    private final Relations relations;
    private final TypeRegistry<Target> targets;
    private final Option<String> at;
    private final OptionSchema schema;

    /**
     * @param host finds and reads the entity struck and the entities around, and pushes them
     * @param protection answers whether each entity other than the one struck may be moved
     * @param relations tells friends of the actor, who are spared
     * @param targets the target types {@code at} may name
     */
    AreaPush(Host host, Protection protection, Relations relations, TypeRegistry<Target> targets) {
        this.host = host;
        this.protection = protection;
        this.relations = relations;
        this.targets = targets;
        this.at = Option.optional("at", OptionTypes.choice("a target", targets::ids), "self",
            "The centre: the named target. The entity at the centre is pushed away from the holder, the others away"
                + " from the centre.");
        this.schema = OptionSchema.of(at, RADIUS, POWER, LIFT, FOES);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String description() {
        return "Pushes the entities around a target away from it: the holder, the victim or the attacker. The entity a"
            + " hit struck is pushed too when foes reaches it, a named or leashed mob or a friend included, unless it"
            + " is the holder, a statue or the holder's pet or mount. Around the centre, the holder, statues, the"
            + " holder's pets and mount, named or leashed mobs that do not attack the holder, friends and entities"
            + " behind a block stay where they are, and protection plugins decide for every other entity. The entity"
            + " at the centre is pushed away from the holder.";
    }

    @Override
    public OptionSchema options() {
        return schema;
    }

    @Override
    public boolean onGenerated() {
        return false;
    }

    /**
     * Pushes the entity the trigger struck and the foes around the centre, or does nothing but note why when the
     * trigger has no entity {@code at} names.
     */
    @Override
    public void apply(Activation activation, Options options) {
        LivingEntity centre = BuiltInTargets.resolve(host, targets, at, activation, options);
        if (centre == null) {
            activation.unchanged();
            return;
        }
        int level = activation.level();
        double radius = options.get(RADIUS).at(level);
        double power = options.get(POWER).at(level);
        double lift = options.get(LIFT).at(level);
        String foes = options.get(FOES);
        LivingEntity actor = activation.actor();
        String named = options.get(at);
        String around = "self".equals(named) ? "the holder" : "the " + named;
        Predicate<Standing> reach = AreaDamage.reach(foes, actor);
        LivingEntity struck = BuiltInEffects.direct(activation).orElse(null);
        if (struck != null) {
            String spared = spared(actor, struck, foes, reach);
            if (spared == null) {
                host.knock(struck, from(struck, centre, actor), power, lift);
            } else {
                activation.note(spared);
            }
        }
        List<LivingEntity> found = Nearby.foes(host, relations, activation, host.middle(centre), radius, around, ID,
            struck, reach).foes();
        if (found.isEmpty()) {
            activation.note("No entity within " + Nearby.blocks(radius) + " blocks of " + around + " was reached"
                + (struck != null ? " besides the one struck." : "."));
            return;
        }
        int denied = 0;
        String first = "";
        for (LivingEntity foe : found) {
            Protection.Decision decision = protection.allows(Protection.Action.MOVE_ENTITY, actor, foe);
            if (decision.allowed()) {
                host.knock(foe, from(foe, centre, actor), power, lift);
            } else if (denied++ == 0) {
                first = decision.reason();
            }
        }
        if (denied > 0) {
            activation.note("Protection stopped " + ID + " on " + denied + " of " + found.size()
                + (found.size() == 1 ? " entity" : " entities") + " near " + around + "; the first: " + first + ".");
        }
    }

    /**
     * Why {@code struck}, the entity the trigger struck, is not pushed, as a note: it is the holder, another thread
     * owns it, or {@code reach} refuses its standing; {@code null} when it is pushed.
     */
    private @Nullable String spared(LivingEntity actor, LivingEntity struck, String foes, Predicate<Standing> reach) {
        if (struck.equals(actor)) {
            return "The entity struck is the holder, whom " + ID + " never reaches, so it was not pushed.";
        }
        if (!host.owned(struck)) {
            return "The victim is in a part of the world another thread runs, so nothing happened to it.";
        }
        if (!reach.test(host.standing(actor, struck))) {
            return "The entity struck is not one " + ID + " reaches with foes: " + foes + ", so it was not pushed.";
        }
        return null;
    }

    /** The entity {@code pushed} is pushed away from: the holder when it is the centre, and the centre otherwise. */
    private static LivingEntity from(LivingEntity pushed, LivingEntity centre, LivingEntity actor) {
        return pushed.equals(centre) ? actor : centre;
    }
}
