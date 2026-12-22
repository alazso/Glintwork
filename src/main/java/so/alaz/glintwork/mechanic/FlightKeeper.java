package so.alaz.glintwork.mechanic;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.SortedSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.WornWatcher;

/**
 * Lets players fly for the effect {@value Flight#ID} and takes away only the flight it gave. A player it lets fly has
 * a grant, saved as the marker {@link #GRANTED}; flight a game mode or another plugin gave is never recorded, so it is
 * never taken away. When a grant ends with the player in the air, the next fall damage of the player is cancelled
 * (a cushion, saved as the marker {@link #CUSHION}), unless the player lands first. A flying player cannot fly from a
 * place the area of the grant allows into one it does not, and a grant ends at the first block outside the area that
 * a player who does not fly moves into.
 *
 * <p>The state of a player is read and changed only on the thread that owns the player. {@link #live} is callable
 * from any thread.
 */
public final class FlightKeeper implements WornWatcher {

    /** The marker of a player with no grant and no cushion. */
    public static final int NONE = 0;
    /** The marker of a player with a grant. */
    public static final int GRANTED = 1;
    /** The marker of a player whose next fall damage is cancelled. */
    public static final int CUSHION = 2;
    /** How long a cushion lasts from the first move after it began. */
    static final Duration CUSHION_TIME = Duration.ofSeconds(30);

    /** Why a grant ended. */
    public enum Ended {
        /** An enemy came near. */
        ENEMY("enemy near"),
        /** The player was where the area of the grant does not reach. */
        PLACE("outside the area"),
        /** The worn items stopped giving flight: taken off, denied, on standby or reloaded without it. */
        WORN("item off"),
        /** The player quit, or Glintwork was disabled. */
        LEFT("quit"),
        /** A plugin took the flight away. */
        TAKEN("taken by a plugin"),
        /** The server reset the flight: a respawn, a change of world or of game mode. */
        RESET("reset by the server");

        private final String label;

        Ended(String label) {
            this.label = label;
        }

        /** How the diagnostics name it. */
        public String label() {
            return label;
        }
    }

    /** What the keeper works with. */
    public record Context(FlightServer server, Host host, Relations relations, Protection protection, FlightView view,
                          FlightStats stats, Predicate<String> flies, LongSupplier nanos) {

        /**
         * Checks that every part is set.
         *
         * @param flies whether the enchantment of an id gives flight under the interval trigger
         * @param nanos the time, as {@link System#nanoTime}
         */
        public Context {
            Objects.requireNonNull(server, "server");
            Objects.requireNonNull(host, "host");
            Objects.requireNonNull(relations, "relations");
            Objects.requireNonNull(protection, "protection");
            Objects.requireNonNull(view, "view");
            Objects.requireNonNull(stats, "stats");
            Objects.requireNonNull(flies, "flies");
            Objects.requireNonNull(nanos, "nanos");
        }
    }

    /** The flight of one player. */
    private static final class State {

        private boolean granted;
        /** The enchantment whose checks keep the grant, or {@code null} until the next check claims it. */
        private @Nullable String key;
        private Protection.@Nullable FlightArea area;
        /** A plugin took the grant away; no grant until no worn item gives flight. */
        private boolean refused;
        private boolean warned;
        private long warningEnds;
        private boolean cushion;
        private boolean cushionTimed;
        private long cushionEnds;
        /** The last move of the player with a cushion ended out of the air; its fall was checked after that move. */
        private boolean landed;
    }

    private final FlightServer server;
    private final Host host;
    private final Relations relations;
    private final Protection protection;
    private final FlightView view;
    private final FlightStats stats;
    private final Predicate<String> flies;
    private final LongSupplier nanos;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();
    private final AtomicInteger live = new AtomicInteger();

    /** A keeper that works with {@code context}. */
    public FlightKeeper(Context context) {
        this.server = context.server();
        this.host = context.host();
        this.relations = context.relations();
        this.protection = context.protection();
        this.view = context.view();
        this.stats = context.stats();
        this.flies = context.flies();
        this.nanos = context.nanos();
    }

    /** The number of players with a grant now. */
    public int live() {
        return live.get();
    }

