package so.alaz.glintwork.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.Host.Standing;

/**
 * The effect {@value #ID}: damage around a centre, the place where the trigger happened or a target. The entity the
 * trigger struck takes it through the host when {@code foes} reaches its kind; every other entity
 * {@link Nearby#foes(Host, Relations, Activation, Location, double, String, String, LivingEntity, Predicate)} picks
 * takes it through protection. Every damage comes from the centre, so its knockback points away from it. It breaks
 * no block, starts no fire and touches no entity that is not living.
 */
public final class AreaDamage implements Effect {

    /** The id definition files use. */
    public static final String ID = "area_damage";
    /** The value of {@code at} that names the place where the trigger happened. */
    public static final String PLACE = "place";
    /** The value of {@code foes} that reaches every living entity a harmful effect may reach. */
    public static final String ALL = "all";

    private static final String HOSTILE = "hostile";
    private static final String EXPLOSION = "explosion";
    private static final String LIGHTNING = "lightning";
    /** How far out from the face it hit the centre of a projectile that landed on a block lies, in blocks. */
    private static final double OFF_THE_FACE = 0.1;

    private static final Option<Scaled> AMOUNT = Option.optional("amount",
        OptionTypes.scaled(0, BuiltInEffects.MOST_HEALTH), Scaled.constant(5),
        "The damage to each entity reached, in half hearts.");
    private static final Option<Scaled> RADIUS = Nearby.radius(Scaled.constant(3),
        "How far from the centre the damage reaches, in blocks.");
    private static final Option<String> LOOK = Option.optional("look",
        OptionTypes.choice("a look", () -> List.of("none", EXPLOSION, LIGHTNING)), "none",
        "What the centre shows: nothing, the particles and sound of an explosion, or a lightning bolt that sets no"
            + " fire and changes no mob.");
    private static final Option<String> FOES = Option.optional("foes",
        OptionTypes.choice("a reach", () -> List.of(HOSTILE, ALL)), HOSTILE,
        "Who is reached: hostile, players, hostile mobs and mobs attacking the holder; all, every living entity."
            + " Statues, the holder's own pets and mount, kept mobs, friends and entities behind a block are never"
            + " reached.");

    private final Host host;
    private final Protection protection;
    private final Relations relations;
    private final TypeRegistry<Target> targets;
    private final Option<String> at;
    private final OptionSchema schema;

