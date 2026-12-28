package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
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
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.platform.CooldownManager;

/**
 * Runs the enchantments that answer a trigger: the deny permission, the conditions, the turn the {@code per} option
 * of a projectile trigger asks for, the cooldown, one chance roll, the {@link ActivationGate} of {@link #gate}, then
 * the effects inside an {@link Execution} frame. A turn stays taken when the cooldown or the roll then ends the
 * attempt. An attempt the gate refuses runs no effect, starts no cooldown, gives back its turn while the calling
 * thread owns the projectile, and ends {@link Attempt.Outcome#CANCELLED}.
 *
 * <p>An enchantment on several of the items that take part in one trigger makes one attempt, at the highest level
 * among them, with the first item of that level: its conditions are tested and its chance rolled once, on that item.
 *
 * <p>An event that arrives while a frame is open on the thread was caused by Glintwork. It activates only
 * bindings with {@code on-generated: true} or {@link TriggerBinding#defends()}, and only from a frame of depth 0, so
 * a chain is at most two activations long. While one frame is open, the attempts of one binding of one enchantment
 * are traced once for each outcome, and counted each time. An attempt of the {@code interval} trigger is traced as
 * the latest check of its binding, apart from the attempts of other triggers.
 *
 * <p>With a {@link Pending}, the effects whose stage is OUTCOME wait in it until the trigger settles the event, and
 * the attempts of that event are traced and counted then. An event that ends cancelled gives back the turns its
 * attempts took.
 *
 * <p>An activation that ran at least one effect, and whose every effect reported {@link Activation#unchanged}, ends
 * {@link Attempt.Outcome#UNCHANGED} and gives back the cooldown it started; a turn it took stays taken. An effect
 * that throws counts as a change.
 *
 * <p>{@link #fire} is called on the thread of the event. The other methods may be called from any thread.
 */
public final class Pipeline {

    /** The deepest frame an activation may open. */
    public static final int MAX_DEPTH = 1;

    /** The detail of an attempt the gate of {@link #gate} refused. */
    static final String CANCELLED_BY_PLUGIN = "a plugin cancelled the activation";

    private static final String BUDGET_NOTE = "The budget of targets or blocks ran out, so the effect stopped early.";

    private final Supplier<EnchantmentRegistry> registry;
    private final EngineTypes types;
    private final RandomGenerator random;
    private final BiPredicate<LivingEntity, String> denied;
    private final Supplier<Budget> budgets;
    private final BiConsumer<String, Throwable> errors;
    private volatile BooleanSupplier standby = () -> false;
    private volatile ActivationGate gate = ActivationGate.OPEN;
    private final Map<UUID, CooldownManager> cooldowns = new ConcurrentHashMap<>();
    private final List<Consumer<UUID>> forgetters = new CopyOnWriteArrayList<>();
    private final Set<String> reported = ConcurrentHashMap.newKeySet();
    private final TraceLog trace = new TraceLog();
    private final EngineStats stats = new EngineStats();
    private final LongAdder passedOver = new LongAdder();
    private final LongAdder abandoned = new LongAdder();
    private final ProjectileStats projectiles;

