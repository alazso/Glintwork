package so.alaz.glintwork.mechanic;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTargets;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.Target;
import so.alaz.glintwork.engine.TypeRegistry;

/**
 * The effect {@value #ID}: calls allies of one kind near the player who triggered it, the owner, and sends them
 * against {@code target}, which it makes a foe of the owner.
 *
 * <p>It acts only for a player in survival or adventure mode, and in a world on Peaceful difficulty only for a kind
 * the server leaves there. The target must be one that allies may fight, as {@link AllyGuard#first} answers. The
 * summon then reserves a slot for each ally in {@link Allies}, against both caps, before it spawns any, and gives
 * back the slots it made no ally for, also when a spawn throws. Each ally is spawned through the protection check at
 * one of the free spots near the owner, which the allies share in turn, and is recorded before its spawn event. A
 * spot whose spawn was refused or cancelled is left out and the next one tried, unless the thread does not own the
 * owner, which ends the summon. Each ally takes one target of the budget, and a spawn that made none gives it back.
 *
 * <p>When no ally came the effect reports that it changed nothing, which gives back the cooldown of the attempt, and
 * a note says why. When fewer came than the summon wanted, a note says why. It holds no state of an activation.
 */
public final class Summon implements Effect {

    /** The id definition files use. */
    public static final String ID = "summon";
    /** The most allies one summon calls. */
    static final int MOST = 16;

    private static final Option<String> MOB = Option.required("mob",
        OptionTypes.choice("a kind of ally", AllyProfile::ids),
        "The kind of ally: wolf, iron_golem, zombie, silverfish, endermite or bee.");
    private static final Option<Scaled> COUNT = Option.required("count", OptionTypes.scaled(1, MOST),
        "How many allies appear, by level, from 1 to " + MOST + ".");
    private static final Option<Duration> LIFETIME = Option.optional("lifetime",
        OptionTypes.duration(Duration.ofSeconds(5), Duration.ofMinutes(2)), Duration.ofSeconds(30),
        "How long each ally stays, from 5 seconds to 2 minutes.");

    private final TypeRegistry<Target> targets;
    private final Option<String> target;
    private final OptionSchema schema;
    private final Host host;
    private final Protection protection;
    private final AllyGuard guard;
    private final Allies allies;
    private final AllyServer server;
    private final Supplier<SummonEffects.Caps> caps;
    private final AllyStats stats;

    /**
     * What became of the slots one summon reserved.
     *
     * <p>{@code open} is the slots the summon may still fill or has filled, {@code made} the allies it made,
     * {@code pending} the ally recorded for the spawn under way, {@code starved} whether the budget ran out, and
     * {@code refusal} and {@code miss} why the first spawn that made no ally made none.
     */
    private static final class Call {

        private int open;
        private int made;
        private @Nullable UUID pending;
        private boolean starved;
        private @Nullable String refusal;
        private AllyStats.Miss miss = AllyStats.Miss.PROTECTION;

        private Call(int open) {
            this.open = open;
        }
    }

