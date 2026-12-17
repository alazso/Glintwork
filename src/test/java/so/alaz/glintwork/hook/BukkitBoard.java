package so.alaz.glintwork.hook;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType.SlotType;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jspecify.annotations.Nullable;

/**
 * The players, inventories and screens of a {@link Board} as the server shows them to a listener, each a stand-in
 * that reads and writes the board. A stack read from them is a new {@link HeldStack} each time, never the same
 * object, and equals every stack of the same text, as on the server. An event a stand-in causes, such as the close
 * of a screen an open replaces, goes to {@link #post}.
 *
 * <p>A menu a plugin opens over the own inventory screen of a player keeps the stack on the cursor out of sight,
 * in the hidden place of the board, until the menu closes and puts it back on the cursor, as the server keeps it on
 * the inventory screen under the menu. Any other open closes the screen it replaces first.
 */
final class BukkitBoard {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    /** Answers a call on a stand-in, or gives {@link #UNHANDLED} for the defaults. */
    @FunctionalInterface
    private interface Answer {
        @Nullable Object answer(String method, @Nullable Object[] arguments);
    }

    private static final Object UNHANDLED = new Object();

    final Board board;
    private final Map<Board.Area, Player> players = new EnumMap<>(Board.Area.class);
    private final Map<Board.Area, PlayerInventory> inventories = new EnumMap<>(Board.Area.class);
    private final Map<Board.Area, Board.View> screens = new EnumMap<>(Board.Area.class);
    private final Map<Board.Area, InventoryView> views = new EnumMap<>(Board.Area.class);
    private final Map<Board.Area, GameMode> modes = new EnumMap<>(Board.Area.class);
    private final Map<Board.Area, Inventory> menus = new EnumMap<>(Board.Area.class);
    final Map<Board.Area, List<String>> said = new EnumMap<>(Board.Area.class);
    @Nullable Location containerLocation;
    Consumer<Event> post = event -> { };
    boolean permitted = true;
    /** The permissions every player lacks even while {@link #permitted} is on. */
    final Set<String> denied = ConcurrentHashMap.newKeySet();
    @Nullable RuntimeException addFailure;

    BukkitBoard(Board board) {
        this.board = board;
        for (Board.Area area : List.of(Board.Area.STEVE, Board.Area.ALEX)) {
            said.put(area, new ArrayList<>());
            modes.put(area, GameMode.SURVIVAL);
            inventories.put(area, inventory(area));
            players.put(area, createPlayer(area));
            screens.put(area, Board.View.own(area));
            views.put(area, view(area, Board.View.own(area)));
        }
    }

    /** The player of {@code area}. */
    Player player(Board.Area area) {
        return players.get(area);
    }

    /** The inventory of the player of {@code area}. */
    PlayerInventory inventoryOf(Board.Area area) {
        return inventories.get(area);
    }

    /** Puts the player of {@code area} in {@code mode}. */
    void mode(Board.Area area, GameMode mode) {
        modes.put(area, mode);
    }

    /** The screen the player of {@code area} has open. */
    Board.View screen(Board.Area area) {
        return screens.get(area);
    }

    /** The view of the screen the player of {@code area} has open. */
    InventoryView view(Board.Area area) {
        return views.get(area);
    }

    /**
     * Opens {@code screen} for its viewer, as when the player opens it: the screen it replaces closes first, the own
     * inventory screen included, and the stack on the cursor goes back to the inventory.
     */
    InventoryView open(Board.View screen) {
        close(screen.viewer(), InventoryCloseEvent.Reason.OPEN_NEW);
        if (screen.top() == Board.Top.CONTAINER && board.top.length != screen.size()) {
            board.top = new String[screen.size()];
        }
        InventoryView view = view(screen.viewer(), screen);
        screens.put(screen.viewer(), screen);
        views.put(screen.viewer(), view);
        return view;
    }

