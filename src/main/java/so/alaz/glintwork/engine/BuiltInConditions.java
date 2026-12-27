package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/** The condition types that ship with the plugin. */
public final class BuiltInConditions {

    private static final Option<Double> PERCENT = Option.required("percent", OptionTypes.decimal(0, 100),
        "The share of the maximum health, in percent.");
    private static final Option<Double> HEALTH = Option.required("health",
        OptionTypes.decimal(0, BuiltInEffects.MOST_HEALTH), "The health, in half hearts.");
    private static final Option<Double> FALL = Option.required("blocks", OptionTypes.decimal(0.1, 1024),
        "The least distance the target must have fallen, in blocks.");
    private static final Option<List<String>> WORLDS = Option.required("worlds", OptionTypes.texts(),
        "The names of the worlds.");
    private static final Option<Integer> FOOD = Option.required("food", OptionTypes.integer(1, 20),
        "The food level it must be under, from 1 to 20; a full food bar is 20.");
    private static final Option<Double> BLOCKS = Option.optional("blocks", OptionTypes.decimal(0.1, 16), 1.0,
        "The least distance the wearer must have moved since the check a second before, in blocks.");
    private static final Option<Duration> TURNED_WITHIN = Option.optional("turned-within",
        OptionTypes.duration(Duration.ofSeconds(1), Duration.ofMinutes(10)), Duration.ofMinutes(1),
        "How recently the wearer must have turned the view: a player at the keyboard turns it often, a key held down"
            + " by a weight does not.");

    private BuiltInConditions() {
    }

