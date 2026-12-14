package so.alaz.glintwork.item;

import java.util.Objects;

/**
 * What an enchantment book holds.
 *
 * @param enchantment the id of the enchantment
 * @param level the level the book gives, 1 or more
 * @param success the percent of applications that put the enchantment on the item, 0 to 100
 * @param destroy the percent of applications that destroy, 0 to 100
 */
public record Book(String enchantment, int level, int success, int destroy) {

    /** The outcome of applying a book. */
    public enum Band {
        /** The enchantment goes on the item. */
        SUCCESS,
        /** The item, its protection or the enchantment is lost. */
        DESTROY,
        /** The book is used up and the item keeps what it has. */
        FAIL
    }

    /** Checks the ranges. */
    public Book {
        Objects.requireNonNull(enchantment, "enchantment");
        if (level < 1 || success < 0 || success > 100 || destroy < 0 || destroy > 100) {
            throw new IllegalArgumentException("A book needs a level of 1 or more and percents from 0 to 100.");
        }
    }

    /**
     * The outcome for one roll. The range 0 to 100 is cut into three bands that never overlap: a roll under
     * {@code success} succeeds, a roll from there up to {@code success + destroy} destroys, and every other roll
     * fails. The destroy band ends at 100, so a book with 90 success and 30 destroy destroys on 10 of 100 rolls.
     *
     * @param roll a number from 0 inclusive to 100 exclusive
     */
    public Band band(double roll) {
        if (roll < success) {
            return Band.SUCCESS;
        }
        return roll < success + destroy ? Band.DESTROY : Band.FAIL;
    }
}
