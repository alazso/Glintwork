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
import java.util.HashSet;
import java.util.LinkedHashMap;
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
 * Reads a definition file of the {@code enchantments} folder, sets its max-level, item groups, categories and the
 * chance of each entry of {@code triggers}, and saves it. Every other byte of the text stays as it was, comments and
 * line endings included: a key is set only where its value is written on the line of the key, and an edit that would
 * change any other value of the file is refused. An edit is also refused when the file, read as a load reads it, gives
 * an error at a key the edit sets. Errors at other keys do not hold an edit back, so a broken file can be fixed one key
 * at a time.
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
    private static final List<DefinitionKey> ROOT = List.of(DefinitionKey.MAX_LEVEL, DefinitionKey.GROUPS,
        DefinitionKey.CATEGORIES);
    private static final String TRIGGERS = "triggers";
    private static final String CHANCE = DefinitionKey.CHANCE.key();
    private static final Set<String> CHANCE_PARTS = Set.of("base", "per-level", "max");
    private static final Pattern CHANCE_PART =
        Pattern.compile("( +)(base|per-level|max):[ ]+[-+]?(\\d+(\\.\\d*)?|\\.\\d+)[ ]*");
    private static final Pattern KEY_VALUE = Pattern.compile("[A-Za-z0-9_-]+:[ ]+[^\\s#\"'\\[\\]{},&*!|>%@`].*");
    private static final DefinitionChance PROBE = new DefinitionChance(37, 0, null);
    private static final DefinitionChance OTHER_PROBE = new DefinitionChance(38, 0, null);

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
     * set without changing another value of the file marked fixed, and each entry of {@code triggers} whose chance it
     * could not set so marked {@link TriggerChance.State#FIXED}. Runs on any thread. An entry that takes no chance is
     * marked by {@link #chanceless}.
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
        for (DefinitionKey key : ROOT) {
            DefinitionChange probe = switch (key) {
                case MAX_LEVEL -> new DefinitionChange(Integer.valueOf(1).equals(maxLevel) ? 2 : 1, null, null);
                case GROUPS -> new DefinitionChange(null, groups.equals(List.of("a")) ? List.of("b") : List.of("a"),
                    null);
                case CATEGORIES -> new DefinitionChange(null, null, categories.isEmpty() ? List.of("a") : List.of());
                case CHANCE -> throw new IllegalStateException("chance is no root key");
            };
            try {
                readBack(text, yaml, probe);
            } catch (DefinitionRefusal refusal) {
                fixed.add(key);
            }
        }
        List<TriggerChance> chances = new ArrayList<>();
        if (yaml.get(TRIGGERS) instanceof List<?> entries) {
            for (int index = 0; index < entries.size(); index++) {
                chances.add(entry(text, yaml, index, entries.get(index)));
            }
        }
        return new DefinitionValues(text.file(), text.revision(), maxLevel, groups, categories, fixed, chances);
    }

    /** What the entry {@code index} of {@code triggers} holds, with the state a probe of its chance gives. */
    private static TriggerChance entry(DefinitionText text, YamlConfiguration yaml, int index,
                                       @Nullable Object element) {
        if (!(element instanceof Map<?, ?> entry)) {
            return new TriggerChance(index, null, List.of(), null, TriggerChance.State.FIXED);
        }
        String trigger = entry.get("trigger") instanceof String name ? name : null;
        List<String> effects = new ArrayList<>();
        if (entry.get("effects") instanceof List<?> uses) {
            for (Object use : uses) {
                if (use instanceof Map<?, ?> effect && effect.get("type") instanceof String type) {
                    effects.add(type);
                }
            }
        }
        boolean held = entry.containsKey(CHANCE);
        DefinitionChance chance = held ? chance(entry.get(CHANCE)).orElse(null) : null;
        if (held && chance == null || dotted(entry)) {
            return new TriggerChance(index, trigger, effects, null, TriggerChance.State.FIXED);
        }
        TreeMap<Integer, DefinitionChance> probe = new TreeMap<>();
        probe.put(index, PROBE.equals(chance) ? OTHER_PROBE : PROBE);
        TriggerChance.State state = TriggerChance.State.EDITABLE;
        try {
            readBack(text, yaml, new DefinitionChange(null, null, null, probe));
        } catch (DefinitionRefusal refusal) {
            state = TriggerChance.State.FIXED;
        }
        return new TriggerChance(index, trigger, effects, chance, state);
    }

    /**
     * Whether {@code entry} holds a key under {@code chance} written with a dot, such as {@code chance.base}, which a
     * load reads into the chance of the entry and over a {@code chance} key.
     */
    private static boolean dotted(Map<?, ?> entry) {
        return entry.keySet().stream().anyMatch(key -> key instanceof String name && name.startsWith(CHANCE + "."));
    }

    /**
     * {@code values} with each entry of {@code triggers} that takes no chance marked {@link TriggerChance.State#NONE}:
     * those where the parser, given a chance on every entry, gives an error at the chance of that entry. Needs the
     * thread the parser asks for. Gives {@code values} as they are when the text or the parser fails otherwise.
     */
    public DefinitionValues chanceless(DefinitionText text, DefinitionValues values) {
        YamlConfiguration yaml;
        try {
            yaml = StrictYaml.parse(text.text(), text.file());
        } catch (ConfigLoadException broken) {
            return values;
        }
        if (!(yaml.get(TRIGGERS) instanceof List<?> entries) || entries.size() != values.chances().size()) {
            return values;
        }
        List<Object> probed = new ArrayList<>(entries.size());
        for (Object element : entries) {
            if (element instanceof Map<?, ?> entry) {
                Map<Object, Object> copy = new LinkedHashMap<>(entry);
                copy.put(CHANCE, (int) PROBE.base());
                probed.add(copy);
            } else {
                probed.add(element);
            }
        }
        yaml.set(TRIGGERS, probed);
        Set<Integer> none = new HashSet<>();
        try {
            parser.parse(id(text), text.file(), yaml);
        } catch (ConfigLoadException failure) {
            for (ConfigProblem problem : failure.problems()) {
                for (int index = 0; index < entries.size(); index++) {
                    if (problem.severity() == ConfigProblem.Severity.ERROR
                        && DefinitionKey.chancePath(index).equals(problem.path())) {
                        none.add(index);
                    }
                }
            }
        } catch (RuntimeException failure) {
            return values;
        }
        if (none.isEmpty()) {
            return values;
        }
        return values.withChances(values.chances().stream()
            .map(entry -> none.contains(entry.index()) ? entry.in(TriggerChance.State.NONE) : entry).toList());
    }

    /**
     * The chance {@code value} gives, read as a load reads it: a number from 0 to 100, or a section of {@code base}
     * from 0 to 100, {@code per-level} and {@code max} from base to 100, with no other key. Empty for anything else.
     */
    static Optional<DefinitionChance> chance(@Nullable Object value) {
        if (value instanceof Number number) {
            double percent = number.doubleValue();
            return percent >= 0 && percent <= 100 ? Optional.of(new DefinitionChance(percent, 0, null))
                : Optional.empty();
        }
        if (!(value instanceof Map<?, ?> section) || !CHANCE_PARTS.containsAll(section.keySet())
            || !(section.get("base") instanceof Number base)) {
            return Optional.empty();
        }
        Object perLevel = section.containsKey("per-level") ? section.get("per-level") : Integer.valueOf(0);
        Object max = section.get("max");
        if (!(perLevel instanceof Number step) || !Double.isFinite(step.doubleValue())
            || (section.containsKey("max") && !(max instanceof Number))) {
            return Optional.empty();
        }
        double from = base.doubleValue();
        Double highest = max instanceof Number top ? top.doubleValue() : null;
        if (!(from >= 0 && from <= 100) || (highest != null && !(highest >= from && highest <= 100))) {
            return Optional.empty();
        }
        return Optional.of(new DefinitionChance(from, step.doubleValue(), highest));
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
        try {
            parser.parse(id(text), text.file(), after);
        } catch (ConfigLoadException failure) {
            for (ConfigProblem problem : failure.problems()) {
                String path = problem.path();
                if (problem.severity() == ConfigProblem.Severity.ERROR && path != null
                    && (changed.stream().anyMatch(key -> key.covers(path))
                    || change.chances().keySet().stream().anyMatch(index -> at(path, index)))) {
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

    /** Whether {@code path} is at the chance of the entry {@code index} of {@code triggers}, or under it. */
    private static boolean at(String path, int index) {
        String chance = DefinitionKey.chancePath(index);
        return path.equals(chance) || path.startsWith(chance + ".");
    }

    private static String id(DefinitionText text) {
        return text.file().substring(0, text.file().length() - SUFFIX.length());
    }

    /**
     * {@code text} with the keys of {@code change} set, read back: each key set holds what the change gives it,
     * and every other value of the file is as it was. The root keys are set first, then each chance, each in the
     * text as the step before left it.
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
        for (Map.Entry<Integer, DefinitionChance> chance : change.chances().entrySet()) {
            int index = chance.getKey();
            edited = setChance(edited, before, index, chance.getValue()).orElseThrow(() ->
                new DefinitionRefusal(DefinitionRefusal.Reason.FORM, DefinitionKey.chancePath(index)));
        }
        String first = changed.isEmpty() ? DefinitionKey.chancePath(change.chances().firstKey())
            : changed.getFirst().key();
        YamlConfiguration after;
        try {
            after = StrictYaml.parse(edited, text.file());
        } catch (ConfigLoadException broken) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.FORM, first);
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
        for (Map.Entry<Integer, DefinitionChance> chance : change.chances().entrySet()) {
            if (!(after.get(TRIGGERS) instanceof List<?> entries) || entries.size() <= chance.getKey()
                || !(entries.get(chance.getKey()) instanceof Map<?, ?> entry)
                || !chance(entry.get(CHANCE)).equals(Optional.of(chance.getValue()))) {
                throw new DefinitionRefusal(DefinitionRefusal.Reason.FORM, DefinitionKey.chancePath(chance.getKey()));
            }
        }
        Set<Integer> chances = change.chances().keySet();
        if (!leaves(before, changed, chances).equals(leaves(after, changed, chances))) {
            throw new DefinitionRefusal(DefinitionRefusal.Reason.FORM, first);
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

    /**
     * {@code text} with the chance of the entry {@code index} of {@code triggers} set to {@code chance}. The entries
     * are the lines of the block list under the one line that starts with {@code triggers:}: each from its dash line,
     * whose keys sit at the column of the first key after the dash, to the next dash line. The chance of the entry is
     * the one line of it at that column, or its dash line, that starts with {@code chance:}. A value on that line is
     * replaced there, keeping what follows it; a section written as a block of {@code base}, {@code per-level} and
     * {@code max} lines right under it becomes one line, and the lines after them stay as they are; an entry with no
     * chance gets one on a new line under its dash line. A held number stays a number while the chance has no per-level
     * and no max. Empty for any other form: a chance a load would not read, a key under the chance written with a dot,
     * the list in another form, its entries not as many as the list holds, an indent with a tab, an entry with no key
     * on its dash line, a chance key the entry holds but no line starts with, a value over several lines, and every
     * text that breaks lines on another character than a line feed.
     */
    private static Optional<String> setChance(String text, YamlConfiguration before, int index,
                                              DefinitionChance chance) {
        if (OTHER_BREAK.matcher(text).find() || !(before.get(TRIGGERS) instanceof List<?> entries)
            || index >= entries.size() || !(entries.get(index) instanceof Map<?, ?> held)
            || held.containsKey(CHANCE) && chance(held.get(CHANCE)).isEmpty() || dotted(held)) {
            return Optional.empty();
        }
        List<String> lines = lines(text);
        int list = -1;
        for (int at = 0; at < lines.size(); at++) {
            if (lines.get(at).startsWith(TRIGGERS + ":")) {
                if (list >= 0) {
                    return Optional.empty();
                }
                list = at;
            }
        }
        if (list < 0 || !value(strip(lines.get(list)).substring(TRIGGERS.length() + 1)).isEmpty()) {
            return Optional.empty();
        }
        List<Integer> dashes = new ArrayList<>();
        int dash = -1;
        int end = lines.size();
        for (int at = list + 1; at < lines.size(); at++) {
            String line = strip(lines.get(at));
            if (line.isBlank() || line.stripLeading().startsWith("#")) {
                continue;
            }
            int indent = indent(line);
            if (indent < 0) {
                return Optional.empty();
            }
            boolean entry = line.charAt(indent) == '-'
                && (indent + 1 == line.length() || Character.isWhitespace(line.charAt(indent + 1)));
            if (dash < 0) {
                if (!entry) {
                    return Optional.empty();
                }
                dash = indent;
            }
            if (indent < dash || (indent == dash && !entry)) {
                end = at;
                break;
            }
            if (indent == dash) {
                dashes.add(at);
            }
        }
        if (dashes.size() != entries.size()) {
            return Optional.empty();
        }
        int first = dashes.get(index);
        int last = index + 1 < dashes.size() ? dashes.get(index + 1) : end;
        String dashLine = strip(lines.get(first));
        int column = dash + 1;
        while (column < dashLine.length() && dashLine.charAt(column) == ' ') {
            column++;
        }
        if (column == dashLine.length() || dashLine.charAt(column) == '#' || dashLine.charAt(column) == '\t') {
            return Optional.empty();
        }
        int key = startsWithChance(dashLine, column) ? first : -1;
        for (int at = first + 1; at < last; at++) {
            String line = strip(lines.get(at));
            if (line.isBlank() || line.stripLeading().startsWith("#")) {
                continue;
            }
            int indent = indent(line);
            if (indent < 0) {
                return Optional.empty();
            }
            if (indent == column && startsWithChance(line, column)) {
                if (key >= 0) {
                    return Optional.empty();
                }
                key = at;
            }
        }
        String written = chance.written(!(held.get(CHANCE) instanceof Map<?, ?>));
        if (key < 0) {
            return held.containsKey(CHANCE) ? Optional.empty() : inserted(lines, first, column, written);
        }
        String line = strip(lines.get(key));
        String ending = lines.get(key).substring(line.length());
        String rest = line.substring(column + CHANCE.length() + 1);
        String value = value(rest);
        if (!value.isEmpty()) {
            if (!complete(value)) {
                return Optional.empty();
            }
            int after = rest.indexOf(value) + value.length();
            return Optional.of(replaced(lines, key, key + 1,
                line.substring(0, column) + CHANCE + ": " + written + rest.substring(after) + ending));
        }
        int stop = key + 1;
        String indent = null;
        while (stop < lines.size()) {
            Matcher part = CHANCE_PART.matcher(strip(lines.get(stop)));
            if (!part.matches() || part.group(1).length() <= column
                || (indent != null && !indent.equals(part.group(1)))) {
                break;
            }
            indent = part.group(1);
            stop++;
        }
        if (stop == key + 1) {
            return Optional.empty();
        }
        for (int at = stop; at < lines.size(); at++) {
            String next = strip(lines.get(at));
            if (next.isBlank() || next.stripLeading().startsWith("#")) {
                continue;
            }
            if (indent(next) < 0 || indent(next) > column) {
                return Optional.empty();
            }
            break;
        }
        return Optional.of(replaced(lines, key, stop,
            line.substring(0, column) + CHANCE + ": " + written + rest + ending));
    }

    /**
     * The lines with a new line of {@code chance: written} at {@code column} under the dash line {@code first}, which
     * must hold a key with a plain value and end in a line ending; empty otherwise.
     */
    private static Optional<String> inserted(List<String> lines, int first, int column, String written) {
        String dashLine = strip(lines.get(first));
        String ending = lines.get(first).substring(dashLine.length());
        if (ending.isEmpty() || !KEY_VALUE.matcher(dashLine.substring(column)).matches()
            || !complete(value(dashLine.substring(dashLine.indexOf(':', column) + 1)))) {
            return Optional.empty();
        }
        StringBuilder text = new StringBuilder();
        for (int at = 0; at < lines.size(); at++) {
            text.append(lines.get(at));
            if (at == first) {
                text.append(" ".repeat(column)).append(CHANCE).append(": ").append(written).append(ending);
            }
        }
        return Optional.of(text.toString());
    }

    /** The lines with those from {@code from} to before {@code to} replaced by {@code line}. */
    private static String replaced(List<String> lines, int from, int to, String line) {
        StringBuilder text = new StringBuilder();
        for (int at = 0; at < lines.size(); at++) {
            if (at == from) {
                text.append(line);
            } else if (at < from || at >= to) {
                text.append(lines.get(at));
            }
        }
        return text.toString();
    }

    /** Whether {@code line} holds the key {@code chance} at {@code column}, followed by a space, a tab or its end. */
    private static boolean startsWithChance(String line, int column) {
        int after = column + CHANCE.length() + 1;
        return line.startsWith(CHANCE + ":", column)
            && (after == line.length() || Character.isWhitespace(line.charAt(after)));
    }

    /** The value in {@code rest}, the text after a key and its colon: without the comment, stripped. */
    private static String value(String rest) {
        int comment = comment(rest);
        return (comment < 0 ? rest : rest.substring(0, comment)).strip();
    }

    /** Whether {@code value} is all of a value on one line: no block scalar, no quotes, no open flow collection. */
    private static boolean complete(String value) {
        if (value.isEmpty() || "|>\"'[&*!%@`".indexOf(value.charAt(0)) >= 0) {
            return false;
        }
        return value.charAt(0) != '{' || value.endsWith("}");
    }

    /** The number of spaces {@code line} starts with, or -1 when a tab comes before its first other character. */
    private static int indent(String line) {
        int indent = 0;
        while (indent < line.length() && line.charAt(indent) == ' ') {
            indent++;
        }
        return indent < line.length() && line.charAt(indent) == '\t' ? -1 : indent;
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

    /**
     * Every value of {@code yaml} that is no section, by path, except those at or under the keys {@code changed}; the
     * list of {@code triggers} as a copy without the chance of the entries {@code chances}. Changes nothing of
     * {@code yaml}.
     */
    private static Map<String, Object> leaves(YamlConfiguration yaml, List<DefinitionKey> changed,
                                              Set<Integer> chances) {
        Map<String, Object> leaves = new TreeMap<>();
        for (Map.Entry<String, Object> entry : yaml.getValues(true).entrySet()) {
            String path = entry.getKey();
            Object value = entry.getValue();
            if (!(value instanceof ConfigurationSection)
                && changed.stream().noneMatch(key -> path.equals(key.key()) || path.startsWith(key.key() + "."))) {
                leaves.put(path, path.equals(TRIGGERS) && value instanceof List<?> entries && !chances.isEmpty()
                    ? withoutChances(entries, chances) : value);
            }
        }
        return leaves;
    }

    /** A copy of {@code entries} with a copy of each entry of the indexes {@code chances} that holds no chance. */
    private static List<Object> withoutChances(List<?> entries, Set<Integer> chances) {
        List<Object> copy = new ArrayList<>(entries.size());
        for (int index = 0; index < entries.size(); index++) {
            Object element = entries.get(index);
            if (chances.contains(index) && element instanceof Map<?, ?> entry) {
                Map<Object, Object> without = new LinkedHashMap<>(entry);
                without.remove(CHANCE);
                element = without;
            }
            copy.add(element);
        }
        return copy;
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
