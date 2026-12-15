package so.alaz.glintwork.item;

import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * What a dust holds.
 *
 * @param kind what the dust does
 * @param percent how far a success dust raises the success percent of a book and a destroy dust lowers its
 *     destroy percent, or the highest percent of the dust a mystery dust becomes, 1 to 100. A failed dust has 0
 */
public record Dust(Kind kind, int percent) {

    /** What a dust does. */
    public enum Kind {
        /** Raises the success percent of a book. */
        SUCCESS,
        /** Lowers the destroy percent of a book. */
        DESTROY,
        /** Becomes a success, destroy or failed dust on a right click. */
        MYSTERY,
        /** Does nothing. */
        FAILED;

        /** The name of the kind in item data, commands and the language file, in lower case. */
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The kind with the id {@code id}, or empty. */
        public static Optional<Kind> of(String id) {
            return Arrays.stream(values()).filter(kind -> kind.id().equals(id)).findFirst();
        }
    }

    /** The one failed dust. */
    public static final Dust FAILED = new Dust(Kind.FAILED, 0);

    /**
     * Checks the percent.
     *
     * @throws IllegalArgumentException when a failed dust has a percent other than 0 or another dust has one
     *     outside 1 to 100
     */
    public Dust {
        Objects.requireNonNull(kind, "kind");
        if (kind == Kind.FAILED ? percent != 0 : percent < 1 || percent > 100) {
            throw new IllegalArgumentException("A failed dust has no percent and every other dust one from 1 to 100.");
        }
    }

    /**
     * The dust of {@code kind} with {@code percent}, or empty when the kind cannot hold the percent. A failed dust
     * holds any percent as none.
     */
    public static Optional<Dust> of(Kind kind, int percent) {
        if (kind == Kind.FAILED) {
            return Optional.of(FAILED);
        }
        return percent < 1 || percent > 100 ? Optional.empty() : Optional.of(new Dust(kind, percent));
    }
}