    /**
     * Checks the flight of {@code player} for the activation of {@value Flight#ID}: ends a grant outside
     * {@code area} or with an enemy near, after the warning when the player flies, and grants flight when there is
     * none. Notes what it found, and reports the activation unchanged when it changed nothing.
     *
     * @param radius how far from the player an enemy counts, in blocks; 0 turns the enemy rule off
     * @param warning the time from the warning to the end of the flight
     */
    void check(Activation activation, Player player, Protection.FlightArea area, int radius, Duration warning) {
        if (!server.playing(player)) {
            activation.unchanged("Only players in survival or adventure fly by " + Flight.ID
                + "; creative and spectator players fly on their own.");
            return;
        }
        State state = state(player);
        String key = activation.enchantment();
        if (state.granted && !server.mayFly(player)) {
            release(player, state, Ended.TAKEN, false);
            state.refused = true;
        }
        if (state.refused) {
            activation.unchanged("A plugin took the flight away, so " + Flight.ID + " gives none until the item that"
                + " gives it comes off.");
            return;
        }
        if (state.granted) {
            if (state.key == null) {
                state.key = key;
            } else if (!state.key.equals(key)) {
                activation.unchanged("The flight comes from " + state.key + ".");
                return;
            }
            state.area = area;
        } else if (server.mayFly(player)) {
            activation.unchanged("The player may fly already: its game mode or another plugin lets it.");
            return;
        }
        Protection.Decision place = protection.allowsFlight(player, server.place(player), area);
        if (!place.allowed()) {
            if (!state.granted) {
                activation.unchanged("No flight: " + place.reason() + ".");
                return;
            }
            boolean flying = server.flying(player);
            end(player, state, Ended.PLACE, flying);
            if (flying) {
                view.left(player);
            }
            activation.note("The flight ended: " + place.reason() + ".");
            return;
        }
        if (state.granted && state.warned) {
            long left = state.warningEnds - nanos.getAsLong();
            if (left > 0) {
                activation.unchanged("An enemy came near; the flight ends in " + seconds(left) + " seconds.");
                return;
            }
            end(player, state, Ended.ENEMY, server.flying(player) || server.airborne(player));
            view.ended(player);
            activation.note("An enemy came near, so the flight ended.");
            return;
        }
        Player enemy = enemy(player, radius);
        if (enemy != null) {
            String near = "n enemy, " + enemy.getName() + ", is near";
            if (!state.granted) {
                activation.unchanged("No flight: a" + near + ".");
                return;
            }
            boolean flying = server.flying(player);
            if (flying && !warning.isZero()) {
                state.warned = true;
                state.warningEnds = nanos.getAsLong() + warning.toNanos();
                stats.warned();
                long seconds = seconds(warning.toNanos());
                view.warned(player, seconds);
                activation.note("A" + near + "; the flight ends in " + seconds + " seconds.");
                return;
            }
            end(player, state, Ended.ENEMY, flying || server.airborne(player));
            if (flying) {
                view.ended(player);
            }
            activation.note("A" + near + ", so the flight ended.");
            return;
        }
        if (state.granted) {
            activation.unchanged("The player may fly.");
            return;
        }
        server.lift(player);
        state.granted = true;
        state.key = key;
        state.area = area;
        state.warned = false;
        state.cushion = false;
        live.incrementAndGet();
        server.mark(player, GRANTED);
        stats.granted();
    }

    /** {@code nanos} as whole seconds, rounded up, at least 1. */
    private static long seconds(long nanos) {
        return Math.max(1, (nanos + 999_999_999L) / 1_000_000_000L);
    }

    /**
     * The first enemy of {@code player} within {@code radius} blocks, or {@code null} when there is none or the rule
     * does not apply: the radius is 0, PvP is off in the world, the player has {@value Flight#BYPASS} or is marked
     * vanished. An enemy is another player in survival or adventure that the thread owns, not marked vanished, not a
     * non-player character, not a friend of {@code player}, with a clear line from its middle to {@code player}.
     */
    private @Nullable Player enemy(Player player, int radius) {
        if (radius <= 0 || !server.pvp(player) || host.permitted(player, Flight.BYPASS) || host.vanished(player)) {
            return null;
        }
        boolean alone = relations.friendless(player) != null;
        for (LivingEntity found : host.near(player, radius)) {
            if (!(found instanceof Player other) || other.equals(player) || !host.owned(other)) {
                continue;
            }
            if (host.spectating(other) || host.vanished(other) || host.character(other) || !server.playing(other)) {
                continue;
            }
            if (!alone && relations.between(player, other) == Relations.Relation.FRIENDLY) {
                continue;
            }
            if (host.clear(host.middle(other), player)) {
                return other;
            }
        }
        return null;
    }

    /**
     * Takes stock of the enchantments the interval trigger runs for {@code player}: when none gives flight, a grant
     * ends and a refusal is forgotten; when the enchantment of the grant no longer gives it, the next check of one
     * that does keeps the grant.
     */
    @Override
    public void worn(Player player, SortedSet<String> running) {
        State state = state(player);
        boolean any = false;
        for (String id : running) {
            if (flies.test(id)) {
                any = true;
                break;
            }
        }
        if (!any) {
            state.refused = false;
            if (state.granted) {
                end(player, state, Ended.WORN, server.flying(player) || server.airborne(player));
            }
            return;
        }
        if (state.granted && state.key != null && !(running.contains(state.key) && flies.test(state.key))) {
            state.key = null;
        }
    }

    /** Ends the grant of {@code player}, with a cushion saved when it is in the air, and forgets it. */
    @Override
    public void left(Player player) {
        State state = states.remove(player.getUniqueId());
        if (state != null && state.granted) {
            end(player, state, Ended.LEFT, server.flying(player) || server.airborne(player));
        }
    }

    /**
     * Starts the state of {@code player} as it joins. The server never keeps the leave to fly of a player in survival
     * or adventure across a join, so a saved grant is not taken up: any saved marker becomes a cushion.
     */
    public void joined(Player player) {
        State state = new State();
        if (server.marker(player) != NONE) {
            state.cushion = true;
            server.mark(player, CUSHION);
        }
        State old = states.put(player.getUniqueId(), state);
        if (old != null && old.granted) {
            live.decrementAndGet();
        }
    }

