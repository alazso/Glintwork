package so.alaz.glintwork.hook;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.jspecify.annotations.Nullable;

/**
 * Everything the dupe and loss tests can see, as texts such as {@code diamond*3}: the inventories and cursors of
 * two players, Steve and Alex, the stack each keeps out of sight under a menu, a container either of them may have
 * open, the items on the ground, and the money and levels of each player. A stack holds up to 64 items, and two
 * stacks of the same name stack. The experience of a player counts in levels, or in points once {@link #experience}
 * says so.
 *
 * <p>{@link #action} and {@link #perform} model what the server does with a click no listener cancelled, closely
 * enough that every click but a creative clone keeps the totals of the items. A worn armor slot of the own
 * inventory screen takes only the piece of its kind: a {@code helmet}, {@code chestplate}, {@code leggings} or
 * {@code boots}, as the material of a gear item names it. A {@link View} is one open screen: it maps the raw slots
 * of a click to the places on the board.
 */
final class Board {

    static final UUID STEVE = new UUID(7, 9);
    static final UUID ALEX = new UUID(7, 10);
    static final int STORAGE = 36;
    static final int OFF_HAND = 40;
    static final int MAX = 64;
    static final int OUTSIDE = -999;

    /** Who holds a place: one of the two players, or the container. */
    enum Area {
        STEVE, ALEX, TOP
    }

    /** A place on the board: a slot of an inventory as {@link Slots} counts it, or of the container. */
    record Spot(Area area, int index) {
    }

    /** What a screen shows above the inventory of its viewer. */
    enum Top {
        /** The player's own inventory screen, with the crafting grid above it, which is not modelled. */
        OWN,
        /** The container of the board. */
        CONTAINER,
        /** The whole inventory of Steve, as an inventory plugin shows it to another player. */
        STEVE,
        /** A menu, whose slots are not on the board. */
        MENU
    }

    /**
     * One open screen.
     *
     * @param viewer whose screen it is
     * @param top what it shows above the inventory of the viewer
     * @param size the number of raw slots above the inventory of the viewer
     */
    record View(Area viewer, Top top, int size) {

        /** The own inventory screen of {@code viewer}, whose crafting grid and result are raw slots 0 to 4. */
        static View own(Area viewer) {
            return new View(viewer, Top.OWN, 5);
        }

        /** One past the highest raw slot of the screen. */
        int end() {
            return top == Top.OWN ? 46 : size + STORAGE;
        }

        /** The container of the board, of {@code size} slots, open for {@code viewer}. */
        static View container(Area viewer, int size) {
            return new View(viewer, Top.CONTAINER, size);
        }

        /** The inventory of Steve, open for Alex through an inventory plugin. */
        static View steveForAlex() {
            return new View(Area.ALEX, Top.STEVE, 41);
        }

        /** A menu of {@code size} slots open for {@code viewer}. */
        static View menu(Area viewer, int size) {
            return new View(viewer, Top.MENU, size);
        }
    }

    /**
     * What a drag does.
     *
     * @param slots the new stack of each raw slot the drag puts items in
     * @param cursor the stack left on the cursor
     */
    record Drag(Map<Integer, String> slots, @Nullable String cursor) {
    }

    final MemorySlots steve = new MemorySlots(STORAGE);
    final MemorySlots alex = new MemorySlots(STORAGE);
    @Nullable String[] top = new String[0];
    final List<String> ground = new ArrayList<>();
    final Map<Area, String> hidden = new EnumMap<>(Area.class);
    final ScriptedEconomy economy = new ScriptedEconomy();
    final MemoryBars bars = new MemoryBars();
    int held;
    /** The currency a snapshot counts the experience of a player in: levels, or points as the game counts them. */
    String experience = Currencies.XP_LEVELS;

    /** The inventory and cursor of {@code viewer}. */
    MemorySlots slots(Area viewer) {
        return switch (viewer) {
            case STEVE -> steve;
            case ALEX -> alex;
            case TOP -> throw new IllegalArgumentException("the container has no cursor");
        };
    }

    @Nullable String get(Spot spot) {
        return spot.area() == Area.TOP ? top[spot.index()] : slots(spot.area()).get(spot.index());
    }

    void set(Spot spot, @Nullable String item) {
        if (spot.area() == Area.TOP) {
            top[spot.index()] = item;
        } else {
            slots(spot.area()).set(spot.index(), item);
        }
    }