    /**
     * @param registry gives the enchantments in effect
     * @param types the registries conditions and effects are looked up in
     * @param random the source of the chance rolls
     * @param denied whether an actor is denied an enchantment, by its id
     * @param budgets gives a fresh budget for each activation
     * @param errors receives the first exception of each effect of each enchantment, with its source
     * @param projectiles counts the turns the {@code per} option took, refused and gave back, and the defences that
     *     fired on damage an enchantment caused
     */
    public Pipeline(Supplier<EnchantmentRegistry> registry, EngineTypes types, RandomGenerator random,
                    BiPredicate<LivingEntity, String> denied, Supplier<Budget> budgets,
                    BiConsumer<String, Throwable> errors, ProjectileStats projectiles) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.types = Objects.requireNonNull(types, "types");
        this.random = Objects.requireNonNull(random, "random");
        this.denied = Objects.requireNonNull(denied, "denied");
        this.budgets = Objects.requireNonNull(budgets, "budgets");
        this.errors = Objects.requireNonNull(errors, "errors");
        this.projectiles = Objects.requireNonNull(projectiles, "projectiles");
    }

    /** Whether any enchantment in effect answers {@code trigger}. */
    public boolean listens(String trigger) {
        return registry.get().uses(trigger);
    }

    /**
     * Whether an event of {@code trigger} on this thread may activate anything: nothing stands by, an enchantment in
     * effect answers the trigger, and, for an event caused inside an open activation, one of its bindings of that
     * trigger has {@code on-generated: true} or {@link TriggerBinding#defends()}. A refusal for the last reason is
     * counted in {@link #passedOver()}. Call it on the thread of the event, before reading equipment.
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

    /** Sets the gate asked once the chance roll of an activation passed, before any of its effects runs. */
    public void gate(ActivationGate gate) {
        this.gate = Objects.requireNonNull(gate, "gate");
    }

    /** Whether every enchantment is stopped by the check of {@link #standDown}. */
    public boolean standingBy() {
        return standby.getAsBoolean();
    }

    /** A pending event for {@link #fire}; {@code event} names it in the trace, such as {@code hit}. */
    public Pending pending(String event) {
        return pending(event, System::nanoTime);
    }

    /** A pending event whose cooldown refunds read {@code nanos}. */
    Pending pending(String event, LongSupplier nanos) {
        return new Pending(this, event, nanos);
    }

    /**
     * Runs every enchantment of {@code held} that answers {@code trigger}, once for each id.
     *
     * @param actor the entity that wears, holds or shot the items
     * @param held the items that take part, in the order that decides between items of the same level
     * @param seed puts the values of the trigger on each activation before its conditions are tested
     * @return whether an attempt was made that the {@code per} option of its binding did not refuse
     */
    public boolean fire(String trigger, LivingEntity actor, Collection<Held> held, Consumer<Activation> seed) {
        return fire(trigger, actor, held, null, seed);
    }

    /**
     * Runs every enchantment of {@code held} that answers {@code trigger}, once for each id. With {@code pending},
     * each activation that fires runs its EVENT effects and the {@link Effect#prepare} step of the others now and
     * keeps the others in {@code pending}, and every attempt is traced and counted when {@code pending} is settled.
     * Every activation carries {@code held} under {@link Keys#HELD}.
     *
     * @param actor the entity that wears, holds or shot the items
     * @param held the items that take part, in the order that decides between items of the same level
     * @param pending holds the effects that act on the world until the event stands, or {@code null} to run them now
     * @param seed puts the values of the trigger on each activation before its conditions are tested
     * @return whether an attempt was made that the {@code per} option of its binding did not refuse
     */
    public boolean fire(String trigger, LivingEntity actor, Collection<Held> held, @Nullable Pending pending,
                        Consumer<Activation> seed) {
        if (held.isEmpty() || standby.getAsBoolean() || !listens(trigger)) {
            return false;
        }
        boolean allowed = false;
        Execution.Frame outer = Execution.current();
        List<Held> taking = List.copyOf(held);
        Map<String, StoredEnchant> highest = new HashMap<>();
        Map<String, Integer> items = new HashMap<>();
        for (Held item : held) {
            for (StoredEnchant stored : item.enchants()) {
                highest.merge(stored.id(), stored, (first, other) -> other.level() > first.level() ? other : first);
                items.merge(stored.id(), 1, Integer::sum);
            }
        }
        for (Held item : held) {
            for (StoredEnchant stored : item.enchants()) {
                // Identity, not equals: two items of the same level hold equal records, and only the first counts.
                if (highest.get(stored.id()) != stored) {
                    continue;
                }
                highest.remove(stored.id());
                int on = items.get(stored.id());
                EnchantmentDefinition definition = stored.definition();
                List<TriggerBinding> bindings = definition == null ? List.of() : definition.bindings(trigger);
                for (int index = 0; index < bindings.size(); index++) {
                    long started = System.nanoTime();
                    Activation activation = new Activation(trigger, actor, stored.id(), stored.level(), item.slot())
                        .set(Keys.HELD, taking);
                    if (on > 1) {
                        activation.note("On " + on + " items; it counts once, at its highest level, " + stored.level()
                            + ".");
                    }
                    Pending.Entry entry = attempt(activation, stored, bindings.get(index), index, outer, seed, pending,
                        started);
                    Attempt ended = entry.ended();
                    if (ended == null || ended.outcome() != Attempt.Outcome.ONCE) {
                        allowed = true;
                    }
                    if (pending != null) {
                        pending.add(entry);
                    } else if (ended != null) {
                        record(entry, ended, entry.nanos());
                    } else {
                        release(entry);
                    }
                }
            }
        }
        return allowed;
    }

    private Pending.Entry attempt(Activation activation, StoredEnchant stored, TriggerBinding binding, int index,
                                  Execution.@Nullable Frame outer, Consumer<Activation> seed,
                                  @Nullable Pending pending, long started) {
        UUID actor = activation.actor().getUniqueId();
        String key = stored.id() + "#" + index + "#" + binding.trigger();
        Duration cooldown = binding.cooldown();
        Attempt ended = check(activation, stored, binding, outer, seed);
        Turns.Taken taken = null;
        if (ended == null) {
            Turns.Claim claim = Turns.claim(activation, binding, key);
            if (claim instanceof Turns.Refused refused) {
                projectiles.turnRefused();
                ended = end(activation, Attempt.Outcome.ONCE, refused.detail());
            } else if (claim instanceof Turns.Taken turn) {
                projectiles.turnTaken();
                taken = turn;
            }
        }
        CooldownManager cooldowns = null;
        if (ended == null && !cooldown.isZero() && !cooldown.isNegative()) {
            cooldowns = this.cooldowns.computeIfAbsent(actor, id -> new CooldownManager());
            if (cooldowns.isOnCooldown(key)) {
                ended = end(activation, Attempt.Outcome.COOLDOWN, "");
            }
        }
        if (ended == null) {
            ended = roll(activation, binding.chance().at(stored.level()));
        }
        if (ended == null && cooldowns != null) {
            // An activation the gate's listeners set off finds this binding cooling down, as one its effects set off.
            cooldowns.set(key, cooldown);
        }
        if (ended == null && !gate.allows(activation, outer != null)) {
            if (cooldowns != null) {
                cooldowns.set(key, Duration.ZERO);
            }
            if (taken != null && taken.store().owned()) {
                taken.store().giveBack(taken.turn());
                activation.note(taken.note());
                countGivenBack();
                taken = null;
            }
            ended = end(activation, Attempt.Outcome.CANCELLED, CANCELLED_BY_PLUGIN);
        }
        if (ended != null) {
            return new Pending.Entry(actor, activation.trigger(), key, outer, activation, ended, null, List.of(), null,
                taken, System.nanoTime() - started);
        }
        if (outer != null && binding.defends()) {
            projectiles.generatedAnswered();
        }
        Pending.Cooldown refund = null;
        if (cooldowns != null) {
            refund = new Pending.Cooldown(cooldowns, key, cooldown, pending == null ? System.nanoTime()
                : pending.now());
            cooldowns.set(key, cooldown);
        }
        Budget budget = budgets.get();
        activation.budget(budget);
        Execution.Frame frame = new Execution.Frame(stored.id(), outer == null ? 0 : outer.depth() + 1, budget);
        List<TypeUse> kept = new ArrayList<>();
        Execution.run(frame, () -> {
            for (TypeUse use : binding.effects()) {
                if (pending == null || stage(use) == Effect.Stage.EVENT) {
                    run(activation, use);
                } else {
                    prepare(activation, use);
                    kept.add(use);
                }
            }
        });
        return new Pending.Entry(actor, activation.trigger(), key, outer, activation, null, frame, List.copyOf(kept),
            refund, taken, System.nanoTime() - started);
    }

    /**
     * Whether one of {@code stored} would attempt {@code trigger} for {@code actor}: it is active, the actor is not
     * denied it and its definition binds the trigger. Call it on the thread that owns the actor.
     */
    public boolean answers(LivingEntity actor, Collection<StoredEnchant> stored, String trigger) {
        for (StoredEnchant each : stored) {
            EnchantmentDefinition definition = each.definition();
            if (each.active() && definition != null && !definition.bindings(trigger).isEmpty()
                && !denied.test(actor, each.id())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Traces and counts an attempt of the binding {@code index} of {@code stored} under {@code trigger} that ended
     * with {@code outcome} before the trigger could fire, for a reason only the caller knows. While a frame is open on
     * the thread, it is traced once for each outcome, as any attempt is.
     *
     * @param detail what decided the outcome, for the explain command
     */
    public void unstarted(LivingEntity actor, String trigger, StoredEnchant stored, int index,
                          Attempt.Outcome outcome, String detail) {
        Activation activation = new Activation(trigger, actor, stored.id(), stored.level(), null);
        Attempt ended = end(activation, outcome, detail);
        record(new Pending.Entry(actor.getUniqueId(), trigger, stored.id() + "#" + index + "#" + trigger,
            Execution.current(), activation, ended, null, List.of(), null, null, 0), ended, 0);
    }

    /** The attempt when the activation ends before its cooldown, or {@code null} when it goes on. */
    private @Nullable Attempt check(Activation activation, StoredEnchant stored, TriggerBinding binding,
                                    Execution.@Nullable Frame outer, Consumer<Activation> seed) {
        if (!stored.active()) {
            return end(activation, Attempt.Outcome.INACTIVE, "the definition is disabled");
        }
        if (outer != null && !binding.onGenerated() && !binding.defends()) {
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
        return null;
    }

    /** The attempt when the chance roll fails, or {@code null} when it passes. */
    private @Nullable Attempt roll(Activation activation, double chance) {
        if (chance >= 100) {
            return null;
        }
        double roll = chance <= 0 ? 100 : random.nextDouble() * 100;
        return roll >= chance ? end(activation, Attempt.Outcome.CHANCE, "chance " + OptionTypes.plain(chance)) : null;
    }

    /** The stage of the effect {@code use} names; an effect that is no longer registered counts as EVENT. */
    private Effect.Stage stage(TypeUse use) {
        return types.effects().find(use.type()).map(Effect::stage).orElse(Effect.Stage.EVENT);
    }

    /**
     * Runs the effects {@code entry} keeps inside its frame, then traces and counts it as fired, or as unchanged with
     * its cooldown given back when every effect it ran reported that it changed nothing. The budget note is added once
     * every effect of the activation ran.
     */
    void release(Pending.Entry entry) {
        long started = System.nanoTime();
        Activation activation = entry.activation();
        Execution.Frame frame = Objects.requireNonNull(entry.frame(), "frame");
        if (!entry.held().isEmpty()) {
            Execution.run(frame, () -> entry.held().forEach(use -> run(activation, use)));
        }
        if (frame.budget().exhausted()) {
            activation.note(BUDGET_NOTE);
        }
        Attempt.Outcome outcome = Attempt.Outcome.FIRED;
        if (activation.changedNothing()) {
            outcome = Attempt.Outcome.UNCHANGED;
            Pending.Cooldown cooldown = entry.cooldown();
            if (cooldown != null) {
                cooldown.manager().set(cooldown.key(), Duration.ZERO);
                activation.note(Pending.GIVEN_BACK);
            }
        }
        record(entry, end(activation, outcome, ""), entry.nanos() + System.nanoTime() - started);
    }

    /**
     * Traces {@code attempt} for the actor of {@code entry}, once for each outcome of a binding while one frame is
     * open, and counts it. An attempt of the {@code interval} trigger is kept as the latest check of its binding.
     */
    void record(Pending.Entry entry, Attempt attempt, long nanos) {
        Execution.Frame outer = entry.outer();
        if (BuiltInTriggers.INTERVAL.equals(entry.trigger())) {
            trace.latest(entry.actor(), entry.key(), attempt);
        } else if (outer == null || outer.recorded().add(entry.key() + "#" + attempt.outcome())) {
            trace.record(entry.actor(), attempt);
        }
        stats.record(entry.trigger(), attempt.outcome(), nanos);
    }

    /** Counts a fired activation whose event never reported its outcome. */
    void countAbandoned() {
        abandoned.increment();
    }

    /** Counts a turn of the {@code per} option given back. */
    void countGivenBack() {
        projectiles.turnGivenBack();
    }

    /** How many activations that fired were dropped because the outcome of their event was never reported. */
    public long abandoned() {
        return abandoned.sum();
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
        activation.effectStarted();
        boolean threw = false;
        try {
            effect.apply(activation, use.options());
        } catch (RuntimeException | LinkageError error) {
            threw = true;
            report(activation, use, error);
        }
        activation.effectEnded(threw);
    }

    /**
     * Runs the step of the held effect {@code use} names that changes the event when the trigger fires; skips an
     * effect that is no longer registered. A step that throws counts as a change.
     */
    private void prepare(Activation activation, TypeUse use) {
        Effect effect = types.effects().find(use.type()).orElse(null);
        if (effect == null) {
            return;
        }
        try {
            effect.prepare(activation, use.options());
        } catch (RuntimeException | LinkageError error) {
            report(activation, use, error);
            activation.effectEnded(true);
        }
    }

    private void report(Activation activation, TypeUse use, Throwable error) {
        activation.note(use.type() + " threw " + error.getClass().getSimpleName() + ".");
        String source = "enchantment " + activation.enchantment() + ", " + use.type();
        if (reported.add(source)) {
            errors.accept(source, error);
        }
    }

    /** The attempt of {@code activation} ending now. It reads no entity, so it may run on any thread. */
    static Attempt end(Activation activation, Attempt.Outcome outcome, String detail) {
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
