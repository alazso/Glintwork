package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import org.bukkit.entity.LivingEntity;

/** The effect types that ship with the plugin. */
public final class BuiltInEffects {

    /** The longest a potion effect of an activation lasts. */
    public static final Duration LONGEST_POTION = Duration.ofHours(1);
    /** The longest an activation sets something on fire. */
    public static final Duration LONGEST_FIRE = Duration.ofMinutes(5);
    /** The most damage or health one effect deals or restores. */
    public static final double MOST_HEALTH = 1024;
    /** The highest speed an effect gives, in blocks a tick. */
    public static final double MOST_SPEED = 10;
    /** The widest area an effect reaches, in blocks. */
    public static final double WIDEST = 16;

    private static final Option<Scaled> LEVEL = Option.optional("level", OptionTypes.scaled(1, 256),
        new Scaled(1, 1, 1, 256), "The level of the effect. Without it the effect has the level of the enchantment.");
    private static final Option<Duration> POTION_TIME = Option.required("duration",
        OptionTypes.duration(LONGEST_POTION), "How long the effect lasts.");
    private static final Option<Duration> FIRE_TIME = Option.required("duration",
        OptionTypes.duration(LONGEST_FIRE), "How long the fire lasts.");
    private static final Option<Scaled> AMOUNT = Option.required("amount", OptionTypes.scaled(0, MOST_HEALTH),
        "How much, in half hearts.");
    private static final Option<Scaled> PLAIN_AMOUNT = Option.optional("amount", OptionTypes.scaled(0, MOST_HEALTH),
        Scaled.constant(0), "How much, in half hearts.");
    private static final Option<Scaled> HIT_PERCENT = Option.optional("hit-percent", OptionTypes.scaled(0, 1000),
        Scaled.constant(0), "A share of the damage of the hit that is added to the amount, in percent.");
    private static final Option<Duration> POTION_TIME_STEP = Option.optional("duration-per-level",
        OptionTypes.duration(LONGEST_POTION), Duration.ZERO, "What each level above the first adds to the duration.");
    private static final Option<Duration> FIRE_TIME_STEP = Option.optional("duration-per-level",
        OptionTypes.duration(LONGEST_FIRE), Duration.ZERO, "What each level above the first adds to the duration.");
    private static final Option<Scaled> FACTOR = Option.required("factor", OptionTypes.scaled(0, 100),
        "What the damage is multiplied by.");
    private static final Option<Scaled> PERCENT = Option.required("percent", OptionTypes.scaled(0, 100),
        "The share of the damage that is taken away, in percent.");
    private static final Option<Scaled> FOOD = Option.required("food", OptionTypes.scaled(0, 20),
        "How many food points come back.");
    private static final Option<Scaled> SATURATION = Option.optional("saturation", OptionTypes.scaled(0, 20),
        Scaled.constant(0), "How much saturation comes back.");
    private static final Option<Scaled> POWER = Option.required("power", OptionTypes.scaled(0, MOST_SPEED),
        "The speed, in blocks a tick.");
    private static final Option<Scaled> LIFT = Option.optional("lift", OptionTypes.scaled(0, MOST_SPEED),
        Scaled.constant(0), "The upward speed that comes with it, in blocks a tick.");
    private static final Option<Scaled> STRIKE_DAMAGE = Option.optional("damage", OptionTypes.scaled(0, MOST_HEALTH),
        Scaled.constant(0), "The damage of the bolt, in half hearts. Without it the bolt harms nothing.");
    private static final Option<Double> RADIUS = Option.optional("radius", OptionTypes.decimal(0, WIDEST), 0.0,
        "How far from the target the bolt also damages, in blocks.");
    private static final Option<String> TEXT = Option.required("text", OptionTypes.text(),
        "The text, in MiniMessage. <level>, <enchantment>, <player> and <target> are filled in.");
    private static final Option<String> WHERE = Option.optional("where",
        OptionTypes.choice("a place for a message", () -> List.of("chat", "action_bar")), "chat",
        "chat, or action_bar for the line above the hotbar.");
    private static final Option<Double> VOLUME = Option.optional("volume", OptionTypes.decimal(0, 10), 1.0,
        "How loud it is. 1 carries 16 blocks.");
    private static final Option<Double> PITCH = Option.optional("pitch", OptionTypes.decimal(0.5, 2), 1.0,
        "How high it sounds.");
    private static final Option<Integer> COUNT = Option.optional("count", OptionTypes.integer(1, 100), 10,
        "How many particles appear.");

