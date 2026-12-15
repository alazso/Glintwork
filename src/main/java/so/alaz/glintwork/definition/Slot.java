package so.alaz.glintwork.definition;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** A place an item is worn or held in. */
public enum Slot {
    HEAD, CHEST, LEGS, FEET, MAIN_HAND, OFF_HAND;

    /** The name definition files use, such as {@code main_hand}. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The slot definition files call {@code id}. */
    public static Optional<Slot> find(String id) {
        return Arrays.stream(values()).filter(slot -> slot.id().equals(id)).findFirst();
    }

    /** The names of every slot. */
    public static List<String> ids() {
        return Arrays.stream(values()).map(Slot::id).toList();
    }
}
