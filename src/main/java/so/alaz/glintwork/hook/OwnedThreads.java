package so.alaz.glintwork.hook;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import so.alaz.taffy.platform.Dispatcher;
import so.alaz.taffy.platform.Scheduler;
import so.alaz.taffy.platform.ThreadTag;

/**
 * Runs a task at once when the calling thread is the one the tag names, and hands it to the scheduler otherwise.
 * A task run at once gives a future that is complete: with its result, or with what it threw.
 */
public final class OwnedThreads implements Dispatcher {

    private final Server server;
    private final Scheduler scheduler;

    /**
     * @param server answers which thread the caller is on
     * @param scheduler takes a task for another thread
     */
    public OwnedThreads(Server server, Scheduler scheduler) {
        this.server = server;
        this.scheduler = scheduler;
    }

    @Override
    public <T> CompletableFuture<T> dispatch(ThreadTag tag, Supplier<T> task) {
        if (!owned(tag)) {
            return scheduler.dispatch(tag, task);
        }
        try {
            return CompletableFuture.completedFuture(task.get());
        } catch (Throwable failure) {
            return CompletableFuture.failedFuture(failure);
        }
    }

    private boolean owned(ThreadTag tag) {
        if (tag instanceof ThreadTag.Entity entity) {
            Player player = server.getPlayer(entity.id());
            return player != null && server.isOwnedByCurrentRegion(player);
        }
        return tag instanceof ThreadTag.Global && server.isGlobalTickThread();
    }
}
