package so.alaz.glintwork.mechanic;

import org.bukkit.entity.LivingEntity;
import so.alaz.glintwork.definition.Slot;

/**
 * What the effect {@value Repair#ID} and the condition {@value Repair#REPAIRABLE} read from the server and write to
 * it. Every method runs on the thread that owns the entity it is given; {@link #repairs} is false for any other.
 */
public interface RepairServer {

    /**
     * Whether the items of {@code actor} may be repaired: it is a connected player in survival or adventure mode who
     * is not dead, and the current thread owns it.
     */
    boolean repairs(LivingEntity actor);

    /**
     * The durability the item {@code actor} has in {@code slot} has lost, read from the slot as it is now: 0 for an
     * item that is unbreakable or has no durability, and -1 when the slot holds no item on which the active
     * enchantment {@code id} counts in that slot.
     */
    int wear(LivingEntity actor, Slot slot, String id);

    /**
     * Gives back up to {@code points} durability to the item {@code actor} has in {@code slot}, never past full, only
     * when that item still carries the active enchantment {@code id}, counting in that slot, and can regain
     * durability. It writes the damage of the stack in the slot in place, never putting a stack or a copy into the
     * slot.
     *
     * @return the durability given back, 0 when nothing was
     */
    int repair(LivingEntity actor, Slot slot, String id, int points);
}
