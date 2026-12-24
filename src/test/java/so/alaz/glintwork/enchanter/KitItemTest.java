package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class KitItemTest {

    private static KitItem item(int stackSize, int amount) {
        return new KitItem("bread", null, stackSize, amount, null, List.of(), List.of(), List.of(), null, null,
            List.of(), null, false, 0, false);
    }

    @Test
    void theAmountIsSplitIntoFullStacksAndTheRest() {
        assertThat(item(64, 1).amounts()).containsExactly(1);
        assertThat(item(64, 64).amounts()).containsExactly(64);
        assertThat(item(64, 70).amounts()).containsExactly(64, 6);
        assertThat(item(16, 48).amounts()).containsExactly(16, 16, 16);
        assertThat(item(1, 3).amounts()).containsExactly(1, 1, 1);
    }

    @Test
    void theSplitHoldsTheWholeAmountInAsManyStacksAsTheEntryCounts() {
        KitItem most = item(64, KitItem.MOST);

        assertThat(most.amounts()).hasSize(most.stacks()).hasSize(Kit.STORAGE);
        assertThat(most.amounts().stream().mapToInt(Integer::intValue).sum()).isEqualTo(KitItem.MOST);
        assertThat(item(4, 9).amounts()).hasSize(item(4, 9).stacks());
    }
}
