package so.alaz.glintwork.mechanic;

import java.util.UUID;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

/** The player whose main-hand tool takes no damage while a break runs on the calling thread. */
public final class Spared {

    private static final ThreadLocal<UUID> COVERED = new ThreadLocal<>();

    private Spared() {
    }

    /** Runs {@code task} with {@code player} covered on this thread; the cover ends when it returns or throws. */
    public static <T> T during(UUID player, Supplier<T> task) {
        UUID before = COVERED.get();
        COVERED.set(player);
        try {
            return task.get();
        } finally {
            restore(before);
        }
    }

    private static void restore(@Nullable UUID before) {
        if (before == null) {
            COVERED.remove();
        } else {
            COVERED.set(before);
        }
    }

    /** Whether {@code player} is covered on this thread. */
    public static boolean covers(UUID player) {
        return player.equals(COVERED.get());
    }
}
