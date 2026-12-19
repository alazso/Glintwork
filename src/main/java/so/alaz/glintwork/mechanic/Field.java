package so.alaz.glintwork.mechanic;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The blocks one use of a farming tool changes beyond what the server changes itself, in the order they are
 * changed, and what was left.
 *
 * @param targets the positions to change
 * @param skipped how many blocks of the block group were left, by reason
 * @param unloadedChunks the chunks that were not read because they are not loaded
 * @param unownedChunks the chunks that were not read because another region thread owns them
 */
public record Field(List<Pos> targets, Map<Skip, Integer> skipped, int unloadedChunks, int unownedChunks) {

    /** Copies the list and the map. */
    public Field {
        targets = List.copyOf(targets);
        skipped = skipped.isEmpty() ? Map.of() : Map.copyOf(new EnumMap<>(skipped));
    }

    /** How many blocks were left for {@code reason}. */
    public int skipped(Skip reason) {
        return skipped.getOrDefault(reason, 0);
    }
}
