package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BudgetTest {

    @Test
    void aBlockGivenBackCanBeTakenAgain() {
        Budget budget = new Budget(0, 1);

        assertThat(budget.takeBlock()).isTrue();
        assertThat(budget.takeBlock()).isFalse();
        budget.returnBlock();
        assertThat(budget.exhausted()).isTrue();
        assertThat(budget.takeBlock()).isTrue();
        assertThat(budget.takeBlock()).isFalse();
    }

    @Test
    void aTargetGivenBackCanBeTakenAgain() {
        Budget budget = new Budget(1, 0);

        assertThat(budget.takeTarget()).isTrue();
        assertThat(budget.takeTarget()).isFalse();
        budget.returnTarget();
        assertThat(budget.exhausted()).isTrue();
        assertThat(budget.takeTarget()).isTrue();
        assertThat(budget.takeTarget()).isFalse();
    }
}
