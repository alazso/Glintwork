package so.alaz.glintwork.config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Strict;
import so.alaz.glintwork.drop.HeadTable;
import so.alaz.glintwork.engine.OptionType;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigReader;

/**
 * The heads Headless and Decapitation drop, as {@code heads.yml} gives them: for the id of each entity type, the
 * head and the share of the enchantment's chance it drops with.
 *
 * @param table the heads of the entity types the server has
 * @param warnings one line for each entry left out: an entity type the server does not have, or a statue
 */
public record HeadsFile(HeadTable table, List<String> warnings) {

    /** The name of the file in the data folder and in the plugin jar. */
    public static final String NAME = "heads.yml";
    /** The key that holds the layout version of the file. */
    public static final String VERSION_KEY = "config-version";
    /** The layout version this build reads. */
    public static final int VERSION = 1;

    private static final List<String> KEYS = List.of(VERSION_KEY, "heads", "head", "odds");
    private static final OptionType<String> HEAD = OptionTypes.choice("a head", () -> HeadTable.HEADS);
    private static final OptionType<Double> ODDS = OptionTypes.decimal(0, HeadTable.ALWAYS);
    private static final String EXAMPLE = "zombie: {head: zombie_head}";

    /** Copies the warnings. */
    public HeadsFile {
        warnings = List.copyOf(warnings);
    }

    /**
     * Reads a parsed {@code heads.yml}.
     *
     * @param fileName the name of the file, for the problems
     * @param entityTypes the ids of the entity types of the server, such as {@code zombie}
     * @throws ConfigLoadException when the file has an error, with a message that starts with {@code fileName} and
     *     every error as a problem that names its path
     */
    public static HeadsFile read(YamlConfiguration yaml, String fileName, Collection<String> entityTypes)
        throws ConfigLoadException {
        ConfigReader reader = new ConfigReader(yaml, fileName, line -> { });
        reader.value(VERSION_KEY);
        Map<String, HeadTable.Head> heads = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        if (!reader.isSection("heads")) {
            Object value = reader.value("heads");
            reader.error("heads", value == null ? "is missing"
                    : "is " + ConfigReader.describe(value) + ", which is not a group of keys",
                "put one entity id beneath it for each head, such as " + EXAMPLE);
        }
        for (String type : reader.isSection("heads") ? reader.children("heads") : List.<String>of()) {
            String path = "heads." + type;
            HeadTable.Head head = head(reader, path);
            if (HeadTable.STATUES.contains(type)) {
                warnings.add(path + " is ignored, because armor stands and mannequins never drop heads.");
            } else if (!entityTypes.contains(type)) {
                String closest = Suggest.closest(type, entityTypes);
                warnings.add(path + " names no entity type of the server, so it is left out"
                    + (closest == null ? "." : "; did you mean " + closest + "?"));
            } else if (head != null) {
                heads.put(type, head);
            }
        }
        Strict.rejectUnreadKeys(reader, KEYS);
        try {
            Strict.requireClean(reader);
        } catch (ConfigLoadException failure) {
            throw ConfigLoadException.withProblems(fileName + ": " + failure.getMessage(), failure.problems());
        }
        return new HeadsFile(new HeadTable(heads), warnings);
    }

    private static HeadTable.@Nullable Head head(ConfigReader reader, String path) {
        if (!reader.isSection(path)) {
            reader.error(path, "is " + ConfigReader.describe(reader.value(path)) + ", which is not a group of keys",
                "write the head beneath it, such as " + EXAMPLE);
            return null;
        }
        String head = null;
        if (reader.value(path + ".head") == null) {
            reader.error(path + ".head", "is missing", "add " + HEAD.expected() + ", such as zombie_head");
        } else {
            head = HEAD.read(reader, path + ".head");
        }
        Double odds = reader.value(path + ".odds") == null ? Double.valueOf(HeadTable.ALWAYS)
            : ODDS.read(reader, path + ".odds");
        return head == null || odds == null ? null : new HeadTable.Head(head, odds);
    }
}