    /**
     * @param host deals the damage to the entity struck, shows the look, and finds and reads the entities around
     * @param protection deals the damage to every other entity
     * @param relations tells friends of the actor, who are spared
     * @param targets the target types {@code at} may name
     */
    AreaDamage(Host host, Protection protection, Relations relations, TypeRegistry<Target> targets) {
        this.host = host;
        this.protection = protection;
        this.relations = relations;
        this.targets = targets;
        this.at = Option.optional("at", OptionTypes.choice("place or a target", () -> {
            List<String> names = new ArrayList<>(List.of(PLACE));
            names.addAll(targets.ids());
            return names;
        }), PLACE, "The centre: place, where the trigger happened (the landing spot of a projectile, the victim of a"
            + " hit), or the named target. Where the trigger has no place, place means the victim.");
        this.schema = OptionSchema.of(AMOUNT, RADIUS, at, LOOK, FOES);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String description() {
        return "Deals damage around a centre: where the trigger happened, or a target. The entity struck takes it too"
            + " when foes reaches it. Statues, the holder's pets and mount, named or leashed mobs, friends and"
            + " entities behind a block are spared, and protection plugins decide for every other entity. Breaks no"
            + " block and starts no fire.";
    }

    @Override
    public OptionSchema options() {
        return schema;
    }

    @Override
    public boolean onGenerated() {
        return false;
    }

    @Override
    public void apply(Activation activation, Options options) {
        Centre centre = centre(activation, options);
        if (centre == null) {
            return;
        }
        int level = activation.level();
        double amount = options.get(AMOUNT).at(level);
        double radius = options.get(RADIUS).at(level);
        String foes = options.get(FOES);
        LivingEntity actor = activation.actor();
        switch (options.get(LOOK)) {
            case EXPLOSION -> host.explosion(centre.place());
            case LIGHTNING -> host.lightning(centre.place());
            default -> {
            }
        }
        Predicate<Standing> reach = reach(foes, actor);
        LivingEntity struck = BuiltInEffects.direct(activation).orElse(null);
        if (struck != null) {
            if (!host.owned(struck)) {
                activation.note("The victim is in a part of the world another thread runs, so nothing happened to"
                    + " it.");
            } else if (reach.test(host.standing(actor, struck))) {
                host.damage(struck, amount, actor, centre.place());
            } else {
                activation.note("The entity struck is not one " + ID + " reaches with foes: " + foes
                    + ", so it took no area damage.");
            }
        }
        List<LivingEntity> found = Nearby.foes(host, relations, activation, centre.place(), radius, centre.around(),
            ID, struck, reach);
        if (found.isEmpty()) {
            activation.note("No entity within " + Nearby.blocks(radius) + " blocks of " + centre.around()
                + " was reached" + (struck != null ? " besides the one struck." : "."));
            return;
        }
        int denied = 0;
        int nothing = 0;
        String firstDenied = "";
        String firstNothing = "";
        for (LivingEntity foe : found) {
            Protection.Decision decision = protection.damage(actor, foe, amount, centre.place());
            if (decision.outcome() == Protection.Outcome.DENIED && denied++ == 0) {
                firstDenied = decision.reason();
            } else if (decision.outcome() == Protection.Outcome.NO_EFFECT && nothing++ == 0) {
                firstNothing = decision.reason();
            }
        }
        String near = " of " + found.size() + (found.size() == 1 ? " entity" : " entities") + " near "
            + centre.around() + "; the first: ";
        if (denied > 0) {
            activation.note("Protection stopped " + ID + " on " + denied + near + firstDenied + ".");
        }
        if (nothing > 0) {
            activation.note("The " + ID + " effect dealt nothing to " + nothing + near + firstNothing + ".");
        }
    }

    /**
     * Which standings {@code foes} reaches for {@code actor}: under {@code hostile} players, mobs attacking the actor
     * and, for a player actor, hostile mobs; under {@code all} every standing but statues and the actor's own.
     */
    static Predicate<Standing> reach(String foes, LivingEntity actor) {
        boolean all = ALL.equals(foes);
        boolean player = actor instanceof Player;
        return standing -> switch (standing.kind()) {
            case STATUE, OWN -> false;
            case PLAYER, ATTACKING -> true;
            case HOSTILE -> all || player;
            case OTHER -> all;
        };
    }

    /**
     * The centre {@code at} names for {@code activation}, or {@code null} with a note when there is none. The place
     * of a projectile that landed on a block lies {@value #OFF_THE_FACE} blocks out from the face it hit.
     */
    private @Nullable Centre centre(Activation activation, Options options) {
        String named = options.get(at);
        if (!PLACE.equals(named)) {
            LivingEntity target = BuiltInTargets.resolve(host, targets, at, activation, options);
            return target == null ? null
                : new Centre(host.middle(target), "self".equals(named) ? "the holder" : "the " + named);
        }
        Optional<Location> place = activation.get(Keys.PLACE);
        if (place.isPresent()) {
            Location centre = place.get().clone();
            Optional<BlockFace> face = activation.get(Keys.FACE);
            if (activation.get(Keys.BLOCK).isPresent() && face.isPresent()) {
                centre.add(face.get().getModX() * OFF_THE_FACE, face.get().getModY() * OFF_THE_FACE,
                    face.get().getModZ() * OFF_THE_FACE);
            }
            return new Centre(centre, switch (activation.trigger()) {
                case BuiltInTriggers.MELEE_HIT -> "the victim";
                case BuiltInTriggers.PROJECTILE_HIT -> "the landing spot";
                default -> "the place";
            });
        }
        LivingEntity victim = activation.get(Keys.VICTIM).orElse(null);
        if (victim == null) {
            activation.note("The trigger " + activation.trigger() + " has no place or victim, so " + ID
                + " did nothing.");
            return null;
        }
        if (!host.owned(victim)) {
            activation.note("The victim is in a part of the world another thread runs, so nothing happened to it.");
            return null;
        }
        return new Centre(host.middle(victim), "the victim");
    }

    /**
     * Where the damage comes from.
     *
     * @param place the centre, the activation's own copy
     * @param around names the centre in a note, such as {@code the landing spot}
     */
    private record Centre(Location place, String around) {
    }
}
