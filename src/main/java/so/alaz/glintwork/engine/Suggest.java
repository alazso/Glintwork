package so.alaz.glintwork.engine;

import java.util.Collection;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/** Builds the fix of an error about a name that is not one of a known set. */
public final class Suggest {

    private static final int LISTED = 12;

    private Suggest() {
    }

    /**
     * The fix for {@code given}: the closest known name when one is within two edits, otherwise the known names.
     *
     * @param given the name the file holds
     * @param known the accepted names
     * @return a clause without a full stop, such as {@code use potion} or {@code use one of: heal, potion}
     */
    public static String fix(String given, Collection<String> known) {
        if (known.isEmpty()) {
            return "remove it, because this build has none to choose from";
        }
        String closest = closest(given, known);
        if (closest != null) {
            return "use " + closest;
        }
        List<String> sorted = known.stream().sorted().toList();
        if (sorted.size() <= LISTED) {
            return "use one of: " + String.join(", ", sorted);
        }
        return "use one of: " + String.join(", ", sorted.subList(0, LISTED)) + " and " + (sorted.size() - LISTED)
            + " more";
    }

    /**
     * The known name closest to {@code given}, the first in alphabetical order among equals, or {@code null} when
     * none is within two edits.
     */
    public static @Nullable String closest(String given, Collection<String> known) {
        String closest = null;
        int best = 3;
        for (String candidate : known.stream().sorted().toList()) {
            int distance = distance(given, candidate);
            if (distance < best) {
                best = distance;
                closest = candidate;
            }
        }
        return closest;
    }

    static int distance(String first, String second) {
        int[] previous = new int[second.length() + 1];
        int[] current = new int[second.length() + 1];
        for (int column = 0; column <= second.length(); column++) {
            previous[column] = column;
        }
        for (int row = 1; row <= first.length(); row++) {
            current[0] = row;
            for (int column = 1; column <= second.length(); column++) {
                int substitution = previous[column - 1] + (first.charAt(row - 1) == second.charAt(column - 1) ? 0 : 1);
                current[column] = Math.min(substitution, Math.min(previous[column], current[column - 1]) + 1);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[second.length()];
    }
}
