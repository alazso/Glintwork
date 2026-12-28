package so.alaz.glintwork.service;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.bukkit.Server;
import org.bukkit.entity.Entity;

/**
 * The thread checks of the API.
 *
 * @param tick whether the calling thread is a server tick thread
 * @param owns whether the calling thread owns an entity
 */
public record Threads(BooleanSupplier tick, Predicate<Entity> owns) {

    /** The checks of {@code server}: {@code isPrimaryThread}, true on every tick thread on Folia, and ownership. */
    public static Threads of(Server server) {
        return new Threads(server::isPrimaryThread, server::isOwnedByCurrentRegion);
    }
}
