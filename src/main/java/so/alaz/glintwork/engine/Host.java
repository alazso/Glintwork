package so.alaz.glintwork.engine;

import java.util.Collection;
import java.util.Map;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Slot;

/**
 * What the built-in effects do to the server and what the built-in conditions read from it. Every method runs on
 * the thread that owns the entities of the activation.
 */
public interface Host {

    /**
     * Whether the calling thread may read and change {@code entity}. On a server with one main thread that holds
     * for every entity. Callable from any thread.
     */
    boolean owned(LivingEntity entity);

    /**
     * Gives {@code target} a potion effect.
     *
     * @param type the id of the effect type, such as {@code poison}
     * @param amplifier 0 for level one
     * @param ticks how long it lasts
     */
    void potion(LivingEntity target, String type, int amplifier, int ticks);

    /** Whether the potion effect {@code type}, such as {@code speed}, is one the server counts as beneficial. */
    boolean beneficial(String type);

    /** Removes the potion effects of {@code types} from {@code target}. */
    void cleanse(LivingEntity target, Collection<String> types);

    /** Restores {@code amount} health, up to the maximum of {@code target}. */
    void heal(LivingEntity target, double amount);

    /** Restores food and saturation. Does nothing for an entity that has no hunger. */
    void feed(LivingEntity target, int food, double saturation);

    /** Deals {@code amount} damage to {@code target} with {@code cause} as the attacker. */
    void damage(LivingEntity target, double amount, LivingEntity cause);

    /** Sets {@code target} on fire for at least {@code ticks}. */
    void ignite(LivingEntity target, int ticks);

    /** Puts out {@code target}. */
    void extinguish(LivingEntity target);

    /**
     * Moves {@code target}.
     *
     * @param from the entity the horizontal part points away from, or {@code null} for no horizontal part
     * @param away the horizontal speed away from {@code from}; a negative value points toward it
     * @param up the vertical speed
     */
    void knock(LivingEntity target, @Nullable LivingEntity from, double away, double up);

    /** Shows a lightning bolt at {@code target} that harms nothing. */
    void lightning(LivingEntity target);

    /**
     * The living entities within {@code radius} blocks of {@code center}. Those the calling thread owns come first,
     * alive and nearest first; those another thread owns follow, in no order, unread except for the ownership test,
     * and may lie slightly beyond {@code radius}. Runs on the thread that owns {@code center}.
     */
    Collection<LivingEntity> near(LivingEntity center, double radius);

    /** Whether {@code entity} is a player in spectator mode. Runs on the thread that owns it. */
    boolean spectating(LivingEntity entity);

    /**
     * Whether {@code viewer} is a player that cannot see {@code entity}, as a vanish plugin hides one. False when
     * {@code viewer} is not a player. Runs on the thread that owns both.
     */
    boolean hidden(LivingEntity viewer, LivingEntity entity);

    /**
     * Whether {@code entity} is a player that a vanish plugin marks as vanished, through the {@code vanished}
     * metadata EssentialsX, SuperVanish and PremiumVanish set. Runs on the thread that owns it.
     */
    boolean vanished(LivingEntity entity);

    /**
     * Shows {@code text} to {@code target}.
     *
     * @param text MiniMessage text
     * @param actionBar whether it goes above the hotbar instead of into the chat
     * @param placeholders the tags of the text and what each stands for
     */
    void message(LivingEntity target, String text, boolean actionBar, Map<String, String> placeholders);

    /** Plays the sound {@code sound} at {@code target}. */
    void sound(LivingEntity target, String sound, double volume, double pitch);

    /** Shows {@code count} particles of {@code particle} at {@code target}. */
    void particle(LivingEntity target, String particle, int count);

    /** The health of {@code entity}, in half hearts. */
    double health(LivingEntity entity);

    /** The health of {@code entity} as a percentage of its maximum. */
    double healthPercent(LivingEntity entity);

    /** Whether {@code entity} sneaks. */
    boolean sneaking(LivingEntity entity);

    /** The id of the type of {@code entity}, such as {@code zombie} or {@code player}. */
    String type(LivingEntity entity);

    /** The name of the world {@code entity} is in. */
    String world(LivingEntity entity);

    /** Whether the item {@code entity} has in {@code slot} belongs to one of {@code groups}. */
    boolean holds(LivingEntity entity, Slot slot, Collection<String> groups);

    /**
     * Whether the item type {@code type}, a key such as {@code minecraft:bow}, is in one of the item groups
     * {@code groups} in effect; false for a key that does not parse. Callable from any thread.
     */
    boolean itemIn(String type, Collection<String> groups);

    /**
     * Whether the type of {@code block} is in one of the block groups {@code groups} in effect; false for an id that
     * no longer resolves. Runs on the thread that owns the block.
     */
    boolean blockIn(Block block, Collection<String> groups);

    /**
     * Whether the block type {@code type}, an id such as {@code iron_ore}, is in one of the block groups
     * {@code groups} in effect. Callable from any thread.
     */
    boolean typeIn(String type, Collection<String> groups);
}
