package so.alaz.glintwork.gui;

import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.enchanter.ScramblerReel;
import so.alaz.glintwork.item.Book;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.gui.Route;

/**
 * The menu that shows the animation of a scrambler: the frames of a {@link ScramblerReel}, one every
 * {@link ScramblerReel#PERIOD_TICKS} ticks, until it lands on the book the scrambler made. The menu shows copies
 * made for display, holds no item of a player and has nothing to click. The book in the inventory was changed
 * before the menu opened, so closing the menu, leaving the server or a stop of the plugin changes nothing. The
 * animation ends with the menu.
 */
public final class ScramblerMenu implements Menu<ScramblerReel> {

    private final Menus menus;
    private final Function<Book, ItemStack> books;
    private final BooleanSupplier standby;
    private final MenuKind kind = ScramblerKind.kind();

    /**
     * @param menus the menus this one is registered with, which run its animation
     * @param books makes the item of a book
     * @param standby whether Glintwork stands by, read at each opening
     */
    public ScramblerMenu(Menus menus, Function<Book, ItemStack> books, BooleanSupplier standby) {
        this.menus = menus;
        this.books = books;
        this.standby = standby;
    }

    /** The layout of the menu: the book in the middle of three rows of black glass. Needs a running server. */
    public static MenuLayout layout() {
        return MenuLayout.of(ScramblerKind.MENU, ScramblerKind.ROWS).filler(Material.BLACK_STAINED_GLASS_PANE)
            .item(ItemLayout.of(ScramblerKind.BOOK, List.of(ScramblerKind.BOOK_SLOT), Material.BOOK)
                .action(ScramblerKind.BOOK));
    }

    /**
     * Opens the animation of {@code reel} for {@code player} on the next tick, on the thread of the player. Does
     * nothing while Glintwork stands by. Can be called on any thread.
     */
    public void open(Player player, ScramblerReel reel) {
        if (!standby.getAsBoolean()) {
            menus.openLater(player, new Route(ScramblerKind.MENU, reel, null));
        }
    }

    @Override
    public MenuKind kind() {
        return kind;
    }

    @Override
    public Class<? super ScramblerReel> stateType() {
        return ScramblerReel.class;
    }

    /** A reel of one book without rates, for a menu opened without a reel. {@link #open} always gives one. */
    @Override
    public ScramblerReel initial(Player viewer) {
        return new ScramblerReel(List.of(new Book("none", 1, 0, 0)), 0);
    }

    /** Starts the frames of a reel that has more than one. */
    @Override
    public void opened(MenuSession<ScramblerReel> session, Player viewer) {
        if (!session.state().last()) {
            menus.animate(session, Duration.ofMillis(50L * ScramblerReel.PERIOD_TICKS), shown -> {
                shown.state(shown.state().next());
                return !shown.state().last();
            });
        }
    }

    /** Draws the frame on show. */
    @Override
    public void render(Frame<ScramblerReel> frame) {
        frame.action(ScramblerKind.BOOK, Frame.Spec.display().icon(new Icon.Real(display(frame.state().current()),
            1, List.of())));
    }

    /** A new item that looks like the book and holds no data, so that it is no book. */
    private ItemStack display(Book book) {
        ItemStack item = books.apply(book);
        item.editPersistentDataContainer(data -> List.copyOf(data.getKeys()).forEach(data::remove));
        return item;
    }
}
