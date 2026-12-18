package so.alaz.glintwork.drop.bukkit;

import java.util.Objects;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import so.alaz.glintwork.drop.PendingXp;

/** Settles the XP held for a block break once every handler that may cancel it has run. */
public final class PendingXpListener implements Listener {

    private final PendingXp pending;

    /** @param pending the XP held for breaks in progress */
    public PendingXpListener(PendingXp pending) {
        this.pending = Objects.requireNonNull(pending, "pending");
    }

    /** Counts the XP held for the break when it stands and drops it when it was cancelled. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBreak(BlockBreakEvent event) {
        pending.settle(event, event.isCancelled());
    }
}
