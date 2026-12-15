package so.alaz.glintwork.hook;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The experience of players, held in a map. A player the map lacks is offline. */
final class MemoryBars implements XpBars {

    final Map<UUID, Bar> bars = new HashMap<>();
    final List<Bar> writes = new ArrayList<>();

    @Override
    public @Nullable Bar read(UUID player) {
        return bars.get(player);
    }

    @Override
    public void write(UUID player, Bar bar) {
        if (!bars.containsKey(player)) {
            throw new IllegalStateException("offline");
        }
        bars.put(player, bar);
        writes.add(bar);
    }
}
