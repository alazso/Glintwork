package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Every press of {@link Press#all} with every token of {@link TokenCase#all}, through the real listeners, the
 * planning code and the coordinator, once with every exchange step held until the event ended and once with the
 * steps run inside the event, as the plugin runs them: the items after the press are those before it plus what the
 * press states, a token used on an item leaves the result in the place of that item and every other stack of the
 * players where it was, and a press a listener leaves to the server is one Glintwork changed nothing for. A token
 * on the cursor is pressed on an item in a storage slot, a hotbar slot, the helmet slot and the off hand, wherever
 * the screen shows them; the helmet slot refuses a token, so the server reads no action into the click.
 */
@ExtendWith(InlineMocks.class)
class TokenClickConservationTest {

    private static final int NEIGHBOUR = 12;
    private static final int FAR = 20;
    private static final int OCCUPIED_HOTBAR = 4;

    /** The screen the press is made in, and whose item it lands on. */
    enum Screen {
        /** Steve in his own inventory screen. */
        OWN,
        /** Steve with a chest open, pressing on his own inventory below it. */
        CHEST_BELOW,
        /** Steve with a chest open, pressing on the chest. */
        CHEST_TOP,
        /** Alex looking at the inventory of Steve through an inventory plugin, pressing on Steve's inventory. */
        SECOND_VIEWER
    }

    /** The slot of the item the press lands on. */
    enum Place {
        /** A storage slot. */
        STORAGE(11),
        /** A hotbar slot. */
        HOTBAR(0),
        /** The helmet slot, which holds the item as a worn helmet. */
        HELMET(39),
        /** The off hand. */
        OFF_HAND(Board.OFF_HAND);

        private final int slot;

        Place(int slot) {
            this.slot = slot;
        }

        /** The places {@code screen} shows a token on the cursor pressed on. */
        static List<Place> of(Screen screen) {
            return switch (screen) {
                case OWN, SECOND_VIEWER -> List.of(values());
                case CHEST_BELOW -> List.of(STORAGE, HOTBAR);
                case CHEST_TOP -> List.of(STORAGE);
            };
        }
    }

    /** Where the token and the item it is used on are when the press is made. */
    enum Layout {
        /** The token is on the cursor and the press lands on the item. */
        TOKEN_ON_ITEM,
        /** The item is on the cursor and the press lands on the token. */
        ITEM_ON_TOKEN,
        /** The cursor is empty and the press lands on the token, with the item next to it. */
        TOKEN_ALONE
    }

    static Stream<Arguments> presses() {
        List<Arguments> all = new ArrayList<>();
        for (boolean inline : List.of(false, true)) {
            for (TokenCase token : TokenCase.all()) {
                for (Press press : Press.all()) {
                    for (Screen screen : Screen.values()) {
                        if (press.click() == ClickType.CREATIVE && screen != Screen.OWN) {
                            continue;
                        }
                        for (Place place : Place.of(screen)) {
                            all.add(Arguments.of(token, screen, place, Layout.TOKEN_ON_ITEM, press, inline));
                        }
                    }
                    all.add(Arguments.of(token, Screen.OWN, Place.STORAGE, Layout.ITEM_ON_TOKEN, press, inline));
                    all.add(Arguments.of(token, Screen.OWN, Place.STORAGE, Layout.TOKEN_ALONE, press, inline));
                }
            }
        }
        return all.stream();
    }

    @ParameterizedTest(name = "{0} {1} {2} {3} {4} inline {5}")
    @MethodSource("presses")
    void everyPressMovesExactlyWhatItStates(TokenCase stated, Screen screen, Place place, Layout layout,
                                            Press press, boolean inline) {
        TokenCase token = place == Place.HELMET ? stated.worn() : stated;
        Rig rig = new Rig();
        if (inline) {
            rig.threads.paper();
        }
        token.setUp().accept(rig);
        Board.Area who = screen == Screen.SECOND_VIEWER ? Board.Area.ALEX : Board.Area.STEVE;
        Board.Spot target = open(rig, screen, place);
        Board.Spot neighbour = new Board.Spot(target.area(), NEIGHBOUR);
        rig.board.slots(who).set(OCCUPIED_HOTBAR, "dirt*64");
        place(rig, who, layout, token, target, neighbour);
        Board.View view = rig.bukkit.screen(who);
        int raw = rig.board.raw(view, target);
        boolean clone = press.creative() && press.click() == ClickType.MIDDLE
            && rig.board.action(view, press.click(), raw, 0, true) == InventoryAction.CLONE_STACK;
        @Nullable String cloned = clone ? Ledger.name(rig.board.get(target)) + "*" + Board.MAX : null;
        List<Integer> drags = List.of(raw, rig.board.raw(view, neighbour),
            rig.board.raw(view, new Board.Spot(who, FAR)));

        Rig.Pressed pressed = rig.press(who, press, raw, drags);

        boolean own = screen == Screen.OWN || screen == Screen.CHEST_BELOW;
        boolean applies = !token.refused() && layout == Layout.TOKEN_ON_ITEM && press.swaps()
            && (own || token.anywhere());
        if (!pressed.cancelled()) {
            Ledger.assertUnchanged(pressed.before(), pressed.glintwork());
        }
        Ledger.Outcome outcome = applies ? token.applied() : Ledger.Outcome.none();
        if (cloned != null) {
            outcome.gives(cloned);
        }
        Ledger.assertConserved(pressed.before(), pressed.after(), outcome);
        assertThat(rig.events.needsServer).isEqualTo(applies && token.inClick()
            ? List.of("BookListener.onClick") : List.of());
        if (applies) {
            assertThat(pressed.cancelled()).as("a press that uses a token is cancelled").isTrue();
            if (!token.inClick()) {
                assertThat(rig.last()).hasValueSatisfying(told -> assertThat(told.done()).isTrue());
            }
            assertOwned(pressed, token, who, target);
        } else if (pressed.cancelled()) {
            Ledger.assertUnchanged(pressed.before(), pressed.after());
        }
        if (token.refused()) {
            assertThat(rig.told).noneMatch(Rig.Told::done);
        }
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
        assertThat(rig.guard.held(Board.ALEX)).isFalse();
        assertThat(rig.errors).isEmpty();
        assertThat(rig.reviews.open()).isEmpty();
    }

    /**
     * Checks that the token left the result in the place of the item it was used on, that the token came from the
     * player who clicked and the result went to the owner of the item, and that every other stack of both stayed
     * where it was.
     */
    private static void assertOwned(Rig.Pressed pressed, TokenCase token, Board.Area who, Board.Spot target) {
        String clicker = Board.owner(who);
        String owner = Board.owner(target.area());
        String at = Board.place(target);
        assertThat(pressed.after().places().get(at)).as("the result in " + at).isEqualTo(token.result());
        Map<String, Ledger.Outcome> outcomes = new HashMap<>();
        outcomes.put(clicker, token.spent());
        outcomes.merge(owner, token.changed(), Ledger.Outcome::both);
        Ledger.assertOwned(pressed.before(), pressed.after(), outcomes);
        Set<String> except = new HashSet<>(Set.of(at, clicker + ":cursor"));
        Ledger.assertKept(pressed.before(), pressed.after(), clicker, except);
        Ledger.assertKept(pressed.before(), pressed.after(), owner, except);
    }

    /** Opens the screen and gives the place of the item the press lands on. */
    static Board.Spot open(Rig rig, Screen screen, Place place) {
        return switch (screen) {
            case OWN -> new Board.Spot(Board.Area.STEVE, place.slot);
            case CHEST_BELOW -> {
                rig.bukkit.open(Board.View.container(Board.Area.STEVE, 27));
                yield new Board.Spot(Board.Area.STEVE, place.slot);
            }
            case CHEST_TOP -> {
                rig.bukkit.open(Board.View.container(Board.Area.STEVE, 27));
                yield new Board.Spot(Board.Area.TOP, place.slot);
            }
            case SECOND_VIEWER -> {
                rig.bukkit.open(Board.View.steveForAlex());
                yield new Board.Spot(Board.Area.STEVE, place.slot);
            }
        };
    }

    private static void place(Rig rig, Board.Area who, Layout layout, TokenCase token, Board.Spot target,
                              Board.Spot neighbour) {
        MemorySlots hand = rig.board.slots(who);
        switch (layout) {
            case TOKEN_ON_ITEM -> {
                hand.set(Slots.CURSOR, token.cursor());
                rig.board.set(target, token.target());
            }
            case ITEM_ON_TOKEN -> {
                hand.set(Slots.CURSOR, token.target());
                rig.board.set(target, token.cursor());
            }
            case TOKEN_ALONE -> {
                rig.board.set(target, token.cursor());
                rig.board.set(neighbour, token.target());
            }
        }
    }
}
