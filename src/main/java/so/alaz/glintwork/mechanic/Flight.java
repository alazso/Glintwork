package so.alaz.glintwork.mechanic;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.bukkit.entity.Player;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Protection;
import so.alaz.taffy.platform.WorldMatcher;

/**
 * The effect {@value #ID}: lets a player in survival or adventure fly in the worlds and regions of its options, and
 * ends that flight outside them or when an enemy comes near, as {@link FlightKeeper} keeps it. It acts only under
 * {@code interval}, which runs it once a second, and a trigger that holds it takes no conditions, chance or cooldown,
 * so each check runs.
 */
public final class Flight implements Effect {

    /** The id definition files use. */
    public static final String ID = "flight";
    /** The permission that keeps a player out of the enemy rule, where it is set. */
    public static final String BYPASS = "glintwork.bypass.wings";
    /** The most blocks {@code enemy-radius} takes. */
    public static final int MOST_ENEMY_RADIUS = 64;
    /** The {@code enemy-radius} of an effect that sets none. */
    public static final int ENEMY_RADIUS_DEFAULT = 25;

    static final Option<List<String>> WORLDS = Option.optional("worlds", OptionTypes.texts(), List.of(),
        "The worlds where the wearer may fly, by name; * stands for any run of characters, so * is every world.");
    static final Option<List<String>> REGIONS = Option.optional("regions", OptionTypes.texts(), List.of(),
        "The regions where the wearer may fly, by id, or as <world>:<id> for the region of one world.");
    static final Option<Integer> ENEMY_RADIUS = Option.optional("enemy-radius",
        OptionTypes.integer(0, MOST_ENEMY_RADIUS), ENEMY_RADIUS_DEFAULT,
        "How far from the wearer, in blocks, another player who is not a friend ends the flight; 0 turns the rule"
            + " off.");
    static final Option<Duration> WARNING = Option.optional("warning",
        OptionTypes.duration(Duration.ZERO, Duration.ofSeconds(30)), Duration.ofSeconds(3),
        "The time from the warning that an enemy is near to the end of the flight; 0s ends it at once.");
    private static final OptionSchema SCHEMA = OptionSchema.of(WORLDS, REGIONS, ENEMY_RADIUS, WARNING);

    private final FlightKeeper keeper;

    /** @param keeper keeps the flight it gives */
    Flight(FlightKeeper keeper) {
        this.keeper = keeper;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String description() {
        return "Lets a player in survival or adventure fly in the worlds and regions listed, and ends that flight"
            + " outside them, or when another player who is not a friend is within enemy-radius blocks in clear"
            + " sight, after the warning when the player is flying. Flight that a game mode or another plugin gives is"
            + " never taken away. When the flight ends in the air, the fall damage of the landing is cancelled, except"
            + " for a player who was not flying when it left the area. A flying player cannot fly out of the area. It"
            + " acts only under the trigger interval, with no conditions, chance or cooldown.";
    }

    @Override
    public OptionSchema options() {
        return SCHEMA;
    }

    @Override
    public Set<String> triggers() {
        return Set.of(BuiltInTriggers.INTERVAL);
    }

    @Override
    public boolean onGenerated() {
        return false;
    }

    @Override
    public boolean everyTime() {
        return true;
    }

    @Override
    public void apply(Activation activation, Options options) {
        if (!(activation.actor() instanceof Player player)) {
            activation.unchanged("Only a player flies.");
            return;
        }
        List<String> worlds = options.get(WORLDS);
        Protection.FlightArea area = new Protection.FlightArea(worlds.isEmpty() ? null : WorldMatcher.of(worlds),
            options.get(REGIONS));
        keeper.check(activation, player, area, options.get(ENEMY_RADIUS), options.get(WARNING));
    }
}
