package so.alaz.glintwork.mechanic;

import org.bukkit.Location;
import org.bukkit.entity.Player;

/** What the flight keeper reads and changes on a player. Each method runs on the thread that owns the player. */
public interface FlightServer {

    /** Whether {@code player} is in survival or adventure. */
    boolean playing(Player player);

    /** Whether {@code player} may fly now, whatever let it. */
    boolean mayFly(Player player);

    /** Whether {@code player} is flying now. */
    boolean flying(Player player);

    /** Lets {@code player} fly. */
    void lift(Player player);

    /** Ends the flight of {@code player} and takes away its leave to fly. */
    void ground(Player player);

    /** Whether {@code player} is in the air: not on the ground, in water or lava, climbing or riding. */
    boolean airborne(Player player);

    /** How far {@code player} has fallen since it last landed, in blocks. */
    float fallen(Player player);

    /** Where {@code player} is. */
    Location place(Player player);

    /** Whether players may hurt each other in the world of {@code player}. */
    boolean pvp(Player player);

    /**
     * The flight marker saved with {@code player}: {@link FlightKeeper#NONE}, {@link FlightKeeper#GRANTED} or
     * {@link FlightKeeper#CUSHION}. Any other saved value reads as {@link FlightKeeper#NONE}.
     */
    int marker(Player player);

    /** Saves {@code marker} with {@code player}; {@link FlightKeeper#NONE} removes it. */
    void mark(Player player, int marker);
}