    /**
     * Follows a move of {@code player} from {@code from} to {@code to}: a cushion starts its time at the first move
     * and ends at the move after the player landed, or at a move out of the air with no fall left; a flying player
     * with a grant may not move from a block the area allows into one it does not, and in a block it does not allow,
     * the grant ends, with a cushion only when the player flies.
     *
     * @return whether the move is refused
     */
    public boolean moved(Player player, Location from, Location to) {
        State state = states.get(player.getUniqueId());
        if (state == null) {
            return false;
        }
        if (state.cushion) {
            long now = nanos.getAsLong();
            if (!state.cushionTimed) {
                state.cushionTimed = true;
                state.cushionEnds = now + CUSHION_TIME.toNanos();
            }
            boolean down = !server.airborne(player);
            if (state.landed || (down && server.fallen(player) == 0) || now - state.cushionEnds > 0) {
                state.cushion = false;
                state.landed = false;
                server.mark(player, state.granted ? GRANTED : NONE);
            } else {
                state.landed = down;
            }
        }
        Protection.FlightArea area = state.area;
        if (!state.granted || area == null || sameBlock(from, to)) {
            return false;
        }
        if (protection.allowsFlight(player, to, area).allowed()) {
            return false;
        }
        if (!server.flying(player)) {
            end(player, state, Ended.PLACE, false);
            return false;
        }
        if (protection.allowsFlight(player, from, area).allowed()) {
            stats.stopped();
            return true;
        }
        end(player, state, Ended.PLACE, true);
        view.left(player);
        return false;
    }

    private static boolean sameBlock(Location from, Location to) {
        return from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
            && from.getBlockZ() == to.getBlockZ();
    }

    /**
     * Uses up the cushion of {@code player} as it takes fall damage.
     *
     * @return whether the fall damage is cancelled: the player had a cushion whose time had not run out
     */
    public boolean fell(Player player) {
        State state = states.get(player.getUniqueId());
        if (state == null || !state.cushion) {
            return false;
        }
        state.cushion = false;
        server.mark(player, state.granted ? GRANTED : NONE);
        if (state.cushionTimed && nanos.getAsLong() - state.cushionEnds > 0) {
            return false;
        }
        stats.cushioned();
        return true;
    }

    /**
     * Forgets a grant the server took away as {@code player} respawned or changed world, without counting it as a
     * plugin taking it. A respawn also ends a cushion.
     *
     * @param respawned whether the player respawned, rather than changed world
     */
    public void reset(Player player, boolean respawned) {
        State state = states.get(player.getUniqueId());
        if (state == null) {
            return;
        }
        if (respawned) {
            state.cushion = false;
        }
        if (state.granted && !server.mayFly(player)) {
            release(player, state, Ended.RESET, false);
        } else if (respawned) {
            server.mark(player, state.granted ? GRANTED : NONE);
        }
    }

    /**
     * Follows a change of the game mode of {@code player}, before the server applies it: into survival or adventure
     * a grant ends as any other, with a cushion when the player is in the air; into creative or spectator the grant
     * is forgotten and the flight left to the game mode. A refusal is forgotten.
     *
     * @param playing whether the new game mode is survival or adventure
     */
    public void changing(Player player, boolean playing) {
        State state = states.get(player.getUniqueId());
        if (state == null) {
            return;
        }
        state.refused = false;
        if (!state.granted) {
            return;
        }
        if (playing) {
            end(player, state, Ended.RESET, server.flying(player) || server.airborne(player));
        } else {
            release(player, state, Ended.RESET, false);
        }
    }

    /**
     * The state of {@code player}, made when there is none: outside a join the player stayed online, so a saved grant
     * of a player in survival or adventure that may still fly is taken up; any other saved marker becomes a cushion.
     */
    private State state(Player player) {
        State state = states.get(player.getUniqueId());
        if (state != null) {
            return state;
        }
        state = new State();
        int marker = server.marker(player);
        if (marker == GRANTED && server.playing(player) && server.mayFly(player)) {
            state.granted = true;
            live.incrementAndGet();
        } else if (marker != NONE) {
            state.cushion = true;
            server.mark(player, CUSHION);
        }
        states.put(player.getUniqueId(), state);
        return state;
    }

    /** Takes the flight of {@code player} away, then ends its grant. */
    private void end(Player player, State state, Ended why, boolean cushion) {
        server.ground(player);
        release(player, state, why, cushion);
    }

    /** Ends the grant of {@code player} without touching its flight, with a cushion when {@code cushion} is set. */
    private void release(Player player, State state, Ended why, boolean cushion) {
        state.granted = false;
        state.key = null;
        state.area = null;
        state.warned = false;
        live.decrementAndGet();
        stats.ended(why);
        if (cushion) {
            state.cushion = true;
            state.cushionTimed = false;
            state.landed = false;
        }
        server.mark(player, state.cushion ? CUSHION : NONE);
    }
}
