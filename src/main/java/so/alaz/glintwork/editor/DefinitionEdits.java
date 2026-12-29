package so.alaz.glintwork.editor;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.ce.DefinitionEdit;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.taffy.config.AtomicWriter;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.config.YamlFolder;

/**
 * Reads a definition file of the {@code enchantments} folder, sets its max-level, item groups and categories, and
 * saves it. Every other byte of the text stays as it was, comments and line endings included: a key is set only
 * where its value is written on the line of the key, and an edit that would change any other value of the file is
 * refused. An edit is also refused when the file, read as a load reads it, gives an error at a key the edit sets.
 * Errors at other keys do not hold an edit back, so a broken file can be fixed one key at a time.
 *
 * <p>Nothing here runs on a thread of its own. {@link #read} and {@link #write} block the calling thread on file
 * I/O; {@link #edit} needs the thread the parser asks for. Each call reads the file anew, so calls for different
 * files or viewers may run at the same time; {@link #write} saves only over the bytes it is given the revision of.
 */
public final class DefinitionEdits {

    /** Reads one definition file against the item groups and categories in effect, as a load does. */
    @FunctionalInterface
    public interface Parser {

        /**
         * @throws ConfigLoadException with the problems of the file when it has an error
         */
        YamlFolder.Parsed<EnchantmentDefinition> parse(String id, String fileName, YamlConfiguration yaml)
            throws ConfigLoadException;
    }

    /** How many copies of earlier versions of one file the backups folder keeps. */
    public static final int KEPT = 20;

    private static final String SUFFIX = ".yml";
    private static final long MAX_BYTES = 16L * 1024 * 1024;
    private static final Pattern PLAIN = Pattern.compile("[a-z][a-z0-9_]*");
    private static final Set<String> WORDS = Set.of("y", "yes", "n", "no", "true", "false", "on", "off", "null");
    private static final Pattern ENTRY = Pattern.compile("([ \\t]*)-[ \\t]+[^\\s#\"'\\[\\]{},&*!|>%@`]+[ \\t]*");
    private static final Pattern VERSION = Pattern.compile("-?\\d{1,9}");
    private static final Pattern OTHER_BREAK = Pattern.compile("\\r(?!\\n)|[\\u0085\\u2028\\u2029]");

    private final Path folder;
    private final Path backups;
    private final Parser parser;

    /**
     * @param folder the {@code enchantments} folder
     * @param backups the folder that keeps a copy of each file before a save changes it
     * @param parser reads a file as a load does
     */
    public DefinitionEdits(Path folder, Path backups, Parser parser) {
        this.folder = Objects.requireNonNull(folder, "folder").toAbsolutePath().normalize();
        this.backups = Objects.requireNonNull(backups, "backups");
        this.parser = Objects.requireNonNull(parser, "parser");
    }

    /**
     * Whether the editor works on a file of this name: a name of a file directly in the folder, not starting with a
     * dot, ending in {@code .yml} in any letter case, as a load reads it.
     */
    public static boolean editable(String file) {
        return file.length() > SUFFIX.length() && !file.startsWith(".") && file.indexOf('/') < 0
            && file.indexOf('\\') < 0 && file.regionMatches(true, file.length() - SUFFIX.length(), SUFFIX, 0,
            SUFFIX.length());
    }

