package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.bukkit.entity.LivingEntity;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.platform.CooldownManager;

/**
 * Runs the enchantments that answer a trigger: the deny permission, the conditions, the cooldown, one chance
 * roll, then the effects inside an {@link Execution} frame.
 *
 * <p>An event that arrives while a frame is open on the thread was caused by Glintwork. It activates only
 * triggers with {@code on-generated: true}, and only from a frame of depth 0, so a chain is at most two
 * activations long. While one frame is open, a generated attempt of one binding of one enchantment is traced once,
 * and counted each time.
 *
 * <p>{@link #fire} is called on the thread of the event. The other methods may be called from any thread.
 */
public final class Pipeline {

    /** The deepest frame an activation may open. */
    public static final int MAX_DEPTH = 1;

    private final Supplier<EnchantmentRegistry> registry;
    private final EngineTypes types;
    private final RandomGenerator random;
    private final BiPredicate<LivingEntity, String> denied;
    private final Supplier<Budget> budgets;
    private final BiConsumer<String, Throwable> errors;
    private volatile BooleanSupplier standby = () -> false;
    private final Map<UUID, CooldownManager> cooldowns = new ConcurrentHashMap<>();
    private final List<Consumer<UUID>> forgetters = new CopyOnWriteArrayList<>();
    private final Set<String> reported = ConcurrentHashMap.newKeySet();
    private final TraceLog trace = new TraceLog();
    private final EngineStats stats = new EngineStats();
    private final LongAdder passedOver = new LongAdder();

