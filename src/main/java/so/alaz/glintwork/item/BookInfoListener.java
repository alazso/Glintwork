package so.alaz.glintwork.item;

import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.info.Cooldown;
import so.alaz.glintwork.info.InfoText;

/**
 * Tells a player in chat what the enchantment of the book in the hand of a right click does: a Glintwork book or a
 * CrazyEnchantments book Glintwork reads. For a book whose enchantment is unknown or switched off, the line says so
 * instead. The click is only watched: the book is not used and the event is not changed. It is read at
 * {@link EventPriority#HIGH}, before {@link TokenUseListener} denies the use of every book, so only a denial made
 * before {@link EventPriority#HIGH} silences it. A click on a block that answers a click, such as a chest or a
 * chiseled bookshelf, is left to the block and tells nothing unless the player sneaks. Does nothing on standby,
 * while the switch is off, for a spectator, for a player without the permission, for a click whose item use another
 * plugin denied, and more than once a second for a player. A player who leaves is forgotten by the cooldown.
 */
public final class BookInfoListener implements Listener {

    private final Function<@Nullable ItemStack, Optional<Book>> books;
    private final Function<String, Optional<EnchantmentDefinition>> definitions;
    private final BooleanSupplier enabled;
    private final BooleanSupplier standby;
    private final String permission;
    private final InfoText text;
    private final Cooldown cooldown;

    /**
     * @param books gives the book an item is, else empty
     * @param definitions gives the definition in effect of an enchantment id, else empty
     * @param enabled whether the switch is on, read at each click
     * @param standby whether Glintwork stands by
     * @param permission the permission a player needs
     * @param text renders the line
     * @param cooldown lets a player through once per period
     */
    public BookInfoListener(Function<@Nullable ItemStack, Optional<Book>> books,
                            Function<String, Optional<EnchantmentDefinition>> definitions, BooleanSupplier enabled,
                            BooleanSupplier standby, String permission, InfoText text, Cooldown cooldown) {
        this.books = Objects.requireNonNull(books, "books");
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.enabled = Objects.requireNonNull(enabled, "enabled");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.permission = Objects.requireNonNull(permission, "permission");
        this.text = Objects.requireNonNull(text, "text");
        this.cooldown = Objects.requireNonNull(cooldown, "cooldown");
    }

    /**
     * Tells what the book in the hand of the click does. A right click in the air arrives cancelled, so cancelled
     * events are watched too.
     */
    // Material.isInteractable also names blocks that do nothing on a click, such as a fence or a pumpkin.
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        EquipmentSlot hand = event.getHand();
        if (standby.getAsBoolean() || !enabled.getAsBoolean()
            || (hand != EquipmentSlot.HAND && hand != EquipmentSlot.OFF_HAND)) {
            return;
        }
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.SPECTATOR || !player.hasPermission(permission)) {
            return;
        }
        Optional<Book> book = books.apply(player.getInventory().getItem(hand));
        Block clicked = event.getClickedBlock();
        if (book.isEmpty() || !LostBookClick.opens(event.getAction(), event.useItemInHand() == Event.Result.DENY,
            event.useInteractedBlock() == Event.Result.DENY, player.isSneaking(),
            clicked != null && clicked.getType().isInteractable())) {
            return;
        }
        if (cooldown.pass(player.getUniqueId())) {
            player.sendMessage(text.book(player.locale(), book.get(),
                definitions.apply(book.get().enchantment()).orElse(null)));
        }
    }

    /** Forgets the cooldown of a player who leaves. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        cooldown.forget(event.getPlayer().getUniqueId());
    }
}