    /** The id of the player of {@code area}. */
    static UUID id(Area area) {
        return switch (area) {
            case STEVE -> STEVE;
            case ALEX -> ALEX;
            case TOP -> throw new IllegalArgumentException("the container is no player");
        };
    }

    /** The owner of the places of {@code area} in a {@link Ledger.Snapshot}, such as {@code steve}. */
    static String owner(Area area) {
        return area.name().toLowerCase(Locale.ROOT);
    }

    /** The name of {@code spot} in a {@link Ledger.Snapshot}, such as {@code steve:11} or {@code top:3}. */
    static String place(Spot spot) {
        return owner(spot.area()) + ":" + spot.index();
    }

    /** The name of the balance of {@code currency} of the player of {@code area}, such as {@code money:steve}. */
    static String key(String currency, Area area) {
        return currency + ":" + owner(area);
    }

    /**
     * Every item by place, the place {@code <player>:hidden-cursor} of a stack kept out of sight under a menu
     * included, and the money and the experience of each player, in {@link #experience}.
     */
    Ledger.Snapshot snapshot() {
        Map<String, String> places = new LinkedHashMap<>();
        Map<String, BigDecimal> balances = new LinkedHashMap<>();
        for (Area area : List.of(Area.STEVE, Area.ALEX)) {
            MemorySlots slots = slots(area);
            String prefix = owner(area) + ":";
            for (int slot = 0; slot <= OFF_HAND; slot++) {
                put(places, prefix + slot, slots.get(slot));
            }
            put(places, prefix + "cursor", slots.get(Slots.CURSOR));
            put(places, prefix + "hidden-cursor", hidden.get(area));
            balances.put(key(Currencies.MONEY, area), economy.balances.getOrDefault(id(area), BigDecimal.ZERO));
            XpBars.Bar bar = bars.bars.get(id(area));
            if (bar != null) {
                balances.put(key(experience, area), BigDecimal.valueOf(experience.equals(Currencies.XP_POINTS)
                    ? XpMath.points(bar.level(), bar.progress()) : bar.level()));
            }
        }
        for (int slot = 0; slot < top.length; slot++) {
            put(places, "top:" + slot, top[slot]);
        }
        for (int index = 0; index < ground.size(); index++) {
            put(places, "ground:" + index, ground.get(index));
        }
        return new Ledger.Snapshot(places, balances);
    }

    private static void put(Map<String, String> places, String place, @Nullable String item) {
        if (item != null) {
            places.put(place, item);
        }
    }

    /** The place of the raw slot {@code raw} of {@code view}, or {@code null} for one the board does not hold. */
    @Nullable Spot spot(View view, int raw) {
        if (raw < 0) {
            return null;
        }
        if (view.top() == Top.OWN) {
            if (raw >= 5 && raw <= 8) {
                return new Spot(view.viewer(), 39 - (raw - 5));
            }
            if (raw >= 9 && raw <= 35) {
                return new Spot(view.viewer(), raw);
            }
            if (raw >= 36 && raw <= 44) {
                return new Spot(view.viewer(), raw - 36);
            }
            return raw == 45 ? new Spot(view.viewer(), OFF_HAND) : null;
        }
        if (raw < view.size()) {
            return switch (view.top()) {
                case CONTAINER -> new Spot(Area.TOP, raw);
                case STEVE -> new Spot(Area.STEVE, raw);
                default -> null;
            };
        }
        int below = raw - view.size();
        if (below < 27) {
            return new Spot(view.viewer(), 9 + below);
        }
        return below < STORAGE ? new Spot(view.viewer(), below - 27) : null;
    }

    /**
     * The raw slot of {@code spot} in {@code view}.
     *
     * @throws IllegalArgumentException when the view does not show the place
     */
    int raw(View view, Spot spot) {
        for (int raw = 0; raw < view.end(); raw++) {
            if (spot.equals(spot(view, raw))) {
                return raw;
            }
        }
        throw new IllegalArgumentException(view + " does not show " + spot);
    }

    /** The index of the raw slot {@code raw} in the inventory it belongs to, as the server converts it. */
    int convert(View view, int raw) {
        if (view.top() == Top.OWN) {
            Spot spot = spot(view, raw);
            return spot == null ? raw : spot.index();
        }
        if (raw < view.size()) {
            return raw;
        }
        Spot spot = spot(view, raw);
        return spot == null ? raw : spot.index();
    }

    /** Whether {@code raw} is a slot of the top inventory of {@code view}. */
    boolean above(View view, int raw) {
        return view.top() != Top.OWN && raw >= 0 && raw < view.size();
    }

