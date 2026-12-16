package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import org.bukkit.event.inventory.InventoryAction;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class StationListenerTest {

    private static final int LOOM_RESULT = 3;
    private static final int PLAYER_SLOT = 10;

    @Test
    void aStationWithATokenInEitherSlotGivesNoResult() {
        String book = "book";
        String sword = "sword";
        Predicate<@Nullable String> token = book::equals;

        assertThat(StationListener.refuses(token, book, sword)).isTrue();
        assertThat(StationListener.refuses(token, sword, book)).isTrue();
        assertThat(StationListener.refuses(token, book, null)).isTrue();
        assertThat(StationListener.refuses(token, sword, sword)).isFalse();
        assertThat(StationListener.refuses(token, sword, null)).isFalse();
        assertThat(StationListener.refuses(token, null, null)).isFalse();
    }

    @Test
    void aStationWithATokenInAnyInputSlotGivesNoResult() {
        String book = "book";
        String banner = "banner";
        Predicate<@Nullable String> token = book::equals;

        assertThat(StationListener.refuses(token, Arrays.asList(banner, book, null, banner), 3)).isTrue();
        assertThat(StationListener.refuses(token, Arrays.asList(banner, null, book, null), 3)).isTrue();
        assertThat(StationListener.refuses(token, Arrays.asList(banner, banner, null, banner), 3)).isFalse();
        assertThat(StationListener.refuses(token, Arrays.asList(null, null, null), 2)).isFalse();
    }

    @Test
    void aTokenInTheResultSlotDoesNotRefuseTheStation() {
        String book = "book";
        String emerald = "emerald";
        Predicate<@Nullable String> token = book::equals;

        assertThat(StationListener.refuses(token, Arrays.asList(emerald, null, book), 2)).isFalse();
        assertThat(StationListener.refuses(token, Arrays.asList(emerald, book), 1)).isFalse();
    }

    @Test
    void aStationWithoutAResultSlotIsRefusedByATokenInAnySlot() {
        String dust = "dust";
        String potion = "potion";
        Predicate<@Nullable String> token = dust::equals;

        assertThat(StationListener.refuses(token, Arrays.asList(potion, potion, null, dust, "powder"), -1)).isTrue();
        assertThat(StationListener.refuses(token, Arrays.asList(potion, null, null, "wart", dust), -1)).isTrue();
        assertThat(StationListener.refuses(token, Arrays.asList(potion, potion, potion, "wart", "powder"), -1))
            .isFalse();
    }

    @Test
    void aGrindstoneTakesTheEnchantmentsAndKeepsTheRest() {
        ItemState state = ItemState.EMPTY.with("viper", 3).with("rekt", 1).withSlots(2).withWhiteScroll(true)
            .withCrystal(true);

        ItemState ground = StationListener.ground(state);

        assertThat(ground.enchants()).isEmpty();
        assertThat(ground.slots()).isEqualTo(2);
        assertThat(ground.whiteScroll()).isTrue();
        assertThat(ground.crystal()).isTrue();
    }

    @Test
    void onlyAClickOnTheResultSlotOrACollectToTheCursorReachesTheResult() {
        assertThat(StationListener.reachesResult(LOOM_RESULT, InventoryAction.PICKUP_ALL, LOOM_RESULT)).isTrue();
        assertThat(StationListener.reachesResult(LOOM_RESULT, InventoryAction.MOVE_TO_OTHER_INVENTORY, LOOM_RESULT))
            .isTrue();
        assertThat(StationListener.reachesResult(LOOM_RESULT, InventoryAction.HOTBAR_SWAP, LOOM_RESULT)).isTrue();
        assertThat(StationListener.reachesResult(PLAYER_SLOT, InventoryAction.COLLECT_TO_CURSOR, LOOM_RESULT))
            .isTrue();
        assertThat(StationListener.reachesResult(0, InventoryAction.COLLECT_TO_CURSOR, LOOM_RESULT)).isTrue();
        assertThat(StationListener.reachesResult(PLAYER_SLOT, InventoryAction.MOVE_TO_OTHER_INVENTORY, LOOM_RESULT))
            .isFalse();
        assertThat(StationListener.reachesResult(PLAYER_SLOT, InventoryAction.HOTBAR_SWAP, LOOM_RESULT)).isFalse();
        assertThat(StationListener.reachesResult(1, InventoryAction.PICKUP_ALL, LOOM_RESULT)).isFalse();
    }

    @Test
    void aCollectToTheCursorInALoomWithAScrollInItsDyeSlotIsRefused() {
        String scroll = "black_scroll";
        Predicate<@Nullable String> token = scroll::equals;

        assertThat(StationListener.refusesClick(token, Arrays.asList("banner", scroll, null, "patterned"),
            LOOM_RESULT, PLAYER_SLOT, InventoryAction.COLLECT_TO_CURSOR)).isTrue();
        assertThat(StationListener.refusesClick(token, Arrays.asList("banner", scroll, null, "patterned"),
            LOOM_RESULT, 0, InventoryAction.COLLECT_TO_CURSOR)).isTrue();
    }

    @Test
    void aCollectToTheCursorInEveryGuardedStationWithATokenIsRefused() {
        String book = "book";
        Predicate<@Nullable String> token = book::equals;

        assertThat(StationListener.refusesClick(token, Arrays.asList("sword", book, "sword"), 2, PLAYER_SLOT,
            InventoryAction.COLLECT_TO_CURSOR)).isTrue();
        assertThat(StationListener.refusesClick(token, Arrays.asList(book, "slab"), 1, PLAYER_SLOT,
            InventoryAction.COLLECT_TO_CURSOR)).isTrue();
    }

    @Test
    void aCollectToTheCursorInAStationWithoutATokenIsLeftAlone() {
        Predicate<@Nullable String> token = "black_scroll"::equals;

        assertThat(StationListener.refusesClick(token, Arrays.asList("banner", "black_dye", null, "patterned"),
            LOOM_RESULT, PLAYER_SLOT, InventoryAction.COLLECT_TO_CURSOR)).isFalse();
    }

    @Test
    void aCollectToTheCursorInAViewThatIsNoGuardedStationIsLeftAlone() {
        String book = "book";
        Predicate<@Nullable String> token = book::equals;

        assertThat(StationListener.refusesClick(token, Arrays.asList(book, "sword"), -1, PLAYER_SLOT,
            InventoryAction.COLLECT_TO_CURSOR)).isFalse();
    }

    @Test
    void aClickOutsideTheResultSlotThatIsNoCollectIsLeftAlone() {
        String scroll = "black_scroll";
        Predicate<@Nullable String> token = scroll::equals;
        List<@Nullable String> loom = Arrays.asList("banner", scroll, null, "patterned");

        assertThat(StationListener.refusesClick(token, loom, LOOM_RESULT, PLAYER_SLOT,
            InventoryAction.MOVE_TO_OTHER_INVENTORY)).isFalse();
        assertThat(StationListener.refusesClick(token, loom, LOOM_RESULT, PLAYER_SLOT, InventoryAction.HOTBAR_SWAP))
            .isFalse();
        assertThat(StationListener.refusesClick(token, loom, LOOM_RESULT, LOOM_RESULT,
            InventoryAction.MOVE_TO_OTHER_INVENTORY)).isTrue();
        assertThat(StationListener.refusesClick(token, loom, LOOM_RESULT, LOOM_RESULT, InventoryAction.PICKUP_ALL))
            .isTrue();
    }
}
