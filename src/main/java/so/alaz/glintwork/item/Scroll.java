package so.alaz.glintwork.item;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** What a scroll does when it is dropped on an item. */
public enum Scroll {
    /** Protects the item from the next destroy outcome of a book. */
    WHITE,
    /** Takes one random enchantment off the item and gives it back as a book. */
    BLACK,
    /** Puts the enchantment lines of the item in order and shows their number after its name. */
    TRANSMOG;

    /** The name of the scroll in item data, commands and the language file, in lower case. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The scroll with the id {@code id}, or empty. */
    public static Optional<Scroll> of(String id) {
        return Arrays.stream(values()).filter(scroll -> scroll.id().equals(id)).findFirst();
    }
}
