package so.alaz.glintwork.ce;

import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.item.Book;

/**
 * An item CrazyEnchantments uses up: a book, a dust, a scroll, a crystal or a bottle.
 *
 * @param kind what the item is
 * @param name the enchantment key of a book, the config name of a dust or scroll, the category of a lost book,
 *     the stored amount of a bottle, or nothing
 * @param value the level of a book, the percent of a dust, the points of a bottle, or 0
 * @param first the success percent of a book, the lowest percent of a dust, or 0
 * @param second the destroy percent of a book, the highest percent of a dust, or 0
 */
public record CeToken(Kind kind, String name, int value, int first, int second) {

    /** What a token is. */
    public enum Kind {
        /** An enchantment book. */
        BOOK,
        /** Success, destroy or mystery dust. */
        DUST,
        /** A black, white or transmog scroll. */
        SCROLL,
        /** A lost book of a category. */
        LOST_BOOK,
        /** A scrambler. */
        SCRAMBLER,
        /** A protection crystal. */
        PROTECTION_CRYSTAL,
        /** A slot crystal. */
        SLOT_CRYSTAL,
        /** A bottle of experience from the tinkerer. */
        EXPERIENCE_BOTTLE
    }

    /** A token that holds a name and no numbers. */
    static CeToken of(Kind kind, String name) {
        return new CeToken(kind, name, 0, 0, 0);
    }

    /**
     * One sentence that says what the item is.
     *
     * @param read for a book, the book Glintwork reads from the item, whose rates the sentence names where they
     *     differ from the stored ones; {@code null} for a book Glintwork does not read and for any other token
     */
    public String describe(@Nullable Book read) {
        String what = switch (kind) {
            case BOOK -> "book of " + name + " at level " + value + " (" + first + " percent success, " + second
                + " percent destroy if it fails" + counted(read) + ")";
            case DUST -> "dust " + name + " at " + value + " percent";
            case SCROLL -> "scroll " + name;
            case LOST_BOOK -> "lost book of the category " + name;
            case SCRAMBLER -> "scrambler";
            case PROTECTION_CRYSTAL -> "protection crystal";
            case SLOT_CRYSTAL -> "slot crystal";
            case EXPERIENCE_BOTTLE -> "experience bottle of " + value + " points";
        };
        return "The item is a CrazyEnchantments " + what + ".";
    }

    private String counted(@Nullable Book read) {
        return read == null || read.success() == first && read.destroy() == second ? ""
            : ", counted as " + read.success() + " and " + read.destroy();
    }
}
