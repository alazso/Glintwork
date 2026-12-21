package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class ExecutionTest {

    @Test
    void awayRunsTheTaskInsideACopyOfTheFrameWithItsOwnBudget() throws InterruptedException {
        Execution.Frame frame = new Execution.Frame("boom", 1, new Budget(8, 4));
        frame.recorded().add("boom#0#melee_hit#FIRED");
        AtomicReference<Runnable> away = new AtomicReference<>();
        AtomicReference<Execution.Frame> seen = new AtomicReference<>();

        Execution.run(frame, () -> away.set(Execution.away(() -> seen.set(Execution.current()))));
        Thread other = new Thread(away.get());
        other.start();
        other.join();

        Execution.Frame copy = seen.get();
        assertThat(copy).isNotNull().isNotSameAs(frame);
        assertThat(copy.enchantment()).isEqualTo("boom");
        assertThat(copy.depth()).isEqualTo(1);
        assertThat(copy.budget()).isNotSameAs(frame.budget());
        assertThat(copy.budget().takeTarget()).isFalse();
        assertThat(copy.budget().takeBlock()).isFalse();
        assertThat(copy.recorded()).isEmpty();
        assertThat(frame.recorded()).containsExactly("boom#0#melee_hit#FIRED");
        assertThat(frame.budget().takeTarget()).isTrue();
        assertThat(Execution.current()).isNull();
    }

    @Test
    void awayClosesTheCopyWhenTheTaskReturns() {
        AtomicReference<Runnable> away = new AtomicReference<>();
        Execution.run(new Execution.Frame("boom", 0, new Budget(1, 1)),
            () -> away.set(Execution.away(() -> assertThat(Execution.generated()).isTrue())));

        away.get().run();

        assertThat(Execution.generated()).isFalse();
    }

    @Test
    void awayWithoutAFrameRunsTheTaskAsIs() {
        Runnable task = () -> { };

        assertThat(Execution.away(task)).isSameAs(task);
    }
}
