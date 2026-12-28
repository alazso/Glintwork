package so.alaz.glintwork.item;

import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Messages;

/**
 * Applies a book held on the cursor to the item it is clicked on. The whole change happens in the click event,
 * on the cursor and the clicked slot. A book clicked on a token, such as a dust, stays an ordinary click. A click
 * another plugin cancelled before {@link EventPriority#HIGHEST} applies nothing.
 */
public final class BookListener implements Listener {

    private final BookItems books;
    private final Messages messages;
    private final BooleanSupplier standby;
    private final Predicate<@Nullable ItemStack> token;

    /**
     * @param books applies a book to an item
     * @param messages gives the messages for the player
     * @param standby whether no book is applied
     * @param token whether an item is a book or another token, which no book is applied to
     */
    public BookListener(BookItems books, Messages messages, BooleanSupplier standby,
                        Predicate<@Nullable ItemStack> token) {
        this.books = Objects.requireNonNull(books, "books");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.token = Objects.requireNonNull(token, "token");
    }

    /**
     * Whether a click brings the stack on the cursor to the clicked item without moving either: a left or right
     * click the server resolves to a swap, or to nothing because the slot does not take the stack on the cursor
     * (a worn armor slot), or a slot set from the creative inventory.
     */
    static boolean swaps(ClickType click, InventoryAction action) {
        return click == ClickType.CREATIVE
            || (click == ClickType.LEFT || click == ClickType.RIGHT)
                && (action == InventoryAction.SWAP_WITH_CURSOR || action == InventoryAction.NOTHING);
    }

    /**
     * Whether the click is cancelled for {@code plan}. A refusal, or a change a plugin cancelled, in the creative
     * inventory is not cancelled: the server answers a cancelled creative click by emptying the cursor of the
     * client, which holds the only copy of the book.
     */
    static boolean cancels(ClickType click, BookApply.Plan plan) {
        return plan.kind() != BookApply.Kind.PASS && (plan.consumesBook() || click != ClickType.CREATIVE);
    }

    /** Applies the book on the cursor to the clicked item. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        ClickType click = event.getClick();
        if (standby.getAsBoolean() || !(event.getWhoClicked() instanceof Player player)
            || event.getClickedInventory() == null
            || event.getSlotType() == InventoryType.SlotType.RESULT
            || !swaps(click, event.getAction())) {
            return;
        }
        ItemStack cursor = event.getCursor();
        ItemStack target = event.getCurrentItem();
        Optional<Book> book = books.read(cursor);
        if (book.isEmpty() || target == null || target.isEmpty() || token.test(target)) {
            return;
        }
        BookItems.Applied applied = books.apply(book.get(), cursor.getAmount(), target, Applicant.of(player),
            player.getGameMode() == GameMode.CREATIVE);
        BookApply.Plan plan = applied.plan();
        if (plan.kind() == BookApply.Kind.PASS) {
            return;
        }
        if (cancels(click, plan)) {
            event.setCancelled(true);
        }
        if (plan.consumesBook()) {
            event.setCurrentItem(applied.item());
            player.setItemOnCursor(null);
            boolean gained = plan.kind() == BookApply.Kind.ADDED || plan.kind() == BookApply.Kind.UPGRADED;
            player.playSound(player.getLocation(), gained ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_ITEM_BREAK,
                1f, 1f);
        }
        if (plan.message() == null) {
            return;
        }
        TagResolver[] tags = plan.details().entrySet().stream()
            .map(entry -> entry.getKey().equals("enchantment")
                ? Placeholder.component("enchantment", books.name(entry.getValue()))
                : Placeholder.unparsed(entry.getKey(), entry.getValue()))
            .toArray(TagResolver[]::new);
        player.sendMessage(messages.render(player.locale(), plan.message(), tags));
    }
}
