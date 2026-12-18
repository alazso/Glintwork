package so.alaz.glintwork.engine;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * The drop transforms one block drop asks for, filled by the effects of its enchantments and applied after all of
 * them ran. Not thread-safe: it belongs to the thread of its event.
 */
public final class DropBox {

    /** Why a block's drops were left as they were. */
    public enum Left {
        /** The block held loose items, such as a filled chest. */
        HELD_ITEMS,
        /** The tool in the main hand has Silk Touch. */
        SILK_TOUCH,
        /** Another thread owns the player. */
        OTHER_THREAD,
        /** The player left the server or died before the drops fell. */
        PLAYER_GONE
    }

    private final String broken;
    private final boolean heldItems;
    private final boolean silkTouch;
    private final boolean owned;
    private final boolean present;
    private final Set<Left> left = EnumSet.noneOf(Left.class);
    private boolean smelts;
    private int bonus;
    private boolean picksUp;

    /**
     * @param broken the id of the type the block had before it broke
     * @param heldItems whether the block held loose items, such as a filled chest
     * @param silkTouch whether the tool in the main hand has Silk Touch
     * @param owned whether the thread of the event owns the player
     * @param present whether the player is online and alive
     */
    public DropBox(String broken, boolean heldItems, boolean silkTouch, boolean owned, boolean present) {
        this.broken = Objects.requireNonNull(broken, "broken");
        this.heldItems = heldItems;
        this.silkTouch = silkTouch;
        this.owned = owned;
        this.present = present;
    }

    /** The id of the type the block had before it broke. */
    public String broken() {
        return broken;
    }

    /** Whether the block held loose items, such as a filled chest. */
    public boolean heldItems() {
        return heldItems;
    }

    /** Whether the tool in the main hand has Silk Touch. */
    public boolean silkTouch() {
        return silkTouch;
    }

    /** Whether the thread of the event owns the player. */
    public boolean owned() {
        return owned;
    }

    /** Whether the player is online and alive. */
    public boolean present() {
        return present;
    }

    /** Asks for the drops to be smelted, with {@code bonus} more items of the result; a negative bonus counts as 0. */
    public void smelt(int bonus) {
        smelts = true;
        this.bonus = (int) Math.min(Integer.MAX_VALUE, (long) this.bonus + Math.max(0, bonus));
    }

    /** Asks for the drops to go into the inventory. */
    public void pickup() {
        picksUp = true;
    }

    /** Records that a transform was not asked for because of {@code reason}. */
    public void left(Left reason) {
        left.add(Objects.requireNonNull(reason, "reason"));
    }

    /** Whether smelting was asked for. */
    public boolean smelts() {
        return smelts;
    }

    /** The bonus items asked for, summed over every request. */
    public int bonus() {
        return bonus;
    }

    /** Whether the drops are to go into the inventory. */
    public boolean picksUp() {
        return picksUp;
    }

    /** The reasons a transform was not asked for, each once. */
    public Set<Left> left() {
        return Collections.unmodifiableSet(left);
    }

    /** Whether any transform was asked for. */
    public boolean requested() {
        return smelts || picksUp;
    }
}