    private BuiltInEffects() {
    }

    /** {@code duration} in ticks, 1 at least. */
    static int ticks(Duration duration) {
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, duration.toMillis() / 50));
    }

    /** The ticks of {@code base} plus {@code step} for each level above the first, {@code longest} at most. */
    static int ticks(Duration base, Duration step, int level, Duration longest) {
        Duration total = base.plus(step.multipliedBy(Math.max(0, level - 1)));
        return ticks(total.compareTo(longest) > 0 ? longest : total);
    }

    /** The amount of {@code use} plus its share of the damage of the hit, {@link #MOST_HEALTH} at most. */
    private static double amount(Use use) {
        double hit = use.activation().get(Keys.DAMAGE).map(DamageBox::result).orElse(0.0);
        return Math.min(MOST_HEALTH, use.scaled(PLAIN_AMOUNT) + hit * use.scaled(HIT_PERCENT) / 100);
    }

    /**
     * Registers the built-in effects. The target types must be registered in {@code types} already or later, before
     * a file is read.
     *
     * @param host does what the effects ask for
     * @param names the names option values are checked against
     */
    public static void register(EngineTypes types, Host host, Names names) {
        TypeRegistry<Effect> effects = types.effects();
        TypeRegistry<Target> targets = types.targets();
        Option<String> self = BuiltInTargets.option(targets, "self");
        Option<String> victim = BuiltInTargets.option(targets, "victim");

        Option<String> potion = Option.required("potion", OptionTypes.choice("a potion effect", names.potions()),
            "The potion effect, such as poison.");
        effects.register(Types.effect("potion", "Gives a potion effect for a time.",
            OptionSchema.of(victim, potion, LEVEL, POTION_TIME, POTION_TIME_STEP),
            on(host, targets, victim, (target, use) ->
                host.potion(target, use.options().get(potion), (int) Math.round(use.scaled(LEVEL)) - 1,
                    ticks(use.options().get(POTION_TIME), use.options().get(POTION_TIME_STEP),
                        use.activation().level(), LONGEST_POTION)))));

        Option<List<String>> potions = Option.required("potions",
            OptionTypes.choices("a potion effect", names.potions()), "The potion effects to remove.");
        effects.register(Types.effect("cleanse", "Removes the listed potion effects.",
            OptionSchema.of(self, potions), on(host, targets, self, (target, use) ->
                host.cleanse(target, use.options().get(potions)))));

        effects.register(Types.effect("heal", "Restores health.", OptionSchema.of(self, PLAIN_AMOUNT, HIT_PERCENT),
            on(host, targets, self, (target, use) -> host.heal(target, amount(use)))));

        effects.register(Types.effect("feed", "Restores food and saturation.",
            OptionSchema.of(self, FOOD, SATURATION), on(host, targets, self, (target, use) ->
                host.feed(target, (int) Math.round(use.scaled(FOOD)), use.scaled(SATURATION)))));

        effects.register(Types.effect("damage",
            "Deals damage with the wearer as the attacker. It activates no enchantment. To raise the damage of the"
                + " hit itself, use damage_add.",
            OptionSchema.of(victim, PLAIN_AMOUNT, HIT_PERCENT), on(host, targets, victim, (target, use) ->
                host.damage(target, amount(use), use.activation().actor()))));

        effects.register(Types.effect("damage_multiply", "Multiplies the damage of the hit.",
            OptionSchema.of(FACTOR), onDamage((damage, use) -> damage.multiply(use.scaled(FACTOR)))));
        effects.register(Types.effect("damage_add", "Adds to the damage of the hit.",
            OptionSchema.of(AMOUNT), onDamage((damage, use) -> damage.add(use.scaled(AMOUNT)))));
        effects.register(Types.effect("damage_reduce", "Takes a share of the damage of the hit away.",
            OptionSchema.of(PERCENT), onDamage((damage, use) -> damage.reduce(use.scaled(PERCENT) / 100))));
        effects.register(Types.effect("damage_cancel", "Cancels the hit.", OptionSchema.NONE,
            onDamage((damage, use) -> damage.cancel())));

        effects.register(Types.effect("ignite", "Sets on fire.", OptionSchema.of(victim, FIRE_TIME, FIRE_TIME_STEP),
            on(host, targets, victim, (target, use) -> host.ignite(target, ticks(use.options().get(FIRE_TIME),
                use.options().get(FIRE_TIME_STEP), use.activation().level(), LONGEST_FIRE)))));
        effects.register(Types.effect("extinguish", "Puts a fire out.", OptionSchema.of(self),
            on(host, targets, self, (target, use) -> host.extinguish(target))));

        effects.register(Types.effect("launch", "Throws upward.", OptionSchema.of(self, POWER),
            on(host, targets, self, (target, use) -> host.knock(target, null, 0, use.scaled(POWER)))));
        Option<String> from = Option.optional("from", OptionTypes.choice("a target", targets::ids), "self",
            "Who the movement is measured from. Without it, self.");
        effects.register(Types.effect("push", "Throws the target away from the entity named by from.",
            OptionSchema.of(victim, from, POWER, LIFT), on(host, targets, victim, (target, use) ->
                move(host, targets, from, target, use, use.scaled(POWER)))));
        effects.register(Types.effect("pull", "Draws the target toward the entity named by from.",
            OptionSchema.of(victim, from, POWER, LIFT), on(host, targets, victim, (target, use) ->
                move(host, targets, from, target, use, -use.scaled(POWER)))));

        effects.register(Types.effect("lightning",
            "Shows a lightning bolt, which deals damage when damage is set and reaches the entities around the"
                + " target when radius is set.",
            OptionSchema.of(victim, STRIKE_DAMAGE, RADIUS), on(host, targets, victim, (target, use) ->
                strike(host, target, use.activation(), use.scaled(STRIKE_DAMAGE), use.options().get(RADIUS)))));

        effects.register(Types.effect("message", "Shows a text.", OptionSchema.of(self, TEXT, WHERE),
            on(host, targets, self, (target, use) -> {
                Activation activation = use.activation();
                host.message(target, use.options().get(TEXT), use.options().get(WHERE).equals("action_bar"), Map.of(
                    "level", Integer.toString(activation.level()), "enchantment", activation.enchantment(),
                    "player", activation.actor().getName(), "target", target.getName()));
            })));

        Option<String> sound = Option.required("sound", OptionTypes.choice("a sound", names.sounds()),
            "The sound, such as entity.generic.explode.");
        effects.register(Types.effect("sound", "Plays a sound where the target is.",
            OptionSchema.of(self, sound, VOLUME, PITCH), on(host, targets, self, (target, use) ->
                host.sound(target, use.options().get(sound), use.options().get(VOLUME), use.options().get(PITCH)))));

        Option<String> particle = Option.required("particle",
            OptionTypes.choice("a particle", names.particles()), "The particle, such as flame.");
        effects.register(Types.effect("particle", "Shows particles where the target is.",
            OptionSchema.of(self, particle, COUNT), on(host, targets, self, (target, use) ->
                host.particle(target, use.options().get(particle), use.options().get(COUNT)))));
    }

    private static void move(Host host, TypeRegistry<Target> targets, Option<String> from, LivingEntity target,
                             Use use, double away) {
        LivingEntity origin = BuiltInTargets.resolve(host, targets, from, use.activation(), use.options());
        if (origin != null) {
            host.knock(target, origin, away, use.scaled(LIFT));
        }
    }

    private static void strike(Host host, LivingEntity target, Activation activation, double damage, double radius) {
        host.lightning(target);
        if (damage <= 0) {
            return;
        }
        LivingEntity actor = activation.actor();
        host.damage(target, damage, actor);
        if (radius <= 0) {
            return;
        }
        for (LivingEntity near : host.near(target, radius)) {
            if (near.equals(actor) || near.equals(target)) {
                continue;
            }
            if (!activation.budget().takeTarget()) {
                return;
            }
            host.damage(near, damage, actor);
        }
    }

    /** One run of an effect: its activation and the options of its use. */
    record Use(Activation activation, Options options) {

        /** The value of {@code option} at the level of the enchantment. */
        double scaled(Option<Scaled> option) {
            return options.get(option).at(activation.level());
        }
    }

    private static BiConsumer<Activation, Options> on(Host host, TypeRegistry<Target> targets,
                                                      Option<String> option, BiConsumer<LivingEntity, Use> act) {
        return (activation, options) -> {
            LivingEntity target = BuiltInTargets.resolve(host, targets, option, activation, options);
            if (target != null) {
                act.accept(target, new Use(activation, options));
            }
        };
    }

    private static BiConsumer<Activation, Options> onDamage(BiConsumer<DamageBox, Use> act) {
        return (activation, options) -> activation.get(Keys.DAMAGE).ifPresentOrElse(
            damage -> act.accept(damage, new Use(activation, options)),
            () -> activation.note("The trigger " + activation.trigger() + " has no damage to change."));
    }
}