    /** Whether the raw slot {@code raw} of {@code view} is a worn armor slot that refuses {@code item}. */
    boolean refuses(View view, int raw, String item) {
        if (view.top() != Top.OWN || raw < 5 || raw > 8) {
            return false;
        }
        String kind = List.of("helmet", "chestplate", "leggings", "boots").get(raw - 5);
        return !Ledger.name(item).split("\\+")[0].endsWith(kind);
    }

    /** The action the server reads into a click, from the stacks before it. */
    InventoryAction action(View view, ClickType click, int raw, int hotbar, boolean creative) {
        MemorySlots viewer = slots(view.viewer());
        @Nullable String cursor = viewer.get(Slots.CURSOR);
        if (raw == OUTSIDE) {
            if (cursor == null) {
                return InventoryAction.NOTHING;
            }
            return click == ClickType.LEFT ? InventoryAction.DROP_ALL_CURSOR
                : click == ClickType.RIGHT ? InventoryAction.DROP_ONE_CURSOR : InventoryAction.NOTHING;
        }
        Spot spot = spot(view, raw);
        if (spot == null) {
            return InventoryAction.NOTHING;
        }
        @Nullable String slot = get(spot);
        if ((click == ClickType.LEFT || click == ClickType.RIGHT) && cursor != null && refuses(view, raw, cursor)) {
            return InventoryAction.NOTHING;
        }
        return switch (click) {
            case LEFT -> cursor == null ? slot == null ? InventoryAction.NOTHING : InventoryAction.PICKUP_ALL
                : slot == null ? InventoryAction.PLACE_ALL
                : similar(slot, cursor) ? Ledger.amount(slot) + Ledger.amount(cursor) <= MAX
                    ? InventoryAction.PLACE_ALL : Ledger.amount(slot) < MAX ? InventoryAction.PLACE_SOME
                    : InventoryAction.NOTHING
                : InventoryAction.SWAP_WITH_CURSOR;
            case RIGHT -> cursor == null ? slot == null ? InventoryAction.NOTHING : InventoryAction.PICKUP_HALF
                : slot == null ? InventoryAction.PLACE_ONE
                : similar(slot, cursor) ? Ledger.amount(slot) < MAX ? InventoryAction.PLACE_ONE
                    : InventoryAction.NOTHING
                : InventoryAction.SWAP_WITH_CURSOR;
            case SHIFT_LEFT, SHIFT_RIGHT -> slot == null ? InventoryAction.NOTHING
                : InventoryAction.MOVE_TO_OTHER_INVENTORY;
            case NUMBER_KEY -> slot == null && viewer.get(hotbar) == null ? InventoryAction.NOTHING
                : InventoryAction.HOTBAR_SWAP;
            case SWAP_OFFHAND -> slot == null && viewer.get(OFF_HAND) == null ? InventoryAction.NOTHING
                : InventoryAction.HOTBAR_SWAP;
            case DOUBLE_CLICK -> cursor == null ? InventoryAction.NOTHING : InventoryAction.COLLECT_TO_CURSOR;
            case DROP -> cursor == null && slot != null ? InventoryAction.DROP_ONE_SLOT : InventoryAction.NOTHING;
            case CONTROL_DROP -> cursor == null && slot != null ? InventoryAction.DROP_ALL_SLOT
                : InventoryAction.NOTHING;
            case MIDDLE -> creative && cursor == null && slot != null ? InventoryAction.CLONE_STACK
                : InventoryAction.NOTHING;
            case CREATIVE -> InventoryAction.PLACE_ALL;
            default -> InventoryAction.NOTHING;
        };
    }