    /**
     * Closes the screen of the player of {@code area}, unless it is the own inventory, posts the close and puts the
     * stack on the cursor back as the server does. A stack kept out of sight under a menu comes back on the cursor.
     */
    void close(Board.Area area, InventoryCloseEvent.Reason reason) {
        Board.View screen = screens.get(area);
        if (screen.top() == Board.Top.OWN) {
            board.close(area);
            return;
        }
        InventoryView closing = views.get(area);
        screens.put(area, Board.View.own(area));
        views.put(area, view(area, Board.View.own(area)));
        menus.remove(area);
        post.accept(new InventoryCloseEvent(closing, reason));
        board.close(area);
        board.reveal(area);
    }

    /**
     * A click of the player of {@code area} on the raw slot {@code raw} of the open screen, with the action the
     * server reads into it from the board.
     *
     * @param hotbar the hotbar slot of a number key, from 0 to 8, and ignored for any other click
     */
    InventoryClickEvent click(Board.Area area, ClickType click, int raw, int hotbar) {
        Board.View screen = screens.get(area);
        InventoryView view = views.get(area);
        InventoryAction action = board.action(screen, click, raw, hotbar, modes.get(area) == GameMode.CREATIVE);
        SlotType type = slotType(screen, raw);
        if (click == ClickType.CREATIVE) {
            return new InventoryCreativeEvent(view, type, raw, Stacks.held(board.slots(area).get(Slots.CURSOR)));
        }
        if (click == ClickType.NUMBER_KEY) {
            return new InventoryClickEvent(view, type, raw, click, action, hotbar);
        }
        return new InventoryClickEvent(view, type, raw, click, action);
    }

    /** A drag of the player of {@code area}, with what the board says it does. */
    InventoryDragEvent drag(Board.Area area, boolean oneEach, Board.Drag drag) {
        Map<Integer, ItemStack> slots = new HashMap<>();
        drag.slots().forEach((raw, item) -> slots.put(raw, Stacks.held(item)));
        ItemStack cursor = drag.cursor() == null ? null : Stacks.held(drag.cursor());
        return new InventoryDragEvent(views.get(area), cursor, Stacks.held(board.slots(area).get(Slots.CURSOR)),
            !oneEach, slots);
    }

    private SlotType slotType(Board.View screen, int raw) {
        if (raw == Board.OUTSIDE) {
            return SlotType.OUTSIDE;
        }
        if (screen.top() == Board.Top.OWN && raw >= 5 && raw <= 8) {
            return SlotType.ARMOR;
        }
        Board.Spot spot = board.spot(screen, raw);
        if (spot != null && spot.area() == screen.viewer() && !board.above(screen, raw) && spot.index() < 9) {
            return SlotType.QUICKBAR;
        }
        return SlotType.CONTAINER;
    }

    private Player createPlayer(Board.Area area) {
        return fake(Player.class, area.name(), (method, arguments) -> switch (method) {
            case "getUniqueId" -> area == Board.Area.STEVE ? Board.STEVE : Board.ALEX;
            case "getName" -> area == Board.Area.STEVE ? "Steve" : "Alex";
            case "getInventory" -> inventories.get(area);
            case "getItemOnCursor" -> Stacks.held(board.slots(area).get(Slots.CURSOR));
            case "setItemOnCursor" -> {
                board.slots(area).set(Slots.CURSOR, Stacks.text((ItemStack) arguments[0]));
                yield null;
            }
            case "isConnected", "isOnline" -> board.slots(area).connected;
            case "hasPermission" -> permitted && !denied.contains(String.valueOf(arguments[0]));
            case "isPermissionSet" -> false;
            case "getEffectivePermissions" -> Set.of();
            case "locale" -> Locale.ENGLISH;
            case "getGameMode" -> modes.get(area);
            case "isSneaking" -> false;
            case "getOpenInventory" -> views.get(area);
            case "openInventory" -> openMenu(area, (Inventory) arguments[0]);
            case "closeInventory" -> {
                close(area, arguments == null || arguments.length == 0 ? InventoryCloseEvent.Reason.PLUGIN
                    : (InventoryCloseEvent.Reason) arguments[0]);
                yield null;
            }
            case "sendMessage" -> {
                Object last = arguments[arguments.length - 1];
                said.get(area).add(last instanceof Component component ? PLAIN.serialize(component)
                    : String.valueOf(last));
                yield null;
            }
            case "getLocation" -> null;
            default -> UNHANDLED;
        });
    }

