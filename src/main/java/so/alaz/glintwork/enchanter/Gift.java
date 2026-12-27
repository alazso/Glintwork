package so.alaz.glintwork.enchanter;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.item.Book;

/**
 * What a passed roll of a vanilla source gives.
 *
 * @param kind what it is
 * @param category the id of the category it was drawn from
 * @param book for a {@link Kind#BOOK} its enchantment, level and percents; for an {@link Kind#ENCHANTMENT} its
 *     enchantment and level, with 100 success and 0 destroy; {@code null} for a {@link Kind#LOST_BOOK}
 */
public record Gift(Kind kind, String category, @Nullable Book book) {

    /** What a gift is. */
    public enum Kind {
        /** One enchantment written on the item at hand. */
        ENCHANTMENT,
        /** An enchantment book. */
        BOOK,
        /** A lost book of the category. */
        LOST_BOOK
    }

    /**
     * Checks that {@code book} is {@code null} for a {@link Kind#LOST_BOOK} and only then.
     *
     * @throws IllegalArgumentException when it is not
     */
    public Gift {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(category, "category");
        if ((book == null) != (kind == Kind.LOST_BOOK)) {
            throw new IllegalArgumentException("A lost book has no book and every other gift has one: " + kind);
        }
    }
}
