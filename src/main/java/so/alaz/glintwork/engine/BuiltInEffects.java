package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
    /** The id of the effect that restores health. */
    public static final String HEAL = "heal";
    /** The id of the effect that gives the friends near the holder helpful potion effects. */
    public static final String FRIENDS_POTION = "friends_potion";
    /** The id of the effect that adds to the damage of the hit for each friend near the holder. */
    public static final String DAMAGE_PER_FRIEND = "damage_per_friend";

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
    private static final Option<Scaled> FRIEND_RADIUS = Nearby.radius(Scaled.constant(8),
        "How far from the holder a friend may be, in blocks.");
    private static final Option<Boolean> HOLDER = Option.optional("holder", OptionTypes.bool(), false,
        "Whether the holder gets them too.");
    private static final Option<Duration> RENEW = Option.absent("renew", OptionTypes.duration(LONGEST_POTION),
        "Gives a friend a potion effect only when what they have of it, at this level or higher, has this much or less"
            + " left. Without it, a friend is given it when they have less than the duration left.");
    private static final Option<Scaled> PER_FRIEND = Option.optional("amount", OptionTypes.scaled(0, MOST_HEALTH),
        Scaled.constant(0.5), "What each friend adds, in half hearts.");
    private static final Option<Integer> MOST_FRIENDS = Option.optional("most", OptionTypes.integer(1, 16), 8,
        "The most friends that count.");

    private static final String MINECRAFT = "minecraft:";

    private BuiltInEffects() {
    }

    /** {@code duration} in ticks, 1 at least. */
    static int ticks(Duration duration) {
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, duration.toMillis() / 50));
    }

    /** The ticks of {@code base} plus {@code step} for each level above the first, {@code longest} at most. */
    public static int ticks(Duration base, Duration step, int level, Duration longest) {
        Duration total = base.plus(step.multipliedBy(Math.max(0, level - 1)));
        return ticks(total.compareTo(longest) > 0 ? longest : total);
    }

    /**
     * The amount of {@code use} plus its share of the damage of the hit, which is the damage the hit landed with once
     * the hit is settled, {@link #MOST_HEALTH} at most.
     */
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
     * @param protection answers for an effect on an entity other than the actor and the direct target of the trigger
     * @param relations tells friends of the actor, whom an effect on the entities around a target spares and
     *     {@value #FRIENDS_POTION} and {@value #DAMAGE_PER_FRIEND} count
     * @param projectiles counts the runs of {@code area_damage}
     */
    public static void register(EngineTypes types, Host host, Names names, Protection protection,
                                Relations relations, ProjectileStats projectiles) {
        TypeRegistry<Effect> effects = types.effects();
        TypeRegistry<Target> targets = types.targets();
        Option<String> self = BuiltInTargets.option(targets, "self");
        Option<String> victim = BuiltInTargets.option(targets, "victim");

        Option<String> potion = Option.required("potion", OptionTypes.choice("a potion effect", names.potions()),
            "The potion effect, such as poison.");
        effects.register(Types.effect("potion", "Gives a potion effect for a time.",
            OptionSchema.of(victim, potion, LEVEL, POTION_TIME, POTION_TIME_STEP),
            on(host, targets, victim, (target, use) -> {
                String type = use.options().get(potion);
                if (helpful(host, type)
                    || reaches(protection, Protection.Action.APPLY_EFFECT, target, use, "potion", victim)) {
                    host.potion(target, type, (int) Math.round(use.scaled(LEVEL)) - 1,
                        ticks(use.options().get(POTION_TIME), use.options().get(POTION_TIME_STEP),
                            use.activation().level(), LONGEST_POTION));
                }
            })));

        Option<List<String>> potions = Option.required("potions",
            OptionTypes.choices("a potion effect", names.potions()), "The potion effects to remove.");
        effects.register(Types.effect("cleanse", "Removes the listed potion effects.",
            OptionSchema.of(self, potions), on(host, targets, self, (target, use) -> {
                List<String> listed = use.options().get(potions);
                if (listed.stream().noneMatch(type -> helpful(host, type))
                    || reaches(protection, Protection.Action.APPLY_EFFECT, target, use, "cleanse", self)) {
                    host.cleanse(target, listed);
                }
            })));

        Option<List<String>> helpfulPotions = Option.required("potions",
            OptionTypes.choices("a helpful potion effect",
                () -> names.potions().get().stream().filter(type -> helpful(host, type)).toList()),
            "The helpful potion effects, such as speed. Instant health, which hurts the undead, is not one.");
        effects.register(Types.effect(FRIENDS_POTION, "Gives the friends near the holder helpful potion effects for a"
                + " time, and the holder too when holder is true. It never gives them to the attacker or the victim of"
                + " the trigger.",
            OptionSchema.of(helpfulPotions, LEVEL, POTION_TIME, POTION_TIME_STEP, FRIEND_RADIUS, HOLDER, RENEW),
            (activation, options) -> giveFriends(host, relations, new Use(activation, options),
                options.get(helpfulPotions))));

        effects.register(Types.effect(HEAL, "Restores health.", OptionSchema.of(self, PLAIN_AMOUNT, HIT_PERCENT),
            on(host, targets, self, (target, use) -> {
                if (host.heal(target, amount(use)) <= 0) {
                    use.activation().unchanged("The heal effect restored no health: the target is dead or at full"
                        + " health, the amount is 0, or a plugin cancelled the healing.");
                }
            })));

        effects.register(Types.effect("feed", "Restores food and saturation.",
            OptionSchema.of(self, FOOD, SATURATION), on(host, targets, self, (target, use) -> {
                if (!host.feed(target, (int) Math.round(use.scaled(FOOD)), use.scaled(SATURATION))) {
                    use.activation().unchanged("The feed effect restored nothing: the target has no hunger, or its"
                        + " food and saturation are already as high as the effect takes them.");
                }
            })));

        effects.register(Types.effect("damage",
            "Deals damage with the wearer as the attacker. It activates no enchantment. To raise the damage of the"
                + " hit itself, use damage_add.",
            OptionSchema.of(victim, PLAIN_AMOUNT, HIT_PERCENT), on(host, targets, victim, (target, use) ->
                hurt(host, protection, target, amount(use), use, "damage", use.options().get(victim)))));

        effects.register(Types.eventEffect("damage_multiply", "Multiplies the damage of the hit.",
            OptionSchema.of(FACTOR), Set.of(), onDamage((damage, use) -> damage.multiply(use.scaled(FACTOR)))));
        effects.register(Types.eventEffect("damage_add", "Adds to the damage of the hit.",
            OptionSchema.of(AMOUNT), Set.of(), onDamage((damage, use) -> damage.add(use.scaled(AMOUNT)))));
        effects.register(Types.eventEffect(DAMAGE_PER_FRIEND, "Adds to the damage of the hit for each friend near the"
                + " holder, up to the number most sets, never counting the attacker or the victim of the trigger. As"
                + " with damage_add, damage_multiply does not multiply what it adds.",
            OptionSchema.of(PER_FRIEND, FRIEND_RADIUS, MOST_FRIENDS), Set.of(), onDamage((damage, use) -> {
                int friends = Math.min(use.options().get(MOST_FRIENDS), beside(host, relations, use.activation(),
                    use.scaled(FRIEND_RADIUS), DAMAGE_PER_FRIEND + " never counts").size());
                if (friends > 0) {
                    damage.add(Math.min(MOST_HEALTH, use.scaled(PER_FRIEND) * friends));
                }
            })));
        effects.register(Types.eventEffect("damage_reduce", "Takes a share of the damage of the hit away.",
            OptionSchema.of(PERCENT), Set.of(), onDamage((damage, use) -> damage.reduce(use.scaled(PERCENT) / 100))));
        effects.register(Types.eventEffect("damage_cancel", "Cancels the hit.", OptionSchema.NONE, Set.of(),
            onDamage((damage, use) -> {
                damage.cancel();
                use.activation().claimCancel();
            })));

        effects.register(Types.effect("ignite", "Sets on fire.", OptionSchema.of(victim, FIRE_TIME, FIRE_TIME_STEP),
            on(host, targets, victim, (target, use) -> {
                int ticks = ticks(use.options().get(FIRE_TIME), use.options().get(FIRE_TIME_STEP),
                    use.activation().level(), LONGEST_FIRE);
                if (secondary(use.activation(), target)) {
                    note(use, protection.ignite(use.activation().actor(), target, ticks), "ignite",
                        use.options().get(victim));
                } else {
                    host.ignite(target, ticks);
                }
            })));
        effects.register(Types.effect("extinguish", "Puts a fire out.", OptionSchema.of(self),
            on(host, targets, self, (target, use) -> host.extinguish(target))));

        effects.register(Types.effect("launch", "Throws upward.", OptionSchema.of(self, POWER),
            on(host, targets, self, (target, use) -> {
                if (reaches(protection, Protection.Action.MOVE_ENTITY, target, use, "launch", self)) {
                    host.knock(target, null, 0, use.scaled(POWER));
                }
            })));
        Option<String> from = Option.optional("from", OptionTypes.choice("a target", targets::ids), "self",
            "Who the movement is measured from. Without it, self.");
        effects.register(Types.effect("push", "Throws the target away from the entity named by from.",
            OptionSchema.of(victim, from, POWER, LIFT), on(host, targets, victim, (target, use) ->
                move(host, protection, targets, from, victim, target, use, "push", use.scaled(POWER)))));
        effects.register(Types.effect("pull", "Draws the target toward the entity named by from.",
            OptionSchema.of(victim, from, POWER, LIFT), on(host, targets, victim, (target, use) ->
                move(host, protection, targets, from, victim, target, use, "pull", -use.scaled(POWER)))));

        effects.register(Types.effect("lightning",
            "Shows a lightning bolt, which deals damage when damage is set and reaches the entities around the"
                + " target when radius is set. For damage around a landing spot with a choice of who it reaches, use"
                + " area_damage.",
            OptionSchema.of(victim, STRIKE_DAMAGE, RADIUS), on(host, targets, victim, (target, use) ->
                strike(host, protection, relations, target, use, use.options().get(victim),
                    use.scaled(STRIKE_DAMAGE), use.options().get(RADIUS)))));
        effects.register(new AreaDamage(host, protection, relations, targets, projectiles));
        effects.register(new AreaPush(host, protection, relations, targets));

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

    /**
     * The entity the trigger already let the actor act on: the victim of melee_hit and projectile_hit, unless the
     * activation's own cancel of the hit stands.
     */
    public static Optional<LivingEntity> direct(Activation activation) {
        String trigger = activation.trigger();
        return !activation.cancelStands()
            && (BuiltInTriggers.MELEE_HIT.equals(trigger) || BuiltInTriggers.PROJECTILE_HIT.equals(trigger))
            ? activation.get(Keys.VICTIM) : Optional.empty();
    }

    /** Whether {@code target} is neither the actor nor the direct target of the trigger of {@code activation}. */
    static boolean secondary(Activation activation, LivingEntity target) {
        return !target.equals(activation.actor()) && !direct(activation).map(target::equals).orElse(false);
    }

    /**
     * Whether a use of {@code effect} with {@code options} heals the entity that wears, holds or shot the item: the
     * effect is {@value #HEAL} and its {@code target} is {@code self}, set or by default.
     */
    public static boolean healsTheActor(Effect effect, Options options) {
        if (!HEAL.equals(effect.id())) {
            return false;
        }
        for (Option<?> option : effect.options().options()) {
            if (option.name().equals("target")) {
                return "self".equals(options.find(option).orElse(null));
            }
        }
        return false;
    }

    /**
     * Whether the potion effect {@code type} helps whoever gets it, with or without the {@code minecraft:}
     * namespace. Instant health hurts the undead, so it never counts as helpful.
     */
    static boolean helpful(Host host, String type) {
        String key = type.toLowerCase(Locale.ROOT);
        if (key.startsWith(MINECRAFT)) {
            key = key.substring(MINECRAFT.length());
        }
        return !"instant_health".equals(key) && host.beneficial(type);
    }

    /**
     * Whether an effect may reach {@code target}: always for the actor and the direct target, and otherwise when
     * {@code protection} allows {@code action}, with a note on the activation when it does not.
     *
     * @param option the target option of the effect, whose value names the target in the note
     */
    private static boolean reaches(Protection protection, Protection.Action action, LivingEntity target, Use use,
                                   String effect, Option<String> option) {
        if (!secondary(use.activation(), target)) {
            return true;
        }
        Protection.Decision decision = protection.allows(action, use.activation().actor(), target);
        note(use, decision, effect, use.options().get(option));
        return decision.allowed();
    }

    /** Notes a decision that did not let the effect through on the activation. */
    private static void note(Use use, Protection.Decision decision, String effect, String id) {
        if (decision.outcome() == Protection.Outcome.DENIED) {
            use.activation().note("Protection stopped " + effect + " on the " + id + ": " + decision.reason() + ".");
        } else if (decision.outcome() == Protection.Outcome.NO_EFFECT) {
            use.activation().note("The " + effect + " effect dealt nothing to the " + id + ": " + decision.reason()
                + ".");
        }
    }

    /** Deals damage: through the host to the actor or the direct target, and through protection to anyone else. */
    private static void hurt(Host host, Protection protection, LivingEntity target, double amount, Use use,
                             String effect, String id) {
        LivingEntity actor = use.activation().actor();
        if (secondary(use.activation(), target)) {
            note(use, protection.damage(actor, target, amount), effect, id);
        } else {
            host.damage(target, amount, actor);
        }
    }

    private static void move(Host host, Protection protection, TypeRegistry<Target> targets, Option<String> from,
                             Option<String> option, LivingEntity target, Use use, String effect, double away) {
        LivingEntity origin = BuiltInTargets.resolve(host, targets, from, use.activation(), use.options());
        if (origin == null) {
            use.activation().unchanged();
        } else if (reaches(protection, Protection.Action.MOVE_ENTITY, target, use, effect, option)) {
            host.knock(target, origin, away, use.scaled(LIFT));
        }
    }

    /**
     * The friends {@link Nearby#friends} finds within {@code radius} of the actor, nearest first, without the attacker
     * and the victim of the trigger, each of which is noted when it is a friend.
     *
     * @param refuses the id of the effect and what it never does, such as {@code friends_potion never gives to}, as
     *     it reads before {@code the attacker or the victim of the trigger}
     */
    private static List<LivingEntity> beside(Host host, Relations relations, Activation activation, double radius,
                                             String refuses) {
        List<LivingEntity> beside = new ArrayList<>();
        for (LivingEntity friend : Nearby.friends(host, relations, activation, radius)) {
            String role = activation.get(Keys.ATTACKER).filter(friend::equals).isPresent() ? "attacker"
                : activation.get(Keys.VICTIM).filter(friend::equals).isPresent() ? "victim" : null;
            if (role == null) {
                beside.add(friend);
            } else {
                activation.note("The " + role + " is a friend, but " + refuses + " the attacker or the victim of the"
                    + " trigger.");
            }
        }
        return beside;
    }

    /**
     * Gives {@code potions} to the holder when {@code holder} is set, taking nothing from the budget, and to each
     * friend {@link #beside} finds, taking one target of the budget for each friend a potion is due to and stopping
     * when the budget runs out. A potion is due to one who has less than its duration left of it, at its level or
     * higher, and no more than {@code renew} when it is set. A friend no potion is due to takes no target, and one
     * whose every potion the server or a plugin refused gives the target back. Reports that it changed nothing when
     * it gave no one anything. Asks no protection: every potion is helpful.
     */
    private static void giveFriends(Host host, Relations relations, Use use, List<String> potions) {
        Activation activation = use.activation();
        LivingEntity actor = activation.actor();
        int amplifier = (int) Math.round(use.scaled(LEVEL)) - 1;
        int ticks = ticks(use.options().get(POTION_TIME), use.options().get(POTION_TIME_STEP), activation.level(),
            LONGEST_POTION);
        int most = use.options().find(RENEW).map(renew -> Math.min(ticks - 1, ticks(renew))).orElse(ticks - 1);
        double radius = use.scaled(FRIEND_RADIUS);
        List<String> notes = new ArrayList<>();
        boolean gave = false;
        if (use.options().get(HOLDER)) {
            List<String> due = due(host, actor, potions, amplifier, most);
            if (due.isEmpty()) {
                notes.add("The holder still had enough of what " + FRIENDS_POTION + " gives.");
            } else if (give(host, actor, due, amplifier, ticks)) {
                gave = true;
            } else {
                notes.add("The server or a plugin refused what " + FRIENDS_POTION + " gives to the holder.");
            }
        }
        int covered = 0;
        int refused = 0;
        for (LivingEntity friend : beside(host, relations, activation, radius, FRIENDS_POTION + " never gives to")) {
            List<String> due = due(host, friend, potions, amplifier, most);
            if (due.isEmpty()) {
                covered++;
            } else if (!activation.budget().takeTarget()) {
                break;
            } else if (give(host, friend, due, amplifier, ticks)) {
                gave = true;
            } else {
                activation.budget().returnTarget();
                refused++;
            }
        }
        String within = " within " + Nearby.blocks(radius) + " blocks";
        if (covered > 0) {
            notes.add((covered == 1 ? "1 friend" : covered + " friends") + within + " still had enough of what "
                + FRIENDS_POTION + " gives.");
        }
        if (refused > 0) {
            notes.add("The server or a plugin refused what " + FRIENDS_POTION + " gives to "
                + (refused == 1 ? "1 friend" : refused + " friends") + within + ".");
        }
        if (gave) {
            notes.forEach(activation::note);
        } else if (notes.isEmpty()) {
            activation.unchanged();
        } else {
            notes.subList(0, notes.size() - 1).forEach(activation::note);
            activation.unchanged(notes.getLast());
        }
    }

    /** The potions of {@code potions} {@code target} has {@code most} ticks or less of, at {@code amplifier} or up. */
    private static List<String> due(Host host, LivingEntity target, List<String> potions, int amplifier, int most) {
        return potions.stream().filter(potion -> host.potionLeft(target, potion, amplifier) <= most).toList();
    }

    /** Gives {@code target} each of {@code potions}; returns whether the server took at least one. */
    private static boolean give(Host host, LivingEntity target, List<String> potions, int amplifier, int ticks) {
        boolean took = false;
        for (String potion : potions) {
            took |= host.potion(target, potion, amplifier, ticks);
        }
        return took;
    }

    /**
     * Shows the bolt and deals its damage to {@code target} and, within {@code radius}, to the foes of the actor
     * {@link Nearby#foes(Host, Relations, Activation, LivingEntity, double, String, String)} picks. The entities
     * around the target always go through protection.
     */
    private static void strike(Host host, Protection protection, Relations relations, LivingEntity target, Use use,
                               String id, double damage, double radius) {
        host.lightning(target);
        if (damage <= 0) {
            return;
        }
        Activation activation = use.activation();
        LivingEntity actor = activation.actor();
        hurt(host, protection, target, damage, use, "lightning", id);
        if (radius <= 0) {
            return;
        }
        int asked = 0;
        int denied = 0;
        int nothing = 0;
        String firstDenied = "";
        String firstNothing = "";
        for (LivingEntity near : Nearby.foes(host, relations, activation, target, radius, "the " + id, "lightning")) {
            asked++;
            Protection.Decision decision = protection.damage(actor, near, damage);
            if (decision.outcome() == Protection.Outcome.DENIED && denied++ == 0) {
                firstDenied = decision.reason();
            } else if (decision.outcome() == Protection.Outcome.NO_EFFECT && nothing++ == 0) {
                firstNothing = decision.reason();
            }
        }
        String near = " of " + asked + (asked == 1 ? " entity" : " entities") + " near the " + id + "; the first: ";
        if (denied > 0) {
            activation.note("Protection stopped lightning on " + denied + near + firstDenied + ".");
        }
        if (nothing > 0) {
            activation.note("The lightning effect dealt nothing to " + nothing + near + firstNothing + ".");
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
            if (target == null) {
                activation.unchanged();
                return;
            }
            act.accept(target, new Use(activation, options));
        };
    }

    private static BiConsumer<Activation, Options> onDamage(BiConsumer<DamageBox, Use> act) {
        return (activation, options) -> activation.get(Keys.DAMAGE).ifPresentOrElse(
            damage -> act.accept(damage, new Use(activation, options)),
            () -> activation.note("The trigger " + activation.trigger() + " has no damage to change."));
    }
}
