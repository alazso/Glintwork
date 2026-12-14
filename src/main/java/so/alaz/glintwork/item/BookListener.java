package so.alaz.glintwork.item;

import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import so.alaz.taffy.platform.Messages;

/**
 * Applies a book held on the cursor to the item it is clicked on. The whole change happens in the click event,
 * on the cursor and the clicked slot.
 */
public final class BookListener implements Listener {

    private final BookItems books;
    private final Messages messages;
    private final BooleanSupplier standby;

    /**
     * @param books applies a book to an item
     * @param messages gives the messages for the player
     * @param standby whether no book is applied
     */
    public BookListener(BookItems books, Messages messages, BooleanSupplier standby) {
        this.books = Objects.requireNonNull(books, "books");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.standby = Objects.requireNonNull(standby, "standby");
    }

    /** Applies the book on the cursor to the clicked item. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        ClickType click = event.getClick();
        if (standby.getAsBoolean() || !(event.getWhoClicked() instanceof Player player)
            || event.getClickedInventory() == null
            || event.getSlotType() == InventoryType.SlotType.RESULT
            || click != ClickType.LEFT && click != ClickType.RIGHT && click != ClickType.CREATIVE) {
            return;
        }
        ItemStack cursor = event.getCursor();
        ItemStack target = event.getCurrentItem();
        Optional<Book> book = books.read(cursor);
        if (book.isEmpty() || target == null || target.isEmpty()) {
            return;
        }
        BookItems.Applied applied = books.apply(book.get(), cursor.getAmount(), target,
            Applicant.of(player.getName(), player::hasPermission), player.getGameMode() == GameMode.CREATIVE);
        BookApply.Plan plan = applied.plan();
        if (plan.kind() == BookApply.Kind.PASS) {
            return;
        }
        event.setCancelled(true);
        if (plan.consumesBook()) {
            event.setCurrentItem(applied.item());
            player.setItemOnCursor(null);
            boolean gained = plan.kind() == BookApply.Kind.ADDED || plan.kind() == BookApply.Kind.UPGRADED;
            player.playSound(player.getLocation(), gained ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_ITEM_BREAK,
                1f, 1f);
        }
        TagResolver[] tags = plan.details().entrySet().stream()
            .map(entry -> entry.getKey().equals("enchantment")
                ? Placeholder.component("enchantment", books.name(entry.getValue()))
                : Placeholder.unparsed(entry.getKey(), entry.getValue()))
            .toArray(TagResolver[]::new);
        player.sendMessage(messages.render(player.locale(), plan.message(), tags));
    }
}
