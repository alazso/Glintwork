package so.alaz.glintwork.mechanic;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The blocks one break takes beyond the mined block, in the order they are broken, and what was left.
 *
 * @param blocks the blocks to break
 * @param skipped how many blocks of the group were left, by reason
 * @param unloadedChunks the chunks that were not read because they are not loaded
 * @param unownedChunks the chunks that were not read because another region thread owns them
 * @param capped whether a block was left because the plan reached its limit
 * @param searchLimit whether the search stopped after {@link BlockPlanner#MAX_READS} reads
 * @param noCanopy whether the logs were taken for a build because no log above the mined one carries a crown
 * @param origin the mined block
 * @param connected whether a block of the plan breaks only next to the mined block or a block the run broke
 * @param crops whether the blocks are crops, checked again before each break by their type and whether they are
 *     grown, with nothing around them looked at
 */
public record Plan(List<Planned> blocks, Map<Skip, Integer> skipped, int unloadedChunks, int unownedChunks,
                   boolean capped, boolean searchLimit, boolean noCanopy, Pos origin, boolean connected,
                   boolean crops) {

    /** Copies the list and the map. */
    public Plan {
        blocks = List.copyOf(blocks);
        skipped = skipped.isEmpty() ? Map.of() : Map.copyOf(new EnumMap<>(skipped));
    }

    /** How many blocks were left for {@code reason}. */
    public int skipped(Skip reason) {
        return skipped.getOrDefault(reason, 0);
    }

    /**
     * One block to break.
     *
     * @param pos where it is
     * @param type the id of its type when it was planned
     */
    public record Planned(Pos pos, String type) {
    }
}
