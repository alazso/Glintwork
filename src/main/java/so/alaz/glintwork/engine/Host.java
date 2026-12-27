package so.alaz.glintwork.engine;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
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
     * How an entity a search found stands to the actor of an activation.
     *
     * @param kind what the entity is to the actor
     * @param kept whether someone keeps the entity: a mob with a custom name, on a leash, in a boat or a minecart, or
     *     converting into another mob, or a hostile mob that will not despawn. Never true for a player
     */
    record Standing(Kind kind, boolean kept) {

        /** What an entity is to the actor, the first of these that holds. */
        public enum Kind {
            /** An armor stand or a mannequin. */
            STATUE,
            /**
             * A tamed animal the actor owns, an ally a summon called for the actor, an entity that carries the actor
             * at any depth, or an entity that rides a mount carrying the actor.
             */
            OWN,
            /** A player. */
            PLAYER,
            /** A mob whose target is the actor. */
            ATTACKING,
            /** A hostile mob. */
            HOSTILE,
            /** Any other living entity, such as a villager, an animal, a golem or the pet of someone else. */
            OTHER
        }
    }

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
     * @return whether the effect of that type {@code target} has changed: false when the server or a plugin refused
     *     it, or when {@code target} already had it at least as strong and as long
     */
    boolean potion(LivingEntity target, String type, int amplifier, int ticks);

    /**
     * The ticks left of the potion effect {@code type} that {@code target} has at {@code amplifier} or higher: the
     * most of the effect it has and of the weaker ones that effect hides until it ends. {@link Integer#MAX_VALUE} for
     * an effect without end, and 0 when it has none.
     *
     * @param type the id of the effect type, such as {@code haste}
     * @param amplifier 0 for level one
     */
    int potionLeft(LivingEntity target, String type, int amplifier);

    /**
     * Whether {@code target} never takes the potion effect {@code type}, as the undead never take poison or
     * regeneration.
     *
     * @param type the id of the effect type, such as {@code poison}
     */
    boolean ignores(LivingEntity target, String type);

    /** Whether the potion effect {@code type}, such as {@code speed}, is one the server counts as beneficial. */
    boolean beneficial(String type);

    /** Removes the potion effects of {@code types} from {@code target}. */
    void cleanse(LivingEntity target, Collection<String> types);

    /**
     * Restores {@code amount} health, up to the maximum of {@code target}. A target that is dead or at full health is
     * left alone, and no event fires for it.
     *
     * @return the health restored, in half hearts: 0 when none was, such as when a plugin cancelled the healing
     */
    double heal(LivingEntity target, double amount);

    /**
     * Restores food and saturation. Does nothing for an entity that has no hunger.
     *
     * @return whether the food level or the saturation rose
     */
    boolean feed(LivingEntity target, int food, double saturation);

    /** Deals {@code amount} damage to {@code target} with {@code cause} as the attacker. */
    default void damage(LivingEntity target, double amount, LivingEntity cause) {
        damage(target, amount, cause, null);
    }

    /**
     * Deals {@code amount} damage to {@code target} with {@code cause} as the attacker, as a hit of {@code cause}
     * that came from {@code from}: the knockback points away from it.
     *
     * @param from where the damage comes from, or {@code null} for the position of {@code cause}
     */
    void damage(LivingEntity target, double amount, LivingEntity cause, @Nullable Location from);

    /** Sets {@code target} on fire for at least {@code ticks}. */
    void ignite(LivingEntity target, int ticks);

    /**
     * The ticks {@code target} burns for when a fire of {@code ticks} reaches it: {@code ticks} times its burning
     * time, which Fire Protection lowers, rounded up, as the server counts a fire it sets. 0 when it would not burn.
     */
    int burnTicks(LivingEntity target, int ticks);

    /** The ticks {@code target} is still on fire for; 0 or less when it is not burning. */
    int fireTicks(LivingEntity target);

    /** Whether {@code target} has Fire Resistance, so fire does not hurt it. */
    boolean fireResistant(LivingEntity target);

    /** Whether {@code target} is in water, rain, a bubble column or powder snow, which put out a fire at once. */
    boolean wet(LivingEntity target);

    /**
     * Whether {@code target} is in lava, or its bounding box reaches into a block space that a fire, soul fire, lava
     * or lava cauldron block takes up: those light a fire on it again at once. A space the box only touches on a face
     * does not count, and neither does one in a chunk that is not loaded or that the calling thread does not own.
     * Runs on the thread that owns {@code target}.
     */
    boolean inFire(LivingEntity target);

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

    /** Shows a lightning bolt at {@code place} that harms nothing, sets no fire and changes no mob. */
    void lightning(Location place);

    /**
     * Shows the particles and plays the sound of an explosion at {@code place}, with no explosion: nothing is
     * harmed, broken or moved.
     */
    void explosion(Location place);

    /** The middle of the bounding box of {@code entity}, a new location on each call. */
    Location middle(LivingEntity entity);

    /**
     * The living entities within {@code radius} blocks of {@code center}. Those the calling thread owns come first,
     * alive and nearest first; those another thread owns follow, in no order, unread except for the ownership test,
     * and may lie slightly beyond {@code radius}. Runs on the thread that owns {@code center}.
     */
    Collection<LivingEntity> near(LivingEntity center, double radius);

    /**
     * The living entities whose bounding box comes within {@code radius} blocks of {@code place}. Those the calling
     * thread owns come first, alive and nearest first by the nearest point of their box; those another thread owns
     * follow, in no order, unread except for the ownership test, and may lie beyond {@code radius}. Runs on the
     * thread that owns {@code place}.
     */
    Collection<LivingEntity> near(Location place, double radius);

    /**
     * How {@code found} stands to {@code actor}. Reads {@code found}, the entities it rides or carries, and only the
     * id of {@code actor}. Runs on the thread that owns {@code found}.
     */
    Standing standing(LivingEntity actor, LivingEntity found);

    /**
     * Whether a line from {@code from} to the middle or to the top of the bounding box of {@code to} passes through
     * no block that has a collision box; fluids and blocks without one, such as grass, do not count. False when a
     * chunk the line crosses is not loaded or another thread owns it, and when {@code to} is in another world.
     * Loads nothing. Runs on the thread that owns {@code from} and {@code to}.
     */
    boolean clear(Location from, LivingEntity to);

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
     * Whether {@code entity} stands for a non-player character, through the {@code NPC} metadata Citizens sets. Runs
     * on the thread that owns it.
     */
    boolean character(LivingEntity entity);

    /**
     * Whether {@code entity} is a player for whom the permission {@code node} is set to true, given or inherited.
     * Runs on the thread that owns it.
     */
    boolean permitted(LivingEntity entity, String node);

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

    /**
     * Whether {@code entity} crouches on its own feet: it holds the sneak key, is in the crouching pose and rides
     * nothing. Holding the key in water without sprinting is the crouching pose. Gliding, sprint-swimming, sleeping, a
     * riptide spin and creative flight are other poses, and a crouch that a low ceiling forces does not hold the key.
     */
    boolean crouching(LivingEntity entity);

    /** How far {@code entity} has fallen since it last stood on the ground, in blocks. */
    double fallDistance(LivingEntity entity);

    /** The food level of {@code entity}, 20 for a full food bar, or -1 for an entity that has no hunger. */
    int food(LivingEntity entity);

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

    /**
     * Whether the entity type {@code type}, an id such as {@code blaze}, is in one of the entity groups
     * {@code groups} in effect. Callable from any thread.
     */
    boolean entityIn(String type, Collection<String> groups);

    /**
     * The ids of the types of the entities that ride {@code entity}, and of those that ride them, at most 8 riders
     * deep and each before its own riders, such as {@code player} for a horse a player rides; empty when nothing
     * rides it. Runs on the thread that owns the entity.
     */
    List<String> riderTypes(LivingEntity entity);
}
