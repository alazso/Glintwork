package so.alaz.glintwork.mechanic;

import java.time.Duration;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;

/**
 * What the effect {@value Summon#ID} reads from the server and does on it for the allies it calls. Every method runs
 * on the thread that owns the player who summons, the owner.
 */
public interface AllyServer {

    /** The most spots {@link #spots} gives. */
    int SPOTS = 8;

    /** Whether {@code owner} is in survival or adventure mode, the modes in which a player fights. */
    boolean fighting(Player owner);

    /** Whether the world of {@code owner} is on Peaceful difficulty. */
    boolean peaceful(Player owner);

    /** The chunk {@code owner} stands in. */
    Allies.ChunkKey chunk(Player owner);

    /**
     * The spots near {@code owner} where an ally of {@code profile} fits, {@value #SPOTS} at most. An ally at one of
     * them does not touch {@code owner}, and the calling thread owns each of them. Reads no chunk that is not loaded.
     *
     * @return the spots, in a list the caller may change
     */
    List<Location> spots(Player owner, AllyProfile profile);

    /**
     * Makes {@code mob}, which is not in the world yet, fit to be an ally of {@code owner}: it carries the mark of an
     * ally, is never saved, picks up nothing, and has lost the habits of its kind that an ally must not have.
     *
     * @param lifetime how long the ally will stay
     */
    void prepare(Mob mob, Player owner, Duration lifetime);

    /**
     * Sends {@code ally}, which is in the world, against {@code foe}, and has it removed once {@code lifetime} has
     * passed.
     */
    void fight(Mob ally, LivingEntity foe, Duration lifetime);
}
