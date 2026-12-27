package so.alaz.glintwork.engine;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;

/** The values the built-in triggers put on an activation. */
public final class Keys {

    /** The event the trigger came from. */
    public static final ContextKey<Event> EVENT = ContextKey.of("event");
    /** The entity the actor hit, killed or shot. */
    public static final ContextKey<LivingEntity> VICTIM = ContextKey.of("victim");
    /** The living entity that damaged the actor: the shooter for a projectile. */
    public static final ContextKey<LivingEntity> ATTACKER = ContextKey.of("attacker");
    /**
     * The entity type of the victim, such as {@code zombie}, as {@link Host#type} gives it, read on the thread that
     * owns the victim. Set when the victim may be in a part of the world the thread of the activation does not run.
     */
    public static final ContextKey<String> VICTIM_TYPE = ContextKey.of("victim-type");
    /**
     * The entity type of the attacker, such as {@code player}, as {@link Host#type} gives it. Set when the trigger has
     * an attacker whose entity the thread of the activation may not reach, so it may be set without
     * {@link #ATTACKER}.
     */
    public static final ContextKey<String> ATTACKER_TYPE = ContextKey.of("attacker-type");
    /** The entity that dealt the damage itself, such as the arrow. */
    public static final ContextKey<Entity> DAMAGER = ContextKey.of("damager");
    /** The damage of the event, which effects may change. */
    public static final ContextKey<DamageBox> DAMAGE = ContextKey.of("damage");
    /** The share of the damage that reaches the health of the victim after armor and the like, from 0 to 1. */
    public static final ContextKey<Double> FINAL_SHARE = ContextKey.of("final-share");
    /** The cause of the damage in lower case, such as {@code fall}. */
    public static final ContextKey<String> CAUSE = ContextKey.of("cause");
    /** The projectile launched or the one that hit. */
    public static final ContextKey<Projectile> PROJECTILE = ContextKey.of("projectile");
    /** The block broken, clicked or hit. */
    public static final ContextKey<Block> BLOCK = ContextKey.of("block");
    /** The items a broken block dropped. */
    public static final ContextKey<List<Item>> DROPS = ContextKey.of("drops");
    /** The id of the type a broken block had before it broke, such as {@code iron_ore}. */
    public static final ContextKey<String> BROKEN = ContextKey.of("broken");
    /** The drop transforms the effects of one block drop ask for. */
    public static final ContextKey<DropBox> DROP_BOX = ContextKey.of("drop-box");
    /** Whether the hit of {@code block_damage} breaks the block at once, which its effects may ask for. */
    public static final ContextKey<DigBox> DIG = ContextKey.of("dig");
    /**
     * The item a reel caught from the water, set only on a fish activation of such a catch, while the item is not in
     * the world yet; double_catch asks through it that the item come up as two.
     */
    public static final ContextKey<CatchBox> CATCH = ContextKey.of("catch");
    /**
     * The head and XP the effects of one kill ask of the death. Set only while the thread of the death runs the
     * kill, so a kill that runs on the thread of the killer after the death has none.
     */
    public static final ContextKey<DeathBox> DEATH = ContextKey.of("death");
    /** Whether the state the trigger reports was entered ({@code true}) or left: sneaking, an item put on. */
    public static final ContextKey<Boolean> ENTERED = ContextKey.of("entered");
    /**
     * The face of the mined block the player was digging, of the block the item was used on or of the block a
     * projectile landed on, one of the six.
     */
    public static final ContextKey<BlockFace> FACE = ContextKey.of("face");
    /** The shot of the projectile launched or the one that hit, as captured at its launch. */
    public static final ContextKey<Shot> SHOT = ContextKey.of("shot");
    /** The turns the projectile of {@link #SHOT} took, which the {@code per} option of its trigger reads and takes. */
    public static final ContextKey<ProjectileTurns> TURNS = ContextKey.of("turns");
    /**
     * The place where the trigger happened: where the projectile was when it struck an entity or landed on a block,
     * or the middle of the entity a melee hit struck. Each activation gets its own copy.
     */
    public static final ContextKey<Location> PLACE = ContextKey.of("place");
    /**
     * The items that take part in the trigger, each with its slot, in the order {@link Pipeline#fire} was given them.
     * Set on every activation of {@link Pipeline#fire}, before its conditions are tested.
     */
    public static final ContextKey<List<Held>> HELD = ContextKey.of("held");
    /** How the wearer moved since the check before, set by the {@code interval} trigger. */
    public static final ContextKey<MotionCheck> MOTION = ContextKey.of("motion");

    private Keys() {
    }
}