    private InventoryView openMenu(Board.Area area, Inventory menu) {
        if (screens.get(area).top() == Board.Top.OWN) {
            board.hide(area);
        } else {
            close(area, InventoryCloseEvent.Reason.OPEN_NEW);
        }
        menus.put(area, menu);
        Board.View screen = Board.View.menu(area, menu.getSize());
        InventoryView view = view(area, screen);
        screens.put(area, screen);
        views.put(area, view);
        return view;
    }

    /** Shows the menu {@code owner} has open to {@code viewer}, as an inventory plugin can. */
    InventoryView peek(Board.Area viewer, Board.Area owner) {
        Inventory menu = menus.get(owner);
        if (menu == null) {
            throw new IllegalStateException(owner + " has no menu open");
        }
        Board.View screen = Board.View.menu(viewer, menu.getSize());
        screens.put(viewer, screen);
        menus.put(viewer, menu);
        InventoryView view = view(viewer, screen);
        views.put(viewer, view);
        return view;
    }

    private PlayerInventory inventory(Board.Area area) {
        return fake(PlayerInventory.class, area.name() + " inventory", (method, arguments) -> switch (method) {
            case "getItem" -> arguments[0] instanceof EquipmentSlot slot
                ? Stacks.held(board.slots(area).get(slot == EquipmentSlot.OFF_HAND ? Board.OFF_HAND : board.held))
                : stackOrNull(board.slots(area).get((Integer) arguments[0]));
            case "setItem" -> {
                board.slots(area).set((Integer) arguments[0], Stacks.text((ItemStack) arguments[1]));
                yield null;
            }
            case "getItemInMainHand" -> Stacks.held(board.slots(area).get(board.held));
            case "getItemInOffHand" -> Stacks.held(board.slots(area).get(Board.OFF_HAND));
            case "getHeldItemSlot" -> board.held;
            case "getContents" -> contents(area, Board.OFF_HAND + 1);
            case "getStorageContents" -> contents(area, Board.STORAGE);
            case "getArmorContents" -> {
                @Nullable ItemStack[] armor = new ItemStack[4];
                for (int slot = 0; slot < armor.length; slot++) {
                    armor[slot] = stackOrNull(board.slots(area).get(Board.STORAGE + slot));
                }
                yield armor;
            }
            case "setContents" -> {
                ItemStack[] stacks = (ItemStack[]) arguments[0];
                for (int slot = 0; slot < stacks.length; slot++) {
                    board.slots(area).set(slot, Stacks.text(stacks[slot]));
                }
                yield null;
            }
            case "addItem" -> add(area, (ItemStack[]) arguments[0]);
            case "getMaxStackSize" -> Board.MAX;
            case "getSize" -> Board.OFF_HAND + 1;
            case "getHolder" -> players.get(area);
            default -> UNHANDLED;
        });
    }

    private @Nullable ItemStack[] contents(Board.Area area, int size) {
        @Nullable ItemStack[] stacks = new ItemStack[size];
        for (int slot = 0; slot < size; slot++) {
            stacks[slot] = stackOrNull(board.slots(area).get(slot));
        }
        return stacks;
    }

