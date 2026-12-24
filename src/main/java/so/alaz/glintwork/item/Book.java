package so.alaz.glintwork.item;

import java.util.Objects;

/**
 * What an enchantment book holds.
 *
 * @param enchantment the id of the enchantment
 * @param level the level the book gives, 1 or more
 * @param success the percent of applications that put the enchantment on the item, 0 to 100
 * @param destroy the percent of the applications that fail that destroy, 0 to 100
 */
public record Book(String enchantment, int level, int success, int destroy) {

    /** The outcome of applying a book. */
    public enum Band {
        /** The enchantment goes on the item. */
        SUCCESS,
        /** The book failed and the fail destroys: the item, its protection or the enchantment is lost. */
        DESTROY,
        /** The book failed without destroying and is used up. */
        FAIL
    }

    /** Checks the ranges. */
    public Book {
        Objects.requireNonNull(enchantment, "enchantment");
        if (level < 1 || success < 0 || success > 100 || destroy < 0 || destroy > 100) {
            throw new IllegalArgumentException("A book needs a level of 1 or more and percents from 0 to 100.");
        }
    }

    /** A book of {@code enchantment} at {@code level} with 100 success and 0 destroy. */
    public static Book sure(String enchantment, int level) {
        return new Book(enchantment, level, 100, 0);
    }

    /**
     * The outcome for one roll, with the odds of rolling success first and destroy only for a book that fails: a
     * roll under {@code success} succeeds, the rolls from {@code success} up to 100 fail, and the first
     * {@code destroy} percent of those destroy. A book with 90 success and 10 destroy succeeds on 90 of 100 rolls,
     * destroys on 1 and fails on 9.
     *
     * @param roll a number from 0 inclusive to 100 exclusive
     */
    public Band band(double roll) {
        if (roll < success) {
            return Band.SUCCESS;
        }
        return roll < success + destroy * (100 - success) / 100.0 ? Band.DESTROY : Band.FAIL;
    }
}