    /**
     * Registers the built-in conditions.
     *
     * @param host reads what the conditions test
     * @param names the names option values are checked against
     * @param relations tells whether the target is a friend of the actor
     */
    public static void register(EngineTypes types, Host host, Names names, Relations relations) {
        TypeRegistry<Condition> conditions = types.conditions();
        TypeRegistry<Target> targets = types.targets();
        Option<String> self = BuiltInTargets.option(targets, "self");
        Option<String> victim = BuiltInTargets.option(targets, "victim");

        Option<List<String>> causes = Option.required("causes",
            OptionTypes.choices("a damage cause", names.causes()), "The damage causes, such as fall.");
        conditions.register(Types.condition("damage_cause", "Holds when the damage has one of the listed causes.",
            OptionSchema.of(causes), (activation, options) ->
                activation.get(Keys.CAUSE).filter(options.get(causes)::contains).isPresent()));

        conditions.register(Types.condition("health_below", "Holds when the health is under a share of its maximum.",
            OptionSchema.of(self, PERCENT), on(host, targets, self, (target, options) ->
                host.healthPercent(target) < options.get(PERCENT))));

        conditions.register(Types.condition("health_at_most",
            "Holds when the health is at or under a number of half hearts.",
            OptionSchema.of(self, HEALTH), on(host, targets, self, (target, options) ->
                host.health(target) <= options.get(HEALTH))));

        conditions.register(Types.condition("fallen",
            "Holds when the target has fallen at least a number of blocks since it last stood on the ground.",
            OptionSchema.of(self, FALL), on(host, targets, self, (target, options) ->
                host.fallDistance(target) >= options.get(FALL))));

        conditions.register(Types.condition("lethal",
            "Holds when the hit, as it stands, would take the last health of the wearer.", OptionSchema.NONE,
            (activation, options) -> activation.get(Keys.DAMAGE).filter(damage -> !damage.cancelled()
                && host.health(activation.actor())
                    <= damage.result() * activation.get(Keys.FINAL_SHARE).orElse(1.0)).isPresent()));

        conditions.register(Types.condition("sneaking", "Holds while sneaking.", OptionSchema.of(self),
            on(host, targets, self, (target, options) -> host.sneaking(target))));

        Option<List<String>> potions = Option.required("potions",
            OptionTypes.choices("a potion effect", names.potions()),
            "The potion effects, such as poison; one of them is enough.");
        conditions.register(Types.condition("has_potion",
            "Holds when the target has one of the listed potion effects, at any level and for any time left.",
            OptionSchema.of(self, potions), on(host, targets, self, (target, options) ->
                options.get(potions).stream().anyMatch(type -> host.potionLeft(target, type, 0) > 0))));

        conditions.register(Types.condition("out_of_fire",
            "Holds when no fire, soul fire, lava or lava cauldron touches the target, so a fire put out on it is not"
                + " lit again at once.",
            OptionSchema.of(self), on(host, targets, self, (target, options) -> !host.inFire(target))));

        conditions.register(Types.condition("food_below",
            "Holds when the wearer is a player whose food level is under a number. It never holds for a mob.",
            OptionSchema.of(FOOD), (activation, options) -> {
                int food = host.food(activation.actor());
                return food >= 0 && food < options.get(FOOD);
            }));

        Option<List<String>> entityTypes = Option.required("types",
            OptionTypes.choices("an entity type", names.entityTypes()), "The entity types, such as zombie or player.");
        BiPredicate<Activation, Options> resolved = on(host, targets, victim, (target, options) ->
            options.get(entityTypes).contains(host.type(target)));
        conditions.register(Types.condition("target_type", "Holds when the target is one of the listed entity types.",
            OptionSchema.of(victim, entityTypes), (activation, options) -> {
                String carried = carried(targets, victim, activation, options);
                return carried == null ? resolved.test(activation, options)
                    : options.get(entityTypes).contains(carried);
            }));

        conditions.register(Types.condition("world", "Holds in the listed worlds.", OptionSchema.of(WORLDS),
            (activation, options) -> options.get(WORLDS).contains(host.world(activation.actor()))));

        Option<List<String>> groups = Option.required("groups",
            OptionTypes.choices("an item group", names.groups()), "The item groups, such as axe.");
        conditions.register(Types.condition("item_group",
            "Holds when the enchanted item belongs to one of the listed item groups. Under projectile triggers it"
                + " tests the item that launched the projectile.",
            OptionSchema.of(groups), (activation, options) -> activation.get(Keys.SHOT)
                .map(shot -> shot.launcher() != null && host.itemIn(shot.launcher(), options.get(groups)))
                .orElseGet(() -> activation.slot()
                    .filter(slot -> host.holds(activation.actor(), slot, options.get(groups))).isPresent())));

        Option<List<String>> blockGroups = Option.required("groups",
            OptionTypes.choices("a block group", names.blockGroups()), "The block groups, such as ores.");
        conditions.register(Types.condition("block_group",
            "Holds when the block of the trigger belongs to one of the listed block groups. Under block_drop it"
                + " tests the block as it was before it broke.",
            OptionSchema.of(blockGroups), (activation, options) -> activation.get(Keys.BROKEN)
                .map(type -> host.typeIn(type, options.get(blockGroups)))
                .orElseGet(() -> activation.get(Keys.BLOCK)
                    .filter(block -> host.blockIn(block, options.get(blockGroups))).isPresent())));

        Option<List<String>> entityGroups = Option.required("groups",
            OptionTypes.choices("an entity group", names.entityGroups()), "The entity groups, such as nether_mobs.");
        Option<Boolean> outside = Option.optional("outside", OptionTypes.bool(), false,
            "Whether it holds for a target in none of the groups instead.");
        Option<Boolean> riders = Option.optional("riders", OptionTypes.bool(), false,
            "Whether a target that an entity of the groups rides counts as in them too.");
        conditions.register(Types.condition("entity_group",
            "Holds when the target is of an entity type in one of the listed entity groups of groups.yml, or in none"
                + " of them when outside is true. A mob counts by its type, wherever it is. With riders true, a target"
                + " that an entity of the groups rides, such as a horse with a player on it, counts as in them too. It"
                + " never holds when the trigger has no such target, or when the target is run by another thread and"
                + " the trigger does not carry its type.",
            OptionSchema.of(victim, entityGroups, outside, riders), (activation, options) -> {
                List<String> listed = options.get(entityGroups);
                String type = carried(targets, victim, activation, options);
                LivingEntity target = null;
                if (type == null) {
                    target = BuiltInTargets.resolve(host, targets, victim, activation, options);
                    if (target == null) {
                        return false;
                    }
                    type = host.type(target);
                }
                boolean in = host.entityIn(type, listed);
                if (!in && options.get(riders)) {
                    if (target == null) {
                        activation.note("The " + activation.trigger() + " trigger carries only the type of the "
                            + options.get(victim) + ", so its riders were not read.");
                    } else {
                        in = host.riderTypes(target).stream().anyMatch(rider -> host.entityIn(rider, listed));
                    }
                }
                return in != options.get(outside);
            }));

        conditions.register(Types.condition("friendly",
            "Holds when the target is a friend of the wearer, such as a player on a scoreboard team with them.",
            OptionSchema.of(victim), (activation, options) -> {
                LivingEntity target = BuiltInTargets.resolve(host, targets, victim, activation, options);
                if (target == null || target.equals(activation.actor())) {
                    return false;
                }
                Relations.Relation relation = relations.between(activation.actor(), target);
                if (relation == Relations.Relation.UNKNOWN) {
                    activation.note("The relation check failed, so the " + options.get(victim)
                        + " did not count as a friend.");
                }
                return relation == Relations.Relation.FRIENDLY;
            }));

        conditions.register(Types.condition("moving",
            "Holds when the wearer moved on their own since the check a second before: at least blocks, while"
                + " pressing a movement key or jump, sprinting, gliding, swimming or turning the view, riding nothing,"
                + " and with a turn of the view within turned-within. A move of more than 64 blocks counts as a"
                + " teleport, and the first check in a world does not count.",
            OptionSchema.of(BLOCKS, TURNED_WITHIN), Set.of(BuiltInTriggers.INTERVAL), (activation, options) -> {
                MotionCheck motion = motion(activation);
                if (motion == null) {
                    return false;
                }
                String why = motion.why(options.get(BLOCKS), options.get(TURNED_WITHIN));
                if (why != null) {
                    activation.note(why);
                }
                return why == null;
            }));

        conditions.register(Types.condition("crouching",
            "Holds while the wearer crouches on their own feet: holding the sneak key in the crouching pose and"
                + " riding nothing, with a turn of the view within turned-within. Holding the key in water counts;"
                + " gliding, sprint-swimming, sleeping, creative flight and a crouch a low ceiling forces do not.",
            OptionSchema.of(TURNED_WITHIN), Set.of(BuiltInTriggers.INTERVAL), (activation, options) -> {
                MotionCheck motion = motion(activation);
                if (motion == null) {
                    return false;
                }
                if (!host.crouching(activation.actor())) {
                    activation.note("The wearer does not crouch on their own feet.");
                    return false;
                }
                String unturned = motion.unturned(options.get(TURNED_WITHIN));
                if (unturned != null) {
                    activation.note(unturned);
                }
                return unturned == null;
            }));
    }

    /** The check of how the wearer moved that {@code activation} carries, or {@code null} with a note. */
    private static @Nullable MotionCheck motion(Activation activation) {
        MotionCheck motion = activation.get(Keys.MOTION).orElse(null);
        if (motion == null) {
            activation.note("The trigger " + activation.trigger() + " carries no check of how the wearer moved.");
        }
        return motion;
    }

    /**
     * The entity type the trigger carried for the target {@code option} names, or {@code null} when it carried none.
     * A carried type stands for a target the thread may not own, so a condition tests it before resolving one.
     */
    private static @Nullable String carried(TypeRegistry<Target> targets, Option<String> option,
                                            Activation activation, Options options) {
        return targets.find(options.get(option)).map(target -> target.type(activation)).orElse(null);
    }

    private static BiPredicate<Activation, Options> on(Host host, TypeRegistry<Target> targets,
                                                       Option<String> option, BiPredicate<LivingEntity, Options> test) {
        return (activation, options) -> {
            LivingEntity target = BuiltInTargets.resolve(host, targets, option, activation, options);
            return target != null && test.test(target, options);
        };
    }
}
