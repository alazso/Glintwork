package so.alaz.glintwork.item;

import java.util.List;

/**
 * What a read of one item found.
 *
 * @param state the state in effect, empty for {@link Source#NONE} and {@link Source#NEWER}
 * @param source where the state came from
 * @param notes what the read skipped or could not use, one sentence each, for the inspect command
 */
public record ItemView(ItemState state, Source source, List<String> notes) {

    /** A view of an item that holds nothing Glintwork reads. */
    public static final ItemView NONE = new ItemView(ItemState.EMPTY, Source.NONE, List.of());

    /** Copies the notes. */
    public ItemView {
        notes = List.copyOf(notes);
    }

    /** Whether Glintwork may write the item. */
    public boolean writable() {
        return source != Source.NEWER;
    }

    /** Where the state of an item came from. */
    public enum Source {
        /** The item holds no state. */
        NONE,
        /** Glintwork's own data. */
        GLINTWORK,
        /** The data of another plugin that a {@link ForeignFormat} reads. */
        FOREIGN,
        /** Glintwork data of a schema version this build does not know. It is not read and never written. */
        NEWER
    }
}
