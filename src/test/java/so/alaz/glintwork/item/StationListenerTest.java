package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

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
