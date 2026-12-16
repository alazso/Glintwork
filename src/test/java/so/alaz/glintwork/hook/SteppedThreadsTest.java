package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.ThreadTag;

class SteppedThreadsTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final ThreadTag ENTITY = ThreadTag.entity(PLAYER);

    private final SteppedThreads threads = new SteppedThreads();
    private final List<String> ran = new ArrayList<>();

    private CompletableFuture<String> task(ThreadTag tag, String name) {
        return threads.dispatch(tag, () -> {
            ran.add(name);
            return name;
        });
    }

    @Test
    void theSteppedModeHoldsEveryTaskUntilItIsStepped() {
        CompletableFuture<String> held = task(ENTITY, "entity");

        assertThat(held).isNotDone();
        assertThat(threads.waiting()).isEqualTo(1);
        assertThat(threads.step()).isTrue();
        assertThat(held).isCompletedWithValue("entity");
        assertThat(threads.step()).isFalse();
    }

    @Test
    void paperRunsEveryTaskOnTheStackOfTheCaller() {
        threads.paper();

        assertThat(task(ENTITY, "entity")).isCompletedWithValue("entity");
        assertThat(task(ThreadTag.GLOBAL, "global")).isCompletedWithValue("global");
        assertThat(threads.waiting()).isZero();
    }

    @Test
    void paperHoldsATaskForTheAsyncThread() {
        threads.paper();

        CompletableFuture<String> async = task(ThreadTag.ASYNC, "async");

        assertThat(async).isNotDone();
        assertThat(threads.waiting()).isEqualTo(1);
        threads.drain();
        assertThat(async).isCompletedWithValue("async");
    }

    @Test
    void aTaskThatThrowsAnErrorFailsItsFuture() {
        threads.paper();
        AssertionError thrown = new AssertionError("thrown");

        CompletableFuture<String> failed = threads.dispatch(ThreadTag.GLOBAL, () -> {
            throw thrown;
        });

        assertThat(failed).isCompletedExceptionally();
        assertThat(failed.exceptionNow()).isSameAs(thrown);
    }

    @Test
    void foliaRunsATaskOnAThreadTheCallerOwnsAndHoldsTheOthers() {
        threads.folia(ENTITY);

        assertThat(task(ENTITY, "entity")).isCompletedWithValue("entity");
        CompletableFuture<String> global = task(ThreadTag.GLOBAL, "global");
        global.thenRun(() -> {
            task(ThreadTag.GLOBAL, "global again");
            task(ENTITY, "entity again");
        });

        assertThat(global).isNotDone();
        threads.step();
        assertThat(ran).containsExactly("entity", "global", "global again");
        threads.drain();
        assertThat(ran).containsExactly("entity", "global", "global again", "entity again");
    }

    @Test
    void laterHoldsATaskWhateverThreadTheCallerOwns() {
        threads.paper();

        CompletableFuture<Boolean> later = threads.later(ENTITY, () -> ran.add("later"));

        assertThat(later).isNotDone();
        threads.drain();
        assertThat(later).isCompletedWithValue(true);
    }

    @Test
    void aStopAndALeaveRefuseTasks() {
        CompletableFuture<String> held = task(ThreadTag.GLOBAL, "global");
        threads.leave(PLAYER);

        assertThat(task(ENTITY, "entity")).isCompletedExceptionally();
        assertThat(threads.later(ENTITY, () -> true)).isCompletedExceptionally();
        threads.stop();
        assertThat(held).isCompletedExceptionally();
        threads.paper();
        assertThat(task(ThreadTag.GLOBAL, "global")).isCompletedExceptionally();
        assertThat(ran).isEmpty();
    }
}
