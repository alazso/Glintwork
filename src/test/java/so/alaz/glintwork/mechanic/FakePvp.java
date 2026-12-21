package so.alaz.glintwork.mechanic;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;

/**
 * The server of the effects on the player a hit struck, for tests without a server. It answers for an entity by its
 * name: {@code victim} and {@code self} are players in survival mode with no screen open and nothing carried, and an
 * entity of any other name is no player, unless {@link #people} says otherwise. The current thread owns every entity
 * but those {@link #foreign} names, and a hit is neither blocked by a shield nor lethal unless {@link #blocked} or
 * {@link #lethal} says so.
 */
public final class FakePvp implements PvpServer {

    /** A player in survival mode with no screen open and nothing carried. */
    public static final Person SURVIVOR = new Person(true, false, GameMode.SURVIVAL, false, false);

    /** What each entity is, by name. */
    public final Map<String, Person> people = new HashMap<>(Map.of("victim", SURVIVOR, "self", SURVIVOR));
    /** The names of the entities another thread owns. */
    public final Set<String> foreign = new HashSet<>();
    /** Whether a shield blocked the hit. */
    public boolean blocked;
    /** Whether the hit takes the victim's last health. */
    public boolean lethal;

    @Override
    public boolean owned(LivingEntity entity) {
        return !foreign.contains(entity.getName());
    }

    @Override
    public Person person(LivingEntity entity) {
        return people.getOrDefault(entity.getName(), Person.NONE);
    }

    @Override
    public boolean shieldBlocked(Event event) {
        return blocked;
    }

    @Override
    public boolean lethal(Event event, LivingEntity victim) {
        return lethal;
    }
}