    /**
     * @param targets the targets a definition may name
     * @param context what a summon works with
     */
    Summon(TypeRegistry<Target> targets, SummonEffects.Context context) {
        this.targets = targets;
        this.target = BuiltInTargets.option(targets, "attacker");
        this.schema = OptionSchema.of(MOB, COUNT, LIFETIME, target);
        this.host = context.host();
        this.protection = context.protection();
        this.guard = context.guard();
        this.allies = context.allies();
        this.server = context.server();
        this.caps = context.caps();
        this.stats = context.stats();
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String description() {
        return "Calls allies of one kind next to the player, which fight the target and the other foes of that player"
            + " until their lifetime ends. Only a player in survival or adventure mode calls them, never more than"
            + " engine.allies.per-player and engine.allies.per-chunk allow, and each ally takes one target of the"
            + " budget. On Peaceful difficulty no zombie, silverfish or endermite comes. It acts only under the"
            + " triggers damage_taken, melee_hit and projectile_hit. When no ally came, the cooldown is given back.";
    }

    @Override
    public OptionSchema options() {
        return schema;
    }

    @Override
    public Set<String> triggers() {
        return Set.of(BuiltInTriggers.DAMAGE_TAKEN, BuiltInTriggers.MELEE_HIT, BuiltInTriggers.PROJECTILE_HIT);
    }

    @Override
    public boolean onGenerated() {
        return false;
    }

    @Override
    public void apply(Activation activation, Options options) {
        if (!(activation.actor() instanceof Player owner)) {
            activation.unchanged("Only players summon allies.");
            return;
        }
        if (!server.fighting(owner)) {
            activation.unchanged("The wearer is in creative or spectator mode, so no ally came.");
            return;
        }
        AllyProfile profile = AllyProfile.find(options.get(MOB)).orElseThrow();
        int wanted = (int) options.get(COUNT).at(activation.level());
        if (!profile.peaceful() && server.peaceful(owner)) {
            stats.missed(AllyStats.Miss.PEACEFUL, wanted);
            activation.unchanged("Peaceful difficulty removes " + many(profile) + " at once, so none came.");
            return;
        }
        LivingEntity foe = BuiltInTargets.resolve(host, targets, target, activation, options);
        if (foe == null) {
            activation.unchanged();
            return;
        }
        AllyGuard.Verdict verdict = guard.first(owner, foe);
        if (!verdict.allowed()) {
            if (verdict.refusal() == AllyGuard.Refusal.PROTECTION) {
                stats.missed(AllyStats.Miss.PROTECTION, wanted);
            }
            activation.unchanged(kept(verdict, foe));
            return;
        }
        UUID id = owner.getUniqueId();
        Allies.ChunkKey from = server.chunk(owner);
        SummonEffects.Caps limits = caps.get();
        Allies.Grant grant = allies.reserve(id, from, wanted, limits.perPlayer(), limits.perChunk());
        int reserved = grant.granted();
        boolean player = grant.limit() == Allies.Limit.PLAYER;
        String full = player ? "wearer has the most allies one player may have (" + limits.perPlayer() + ")"
            : "allies called from this chunk and the chunks around it are at the most there may be ("
                + limits.perChunk() + ")";
        if (reserved < wanted) {
            stats.missed(player ? AllyStats.Miss.PLAYER_CAP : AllyStats.Miss.CHUNK_CAP, wanted - reserved);
        }
        if (reserved == 0) {
            activation.unchanged("The " + full + ", so none came.");
            return;
        }
        List<Location> spots = server.spots(owner, profile);
        if (spots.isEmpty()) {
            allies.release(id, from, reserved);
            stats.missed(AllyStats.Miss.NO_ROOM, reserved);
            activation.unchanged("No free spot near the wearer, so no ally came.");
            return;
        }
        Call call = new Call(reserved);
        try {
            fill(call, activation, owner, foe, profile, from, spots, options.get(LIFETIME));
        } finally {
            UUID pending = call.pending;
            if (pending != null && !allies.cancel(pending)) {
                call.open--;
            }
            allies.release(id, from, call.open - call.made);
            if (call.made > 0) {
                allies.foe(id, foe.getUniqueId());
                stats.summoned(profile, call.made);
            }
        }
        int made = call.made;
        if (made < reserved && !call.starved) {
            stats.missed(call.miss, reserved - made);
        }
        if (made == 0) {
            if (call.starved) {
                activation.unchanged();
            } else {
                activation.unchanged("Protection stopped the spawn: " + call.refusal + ".");
            }
        } else if (made < wanted) {
            List<String> why = new ArrayList<>(2);
            if (reserved < wanted) {
                why.add("the " + full);
            }
            if (made < reserved) {
                why.add(call.starved ? "the budget of targets ran out"
                    : "protection stopped the spawn: " + call.refusal);
            }
            activation.note("Only " + made + " of " + wanted + " " + many(profile) + " came: "
                + String.join("; ", why) + ".");
        }
    }

    /**
     * Spawns an ally of {@code owner} for each slot of {@code call} that is open, at the spots of {@code spots} in
     * turn, and sends each against {@code foe}. Stops when the budget has no target left, when no spot is left, and
     * when a spawn made no ally while the thread does not own {@code owner}.
     */
    private void fill(Call call, Activation activation, Player owner, LivingEntity foe, AllyProfile profile,
                      Allies.ChunkKey from, List<Location> spots, Duration lifetime) {
        UUID id = owner.getUniqueId();
        String enchantment = activation.enchantment();
        while (call.made < call.open && !spots.isEmpty()) {
            if (!activation.budget().takeTarget()) {
                call.starved = true;
                return;
            }
            int turn = call.made % spots.size();
            Protection.Spawned<? extends Mob> spawned = protection.spawn(owner, spots.get(turn), profile.type(),
                mob -> {
                    server.prepare(mob, owner, lifetime);
                    UUID ally = mob.getUniqueId();
                    allies.enlist(ally, id, from, enchantment, profile, mob);
                    call.pending = ally;
                });
            UUID recorded = call.pending;
            call.pending = null;
            Mob ally = spawned.entity();
            if (ally != null) {
                call.made++;
                server.fight(ally, foe, lifetime);
                continue;
            }
            activation.budget().returnTarget();
            if (recorded != null && !allies.cancel(recorded)) {
                call.open--;
            }
            if (call.refusal == null) {
                call.refusal = spawned.decision().reason();
                call.miss = recorded == null ? AllyStats.Miss.PROTECTION : AllyStats.Miss.CANCELLED;
            }
            if (!host.owned(owner)) {
                return;
            }
            spots.remove(turn);
        }
    }

    /** The note for a target that allies may not fight, as {@code verdict} has it. */
    private static String kept(AllyGuard.Verdict verdict, LivingEntity foe) {
        String name = foe.getName();
        return switch (Objects.requireNonNull(verdict.refusal(), "refusal")) {
            case OWNER -> never("the wearer");
            case FRIEND -> never("a friend");
            case OWN -> never("the wearer's own pet or mount");
            case ALLY -> never("an ally of the wearer or a friend");
            case CHARACTER, STATUE -> never("an armor stand, mannequin or NPC");
            case PROTECTION -> "Protection stopped allies from attacking " + name + ": " + verdict.reason() + ".";
            case RELATION -> "The relation check failed for " + name + ", so no ally came.";
            default -> "The wearer or " + name + " is in a part of the world another thread runs, so no ally came.";
        };
    }

    private static String never(String whom) {
        return "Allies never attack " + whom + ", so none came.";
    }

    /** The name of several allies of {@code profile}, such as {@code wolves}. */
    private static String many(AllyProfile profile) {
        return switch (profile) {
            case WOLF -> "wolves";
            case SILVERFISH -> "silverfish";
            default -> profile.label() + "s";
        };
    }
}
