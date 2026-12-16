package so.alaz.glintwork.hook;

import java.util.List;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * One token a click puts on an item, for the click tests: the stack on the cursor, the stack it is clicked on, and
 * what a click that uses it makes of them. Each entry of {@link #all} runs through every press, screen, target and
 * layout of {@link TokenClickConservationTest}, every interruption of {@link TokenMidActionTest} when it is used in
 * an exchange, and every menu of {@link MenuConservationTest}. A refused entry is a token that is never used on its
 * item. A later token adds itself as one more entry, with its listener added to {@link Rig}.
 *
 * @param name the name in the report of a test
 * @param cursor the stack on the cursor
 * @param target the stack the cursor is clicked on
 * @param result what the target becomes, or {@code null} when it is used up
 * @param gives what the click gives besides, to the storage slots, or {@code null}
 * @param used how many of the stack on the cursor the click uses
 * @param anywhere whether the token is used on an item in any inventory, and not only in the player's own
 * @param inClick whether the change is made in the click event itself, and not in an exchange
 * @param refused whether the token is never used on the target
 * @param setUp prepares the rig, such as the roll of a book
 */
record TokenCase(String name, String cursor, String target, @Nullable String result, @Nullable String gives,
                 int used, boolean anywhere, boolean inClick, boolean refused, Consumer<Rig> setUp) {

    private static final String GEAR = "sword";
    private static final String WORN = "helmet";

    /** What a click that uses the token moves. */
    Ledger.Outcome applied() {
        Ledger.Outcome outcome = Ledger.Outcome.none().takes(Ledger.name(cursor) + "*" + used).takes(target);
        if (result != null) {
            outcome.gives(result);
        }
        if (gives != null) {
            outcome.gives(gives);
        }
        return outcome;
    }

    /** What the click takes from the cursor of the player who clicked. */
    Ledger.Outcome spent() {
        Ledger.Outcome outcome = Ledger.Outcome.none().takes(Ledger.name(cursor) + "*" + used);
        if (gives != null) {
            outcome.gives(gives);
        }
        return outcome;
    }

    /** What the click makes of the item it is used on. */
    Ledger.Outcome changed() {
        Ledger.Outcome outcome = Ledger.Outcome.none().takes(target);
        if (result != null) {
            outcome.gives(result);
        }
        return outcome;
    }

    /** The same token on the piece of armor a gear target is, worn in the helmet slot. */
    TokenCase worn() {
        return new TokenCase(name, cursor, wear(target), result == null ? null : wear(result), gives, used, anywhere,
            inClick, refused, setUp);
    }

    private static String wear(String item) {
        return item.startsWith(GEAR) ? WORN + item.substring(GEAR.length()) : item;
    }

    /** Every token used by a click, each on an item it changes, and every token a click refuses on its item. */
    static List<TokenCase> all() {
        return List.of(
            exchange("success-dust", "dust_success_25*3", "book_viper_3_40_25*1", "book_viper_3_65_25*1", null),
            exchange("destroy-dust", "dust_destroy_10*1", "book_viper_3_40_25*1", "book_viper_3_40_15*1", null),
            exchange("white-scroll", "scroll_white*2", "sword+viper:3*1", "sword+viper:3+white*1", null),
            exchange("black-scroll", "scroll_black*1", "sword+rekt:1+viper:3*1", "sword+rekt:1*1",
                "book_viper_3_70_20*1"),
            exchange("transmog-scroll", "scroll_transmog*1", "sword+viper:3*1", "sword+viper:3+arranged*1", null),
            exchange("scrambler", "scrambler*2", "book_viper_3_40_25*1", "book_viper_3_70_25*1", null),
            book("book-added", "book_viper_3_100_0*1", "sword*1", "sword+viper:3*1"),
            book("book-destroyed", "book_viper_3_0_100*1", "sword*1", null),
            book("book-protected", "book_viper_3_0_100*1", "sword+white*1", "sword*1"),
            exchange("slot-crystal", "slot_crystal*2", "sword+viper:3*1", "sword+viper:3+slots=1*1", null),
            exchange("ce-slot-crystal", "ce_slot_crystal*2", "sword+viper:3*1", "sword+viper:3+slots=1*1", null),
            exchange("protection-crystal", "protection_crystal*2", "sword+viper:3*1", "sword+viper:3+crystal*1",
                null),
            exchange("ce-protection-crystal", "ce_protection_crystal*2", "sword+viper:3*1",
                "sword+viper:3+crystal*1", null),
            refused("failed-dust-on-book", "dust_failed*1", "book_viper_3_40_25*1"),
            refused("mystery-dust-on-book", "dust_mystery_50*1", "book_viper_3_40_25*1"),
            refused("lost-book-on-gear", "lost_rare*1", "sword+viper:3*1"),
            refused("mystery-dust-on-gear", "dust_mystery_50*1", "sword+viper:3*1"),
            refused("slot-crystal-on-book", "slot_crystal*1", "book_viper_3_40_25*1"),
            refused("ce-slot-crystal-on-book", "ce_slot_crystal*1", "book_viper_3_40_25*1"),
            refused("protection-crystal-on-protected", "protection_crystal*1", "sword+viper:3+crystal*1"),
            refused("ce-protection-crystal-on-protected", "ce_protection_crystal*1", "sword+viper:3+crystal*1"),
            refused("bottle-on-gear", "bottle_100*1", "sword+viper:3*1"),
            refused("ce-bottle-on-gear", "ce_bottle_100*1", "sword+viper:3*1"));
    }

    private static TokenCase exchange(String name, String cursor, String target, String result,
                                      @Nullable String gives) {
        return new TokenCase(name, cursor, target, result, gives, 1, false, false, false, rig -> { });
    }

    private static TokenCase book(String name, String cursor, String target, @Nullable String result) {
        return new TokenCase(name, cursor, target, result, null, 1, true, true, false, rig -> rig.roll = 0);
    }

    private static TokenCase refused(String name, String cursor, String target) {
        return new TokenCase(name, cursor, target, target, null, 0, false, false, true, rig -> { });
    }

    @Override
    public String toString() {
        return name;
    }
}
