package so.alaz.glintwork.hook;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Dispatcher;
import so.alaz.taffy.platform.ThreadTag;

/** A dispatcher that runs each task at once, writes down the tag it was for and refuses the uses a test names. */
final class FakeThreads implements Dispatcher {

    final List<ThreadTag> tags = new ArrayList<>();
    @Nullable RuntimeException failure;
    private final Map<ThreadTag, Set<Integer>> refused = new HashMap<>();
    private final Map<ThreadTag, Integer> uses = new HashMap<>();

    /** Refuses the use of {@code tag} with this number, the first being 1. */
    void refuse(ThreadTag tag, int use) {
        refused.computeIfAbsent(tag, key -> new HashSet<>()).add(use);
    }

    @Override
    public <T> CompletableFuture<T> dispatch(ThreadTag tag, Supplier<T> task) {
        if (failure != null) {
            throw failure;
        }
        tags.add(tag);
        int use = uses.merge(tag, 1, Integer::sum);
        if (refused.getOrDefault(tag, Set.of()).contains(use)) {
            return CompletableFuture.failedFuture(new RejectedExecutionException("refused"));
        }
        try {
            return CompletableFuture.completedFuture(task.get());
        } catch (RuntimeException thrown) {
            return CompletableFuture.failedFuture(thrown);
        }
    }
}
