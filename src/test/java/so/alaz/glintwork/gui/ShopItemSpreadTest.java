package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ShopItemSpreadTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "0|''",
        "1|3",
        "2|2 4",
        "3|1 3 5",
        "4|0 2 4 6",
        "5|1 2 3 4 5",
        "6|0 1 2 3 4 5",
        "7|0 1 2 3 4 5 6",
        "9|0 1 2 3 4 5 6 7 8",
    })
    void entriesSitInTheMiddleOfARowOfSeven(int count, String places) {
        List<Integer> expected = places.isEmpty() ? List.of()
            : List.of(places.split(" ")).stream().map(Integer::valueOf).toList();

        assertThat(ShopItemSpread.positions(count, ShopItemsKind.LIST.size())).isEqualTo(expected);
    }

    @Test
    void aRowOfOtherWidthsIsSpreadTheSameWay() {
        assertThat(ShopItemSpread.positions(2, 9)).containsExactly(3, 5);
        assertThat(ShopItemSpread.positions(1, 1)).containsExactly(0);
        assertThat(ShopItemSpread.positions(2, 2)).containsExactly(0, 1);
        assertThat(ShopItemSpread.positions(3, 4)).containsExactly(0, 1, 2);
    }

    @Test
    void aNegativeCountOrAnEmptyRowIsRefused() {
        assertThatIllegalArgumentException().isThrownBy(() -> ShopItemSpread.positions(-1, 7));
        assertThatIllegalArgumentException().isThrownBy(() -> ShopItemSpread.positions(1, 0));
    }
}
