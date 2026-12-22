package so.alaz.glintwork.mechanic;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * The flight server, for tests without a server. It answers for a player by its name: every player is in survival
 * and stands on the ground at 0 64 0 in a world with PvP on, unless a set here says otherwise. Each lift and ground
 * is written down in the calls, such as {@code lift wearer}; reads and markers are not.
 */
public final class FakeFlight implements FlightServer {

    /** The names of the players in creative or spectator. */
    public final Set<String> resting = new HashSet<>();
    /** The names of the players who may fly. */
    public final Set<String> mayFly = new HashSet<>();
    /** The names of the players who are flying. */
    public final Set<String> flying = new HashSet<>();
    /** The names of the players in the air. */
    public final Set<String> airborne = new HashSet<>();
    /** The marker of each player, by name. */
    public final Map<String, Integer> markers = new HashMap<>();
    private final List<String> calls;

    /** @param calls where each lift and ground is written down */
    public FakeFlight(List<String> calls) {
        this.calls = calls;
    }

    @Override
    public boolean playing(Player player) {
        return !resting.contains(player.getName());
    }

    @Override
    public boolean mayFly(Player player) {
        return mayFly.contains(player.getName());
    }

    @Override
    public boolean flying(Player player) {
        return flying.contains(player.getName());
    }

    @Override
    public void lift(Player player) {
        calls.add("lift " + player.getName());
        mayFly.add(player.getName());
    }

    @Override
    public void ground(Player player) {
        calls.add("ground " + player.getName());
        flying.remove(player.getName());
        mayFly.remove(player.getName());
    }

    @Override
    public boolean airborne(Player player) {
        return airborne.contains(player.getName());
    }

    @Override
    public float fallen(Player player) {
        return 0;
    }

    @Override
    public Location place(Player player) {
        return new Location(null, 0, 64, 0);
    }

    @Override
    public boolean pvp(Player player) {
        return true;
    }

    @Override
    public int marker(Player player) {
        return markers.getOrDefault(player.getName(), FlightKeeper.NONE);
    }

    @Override
    public void mark(Player player, int marker) {
        if (marker == FlightKeeper.NONE) {
            markers.remove(player.getName());
        } else {
            markers.put(player.getName(), marker);
        }
    }
}
