package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import org.bukkit.entity.LivingEntity;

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
                // A carried type stands for a target the thread may not own, so it is tested before resolving one.
                String carried = targets.find(options.get(victim)).map(target -> target.type(activation)).orElse(null);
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
                MotionCheck motion = activation.get(Keys.MOTION).orElse(null);
                if (motion == null) {
                    activation.note("The trigger " + activation.trigger()
                        + " carries no check of how the wearer moved.");
                    return false;
                }
                String why = motion.why(options.get(BLOCKS), options.get(TURNED_WITHIN));
                if (why != null) {
                    activation.note(why);
                }
                return why == null;
            }));
    }

    private static BiPredicate<Activation, Options> on(Host host, TypeRegistry<Target> targets,
                                                       Option<String> option, BiPredicate<LivingEntity, Options> test) {
        return (activation, options) -> {
            LivingEntity target = BuiltInTargets.resolve(host, targets, option, activation, options);
            return target != null && test.test(target, options);
        };
    }
}