    /**
     * Carries out a click the way the server does once no listener cancelled it. A click in the creative
     * inventory puts the stack on the cursor in the slot and picks up what the slot held, as the client of a
     * player in creative mode asks.
     *
     * @param hotbar the hotbar slot of a number key, from 0 to 8
     */
    void perform(View view, ClickType click, int raw, int hotbar, boolean creative) {
        InventoryAction action = action(view, click, raw, hotbar, creative);
        MemorySlots viewer = slots(view.viewer());
        @Nullable String cursor = viewer.get(Slots.CURSOR);
        if (raw == OUTSIDE) {
            if (action == InventoryAction.DROP_ALL_CURSOR) {
                ground.add(Objects.requireNonNull(cursor));
                viewer.set(Slots.CURSOR, null);
            } else if (action == InventoryAction.DROP_ONE_CURSOR) {
                ground.add(Ledger.name(Objects.requireNonNull(cursor)) + "*1");
                viewer.set(Slots.CURSOR, less(cursor, 1));
            }
            return;
        }
        Spot spot = spot(view, raw);
        if (spot == null) {
            return;
        }
        @Nullable String slot = get(spot);
        if (click == ClickType.CREATIVE) {
            set(spot, cursor);
            viewer.set(Slots.CURSOR, slot);
            return;
        }
        switch (action) {
            case PICKUP_ALL -> {
                viewer.set(Slots.CURSOR, slot);
                set(spot, null);
            }
            case PICKUP_HALF -> {
                int taken = (Ledger.amount(slot) + 1) / 2;
                viewer.set(Slots.CURSOR, Ledger.name(slot) + "*" + taken);
                set(spot, less(slot, taken));
            }
            case PLACE_ALL -> {
                set(spot, slot == null ? cursor : more(slot, Ledger.amount(cursor)));
                viewer.set(Slots.CURSOR, null);
            }
            case PLACE_SOME -> {
                int moved = MAX - Ledger.amount(slot);
                set(spot, more(slot, moved));
                viewer.set(Slots.CURSOR, less(cursor, moved));
            }
            case PLACE_ONE -> {
                set(spot, slot == null ? Ledger.name(cursor) + "*1" : more(slot, 1));
                viewer.set(Slots.CURSOR, less(cursor, 1));
            }
            case SWAP_WITH_CURSOR -> {
                set(spot, cursor);
                viewer.set(Slots.CURSOR, slot);
            }
            case MOVE_TO_OTHER_INVENTORY -> set(spot, move(slot, targets(view, spot)));
            case HOTBAR_SWAP -> {
                Spot other = new Spot(view.viewer(), click == ClickType.SWAP_OFFHAND ? OFF_HAND : hotbar);
                @Nullable String swapped = get(other);
                set(other, slot);
                set(spot, swapped);
            }
            case COLLECT_TO_CURSOR -> collect(view, viewer);
            case DROP_ONE_SLOT -> {
                ground.add(Ledger.name(slot) + "*1");
                set(spot, less(slot, 1));
            }
            case DROP_ALL_SLOT -> {
                ground.add(slot);
                set(spot, null);
            }
            case CLONE_STACK -> viewer.set(Slots.CURSOR, Ledger.name(slot) + "*" + MAX);
            default -> {
            }
        }
    }

    /**
     * What a drag of the stack on the cursor of the viewer over {@code raws} does: an even split, or one each. A raw
     * slot of the top inventory the board does not hold, such as a slot of a menu, counts as empty and gets the stack
     * it would hold, which {@link #perform(View, Drag)} skips.
     */
    Drag drag(View view, List<Integer> raws, boolean oneEach) {
        @Nullable String cursor = slots(view.viewer()).get(Slots.CURSOR);
        Map<Integer, String> placed = new LinkedHashMap<>();
        if (cursor == null) {
            return new Drag(placed, null);
        }
        List<Integer> open = new ArrayList<>();
        for (int raw : raws) {
            Spot spot = spot(view, raw);
            @Nullable String slot = spot == null ? null : get(spot);
            if ((spot != null || above(view, raw)) && !refuses(view, raw, cursor)
                && (slot == null || similar(slot, cursor) && Ledger.amount(slot) < MAX)) {
                open.add(raw);
            }
        }
        int left = Ledger.amount(cursor);
        int each = open.isEmpty() ? 0 : oneEach ? 1 : Math.max(1, left / open.size());
        for (int raw : open) {
            if (left == 0) {
                break;
            }
            Spot spot = spot(view, raw);
            @Nullable String slot = spot == null ? null : get(spot);
            int moved = Math.min(Math.min(each, left), MAX - (slot == null ? 0 : Ledger.amount(slot)));
            placed.put(raw, slot == null ? Ledger.name(cursor) + "*" + moved : more(slot, moved));
            left -= moved;
        }
        return new Drag(placed, left == 0 ? null : Ledger.name(cursor) + "*" + left);
    }

    /** Carries out a drag no listener cancelled, on the places of the board it covers. */
    void perform(View view, Drag drag) {
        drag.slots().forEach((raw, item) -> {
            Spot spot = spot(view, raw);
            if (spot != null) {
                set(spot, item);
            }
        });
        slots(view.viewer()).set(Slots.CURSOR, drag.cursor());
    }

