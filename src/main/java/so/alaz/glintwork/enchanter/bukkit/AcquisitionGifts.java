package so.alaz.glintwork.enchanter.bukkit;

import java.util.Locale;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.enchanter.Gift;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookItems;
import so.alaz.glintwork.item.LostBookItems;
import so.alaz.glintwork.item.Roman;
import so.alaz.taffy.platform.Messages;

/**
 * Makes the items a passed roll gives, hands them to players and tells them. Call it on the thread that owns the
 * player.
 */
public final class AcquisitionGifts {

    private final BookItems books;
    private final LostBookItems lostBooks;
    private final Messages messages;

    /**
     * @param books makes enchantment books and names their enchantments
     * @param lostBooks makes lost books
     * @param messages gives the messages for the player
     */
    public AcquisitionGifts(BookItems books, LostBookItems lostBooks, Messages messages) {
        this.books = Objects.requireNonNull(books, "books");
        this.lostBooks = Objects.requireNonNull(lostBooks, "lostBooks");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /**
     * The item of {@code gift}: an enchantment book for a {@link Gift.Kind#BOOK}, one lost book of its category for
     * a {@link Gift.Kind#LOST_BOOK}.
     *
     * @throws IllegalArgumentException for a {@link Gift.Kind#ENCHANTMENT}, which has no item
     */
    public ItemStack item(Gift gift) {
        return switch (gift.kind()) {
            case BOOK -> books.create(Objects.requireNonNull(gift.book(), "book"));
            case LOST_BOOK -> lostBooks.create(gift.category(), 1);
            case ENCHANTMENT -> throw new IllegalArgumentException("An enchantment goes on the item and has no item.");
        };
    }

    /** Puts {@code item} in the inventory of {@code player} and drops what does not fit at the player's feet. */
    public void hand(Player player, ItemStack item) {
        player.getInventory().addItem(item).values()
            .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
    }

    /**
     * Tells {@code player} what {@code gift} gave, in the language of the player: {@code book.found.enchantment},
     * {@code book.found.book} or {@code book.found.lost-book}.
     */
    public void tell(Player player, Gift gift) {
        Locale locale = player.locale();
        Component message = switch (gift.kind()) {
            case ENCHANTMENT -> messages.render(locale, "book.found.enchantment", book(gift));
            case BOOK -> messages.render(locale, "book.found.book", book(gift));
            case LOST_BOOK -> messages.render(locale, "book.found.lost-book",
                Placeholder.component("category", category(locale, gift.category())));
        };
        player.sendMessage(message);
    }

    /** Whether {@code item} is a Glintwork enchantment book or lost book. */
    public boolean found(@Nullable ItemStack item) {
        return books.read(item).isPresent() || lostBooks.read(item).isPresent();
    }

    /** Tells {@code player} that a villager trade of a Glintwork book is refused: {@code book.trade-refused}. */
    public void refuseTrade(Player player) {
        player.sendMessage(messages.render(player.locale(), "book.trade-refused"));
    }

    private TagResolver[] book(Gift gift) {
        Book book = Objects.requireNonNull(gift.book(), "book");
        return new TagResolver[] {
            Placeholder.component("enchantment", books.name(book.enchantment())),
            Placeholder.unparsed("level", Roman.of(book.level())),
        };
    }

    /** The name of the category {@code id} as the language file gives it, or the id. */
    private Component category(Locale locale, String id) {
        String key = Category.nameKey(id);
        return messages.has(locale, key) ? messages.render(locale, key) : Component.text(id);
    }
}