    /**
     * @param registry gives the enchantments in effect
     * @param types the registries conditions and effects are looked up in
     * @param random the source of the chance rolls
     * @param denied whether an actor is denied an enchantment, by its id
     * @param budgets gives a fresh budget for each activation
     * @param errors receives the first exception of each effect of each enchantment, with its source
     */
    public Pipeline(Supplier<EnchantmentRegistry> registry, EngineTypes types, RandomGenerator random,
                    BiPredicate<LivingEntity, String> denied, Supplier<Budget> budgets,
                    BiConsumer<String, Throwable> errors) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.types = Objects.requireNonNull(types, "types");
        this.random = Objects.requireNonNull(random, "random");
        this.denied = Objects.requireNonNull(denied, "denied");
        this.budgets = Objects.requireNonNull(budgets, "budgets");
        this.errors = Objects.requireNonNull(errors, "errors");
    }

    /** Whether any enchantment in effect answers {@code trigger}. */
    public boolean listens(String trigger) {
        return registry.get().uses(trigger);
    }

    /**
     * Whether an event of {@code trigger} on this thread may activate anything: nothing stands by, an enchantment in
     * effect answers the trigger, and, for an event caused inside an open activation, one of its triggers of that
     * id has {@code on-generated: true}. A refusal for the last reason is counted in {@link #passedOver()}. Call it
     * on the thread of the event, before reading equipment.
     */
    public boolean wants(String trigger) {
        if (standingBy() || !listens(trigger)) {
            return false;
        }
        if (Execution.current() != null && !registry.get().answersGenerated(trigger)) {
            passedOver.increment();
            return false;
        }
        return true;
    }

    /** How many events caused inside an activation {@link #wants} refused because no trigger answers them. */
    public long passedOver() {
        return passedOver.sum();
    }

    /** Sets the check that stops every enchantment while it answers {@code true}. */
    public void standDown(BooleanSupplier standby) {
        this.standby = java.util.Objects.requireNonNull(standby, "standby");
    }

    /** Whether every enchantment is stopped by the check of {@link #standDown}. */
    public boolean standingBy() {
        return standby.getAsBoolean();
    }

    /**
     * Runs every enchantment of {@code held} that answers {@code trigger}.
     *
     * @param actor the entity that wears, holds or shot the items
     * @param held the items that take part
     * @param seed puts the values of the trigger on each activation before its conditions are tested
     */
    public void fire(String trigger, LivingEntity actor, Collection<Held> held, Consumer<Activation> seed) {
        if (held.isEmpty() || standby.getAsBoolean() || !listens(trigger)) {
            return;
        }
        Execution.Frame outer = Execution.current();
        for (Held item : held) {
            for (StoredEnchant stored : item.enchants()) {
                EnchantmentDefinition definition = stored.definition();
                List<TriggerBinding> bindings = definition == null ? List.of() : definition.bindings(trigger);
                for (int index = 0; index < bindings.size(); index++) {
                    long started = System.nanoTime();
                    Activation activation = new Activation(trigger, actor, stored.id(), stored.level(), item.slot());
                    Attempt attempt = attempt(activation, stored, bindings.get(index), index, outer, seed);
                    if (outer == null || attempt.outcome() != Attempt.Outcome.GENERATED
                        || outer.recorded().add(stored.id() + "#" + index + "#" + trigger)) {
                        trace.record(actor.getUniqueId(), attempt);
                    }
                    stats.record(trigger, attempt.outcome() == Attempt.Outcome.FIRED, System.nanoTime() - started);
                }
            }
        }
    }

    private Attempt attempt(Activation activation, StoredEnchant stored, TriggerBinding binding, int index,
                            Execution.Frame outer, Consumer<Activation> seed) {
        if (!stored.active()) {
            return end(activation, Attempt.Outcome.INACTIVE, "the definition is disabled");
        }
        if (outer != null && !binding.onGenerated()) {
            return end(activation, Attempt.Outcome.GENERATED,
                "the event was caused by " + outer.enchantment() + " and on-generated is not set");
        }
        if (outer != null && outer.depth() >= MAX_DEPTH) {
            return end(activation, Attempt.Outcome.GENERATED,
                "the event was caused by " + outer.enchantment() + " at the deepest level a chain may reach");
        }
        if (denied.test(activation.actor(), stored.id())) {
            return end(activation, Attempt.Outcome.DENIED, "the deny permission is set");
        }
        seed.accept(activation);
        for (TypeUse use : binding.conditions()) {
            Condition condition = types.conditions().find(use.type()).orElse(null);
            if (condition == null || !passes(condition, activation, use)) {
                return end(activation, Attempt.Outcome.CONDITION, use.type());
            }
        }
        UUID actor = activation.actor().getUniqueId();
        String cooldownKey = stored.id() + "#" + index + "#" + binding.trigger();
        Duration cooldown = binding.cooldown();
        boolean timed = !cooldown.isZero() && !cooldown.isNegative();
        if (timed && cooldowns.computeIfAbsent(actor, id -> new CooldownManager()).isOnCooldown(cooldownKey)) {
            return end(activation, Attempt.Outcome.COOLDOWN, "");
        }
        double chance = binding.chance().at(stored.level());
        if (chance < 100) {
            double roll = chance <= 0 ? 100 : random.nextDouble() * 100;
            if (roll >= chance) {
                return end(activation, Attempt.Outcome.CHANCE, "chance " + OptionTypes.plain(chance));
            }
        }
        if (timed) {
            cooldowns.get(actor).set(cooldownKey, cooldown);
        }
        Budget budget = budgets.get();
        activation.budget(budget);
        Execution.run(new Execution.Frame(stored.id(), outer == null ? 0 : outer.depth() + 1, budget), () -> {
            for (TypeUse use : binding.effects()) {
                run(activation, use);
            }
        });
        if (budget.exhausted()) {
            activation.note("The budget of targets or blocks ran out, so the effect stopped early.");
        }
        return end(activation, Attempt.Outcome.FIRED, "");
    }

    private boolean passes(Condition condition, Activation activation, TypeUse use) {
        try {
            return condition.test(activation, use.options());
        } catch (RuntimeException | LinkageError error) {
            report(activation, use, error);
            return false;
        }
    }

    private void run(Activation activation, TypeUse use) {
        Effect effect = types.effects().find(use.type()).orElse(null);
        if (effect == null) {
            activation.note("The effect " + use.type() + " is no longer registered.");
            return;
        }
        try {
            effect.apply(activation, use.options());
        } catch (RuntimeException | LinkageError error) {
            report(activation, use, error);
        }
    }

    private void report(Activation activation, TypeUse use, Throwable error) {
        activation.note(use.type() + " threw " + error.getClass().getSimpleName() + ".");
        String source = "enchantment " + activation.enchantment() + ", " + use.type();
        if (reported.add(source)) {
            errors.accept(source, error);
        }
    }

    private static Attempt end(Activation activation, Attempt.Outcome outcome, String detail) {
        return new Attempt(System.currentTimeMillis(), activation.trigger(), activation.enchantment(),
            activation.level(), outcome, detail, activation.notes());
    }

    /** Drops the cooldowns and the trace of {@code actor}. */
    public void forget(UUID actor) {
        cooldowns.remove(actor);
        trace.forget(actor);
        forgetters.forEach(forgetter -> forgetter.accept(actor));
    }

    /** Adds something that drops its own state of an actor whenever {@link #forget} runs. */
    public void onForget(Consumer<UUID> forgetter) {
        forgetters.add(forgetter);
    }

    /** The number of actors with a cooldown or a trace. */
    public int tracked() {
        return Math.max(cooldowns.size(), trace.actors());
    }

    /** The latest attempts of each actor. */
    public TraceLog trace() {
        return trace;
    }

    /** The counters of each trigger. */
    public EngineStats stats() {
        return stats;
    }
}