    /**
     * Closes the screen of {@code viewer}: the stack on its cursor goes to its storage slots, and what has no room
     * to the ground.
     */
    void close(Area viewer) {
        MemorySlots slots = slots(viewer);
        @Nullable String cursor = slots.get(Slots.CURSOR);
        if (cursor == null) {
            return;
        }
        slots.set(Slots.CURSOR, null);
        @Nullable String left = move(cursor, storage(viewer));
        if (left != null) {
            ground.add(left);
        }
    }

    /** Keeps the stack on the cursor of {@code viewer} out of sight, as under a menu opened over its inventory. */
    void hide(Area viewer) {
        MemorySlots slots = slots(viewer);
        @Nullable String cursor = slots.get(Slots.CURSOR);
        if (cursor != null) {
            hidden.put(viewer, cursor);
            slots.set(Slots.CURSOR, null);
        }
    }

    /** Puts the stack {@code viewer} keeps out of sight back on its cursor, which must be empty. */
    void reveal(Area viewer) {
        @Nullable String kept = hidden.remove(viewer);
        if (kept != null) {
            slots(viewer).set(Slots.CURSOR, kept);
        }
    }

    /**
     * {@code viewer} leaves the server: its screen closes, the stack on its cursor and the one it keeps out of sight
     * go to its storage slots, and its inventory is no longer reachable.
     */
    void quit(Area viewer) {
        close(viewer);
        reveal(viewer);
        close(viewer);
        slots(viewer).connected = false;
    }

    private List<Spot> storage(Area viewer) {
        List<Spot> spots = new ArrayList<>();
        for (int slot = 0; slot < STORAGE; slot++) {
            spots.add(new Spot(viewer, slot));
        }
        return spots;
    }

    /** Where a shift click moves the stack of {@code spot}. */
    private List<Spot> targets(View view, Spot spot) {
        List<Spot> spots = new ArrayList<>();
        if (view.top() == Top.OWN) {
            int from = spot.index() < 9 ? 9 : 0;
            int to = spot.index() < 9 ? STORAGE : 9;
            for (int slot = from; slot < to; slot++) {
                spots.add(new Spot(view.viewer(), slot));
            }
            if (spot.index() >= STORAGE) {
                spots.addAll(storage(view.viewer()));
            }
            return spots;
        }
        boolean fromTop = spot.area() != view.viewer();
        if (fromTop) {
            return storage(view.viewer());
        }
        for (int raw = 0; raw < view.size(); raw++) {
            Spot target = spot(view, raw);
            if (target != null && !target.equals(spot)) {
                spots.add(target);
            }
        }
        return spots;
    }

    /** Moves {@code item} into {@code spots}, to stacks of its item first, and gives what is left over. */
    private @Nullable String move(@Nullable String item, List<Spot> spots) {
        if (item == null) {
            return null;
        }
        int left = Ledger.amount(item);
        for (Spot spot : spots) {
            @Nullable String held = get(spot);
            if (left > 0 && held != null && similar(held, item) && Ledger.amount(held) < MAX) {
                int moved = Math.min(left, MAX - Ledger.amount(held));
                set(spot, more(held, moved));
                left -= moved;
            }
        }
        for (Spot spot : spots) {
            if (left > 0 && get(spot) == null) {
                int moved = Math.min(left, MAX);
                set(spot, Ledger.name(item) + "*" + moved);
                left -= moved;
            }
        }
        return left == 0 ? null : Ledger.name(item) + "*" + left;
    }

    private void collect(View view, MemorySlots viewer) {
        String cursor = Objects.requireNonNull(viewer.get(Slots.CURSOR));
        int amount = Ledger.amount(cursor);
        for (int raw = 0; raw < view.end() && amount < MAX; raw++) {
            Spot spot = spot(view, raw);
            @Nullable String held = spot == null ? null : get(spot);
            if (held != null && similar(held, cursor)) {
                int moved = Math.min(MAX - amount, Ledger.amount(held));
                amount += moved;
                set(spot, less(held, moved));
            }
        }
        viewer.set(Slots.CURSOR, Ledger.name(cursor) + "*" + amount);
    }

    static boolean similar(String one, String other) {
        return Ledger.name(one).equals(Ledger.name(other));
    }

    static @Nullable String less(String item, int amount) {
        int left = Ledger.amount(item) - amount;
        return left <= 0 ? null : Ledger.name(item) + "*" + left;
    }

    static String more(String item, int amount) {
        return Ledger.name(item) + "*" + (Ledger.amount(item) + amount);
    }
}
