package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class InfoPageTest {

    private static final List<Integer> TWENTY_THREE = IntStream.rangeClosed(1, 23).boxed().toList();

    @Test
    void aPageHoldsItsShareOfTheList() {
        InfoPage<Integer> second = InfoPage.of(TWENTY_THREE, 10, 2);

        assertThat(second.entries()).containsExactlyElementsOf(TWENTY_THREE.subList(10, 20));
        assertThat(second.page()).isEqualTo(2);
        assertThat(second.pages()).isEqualTo(3);
        assertThat(second.total()).isEqualTo(23);
        assertThat(second.hasNext()).isTrue();
        assertThat(InfoPage.of(TWENTY_THREE, 10, 3).entries()).containsExactly(21, 22, 23);
        assertThat(InfoPage.of(TWENTY_THREE, 10, 3).hasNext()).isFalse();
    }

    @Test
    void aRequestOutsideTheListGivesTheNearestPage() {
        assertThat(InfoPage.of(TWENTY_THREE, 10, 9).page()).isEqualTo(3);
        assertThat(InfoPage.of(TWENTY_THREE, 10, 0).page()).isEqualTo(1);
        InfoPage<Integer> empty = InfoPage.of(List.of(), 10, 4);
        assertThat(empty.entries()).isEmpty();
        assertThat(empty.page()).isEqualTo(1);
        assertThat(empty.pages()).isEqualTo(1);
        assertThat(InfoPage.of(TWENTY_THREE.subList(0, 20), 10, 2).hasNext()).isFalse();
    }

    @Test
    void aPageHoldsAtLeastOneEntry() {
        assertThatIllegalArgumentException().isThrownBy(() -> InfoPage.of(TWENTY_THREE, 0, 1));
    }
}
