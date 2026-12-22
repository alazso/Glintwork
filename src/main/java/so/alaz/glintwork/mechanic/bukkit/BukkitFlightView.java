package so.alaz.glintwork.mechanic.bukkit;

import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import so.alaz.glintwork.mechanic.FlightView;

/**
 * Shows above the hotbar why the flight Glintwork gave a player ends: the lines {@value #WARNING}, {@value #ENDED} and
 * {@value #LEFT} of the language file. An empty line shows nothing.
 */
public final class BukkitFlightView implements FlightView {

    /** The key of the line that warns that an enemy is near, with {@code <seconds>} until the flight ends. */
    public static final String WARNING = "movement.flight.warning";
    /** The key of the line that says the flight ended because an enemy is near. */
    public static final String ENDED = "movement.flight.ended";
    /** The key of the line that says the flight ended because the player may not fly where it is. */
    public static final String LEFT = "movement.flight.left";

    private final BukkitRageView.Lines lines;

    /** @param lines gives the lines of the language file */
    public BukkitFlightView(BukkitRageView.Lines lines) {
        this.lines = lines;
    }

    @Override
    public void warned(Player player, long seconds) {
        show(player, WARNING, Map.of("seconds", Long.toString(seconds)));
    }

    @Override
    public void ended(Player player) {
        show(player, ENDED, Map.of());
    }

    @Override
    public void left(Player player) {
        show(player, LEFT, Map.of());
    }

    private void show(Player player, String key, Map<String, String> tags) {
        Component line = lines.line(player, key, tags);
        if (line != null) {
            player.sendActionBar(line);
        }
    }
}
