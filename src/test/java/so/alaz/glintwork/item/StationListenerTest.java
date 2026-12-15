package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class StationListenerTest {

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
}
