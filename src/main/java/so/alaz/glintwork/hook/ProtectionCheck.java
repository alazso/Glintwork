package so.alaz.glintwork.hook;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.ProtectionSettings;
import so.alaz.glintwork.engine.Pending;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * The protection check. An effect on another entity that has no server event passes, in order: the thread rule,
 * the vanilla rules, the relation, the region plugin, and then {@code protection.unhooked-pvp-check}. Damage first
 * spares a friend and then goes through the real event of the server; fire, blocks and spawns go through the real
 * event after the rules that apply to them. An aura passes what an effect passes, and the fire of an aura passes it
 * before its event; the probe for an aura is held apart from the probe for the other actions of the pair, a
 * cancelled one for {@link ProbeCache#AURA_DENIED_HELD}. The attack of an ally is answered as an aura of its owner
 * is, shares the probe of that aura and is counted as damage. Every decision is counted. Each method runs on the
 * thread that owns the actor; {@link #lines()} runs on any thread.
 */
public final class ProtectionCheck implements Protection {

    /** The reason for a target, block or place another thread owns. */
    static final String THREAD = "it is in a part of the world another thread runs";
    /** The reason for a probe that a plugin cancelled. */
    static final String CANCELLED_PROBE = "a protection plugin cancelled the probe";
    /** The reason for a damage the server refused without an event. */
    static final String REFUSED = "the server refused it (invulnerable, PvP off, a shared team, or hit too recently)";
    /** The reason for a relation check that threw or could not tell. */
    static final String RELATION_FAILED = "the relation check failed, so it is denied";
    /** The reason for a target that is a friend of the actor. */
    static final String FRIEND = "they are friends";

    private static final String SELF = "Glintwork";
    private static final String PROBE_SOURCE = "protection.probe";
    private static final String RELATIONS_SOURCE = "protection.relations";

    private final ProtectionServer server;
    private final RegionSource regions;
    private final Relations relations;
    private final ProbeCache probes;
    private final Supplier<ProtectionSettings> settings;
    private final BiConsumer<String, Throwable> errors;
    private final Set<String> reported = ConcurrentHashMap.newKeySet();
    private final AtomicLong relationFailures = new AtomicLong();
    private final Map<Action, LongAdder[]> counts = new EnumMap<>(Action.class);

    /**
     * @param server reads from the server and fires its events
     * @param regions the region plugin
     * @param relations how two entities stand to each other
     * @param probes the answers of recent probes
     * @param settings the settings in effect, read on each call
     * @param errors receives the first failure of the probe and the first failure of the relation check
     */
    public ProtectionCheck(ProtectionServer server, RegionSource regions, Relations relations, ProbeCache probes,
                           Supplier<ProtectionSettings> settings, BiConsumer<String, Throwable> errors) {
        this.server = server;
        this.regions = regions;
        this.relations = relations;
        this.probes = probes;
        this.settings = settings;
        this.errors = errors;
        for (Action action : Action.values()) {
            LongAdder[] adders = new LongAdder[Outcome.values().length];
            for (int index = 0; index < adders.length; index++) {
                adders[index] = new LongAdder();
            }
            counts.put(action, adders);
        }
    }

    @Override
    public Decision allows(Action action, LivingEntity actor, LivingEntity target) {
        if (action != Action.APPLY_EFFECT && action != Action.MOVE_ENTITY) {
            throw new IllegalArgumentException(action + " has a real path");
        }
        return count(answer(action, actor, target, false));
    }

    @Override
    public Decision aura(LivingEntity actor, LivingEntity target) {
        return count(answer(Action.APPLY_EFFECT, actor, target, true));
    }

    @Override
    public Decision damage(LivingEntity actor, LivingEntity target, double amount, @Nullable Location from) {
        Action action = Action.DAMAGE_ENTITY;
        if (amount <= 0) {
            return count(Decision.allow(action));
        }
        if (!server.owned(actor) || !server.owned(target)) {
            return count(Decision.deny(action, THREAD));
        }
        if (server.gone(target)) {
            return count(Decision.noEffect(action, "the target is dead or gone"));
        }
        String relation = relation(actor, target);
        if (relation != null) {
            return count(Decision.deny(action, relation));
        }
        long claimed = Pending.claimedCancels();
        return count(switch (server.damage(actor, target, amount, from)) {
            case DEALT -> Decision.allow(action);
            case CANCELLED -> Pending.claimedCancels() == claimed
                ? Decision.deny(action, "a plugin cancelled the damage")
                : Decision.noEffect(action, "the damage was cancelled by " + Pending.lastClaimers());
            case REFUSED -> Decision.noEffect(action, REFUSED);
        });
    }

    @Override
    public Decision ignite(LivingEntity actor, LivingEntity target, int ticks) {
        Action action = Action.APPLY_EFFECT;
        if (ticks <= 0) {
            return count(Decision.allow(action));
        }
        if (!target.equals(actor)) {
            String denial = rules(actor, target);
            if (denial != null) {
                return count(Decision.deny(action, denial));
            }
        }
        return count(fire(actor, target, ticks));
    }

    @Override
    public Decision burn(LivingEntity actor, LivingEntity target, int ticks) {
        Action action = Action.APPLY_EFFECT;
        if (ticks <= 0) {
            return count(Decision.allow(action));
        }
        Decision decision = answer(action, actor, target, true);
        return count(decision.allowed() ? fire(actor, target, ticks) : decision);
    }

    @Override
    public Decision allyAttack(LivingEntity owner, LivingEntity target) {
        return count(answer(Action.DAMAGE_ENTITY, owner, target, true));
    }

    /** Sets {@code target} on fire through the combust event: allowed only when the event was not cancelled. */
    private Decision fire(LivingEntity actor, LivingEntity target, int ticks) {
        return server.ignite(actor, target, ticks) ? Decision.allow(Action.APPLY_EFFECT)
            : Decision.deny(Action.APPLY_EFFECT, "a plugin cancelled the fire");
    }

    @Override
    public Decision breakBlock(LivingEntity actor, Block block) {
        Action action = Action.BREAK_BLOCK;
        if (!(actor instanceof Player player)) {
            return count(Decision.deny(action, "only a player breaks blocks"));
        }
        if (!server.owned(actor) || !server.owned(block)) {
            return count(Decision.deny(action, THREAD));
        }
        if (!server.loaded(block)) {
            return count(Decision.deny(action, "the chunk of the block, or one next to it, is not loaded"));
        }
        ProtectionServer.BlockFacts facts = server.block(block, player);
        String denial = breaking(facts);
        if (denial == null) {
            denial = building(player, block.getLocation());
        }
        if (denial != null) {
            return count(Decision.deny(action, denial));
        }
        return count(server.breakBlock(player, block) ? Decision.allow(action)
            : Decision.deny(action, BREAK_CANCELLED));
    }

    /** The reason a block may not be broken without asking the region plugin, or {@code null}. */
    private static @Nullable String breaking(ProtectionServer.BlockFacts facts) {
        String where = where(facts);
        if (where != null) {
            return where;
        }
        if (facts.spawnProtected()) {
            return SPAWN_PROTECTED;
        }
        if (facts.air()) {
            return "there is no block";
        }
        if (facts.unbreakable()) {
            return "the block cannot be broken";
        }
        if (facts.blockEntity()) {
            return "the block holds a block entity";
        }
        if (!facts.mayBuild()) {
            return "the player cannot build in this game mode";
        }
        return null;
    }

    @Override
    public Decision placeBlock(LivingEntity actor, Block block, BlockData data, @Nullable Use use) {
        return count(change(Action.PLACE_BLOCK, actor, block, data, null, use));
    }

    @Override
    public Decision modifyBlock(LivingEntity actor, Block block, BlockData data, Change change, @Nullable Use use) {
        return count(change(Action.MODIFY_BLOCK, actor, block, data, change, use));
    }

    @Override
    public <T extends LivingEntity> Spawned<T> spawn(LivingEntity actor, Location place, Class<T> type,
                                                     Consumer<? super T> setup) {
        Action action = Action.SPAWN_ENTITY;
        if (!server.owned(actor) || !server.owned(place)) {
            return new Spawned<>(count(Decision.deny(action, THREAD)), null);
        }
        String denial = building(actor instanceof Player player ? player : null, place);
        if (denial != null) {
            return new Spawned<>(count(Decision.deny(action, denial)), null);
        }
        T entity = server.spawn(place, type, setup);
        if (entity == null) {
            return new Spawned<>(count(Decision.deny(action, "a plugin cancelled the spawn")), null);
        }
        return new Spawned<>(count(Decision.allow(action)), entity);
    }

    @Override
    public Decision allowsFlight(LivingEntity actor, Location place, FlightArea area) {
        Action action = Action.ALLOW_FLIGHT;
        if (!(actor instanceof Player)) {
            return count(Decision.deny(action, "only a player flies"));
        }
        if (!server.owned(actor)) {
            return count(Decision.deny(action, THREAD));
        }
        String world = server.worldName(place);
        if (area.worlds() != null && area.worlds().matches(world)) {
            return count(Decision.allow(action));
        }
        if (!area.regions().isEmpty()) {
            List<String> here = regions.regionsAt(place);
            if (here == null) {
                return count(Decision.deny(action, failed()));
            }
            for (String id : here) {
                if (area.regions().stream().anyMatch(entry -> names(entry, world, id))) {
                    return count(Decision.allow(action));
                }
            }
        }
        return count(Decision.deny(action, "flight is not allowed in the world " + world + " or the regions here"));
    }

    /**
     * Whether {@code protection.unhooked-pvp-check} is {@code allow} while the region plugin is hooked, so effects
     * on other entities pass its regions unasked.
     */
    public boolean allowIgnoresRegions() {
        return settings.get().unhookedPvpCheck() == ProtectionSettings.Fallback.ALLOW
            && regions.status().state() == HookState.ON;
    }

    /** The lines of the diagnostics section on protection. Callable from any thread. */
    public List<DiagnosticReport.Line> lines() {
        List<DiagnosticReport.Line> lines = new ArrayList<>();
        lines.add(DiagnosticReport.Line.redacted("Regions", regions.status().line()));
        String last = regions.lastFailure();
        lines.add(new DiagnosticReport.Line("Region check failures",
            last == null ? Long.toString(regions.failures()) : regions.failures() + ", last " + last));
        lines.add(new DiagnosticReport.Line("Relation check failures", Long.toString(relationFailures.get())));
        lines.add(new DiagnosticReport.Line("Unhooked PvP check", settings.get().unhookedPvpCheck().id()
            + (allowIgnoresRegions() ? " (" + regions.name() + " pvp flags are not read)" : "")));
        lines.add(new DiagnosticReport.Line("Damage listeners at HIGH",
            ListenerOrder.line(server.damageListenersAtHigh(), SELF, regions.name())));
        lines.add(new DiagnosticReport.Line("Probe pairs held", Integer.toString(probes.size())));
        for (Action action : Action.values()) {
            LongAdder[] adders = counts.get(action);
            lines.add(new DiagnosticReport.Line(action.name().toLowerCase(Locale.ROOT),
                "allowed " + adders[Outcome.ALLOWED.ordinal()].sum() + ", denied "
                    + adders[Outcome.DENIED.ordinal()].sum() + ", dealt nothing "
                    + adders[Outcome.NO_EFFECT.ordinal()].sum()));
        }
        return lines;
    }

    private Decision count(Decision decision) {
        counts.get(decision.action())[decision.outcome().ordinal()].increment();
        return decision;
    }

    /** The reason the thread rule, the vanilla rules, the relation or the region plugin gives, or {@code null}. */
    private @Nullable String rules(LivingEntity actor, LivingEntity target) {
        if (!server.owned(actor) || !server.owned(target)) {
            return THREAD;
        }
        String vanilla = VanillaRules.denial(server.facts(actor, target));
        if (vanilla != null) {
            return vanilla;
        }
        String relation = relation(actor, target);
        if (relation != null) {
            return relation;
        }
        return switch (regions.pvp(actor, target)) {
            case DENY -> regions.name() + " denies it here";
            case FAILED -> failed();
            case ALLOW, ABSTAIN -> null;
        };
    }

    /** The reason the relation of the pair gives: a friend or a failed check. {@code null} otherwise. */
    private @Nullable String relation(LivingEntity actor, LivingEntity target) {
        Relations.Relation relation;
        try {
            relation = relations.between(actor, target);
        } catch (RuntimeException | LinkageError failure) {
            relationFailures.incrementAndGet();
            if (reported.add(RELATIONS_SOURCE)) {
                errors.accept(RELATIONS_SOURCE, failure);
            }
            return RELATION_FAILED;
        }
        return switch (relation) {
            case FRIENDLY -> FRIEND;
            case UNKNOWN -> {
                relationFailures.incrementAndGet();
                yield RELATION_FAILED;
            }
            case NEUTRAL, HOSTILE -> null;
        };
    }

    /**
     * The answer of the rules and then of {@code protection.unhooked-pvp-check}, not yet counted. The actor may
     * always affect itself.
     *
     * @param aura whether the effect comes from an aura, whose probe is held apart
     */
    private Decision answer(Action action, LivingEntity actor, LivingEntity target, boolean aura) {
        if (target.equals(actor)) {
            return Decision.allow(action);
        }
        String denial = rules(actor, target);
        return denial != null ? Decision.deny(action, denial) : fallback(action, actor, target, aura);
    }

    private Decision fallback(Action action, LivingEntity actor, LivingEntity target, boolean aura) {
        return switch (settings.get().unhookedPvpCheck()) {
            case ALLOW -> Decision.allow(action);
            case DENY -> Decision.deny(action,
                "no protection plugin answered and protection.unhooked-pvp-check is deny");
            case PROBE -> probe(action, actor, target, aura);
        };
    }

    /** The answer held for the pair, for an aura or not as {@code aura} says, or a new probe when none is held. */
    private Decision probe(Action action, LivingEntity actor, LivingEntity target, boolean aura) {
        UUID actorId = actor.getUniqueId();
        UUID targetId = target.getUniqueId();
        ProbeCache.State held = probes.held(actorId, targetId, aura);
        if (held != null) {
            return switch (held) {
                case ALLOWED -> Decision.allow(action);
                case DENIED -> Decision.deny(action, CANCELLED_PROBE);
                case PENDING -> Decision.deny(action, "a probe for this pair is still running");
            };
        }
        if (!probes.reserve(actorId, targetId, aura)) {
            return Decision.deny(action, "more pairs were probed in the last seconds than the check holds");
        }
        boolean allowed = false;
        try {
            allowed = server.probe(actor, target);
        } catch (RuntimeException failure) {
            if (reported.add(PROBE_SOURCE)) {
                errors.accept(PROBE_SOURCE, failure);
            }
            return Decision.deny(action, "the probe failed");
        } finally {
            probes.complete(actorId, targetId, aura, allowed);
        }
        return allowed ? Decision.allow(action) : Decision.deny(action, CANCELLED_PROBE);
    }

    /**
     * Places or changes a block; {@code change} is {@code null} for a place. A place event that comes out unbuildable
     * without a cancel went in unbuildable, which only spawn protection makes it, and is refused with
     * {@link #SPAWN_PROTECTED}.
     */
    private Decision change(Action action, LivingEntity actor, Block block, BlockData data, @Nullable Change change,
                            @Nullable Use use) {
        if (!server.owned(actor) || !server.owned(block)) {
            return Decision.deny(action, THREAD);
        }
        Player player = actor instanceof Player found ? found : null;
        ProtectionServer.BlockFacts facts = server.block(block, player);
        if (facts.blockEntity()) {
            return Decision.deny(action, "the block holds a block entity");
        }
        if (change == null && !facts.replaceable()) {
            return Decision.deny(action, "the block is not replaceable");
        }
        String where = where(facts);
        if (where != null) {
            return Decision.deny(action, where);
        }
        if (!facts.mayBuild()) {
            return Decision.deny(action, "the player cannot build in this game mode");
        }
        if (player == null && !facts.mobGriefing()) {
            return Decision.deny(action, "mob griefing is off in this world");
        }
        if (change == Change.GROWTH && facts.spawnProtected()) {
            return Decision.deny(action, SPAWN_PROTECTED);
        }
        String denial = building(player, block.getLocation());
        if (denial != null) {
            return Decision.deny(action, denial);
        }
        boolean canBuild = !facts.spawnProtected();
        ProtectionServer.Outcome outcome = change == null ? server.placeBlock(actor, block, data, use, canBuild)
            : server.modifyBlock(actor, block, data, change, use, canBuild);
        return switch (outcome) {
            case CHANGED -> Decision.allow(action);
            case NOT_BUILDABLE -> Decision.deny(action, SPAWN_PROTECTED);
            case CANCELLED -> Decision.deny(action, player == null ? "a plugin cancelled the block change"
                : change == Change.GROWTH ? GROWTH_CANCELLED : PLACE_CANCELLED);
        };
    }

    /** The reason a block is out of reach, or {@code null}. */
    private static @Nullable String where(ProtectionServer.BlockFacts facts) {
        if (!facts.sameWorld()) {
            return "the block is in another world";
        }
        if (!facts.insideBorder()) {
            return "the block is outside the world border";
        }
        return null;
    }

    /**
     * The reason the region plugin gives against building at {@code place}, or {@code null}. A player is asked about
     * by name; for any other actor, every region at the place denies.
     */
    private @Nullable String building(@Nullable Player player, Location place) {
        if (player != null) {
            return switch (regions.build(player, place)) {
                case DENY -> regions.name() + " denies building here";
                case FAILED -> failed();
                case ALLOW, ABSTAIN -> null;
            };
        }
        List<String> here = regions.regionsAt(place);
        if (here == null) {
            return failed();
        }
        return here.isEmpty() ? null : "only a player is asked about building inside a region";
    }

    /**
     * Whether the flight area entry {@code entry} names the region {@code id} of the world {@code world}: an entry
     * {@code <world>:<id>} names the region of that world only, any other entry the region of that id in any world.
     * Both parts are compared without regard to case. Region plugins allow no colon in an id.
     */
    static boolean names(String entry, String world, String id) {
        int colon = entry.indexOf(':');
        if (colon < 0) {
            return entry.equalsIgnoreCase(id);
        }
        return entry.substring(0, colon).equalsIgnoreCase(world) && entry.substring(colon + 1).equalsIgnoreCase(id);
    }

    private String failed() {
        return regions.name() + " failed, so it is denied";
    }
}
