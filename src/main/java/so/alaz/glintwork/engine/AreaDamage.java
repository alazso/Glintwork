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
 * trigger struck takes it as part of the damage of the hit, when there is a centre, {@code foes} reaches its kind
 * and it is not the holder: on a trigger that holds effects it is added to the hit in {@link #prepare}, so the
 * server applies it with the hit and a cancel of the hit voids it. No second damage is dealt to that entity while
 * its own hit is in progress. Every other entity
 * {@link Nearby#foes(Host, Relations, Activation, Location, double, String, String, LivingEntity, Predicate)} picks
 * takes it through protection, from the centre, so its knockback points away from it; the entity at the centre takes
 * it from the holder, so it is knocked away from the holder. It breaks no block, starts no fire and touches no entity
 * that is not living.
 */
public final class AreaDamage implements Effect {

    /** The id definition files use. */
    public static final String ID = "area_damage";
    /** The value of {@code at} that names the place where the trigger happened. */
    public static final String PLACE = "place";
    /** The value of {@code foes} that reaches every living entity a harmful effect may reach. */
    public static final String ALL = "all";
    /** The value of {@code foes} that reaches players, mobs attacking the holder and, for a player, hostile mobs. */
    public static final String HOSTILE = "hostile";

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
            + " Around the centre, the holder, statues, the holder's own pets and mount, kept mobs that do not attack"
            + " the holder, friends and entities behind a block are never reached. The entity a hit struck takes it"
            + " with the hit when its kind is reached, also when it is kept or a friend, unless it is the holder, a"
            + " statue or the holder's own pet or mount.");

    private final Host host;
    private final Protection protection;
    private final Relations relations;
    private final TypeRegistry<Target> targets;
    private final ProjectileStats stats;
    private final Option<String> at;
    private final OptionSchema schema;

    /**
     * @param host shows the look, and finds and reads the entity struck and the entities around
     * @param protection deals the damage to every other entity
     * @param relations tells friends of the actor, who are spared
     * @param targets the target types {@code at} may name
     * @param stats counts each run
     */
    AreaDamage(Host host, Protection protection, Relations relations, TypeRegistry<Target> targets,
               ProjectileStats stats) {
        this.host = host;
        this.protection = protection;
        this.relations = relations;
        this.targets = targets;
        this.stats = stats;
        this.at = Option.optional("at", OptionTypes.choice("place or a target", () -> {
            List<String> names = new ArrayList<>(List.of(PLACE));
            names.addAll(targets.ids());
            return names;
        }), PLACE, "The centre: place, where the trigger happened (the landing spot of a projectile, the victim of a"
            + " hit), or the named target. Where the trigger has no place, place means the victim. The entity at the"
            + " centre is knocked away from the holder, the others away from the centre.");
        this.schema = OptionSchema.of(AMOUNT, RADIUS, at, LOOK, FOES);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String description() {
        return "Deals damage around a centre: where the trigger happened, or a target. The entity a hit struck takes it"
            + " with the hit when foes reaches it, a named or leashed mob or a friend included, unless it is the"
            + " holder, a statue or the holder's pet or mount. Around the centre, the holder, statues, the holder's"
            + " pets and mount, named or leashed mobs that do not attack the holder, friends and entities behind a"
            + " block are spared, and protection plugins decide for every other entity. Breaks no block and starts no"
            + " fire.";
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
     * Adds the damage to the hit of the entity the trigger struck when {@code at} names a centre {@link #apply} can
     * use, or notes why that entity takes none. Without such a centre it adds and notes nothing, and {@link #apply}
     * writes the note.
     */
    @Override
    public void prepare(Activation activation, Options options) {
        LivingEntity struck = BuiltInEffects.direct(activation).orElse(null);
        Optional<DamageBox> hit = activation.get(Keys.DAMAGE);
        if (struck != null && hit.isPresent() && !hit.get().settled() && centred(activation, options)) {
            share(activation, options, struck);
        }
    }

    /**
     * Deals the damage around the centre, or does nothing but note why when there is no centre. The entity the
     * trigger struck takes its share here only while its hit is not settled, which is the case where the trigger
     * holds nothing; once the hit is settled, {@link #prepare} added the share before the hit stood.
     */
    @Override
    public void apply(Activation activation, Options options) {
        Centre centre = centre(activation, options);
        if (centre == null) {
            stats.area(Nearby.Reach.NONE, false, 0, 0);
            activation.unchanged();
            return;
        }
        int level = activation.level();
        double amount = options.get(AMOUNT).at(level);
        double radius = options.get(RADIUS).at(level);
        LivingEntity actor = activation.actor();
        switch (options.get(LOOK)) {
            case EXPLOSION -> host.explosion(centre.place());
            case LIGHTNING -> host.lightning(centre.place());
            default -> {
            }
        }
        Predicate<Standing> reach = reach(options.get(FOES), actor);
        LivingEntity struck = BuiltInEffects.direct(activation).orElse(null);
        boolean hurt = false;
        if (struck != null) {
            Optional<DamageBox> hit = activation.get(Keys.DAMAGE);
            hurt = hit.isPresent() && hit.get().settled() ? spared(activation, options, struck) == null
                : share(activation, options, struck);
        }
        Nearby.Reach reached = Nearby.foes(host, relations, activation, centre.place(), radius, centre.around(), ID,
            struck, reach);
        List<LivingEntity> found = reached.foes();
        if (found.isEmpty()) {
            activation.note("No entity within " + Nearby.blocks(radius) + " blocks of " + centre.around()
                + " was reached" + (struck != null ? " besides the one struck." : "."));
            stats.area(reached, hurt, 0, 0);
            return;
        }
        int denied = 0;
        int nothing = 0;
        String firstDenied = "";
        String firstNothing = "";
        for (LivingEntity foe : found) {
            Location from = foe.equals(centre.entity()) ? host.middle(actor) : centre.place();
            Protection.Decision decision = protection.damage(actor, foe, amount, from);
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
        stats.area(reached, hurt, denied, nothing);
    }

    /**
     * Which standings {@code foes} reaches for {@code actor}: under {@code hostile} players, mobs attacking the actor
     * and, for a player actor, hostile mobs; under {@code all} every standing but statues and the actor's own.
     */
    public static Predicate<Standing> reach(String foes, LivingEntity actor) {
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
     * Adds the amount to the damage of the hit that struck {@code struck}, unless {@link #spared} gives a reason,
     * which is noted instead.
     *
     * @return whether the amount was added
     */
    private boolean share(Activation activation, Options options, LivingEntity struck) {
        String spared = spared(activation, options, struck);
        if (spared != null) {
            activation.note(spared);
            return false;
        }
        activation.get(Keys.DAMAGE).orElseThrow().add(options.get(AMOUNT).at(activation.level()));
        return true;
    }

    /**
     * Why {@code struck}, the entity the trigger struck, takes no share of the damage, as a note: it is the holder,
     * another thread owns it, {@code foes} does not reach its kind, or the trigger has no damage to add to;
     * {@code null} when it takes one.
     */
    private @Nullable String spared(Activation activation, Options options, LivingEntity struck) {
        LivingEntity actor = activation.actor();
        String foes = options.get(FOES);
        if (struck.equals(actor)) {
            return "The entity struck is the holder, whom " + ID + " never reaches, so it took no area damage.";
        }
        if (!host.owned(struck)) {
            return "The victim is in a part of the world another thread runs, so nothing happened to it.";
        }
        if (!reach(foes, actor).test(host.standing(actor, struck))) {
            return "The entity struck is not one " + ID + " reaches with foes: " + foes + ", so it took no area"
                + " damage.";
        }
        if (activation.get(Keys.DAMAGE).isEmpty()) {
            return "The trigger " + activation.trigger() + " has no damage to add to, so the entity struck took no"
                + " area damage.";
        }
        return null;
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
                : new Centre(host.middle(target), "self".equals(named) ? "the holder" : "the " + named, target);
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
            }, null);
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
        return new Centre(host.middle(victim), "the victim", victim);
    }

    /** Whether {@link #centre} finds a centre for {@code activation}, decided the same way but without a note. */
    private boolean centred(Activation activation, Options options) {
        String named = options.get(at);
        if (PLACE.equals(named) && activation.get(Keys.PLACE).isPresent()) {
            return true;
        }
        LivingEntity entity = PLACE.equals(named) ? activation.get(Keys.VICTIM).orElse(null)
            : targets.find(named).map(target -> target.resolve(activation)).orElse(null);
        return entity != null && host.owned(entity);
    }

    /**
     * Where the damage comes from.
     *
     * @param place the centre, the activation's own copy
     * @param around names the centre in a note, such as {@code the landing spot}
     * @param entity the entity the centre is the middle of, which is knocked away from the holder; {@code null} for a
     *     place
     */
    private record Centre(Location place, String around, @Nullable LivingEntity entity) {
    }
}