    /**
     * Reads the file. Blocks on the read.
     *
     * @throws DefinitionRefusal {@link DefinitionRefusal.Reason#GONE}, {@link DefinitionRefusal.Reason#NOT_TEXT}
     *     or {@link DefinitionRefusal.Reason#FAILED}
     * @throws IllegalArgumentException when the editor does not work on a file of this name
     */
    public DefinitionText read(String file) throws DefinitionRefusal {
        Path path = path(file);
        byte[] bytes;
        try {
            if (!Files.isRegularFile(path)) {
                throw new DefinitionRefusal(DefinitionRefusal.Reason.GONE, null);
            }
            if (Files.size(path) > MAX_BYTES) {
                throw new DefinitionRefusal(DefinitionRefusal.Reason.NOT_TEXT, null);
            }
            bytes = Files.readAllBytes(path);
        } catch (NoSuchFileException gone) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.GONE, null);
        } catch (IOException failure) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.FAILED, failure.getClass().getSimpleName(), failure);
        }
        try {
            String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
            return new DefinitionText(file, text, AtomicWriter.revision(bytes));
        } catch (CharacterCodingException notText) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.NOT_TEXT, null);
        }
    }

    /**
     * What {@code text} holds for the keys the editor sets, with each key the editor could not set and read back as
     * set without changing another value of the file marked fixed. Runs on any thread.
     *
     * @throws DefinitionRefusal {@link DefinitionRefusal.Reason#NOT_YAML} or {@link DefinitionRefusal.Reason#NEWER}
     */
    public DefinitionValues values(DefinitionText text) throws DefinitionRefusal {
        YamlConfiguration yaml = yaml(text);
        if (version(yaml.get(DefinitionParser.VERSION_KEY)) > DefinitionParser.VERSION) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.NEWER, null);
        }
        Integer maxLevel = maxLevel(yaml);
        List<String> groups = entries(yaml, DefinitionKey.GROUPS);
        List<String> categories = entries(yaml, DefinitionKey.CATEGORIES);
        Set<DefinitionKey> fixed = EnumSet.noneOf(DefinitionKey.class);
        for (DefinitionKey key : DefinitionKey.values()) {
            DefinitionChange probe = switch (key) {
                case MAX_LEVEL -> new DefinitionChange(Integer.valueOf(1).equals(maxLevel) ? 2 : 1, null, null);
                case GROUPS -> new DefinitionChange(null, groups.equals(List.of("a")) ? List.of("b") : List.of("a"),
                    null);
                case CATEGORIES -> new DefinitionChange(null, null, categories.isEmpty() ? List.of("a") : List.of());
            };
            try {
                readBack(text, yaml, probe);
            } catch (DefinitionRefusal refusal) {
                fixed.add(key);
            }
        }
        return new DefinitionValues(text.file(), text.revision(), maxLevel, groups, categories, fixed);
    }

    /**
     * {@code text} with the keys of {@code change} set. Needs the thread the parser asks for.
     *
     * @throws DefinitionRefusal {@link DefinitionRefusal.Reason#NOT_YAML}, {@link DefinitionRefusal.Reason#FORM},
     *     {@link DefinitionRefusal.Reason#ERROR} or {@link DefinitionRefusal.Reason#FAILED}
     */
    public String edit(DefinitionText text, DefinitionChange change) throws DefinitionRefusal {
        YamlConfiguration before = yaml(text);
        if (change.empty()) {
            return text.text();
        }
        Edited edited = readBack(text, before, change);
        List<DefinitionKey> changed = edited.changed();
        YamlConfiguration after = edited.yaml();
        String id = text.file().substring(0, text.file().length() - SUFFIX.length());
        try {
            parser.parse(id, text.file(), after);
        } catch (ConfigLoadException failure) {
            for (ConfigProblem problem : failure.problems()) {
                String path = problem.path();
                if (problem.severity() == ConfigProblem.Severity.ERROR && path != null
                    && changed.stream().anyMatch(key -> key.covers(path))) {
                    throw new DefinitionRefusal(DefinitionRefusal.Reason.ERROR, path + " " + problem.message());
                }
            }
        } catch (RuntimeException failure) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.FAILED, failure.getClass().getSimpleName(), failure);
        }
        return edited.text();
    }

    private record Edited(String text, YamlConfiguration yaml, List<DefinitionKey> changed) {
    }

    /**
     * {@code text} with the keys of {@code change} set, read back: each key set holds what the change gives it,
     * and every other value of the file is as it was.
     */
    private static Edited readBack(DefinitionText text, YamlConfiguration before, DefinitionChange change)
        throws DefinitionRefusal {
        List<DefinitionKey> changed = new ArrayList<>();
        String edited = text.text();
        if (change.maxLevel() != null) {
            edited = apply(edited, before, DefinitionKey.MAX_LEVEL, Integer.toString(change.maxLevel()));
            changed.add(DefinitionKey.MAX_LEVEL);
        }
        if (change.groups() != null) {
            edited = apply(edited, before, DefinitionKey.GROUPS, flow(change.groups()));
            changed.add(DefinitionKey.GROUPS);
        }
        if (change.categories() != null) {
            edited = apply(edited, before, DefinitionKey.CATEGORIES, flow(change.categories()));
            changed.add(DefinitionKey.CATEGORIES);
        }
        DefinitionKey first = changed.getFirst();
        YamlConfiguration after;
        try {
            after = StrictYaml.parse(edited, text.file());
        } catch (ConfigLoadException broken) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.FORM, first.key());
        }
        if (change.maxLevel() != null && !change.maxLevel().equals(maxLevel(after))) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.FORM, DefinitionKey.MAX_LEVEL.key());
        }
        for (DefinitionKey key : List.of(DefinitionKey.GROUPS, DefinitionKey.CATEGORIES)) {
            List<String> wanted = key == DefinitionKey.GROUPS ? change.groups() : change.categories();
            if (wanted != null && !wanted.equals(entries(after, key))) {
                throw new DefinitionRefusal(DefinitionRefusal.Reason.FORM, key.key());
            }
        }
        if (!leaves(before, changed).equals(leaves(after, changed))) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.FORM, first.key());
        }
        return new Edited(edited, after, List.copyOf(changed));
    }

    /**
     * Saves {@code edited} as the file {@code base} was read from, when the file still holds the bytes {@code base}
     * was read from, and keeps a copy of those bytes in the backups folder. Blocks on the write.
     *
     * @throws DefinitionRefusal {@link DefinitionRefusal.Reason#CHANGED} or {@link DefinitionRefusal.Reason#FAILED};
     *     the file is unchanged then
     */
    public void write(DefinitionText base, String edited) throws DefinitionRefusal {
        try {
            AtomicWriter.Result result = AtomicWriter.replace(path(base.file()), edited, base.revision(), backups,
                KEPT);
            if (result instanceof AtomicWriter.Conflict) {
                throw new DefinitionRefusal(DefinitionRefusal.Reason.CHANGED, null);
            }
        } catch (IOException failure) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.FAILED, failure.getClass().getSimpleName(), failure);
        }
    }

    private Path path(String file) {
        Path path = folder.resolve(file).normalize();
        if (!editable(file) || !folder.equals(path.getParent())) {
            throw new IllegalArgumentException("not a definition file of the folder: " + file);
        }
        return path;
    }

    private static YamlConfiguration yaml(DefinitionText text) throws DefinitionRefusal {
        try {
            return StrictYaml.parse(text.text(), text.file());
        } catch (ConfigLoadException broken) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.NOT_YAML, broken.getMessage());
        }
    }

    private static String apply(String text, YamlConfiguration before, DefinitionKey key, String value)
        throws DefinitionRefusal {
        return set(text, before, key, value)
            .orElseThrow(() -> new DefinitionRefusal(DefinitionRefusal.Reason.FORM, key.key()));
    }

    /**
     * {@code text} with {@code key} set to {@code value}. A value written on the line of its key is replaced there,
     * keeping a comment after it; a list written as a block of plain entries, one {@code - id} on each line, is
     * replaced by one line; a missing key is added before the first of {@code triggers}, {@code passive} and
     * {@code mechanic}. Empty for another form: several lines starting with the key, a key no line starts with as a
     * quoted one, a value over several lines, and every key of a text that breaks lines on another character than
     * a line feed.
     */
    private static Optional<String> set(String text, YamlConfiguration before, DefinitionKey key, String value) {
        if (OTHER_BREAK.matcher(text).find()) {
            return Optional.empty();
        }
        String start = key.key() + ":";
        List<String> lines = lines(text);
        int at = -1;
        for (int index = 0; index < lines.size(); index++) {
            if (lines.get(index).startsWith(start)) {
                if (at >= 0) {
                    return Optional.empty();
                }
                at = index;
            }
        }
        if (at < 0 && before.contains(key.key())) {
            return Optional.empty();
        }
        if (at >= 0 && key != DefinitionKey.MAX_LEVEL) {
            String rest = strip(lines.get(at).substring(start.length()));
            int comment = comment(rest);
            if (rest.substring(0, comment < 0 ? rest.length() : comment).isBlank()) {
                return block(lines, at, start, value, comment < 0 ? "" : rest.substring(comment));
            }
        }
        return DefinitionEdit.root(text, key.key(), value);
    }

    /** The lines of {@code key} and its block of plain list entries replaced by {@code key: value}. */
    private static Optional<String> block(List<String> lines, int at, String start, String value, String comment) {
        int end = at + 1;
        String indent = null;
        while (end < lines.size()) {
            Matcher entry = ENTRY.matcher(strip(lines.get(end)));
            if (!entry.matches() || (indent != null && !indent.equals(entry.group(1)))) {
                break;
            }
            indent = entry.group(1);
            end++;
        }
        if (end == at + 1) {
            return Optional.empty();
        }
        String last = lines.get(end - 1);
        String ending = last.substring(strip(last).length());
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < lines.size(); index++) {
            if (index == at) {
                text.append(start).append(' ').append(value).append(comment.isEmpty() ? "" : " " + comment)
                    .append(ending);
            } else if (index < at || index >= end) {
                text.append(lines.get(index));
            }
        }
        return Optional.of(text.toString());
    }

    /** The lines of {@code text}, each with its line ending. */
    private static List<String> lines(String text) {
        List<String> lines = new ArrayList<>();
        int from = 0;
        while (from < text.length()) {
            int end = text.indexOf('\n', from);
            int next = end < 0 ? text.length() : end + 1;
            lines.add(text.substring(from, next));
            from = next;
        }
        return lines;
    }

    /** {@code line} without its line ending. */
    private static String strip(String line) {
        int end = line.length();
        while (end > 0 && (line.charAt(end - 1) == '\n' || line.charAt(end - 1) == '\r')) {
            end--;
        }
        return line.substring(0, end);
    }

    /** Where the comment in {@code value} starts, at a {@code #} after a space or a tab, or -1. */
    private static int comment(String value) {
        for (int index = 0; index < value.length(); index++) {
            if (value.charAt(index) == '#' && (index == 0 || Character.isWhitespace(value.charAt(index - 1)))) {
                return index;
            }
        }
        return -1;
    }

    /**
     * The layout version {@code value} gives, as a load reads it: a number, or a text of up to nine digits; 0 for
     * any other value.
     */
    private static int version(@Nullable Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text && VERSION.matcher(text.strip()).matches()) {
            return Integer.parseInt(text.strip());
        }
        return 0;
    }

    private static @Nullable Integer maxLevel(YamlConfiguration yaml) {
        Object value = yaml.get(DefinitionKey.MAX_LEVEL.key());
        if (value instanceof Integer || value instanceof Long) {
            long level = ((Number) value).longValue();
            if (level >= 1 && level <= 255) {
                return (int) level;
            }
        }
        return null;
    }

    private static List<String> entries(YamlConfiguration yaml, DefinitionKey key) {
        Object value = yaml.get(key.key());
        Set<String> entries = new LinkedHashSet<>();
        if (value instanceof List<?> list) {
            list.stream().filter(Objects::nonNull).map(String::valueOf).forEach(entries::add);
        } else if (value != null && !(value instanceof ConfigurationSection)) {
            entries.add(String.valueOf(value));
        }
        return List.copyOf(entries);
    }

    /** Every value of {@code yaml} that is no section, by path, except those at or under the keys {@code changed}. */
    private static Map<String, Object> leaves(YamlConfiguration yaml, List<DefinitionKey> changed) {
        Map<String, Object> leaves = new TreeMap<>();
        for (Map.Entry<String, Object> entry : yaml.getValues(true).entrySet()) {
            String path = entry.getKey();
            if (!(entry.getValue() instanceof ConfigurationSection)
                && changed.stream().noneMatch(key -> path.equals(key.key()) || path.startsWith(key.key() + "."))) {
                leaves.put(path, entry.getValue());
            }
        }
        return leaves;
    }

    private static String flow(List<String> ids) {
        return "[" + String.join(", ", ids.stream().map(DefinitionEdits::scalar).toList()) + "]";
    }

    /** {@code id} as YAML reads it back as that text: plain when it can be, else in double quotes. */
    private static String scalar(String id) {
        if (PLAIN.matcher(id).matches() && !WORDS.contains(id)) {
            return id;
        }
        return "\"" + id.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
