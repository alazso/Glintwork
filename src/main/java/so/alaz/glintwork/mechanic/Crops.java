package so.alaz.glintwork.mechanic;

import java.util.Map;
import java.util.OptionalInt;
import org.jetbrains.annotations.Nullable;

/**
 * When a crop is grown, how far the farming tools grow it and which crops they plant. The table is fixed: a block
 * type without a row, such as sugar cane, cactus, bamboo, a melon, a pumpkin, hay or a flower, is never grown, never
 * grown further and never planted, whatever block group holds it.
 */
public final class Crops {

    private static final int NEVER = -1;

    private static final Map<String, Row> ROWS = Map.ofEntries(
        Map.entry("wheat", new Row(7, 7, true)),
        Map.entry("carrots", new Row(7, 7, true)),
        Map.entry("potatoes", new Row(7, 7, true)),
        Map.entry("beetroots", new Row(3, 3, true)),
        Map.entry("nether_wart", new Row(3, 3, true)),
        Map.entry("melon_stem", new Row(NEVER, 7, true)),
        Map.entry("pumpkin_stem", new Row(NEVER, 7, true)),
        Map.entry("cocoa", new Row(2, 2, false)),
        Map.entry("sweet_berry_bush", new Row(NEVER, 3, true)),
        // Age 2 of the torchflower crop is the torchflower block, and age 3 of the pitcher crop needs its upper half.
        Map.entry("torchflower_crop", new Row(NEVER, 1, true)),
        Map.entry("pitcher_crop", new Row(4, 2, true)));

    private Crops() {
    }

    /**
     * A crop block as its block data shows it.
     *
     * @param type the id of the block type
     * @param age its age
     * @param maximum the highest age its block data holds
     * @param upper whether it is the upper half of a crop two blocks tall
     */
    public record Crop(String type, int age, int maximum, boolean upper) {
    }

    /**
     * Whether {@code crop} is grown: its type has a row with a ripe age, it is not an upper half, and it reached
     * that age. {@code null} is never grown.
     */
    public static boolean grown(@Nullable Crop crop) {
        Row row = crop == null ? null : ROWS.get(crop.type());
        return row != null && row.ripe() != NEVER && !crop.upper() && crop.age() >= row.ripe();
    }

    /**
     * Whether a block of {@code type} has a ripe age, so that {@link #grown} can ever hold for it. A type without
     * one, such as a melon, hay, sugar cane or a melon stem, is never harvested.
     */
    public static boolean ripens(String type) {
        Row row = ROWS.get(type);
        return row != null && row.ripe() != NEVER;
    }

    /**
     * The age {@code stages} more stages give {@code crop}, never past the last stage of its row nor past its
     * maximum, or empty when its type has no row, it is an upper half, it is at that last stage already, or
     * {@code stages} is below 1.
     */
    public static OptionalInt next(Crop crop, int stages) {
        Row row = ROWS.get(crop.type());
        if (row == null || crop.upper() || stages < 1) {
            return OptionalInt.empty();
        }
        int last = Math.min(row.last(), crop.maximum());
        if (crop.age() >= last) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(stages >= last - crop.age() ? last : crop.age() + stages);
    }

    /** Whether the farming tools place a block of {@code type}: one of the ten crops grown from a seed. */
    public static boolean plantable(String type) {
        Row row = ROWS.get(type);
        return row != null && row.plantable();
    }

    /**
     * One crop of the table.
     *
     * @param ripe the age at which it is grown, {@link #NEVER} for a crop that is never harvested
     * @param last the highest age the farming tools grow it to
     * @param plantable whether the farming tools place it
     */
    private record Row(int ripe, int last, boolean plantable) {
    }
}
