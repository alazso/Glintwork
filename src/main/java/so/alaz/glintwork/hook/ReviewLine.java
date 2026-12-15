package so.alaz.glintwork.hook;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The lines of {@code transactions.log}. A line is a list of fields with a tab between them. In a field a
 * backslash is written as two, a tab as {@code \t}, a line feed as {@code \n} and a carriage return as {@code \r}.
 * An {@code OPEN} line holds the reference, the time, the outcome, the id and the name of the player, the kind, the
 * currency, the amount, the goods and the error. A {@code RESOLVED} line holds the reference, the time and the
 * name of the admin.
 */
public final class ReviewLine {

    private static final String OPEN = "OPEN";
    private static final String RESOLVED = "RESOLVED";

    private ReviewLine() {
    }

    /** The line that lists {@code entry}. */
    public static String open(ReviewEntry entry) {
        return join(OPEN, entry.reference(), entry.time().toString(), entry.outcome().name(),
            entry.player().toString(), entry.playerName(), entry.kind(), entry.currency(), entry.amount(),
            entry.items(), entry.error());
    }

    /** The line that marks the entry of {@code reference} resolved by {@code admin}. */
    public static String resolved(String reference, Instant time, String admin) {
        return join(RESOLVED, reference, time.toString(), admin.isEmpty() ? ReviewEntry.NONE : admin);
    }

    /**
     * What {@code lines} leave open.
     *
     * @param open the listed entries no line resolves, oldest first
     * @param unreadable how many lines are neither a listing nor a resolution
     * @param references the reference of every listing and every resolution, open or not
     */
    public record Replay(List<ReviewEntry> open, int unreadable, Set<String> references) {

        /** Copies the entries and the references. */
        public Replay {
            open = List.copyOf(open);
            references = Set.copyOf(references);
        }
    }

    /**
     * Reads the lines of a file. A resolution ends one listing of its reference: the oldest open one above its
     * line, or the next one below it when none stands above. An empty line is passed over.
     */
    public static Replay replay(List<String> lines) {
        List<ReviewEntry> listed = new ArrayList<>();
        Map<String, Integer> waiting = new HashMap<>();
        Set<String> references = new HashSet<>();
        int unreadable = 0;
        for (String line : lines) {
            if (line.isBlank()) {
                continue;
            }
            List<String> fields = split(line);
            ReviewEntry entry = fields == null ? null : entry(fields);
            if (entry != null) {
                references.add(entry.reference());
                if (waiting.getOrDefault(entry.reference(), 0) > 0) {
                    waiting.merge(entry.reference(), -1, Integer::sum);
                } else {
                    listed.add(entry);
                }
            } else if (fields != null && fields.size() == 4 && fields.getFirst().equals(RESOLVED)) {
                String reference = fields.get(1);
                references.add(reference);
                if (!remove(listed, reference)) {
                    waiting.merge(reference, 1, Integer::sum);
                }
            } else {
                unreadable++;
            }
        }
        return new Replay(listed.stream().sorted(Comparator.comparing(ReviewEntry::time)).toList(), unreadable,
            references);
    }

    /** Takes the first entry of {@code reference} out of {@code listed}. Gives whether there was one. */
    private static boolean remove(List<ReviewEntry> listed, String reference) {
        for (int index = 0; index < listed.size(); index++) {
            if (listed.get(index).reference().equals(reference)) {
                listed.remove(index);
                return true;
            }
        }
        return false;
    }

    private static @Nullable ReviewEntry entry(List<String> fields) {
        if (fields.size() != 11 || !fields.getFirst().equals(OPEN)) {
            return null;
        }
        try {
            return new ReviewEntry(fields.get(1), Instant.parse(fields.get(2)), ExchangeOutcome.valueOf(fields.get(3)),
                UUID.fromString(fields.get(4)), fields.get(5), fields.get(6), fields.get(7), fields.get(8),
                fields.get(9), fields.get(10));
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    private static String join(String... fields) {
        StringBuilder line = new StringBuilder();
        for (String field : fields) {
            if (!line.isEmpty()) {
                line.append('\t');
            }
            for (int index = 0; index < field.length(); index++) {
                char letter = field.charAt(index);
                switch (letter) {
                    case '\\' -> line.append("\\\\");
                    case '\t' -> line.append("\\t");
                    case '\n' -> line.append("\\n");
                    case '\r' -> line.append("\\r");
                    default -> line.append(letter);
                }
            }
        }
        return line.toString();
    }

    /** The fields of {@code line}, or {@code null} when a backslash is followed by a letter no field is written with. */
    private static @Nullable List<String> split(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        for (int index = 0; index < line.length(); index++) {
            char letter = line.charAt(index);
            if (letter == '\t') {
                fields.add(field.toString());
                field.setLength(0);
            } else if (letter != '\\') {
                field.append(letter);
            } else if (++index == line.length()) {
                return null;
            } else {
                switch (line.charAt(index)) {
                    case '\\' -> field.append('\\');
                    case 't' -> field.append('\t');
                    case 'n' -> field.append('\n');
                    case 'r' -> field.append('\r');
                    default -> {
                        return null;
                    }
                }
            }
        }
        fields.add(field.toString());
        return fields;
    }
}
