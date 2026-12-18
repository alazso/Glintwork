package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** How the extra blocks of a break wear the tool. */
public enum Wear {
    /** Each block wears the tool as a normal break does. */
    PER_BLOCK("per_block"),
    /** Only the mined block wears the tool. */
    ONCE("once");

    private final String id;

    Wear(String id) {
        this.id = id;
    }

    /** The value a definition file writes. */
    public String id() {
        return id;
    }

    /** The values a definition file may write. */
    public static List<String> ids() {
        return Stream.of(values()).map(Wear::id).toList();
    }

    /** The rule written {@code id}. */
    public static Optional<Wear> find(String id) {
        return Stream.of(values()).filter(wear -> wear.id.equals(id)).findFirst();
    }
}