    private HashMap<Integer, ItemStack> add(Board.Area area, ItemStack[] stacks) {
        if (addFailure != null) {
            throw addFailure;
        }
        HashMap<Integer, ItemStack> left = new HashMap<>();
        MemorySlots slots = board.slots(area);
        for (int index = 0; index < stacks.length; index++) {
            String item = Stacks.text(stacks[index]);
            if (item == null) {
                continue;
            }
            if (slots.fits(Map.of(), List.of(item))) {
                slots.add(List.of(item));
            } else {
                left.put(index, stacks[index]);
            }
        }
        return left;
    }

    private Inventory container() {
        return fake(Inventory.class, "container", (method, arguments) -> switch (method) {
            case "getItem" -> stackOrNull(board.top[(Integer) arguments[0]]);
            case "setItem" -> {
                board.top[(Integer) arguments[0]] = Stacks.text((ItemStack) arguments[1]);
                yield null;
            }
            case "getContents", "getStorageContents" -> {
                @Nullable ItemStack[] stacks = new ItemStack[board.top.length];
                for (int slot = 0; slot < stacks.length; slot++) {
                    stacks[slot] = stackOrNull(board.top[slot]);
                }
                yield stacks;
            }
            case "getSize" -> board.top.length;
            case "getHolder" -> null;
            case "getLocation" -> containerLocation;
            default -> UNHANDLED;
        });
    }

    /** The container of the board as an inventory, such as the source of a hopper. */
    Inventory containerInventory() {
        return container();
    }

    private Inventory crafting() {
        return fake(Inventory.class, "crafting", (method, arguments) -> switch (method) {
            case "getItem" -> null;
            case "getSize" -> 5;
            case "getContents" -> new ItemStack[5];
            case "getHolder" -> null;
            default -> UNHANDLED;
        });
    }

    private InventoryView view(Board.Area area, Board.View screen) {
        Inventory top = switch (screen.top()) {
            case OWN -> crafting();
            case CONTAINER -> container();
            case STEVE -> inventories.get(Board.Area.STEVE);
            case MENU -> menus.get(area);
        };
        Inventory bottom = inventories.get(area);
        int topSize = screen.top() == Board.Top.OWN ? 5 : screen.size();
        String label = area.name() + " view of " + screen.top();
        return fake(InventoryView.class, label, (method, arguments) -> switch (method) {
            case "getTopInventory" -> top;
            case "getBottomInventory" -> bottom;
            case "getPlayer" -> players.get(area);
            case "getCursor" -> Stacks.held(board.slots(area).get(Slots.CURSOR));
            case "setCursor" -> {
                board.slots(area).set(Slots.CURSOR, Stacks.text((ItemStack) arguments[0]));
                yield null;
            }
            case "getItem" -> {
                Board.Spot spot = board.spot(screen, (Integer) arguments[0]);
                yield spot == null ? null : stackOrNull(board.get(spot));
            }
            case "setItem" -> {
                Board.Spot spot = board.spot(screen, (Integer) arguments[0]);
                if (spot == null) {
                    throw new IllegalArgumentException("the board does not hold the raw slot " + arguments[0]);
                }
                board.set(spot, Stacks.text((ItemStack) arguments[1]));
                yield null;
            }
            case "getInventory" -> {
                int raw = (Integer) arguments[0];
                yield raw < 0 ? null : raw < topSize ? top : bottom;
            }
            case "convertSlot" -> board.convert(screen, (Integer) arguments[0]);
            case "countSlots" -> screen.end();
            default -> UNHANDLED;
        });
    }

    private static @Nullable ItemStack stackOrNull(@Nullable String item) {
        return item == null ? null : Stacks.held(item);
    }

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, String label, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, arguments) -> {
            Object answered = answer.answer(method.getName(), arguments);
            if (answered != UNHANDLED) {
                return answered;
            }
            return switch (method.getName()) {
                case "equals" -> proxy == arguments[0];
                case "hashCode" -> System.identityHashCode(proxy);
                case "toString" -> label;
                default -> {
                    if (method.getReturnType() == void.class) {
                        yield null;
                    }
                    throw new UnsupportedOperationException(label + " has no " + method.getName());
                }
            };
        });
    }
}
