package so.alaz.glintwork.ce;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import so.alaz.glintwork.item.SlotLimit;

/**
 * Which permissions of Glintwork stand for each permission of CrazyEnchantments 2.9.0, in the order of the table
 * shipped inside the plugin jar. Immutable.
 */
public final class CePermissions {

    /** The start of every permission of CrazyEnchantments. */
    public static final String PREFIX = "crazyenchantments.";

    private static final String RESOURCE = "/ce-permissions.properties";
    private static final String NONE = "none";
    private static final String NUMBER = "<n>";
    private static final String ENCHANTMENT = "<enchantment>";
    private static final String KIT = "<kit>";
    private static final String ANY = "*";

    private final List<Row> rows;

    private CePermissions(List<Row> rows) {
        this.rows = List.copyOf(rows);
    }

    /**
     * One line of the table.
     *
     * @param source the permission of CrazyEnchantments, which may hold {@code <n>}, {@code <enchantment>} or
     *     {@code <kit>} for a part that varies
     * @param nodes the permissions of Glintwork that stand for it, none for a permission without one
     */
    public record Row(String source, List<String> nodes) {

        /** Copies the list. */
        public Row {
            nodes = List.copyOf(nodes);
        }
    }

    /** What the table says of one permission a server holds. */
    public sealed interface Match permits Nodes, None, Wildcard, Number, Enchantment, Unread {
    }

    /**
     * The permissions of Glintwork that stand for it.
     *
     * @param nodes the permissions, with the number or the enchantment id of the held permission filled in
     */
    public record Nodes(List<String> nodes) implements Match {

        /** Copies the list. */
        public Nodes {
            nodes = List.copyOf(nodes);
        }
    }

    /** No permission of Glintwork stands for it. */
    public record None() implements Match {
    }

    /** It holds {@code *} for a number or an enchantment, or ends in {@code .*}, and is no line of the table. */
    public record Wildcard() implements Match {
    }

    /** It is a limit permission whose number Glintwork does not read. */
    public record Number() implements Match {
    }

    /**
     * It denies an enchantment CrazyEnchantments 2.9.0 does not have.
     *
     * @param key the enchantment key the permission names
     */
    public record Enchantment(String key) implements Match {
    }

    /** CrazyEnchantments 2.9.0 does not read it. */
    public record Unread() implements Match {
    }

    /**
     * Reads the table shipped inside the plugin jar.
     *
     * @throws IllegalStateException when the jar holds no table
     * @throws UncheckedIOException when the table cannot be read
     */
    public static CePermissions load() {
        try (InputStream stream = CePermissions.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("the jar holds no " + RESOURCE);
            }
            return of(new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).lines().toList());
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /**
     * A table of {@code lines}, each a permission of CrazyEnchantments, {@code =} and the permissions of Glintwork
     * with commas between them, or {@code none}. A blank line and a line that starts with {@code #} are left out.
     *
     * @throws IllegalArgumentException when a line has no {@code =}
     */
    static CePermissions of(List<String> lines) {
        List<Row> rows = new ArrayList<>();
        for (String line : lines) {
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("#")) {
                continue;
            }
            int equals = text.indexOf('=');
            if (equals < 0) {
                throw new IllegalArgumentException(text + " has no =");
            }
            String value = text.substring(equals + 1).strip();
            rows.add(new Row(text.substring(0, equals).strip(), value.equals(NONE) ? List.of()
                : Arrays.stream(value.split(",")).map(String::strip).filter(node -> !node.isEmpty()).toList()));
        }
        return new CePermissions(rows);
    }

    /** The lines of the table, in the order of the file. */
    public List<Row> rows() {
        return rows;
    }

    /** One text for each line of the table: the permission, a colon and what stands for it, or {@code none}. */
    public List<String> table() {
        return rows.stream().map(row -> row.source() + ": "
            + (row.nodes().isEmpty() ? NONE : String.join(", ", row.nodes()))).toList();
    }

    /**
     * What the table says of the permission {@code key}, without regard to letter case. A line that names
     * {@code key} whole comes first, then a kit, a limit and a denied enchantment, then a wildcard. A limit or a
     * denied enchantment whose varying part is {@code *} is a wildcard, and one whose varying part holds a dot is
     * not read. A kit is filled in as {@link CeKitIds#id} gives its id, and {@code *} for a kit stays {@code *}.
     *
     * @param aliases gives the Glintwork id of a denied enchantment
     */
    public Match match(String key, CeAliases aliases) {
        String lower = key.toLowerCase(Locale.ROOT);
        for (Row row : rows) {
            if (!varies(row) && row.source().equals(lower)) {
                return row.nodes().isEmpty() ? new None() : new Nodes(row.nodes());
            }
        }
        for (String part : List.of(KIT, NUMBER, ENCHANTMENT)) {
            for (Row row : rows) {
                Optional<Match> match = row.source().contains(part) ? vary(row, part, lower, aliases)
                    : Optional.empty();
                if (match.isPresent()) {
                    return match.get();
                }
            }
        }
        return lower.endsWith(".*") ? new Wildcard() : new Unread();
    }

    private static boolean varies(Row row) {
        return row.source().contains(KIT) || row.source().contains(NUMBER) || row.source().contains(ENCHANTMENT);
    }

    /** What {@code row}, whose permission holds {@code part}, says of {@code key}, or empty when it is not of it. */
    private static Optional<Match> vary(Row row, String part, String key, CeAliases aliases) {
        int at = row.source().indexOf(part);
        String before = row.source().substring(0, at);
        String after = row.source().substring(at + part.length());
        if (!key.startsWith(before) || !key.endsWith(after) || key.length() <= before.length() + after.length()) {
            return Optional.empty();
        }
        String value = key.substring(before.length(), key.length() - after.length());
        if (value.indexOf('.') >= 0) {
            return Optional.empty();
        }
        if (part.equals(KIT)) {
            return Optional.of(row.nodes().isEmpty() ? new None()
                : filled(row, part, value.equals(ANY) ? ANY : CeKitIds.id(value)));
        }
        if (value.equals(ANY)) {
            return Optional.of(new Wildcard());
        }
        if (part.equals(NUMBER)) {
            OptionalInt number = SlotLimit.number(before, key);
            return Optional.of(number.isEmpty() ? new Number()
                : filled(row, part, Integer.toString(number.getAsInt())));
        }
        Optional<String> id = aliases.id(value);
        return Optional.of(id.isEmpty() ? new Enchantment(value) : filled(row, part, id.get()));
    }

    private static Match filled(Row row, String part, String value) {
        return new Nodes(row.nodes().stream().map(node -> node.replace(part, value)).toList());
    }
}
