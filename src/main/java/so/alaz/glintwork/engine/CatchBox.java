package so.alaz.glintwork.engine;

import java.util.Objects;

/**
 * The item a reel caught from the water, before the server adds it to the world, and whether the effects of the reel
 * ask that it come up as two. The trigger grows the item after every effect ran. Not thread-safe: it belongs to the
 * thread of its event.
 */
public final class CatchBox {

    private final String type;
    private final int amount;
    private final int most;
    private final boolean plain;
    private boolean asked;

    /**
     * @param type the id of the item type, such as {@code cod}
     * @param amount the size of the caught stack
     * @param most the largest stack the item type makes
     * @param plain whether the stack carries no data: no name, enchantments or plugin marks
     */
    public CatchBox(String type, int amount, int most, boolean plain) {
        this.type = Objects.requireNonNull(type, "type");
        this.amount = amount;
        this.most = most;
        this.plain = plain;
    }

    /** The id of the item type, such as {@code cod}. */
    public String type() {
        return type;
    }

    /** The size of the caught stack. */
    public int amount() {
        return amount;
    }

    /** Whether the stack carries no data: no name, enchantments or plugin marks. */
    public boolean plain() {
        return plain;
    }

    /** Whether the stack is as large as its item type makes one. */
    public boolean full() {
        return amount >= most;
    }

    /** The size the stack comes up with as two: twice its size, at most a full stack. */
    public int doubled() {
        return (int) Math.min(most, 2L * amount);
    }

    /** Asks that the item come up as two. */
    public void ask() {
        asked = true;
    }

    /** Whether an effect asked that the item come up as two. */
    public boolean asked() {
        return asked;
    }
}
