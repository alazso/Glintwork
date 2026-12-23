package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import net.kyori.adventure.text.Component;
import org.bukkit.persistence.PersistentDataContainer;
import org.jetbrains.annotations.Nullable;

/**
 * The item data of another plugin that Glintwork reads and keeps in step with its own. Implementations are
 * stateless and safe to call from any thread that may touch the item.
 */
public interface ForeignFormat {

    /** A format that reads nothing and writes nothing. */
    ForeignFormat NONE = new ForeignFormat() {
    };

    /**
     * What a read of the format found.
     *
     * @param state the state the format holds
     * @param readable {@code false} when the data is damaged, so that the state says nothing about what the other
     *     plugin meant
     * @param notes what the read skipped or could not use, one sentence each
     */
    record Held(ItemState state, boolean readable, List<String> notes) {

        /** Copies the notes. */
        public Held {
            notes = List.copyOf(notes);
        }
    }

    /** Whether the item holds state in this format. */
    default boolean present(PersistentDataContainerView data) {
        return false;
    }

    /** The state the format holds on the item. Changes nothing. */
    default Held read(PersistentDataContainerView data) {
        return new Held(ItemState.EMPTY, true, List.of());
    }

    /** A number that changes when the state values of the format on the item change. */
    default long stamp(PersistentDataContainerView data) {
        return 0L;
    }

    /**
     * The state of an item whose foreign data changed after Glintwork wrote it.
     *
     * @param mirrored whether that write also wrote the foreign form. When it did, the foreign values win for
     *     everything the format can hold and {@code own} keeps the rest. When it did not, the foreign data holds
     *     only what the other plugin added since, and it is added to {@code own}.
     */
    default ItemState merge(ItemState own, ItemState foreign, boolean mirrored) {
        return own;
    }

    /**
     * Brings the format on the item in line with {@code state}: writes its form of the state while the format
     * is mirrored, and removes its state otherwise and for an empty state. Data of the format that Glintwork
     * cannot read as state is kept.
     *
     * @return whether the item now holds the form of {@code state}
     */
    default boolean mirror(PersistentDataContainer data, ItemState state) {
        return false;
    }

    /**
     * Whether the item holds state of the format that a {@link #mirror} which does not write the form removes, and
     * all of that state is what {@link #read} gives.
     */
    default boolean redundant(PersistentDataContainerView data) {
        return false;
    }

    /** The book the format says the item is. */
    default Optional<Book> book(PersistentDataContainerView data) {
        return Optional.empty();
    }

    /** A number that changes when the book values of the format on the item change. */
    default long bookStamp(PersistentDataContainerView data) {
        return 0L;
    }

    /**
     * Brings the book data of the format in line with {@code book}, or removes it when the format is not
     * mirrored or cannot hold the book.
     *
     * @return whether the item now holds the form of {@code book}
     */
    default boolean mirrorBook(PersistentDataContainer data, Book book) {
        return false;
    }

    /**
     * The category the format says the item is a lost book of, in lower case. The category need not be one in
     * effect.
     */
    default Optional<String> lostBook(PersistentDataContainerView data) {
        return Optional.empty();
    }

    /** The dust the format says the item is. A dust the format holds with a percent outside 1 to 100 is none. */
    default Optional<Dust> dust(PersistentDataContainerView data) {
        return Optional.empty();
    }

    /** The scroll the format says the item is. */
    default Optional<Scroll> scroll(PersistentDataContainerView data) {
        return Optional.empty();
    }

    /** Whether the format says the item is a scrambler. */
    default boolean scrambler(PersistentDataContainerView data) {
        return false;
    }

    /** Whether the format says the item is a slot crystal. */
    default boolean slotCrystal(PersistentDataContainerView data) {
        return false;
    }

    /** Whether the format says the item is a protection crystal. */
    default boolean protectionCrystal(PersistentDataContainerView data) {
        return false;
    }

    /**
     * The experience points the format says the item is a bottle of. A bottle the format holds with no whole
     * number of points above zero is none.
     */
    default OptionalInt experience(PersistentDataContainerView data) {
        return OptionalInt.empty();
    }

    /** What the item is to the other plugin when it is one of its tokens: a book, a dust, a scroll. */
    default Optional<String> token(PersistentDataContainerView data) {
        return Optional.empty();
    }

    /**
     * {@code lore} without the lines of the other plugin that a write makes stale: the line of a protection the
     * write used up, the lines of a white scroll protection and of a crystal protection while Glintwork shows its
     * own, and the enchantment lines of {@code held}.
     *
     * @param previous the state before the write
     * @param next the state after it
     * @param held the state the foreign data held before the write when that data decided the state, else
     *     {@code null}
     */
    default List<Component> withoutLore(List<Component> lore, ItemState previous, ItemState next,
                                        @Nullable ItemState held) {
        return lore;
    }
}
