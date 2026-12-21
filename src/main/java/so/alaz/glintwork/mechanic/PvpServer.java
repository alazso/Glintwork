package so.alaz.glintwork.mechanic;

import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;

/**
 * What the effects on the player a hit struck read from the server. Every method runs on the thread that owns the
 * entities it is given, except {@link #owned}, which may be asked of any entity.
 */
public interface PvpServer {

    /**
     * What an entity is, as the effects on the player a hit struck see it.
     *
     * @param player whether it is a player
     * @param character whether it is a player a plugin made to stand for a non-player character, such as a Citizens
     *     NPC
     * @param mode its game mode, {@code null} for an entity that is no player
     * @param viewing whether it has a container open: any screen but its own inventory
     * @param carrying whether it holds an item on the cursor or in the crafting grid of its own inventory, which the
     *     server gives back to its inventory, or drops, when the screen closes
     */
    record Person(boolean player, boolean character, @Nullable GameMode mode, boolean viewing, boolean carrying) {

        /** What every entity that is no player is. */
        public static final Person NONE = new Person(false, false, null, false, false);
    }

    /** Whether the current thread owns {@code entity}. */
    boolean owned(LivingEntity entity);

    /** What {@code entity} is. */
    Person person(LivingEntity entity);

    /** Whether {@code event} is a hit whose damage a shield blocked. */
    boolean shieldBlocked(Event event);

    /**
     * Whether {@code event} is a hit whose damage, after armor and absorption, takes the last health of
     * {@code victim}.
     */
    boolean lethal(Event event, LivingEntity victim);
}
