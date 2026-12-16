package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.junit.jupiter.api.Test;

class BoardTest {

    private static final int HELMET_RAW = 5;
    private static final int HELMET = 39;

    private final Board board = new Board();
    private final Board.View own = Board.View.own(Board.Area.STEVE);

    @Test
    void aWornArmorSlotRefusesAnItemThatIsNotItsPiece() {
        board.steve.set(HELMET, "helmet*1");
        board.steve.set(Slots.CURSOR, "book_viper_3_40_25*1");

        for (ClickType click : List.of(ClickType.LEFT, ClickType.RIGHT)) {
            assertThat(board.action(own, click, HELMET_RAW, 0, false)).isEqualTo(InventoryAction.NOTHING);
            board.perform(own, click, HELMET_RAW, 0, false);
        }
        assertThat(board.drag(own, List.of(HELMET_RAW, 9), false).slots()).containsOnlyKeys(9);
        assertThat(board.steve.get(HELMET)).isEqualTo("helmet*1");
        assertThat(board.steve.get(Slots.CURSOR)).isEqualTo("book_viper_3_40_25*1");
    }

    @Test
    void aWornArmorSlotSwapsItsOwnPieceAndShowsAsAContainerSlotElsewhere() {
        board.steve.set(HELMET, "helmet*1");
        board.steve.set(Slots.CURSOR, "helmet+viper:3*1");

        assertThat(board.action(own, ClickType.LEFT, HELMET_RAW, 0, false))
            .isEqualTo(InventoryAction.SWAP_WITH_CURSOR);
        board.alex.set(Slots.CURSOR, "dirt*1");
        assertThat(board.action(Board.View.steveForAlex(), ClickType.LEFT, HELMET, 0, false))
            .isEqualTo(InventoryAction.SWAP_WITH_CURSOR);
    }

    @Test
    void theOwnInventoryScreenMapsTheArmorAndOffHandRawSlotsToTheirSlots() {
        assertThat(board.spot(own, HELMET_RAW)).isEqualTo(new Board.Spot(Board.Area.STEVE, HELMET));
        assertThat(board.spot(own, 8)).isEqualTo(new Board.Spot(Board.Area.STEVE, 36));
        assertThat(board.spot(own, 45)).isEqualTo(new Board.Spot(Board.Area.STEVE, Board.OFF_HAND));
    }

    @Test
    void aDragOverAMenuPassesItsMenuSlotsAndPutsItemsOnlyInThePlacesOfTheBoard() {
        Board.View menu = Board.View.menu(Board.Area.STEVE, 27);
        board.steve.set(Slots.CURSOR, "dirt*4");

        Board.Drag drag = board.drag(menu, List.of(3, 27, 28), true);
        assertThat(drag.slots()).containsExactly(Map.entry(3, "dirt*1"), Map.entry(27, "dirt*1"),
            Map.entry(28, "dirt*1"));
        assertThat(drag.cursor()).isEqualTo("dirt*1");
        board.perform(menu, drag);

        assertThat(board.snapshot().places()).containsOnly(Map.entry("steve:9", "dirt*1"),
            Map.entry("steve:10", "dirt*1"), Map.entry("steve:cursor", "dirt*1"));
    }

    @Test
    void aHiddenStackIsInTheSnapshotComesBackOnTheCursorAndGoesToStorageOnQuit() {
        board.steve.set(Slots.CURSOR, "dirt*5");

        board.hide(Board.Area.STEVE);
        assertThat(board.snapshot().places()).containsEntry("steve:hidden-cursor", "dirt*5")
            .doesNotContainKey("steve:cursor");
        board.reveal(Board.Area.STEVE);
        assertThat(board.steve.get(Slots.CURSOR)).isEqualTo("dirt*5");

        board.hide(Board.Area.STEVE);
        board.steve.set(Slots.CURSOR, "stone*2");
        board.quit(Board.Area.STEVE);
        assertThat(board.snapshot().places()).containsEntry("steve:0", "stone*2").containsEntry("steve:1", "dirt*5")
            .hasSize(2);
    }

    @Test
    void theBalancesOfEachPlayerHaveAKeyOfTheirOwn() {
        board.economy.balances.put(Board.ALEX, new java.math.BigDecimal("7"));
        board.bars.bars.put(Board.STEVE, new XpBars.Bar(30, 0.5F));

        assertThat(board.snapshot().balances()).containsOnlyKeys("money:steve", "money:alex", "xp_levels:steve")
            .containsEntry("money:alex", new java.math.BigDecimal("7"));
    }
}
