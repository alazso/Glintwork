package so.alaz.glintwork.definition;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.taffy.config.ConfigHolder;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.config.YamlFolder;

/**
 * The item groups, the categories and the enchantments in effect, read from {@code groups.yml},
 * {@code categories.yml} and the {@code enchantments} folder of the data folder.
 *
 * <p>A block group or entity group the server's {@code groups.yml} does not define keeps the default of the plugin
 * jar, and the logger is told which ones. The category {@link Originals#CATEGORY} is that of the plugin jar while
 * the server's {@code categories.yml} holds categories and not that one.
 *
 * <p>The getters may be called from any thread. {@link #load} and {@link #reload()} block the calling thread on
 * file reads, and need the thread the {@link MaterialSource} asks for.
 */
public final class Catalog {

    /** The file in the data folder that lists the default enchantment files the server received. */
    public static final String RECEIVED = "received-enchantments.txt";

    /**
     * The file in the data folder that lists the default enchantment files written at a start that did not reach
     * {@link #announced()}.
     */
    public static final String UNANNOUNCED = "unannounced-enchantments.txt";

    private static final String SHIPPED_FOLDER = "enchantments/";
    private static final ShippedFolder SHIPPED = new ShippedFolder(SHIPPED_FOLDER, RECEIVED, List.of(
        "# The default enchantment files this server received. Glintwork writes each of them once, so a",
        "# file you delete stays deleted. Remove a line to get that file back on the next start."));
    private static final String YML = ".yml";
    private static final int VERSION = 1;

    private final ConfigHolder<ItemGroups> groups;
    private final ConfigHolder<Categories> categories;
    private final DefinitionStore definitions;
    private final DefinitionParser parser;
    private final Path folder;
    private final Validator validator;
    private final Read<Categories> categoriesOnDisk;
    private final Read<Set<String>> groupsOnDisk;
    private final Set<String> arrivedOriginals;
    private final Path unannounced;
    private final Logger logger;

    private Catalog(ConfigHolder<ItemGroups> groups, ConfigHolder<Categories> categories,
                    DefinitionStore definitions, DefinitionParser parser, Path folder, Validator validator,
                    Read<Categories> categoriesOnDisk, Read<Set<String>> groupsOnDisk, Set<String> arrivedOriginals,
                    Path unannounced, Logger logger) {
        this.categoriesOnDisk = categoriesOnDisk;
        this.groupsOnDisk = groupsOnDisk;
        this.groups = groups;
        this.categories = categories;
        this.definitions = definitions;
        this.parser = parser;
        this.folder = folder;
        this.validator = validator;
        this.arrivedOriginals = arrivedOriginals;
        this.unannounced = unannounced;
        this.logger = logger;
    }

    private interface Validator {
        Checked check();
    }

    /**
     * What a read of the three sources gave, with nothing put in effect.
     *
     * @param lines one line for each error and each warning, as {@link #validate()} gives them
     * @param enchantments the enchantments a {@link #reload()} would leave in effect
     * @param groups the item groups a {@link #reload()} would leave in effect
     */
    public record Checked(List<String> lines, EnchantmentRegistry enchantments, ItemGroups groups) {

        /** Copies {@code lines}. */
        public Checked {
            lines = List.copyOf(lines);
        }
    }

    /**
     * Runs the first load. The {@code enchantments} folder gets each enchantment file of the plugin jar once: a
     * file the server received before is not written again, so a deleted file stays deleted. The files written are
     * listed in {@link #UNANNOUNCED} until {@link #announced()} is called.
     * A default {@code groups.yml} or {@code categories.yml} is written when there is none,
     * and the {@code enchantments} folder is created.
     *
     * @param dataFolder the plugin's data folder
     * @param shipped opens a file inside the plugin jar by name, or gives {@code null} when the jar has none
     * @param types the registries definition files name types from
     * @param materials the item types and tags of the server
     * @param logger receives the error lines and one summary line for each load
     * @throws ConfigLoadException when {@code groups.yml} or {@code categories.yml} has an error, after its
     *     lines went to the logger, or when the folder cannot be created or listed
     */
    public static Catalog load(Path dataFolder, Function<String, @Nullable InputStream> shipped, EngineTypes types,
                               MaterialSource materials, Logger logger) throws ConfigLoadException {
        return load(dataFolder, shipped, types, materials, logger, groups -> { });
    }

    /**
     * Runs the first load as {@link #load(Path, Function, EngineTypes, MaterialSource, Logger)} does.
     *
     * @param groupsLoaded receives the source of the item groups in effect once {@code groups.yml} is read, before
     *     the first definition file is
     */
    public static Catalog load(Path dataFolder, Function<String, @Nullable InputStream> shipped, EngineTypes types,
                               MaterialSource materials, Logger logger,
                               Consumer<Supplier<ItemGroups>> groupsLoaded) throws ConfigLoadException {
        ShippedYaml groupsFile = new ShippedYaml(dataFolder, "groups.yml", () -> shipped.apply("groups.yml"),
            ItemGroups.VERSION_KEY, VERSION, logger);
        ShippedYaml categoriesFile = new ShippedYaml(dataFolder, "categories.yml",
            () -> shipped.apply("categories.yml"), Categories.VERSION_KEY, VERSION, logger);
        AtomicReference<Set<String>> announced = new AtomicReference<>(Set.of());
        AtomicReference<Set<String>> announcedEntities = new AtomicReference<>(Set.of());
        ConfigHolder<ItemGroups> groups = ConfigHolder.load(
            () -> logged(groupsFile, logger, () -> {
                ItemGroups read = ItemGroups.read(groupsFile.load(), groupsFile.name(), materials,
                    defaults(shipped, groupsFile.name()));
                announce(read.defaulted(), "block groups", groupsFile.name(), announced, logger);
                announce(read.defaultedEntities(), "entity groups", groupsFile.name(), announcedEntities, logger);
                return read;
            }),
            logger::warning);
        groupsLoaded.accept(groups::get);
        Read<Categories> readCategories = () -> Categories.read(categoriesFile.load(), categoriesFile.name(),
            defaults(shipped, categoriesFile.name()));
        ConfigHolder<Categories> categories = ConfigHolder.load(
            () -> logged(categoriesFile, logger, readCategories), logger::warning);
        Path folder = dataFolder.resolve("enchantments");
        Set<String> unannounced;
        try {
            Files.createDirectories(folder);
            unannounced = writeShipped(dataFolder, folder, shipped, logger);
        } catch (IOException failure) {
            throw new ConfigLoadException("cannot create the enchantments folder: "
                + failure.getClass().getSimpleName() + " " + failure.getMessage(), failure);
        }
        DefinitionParser parser =
            new DefinitionParser(types, () -> Vocabulary.of(groups.get(), categories.get()));
        DefinitionStore definitions = DefinitionStore.load(new DefinitionLoader(folder, parser, logger), logger);
        Validator validator = () -> {
            List<String> lines = new ArrayList<>();
            ItemGroups readGroups = groups.get();
            Categories nowCategories = categories.get();
            try {
                readGroups = ItemGroups.read(groupsFile.load(), groupsFile.name(), materials,
                    defaults(shipped, groupsFile.name()));
            } catch (ConfigLoadException failure) {
                Strict.lines(failure, groupsFile.name(), lines::add);
            }
            try {
                nowCategories = readCategories.read();
            } catch (ConfigLoadException failure) {
                Strict.lines(failure, categoriesFile.name(), lines::add);
            }
            Vocabulary vocabulary = Vocabulary.of(readGroups, nowCategories);
            EnchantmentRegistry readEnchantments = definitions.get();
            try {
                DefinitionLoader.Result result = new DefinitionLoader(folder,
                    new DefinitionParser(types, () -> vocabulary), logger).load(readEnchantments);
                lines.addAll(result.lines());
                readEnchantments = result.registry();
            } catch (ConfigLoadException failure) {
                lines.add(failure.getMessage());
            }
            return new Checked(lines, readEnchantments, readGroups);
        };
        Set<String> arrived = new TreeSet<>();
        for (String name : unannounced) {
            if (name.endsWith(YML)) {
                String id = name.substring(0, name.length() - YML.length());
                if (definitions.get().find(id).filter(definition -> definition.enabled()
                    && definition.categories().contains(Originals.CATEGORY)).isPresent()) {
                    arrived.add(id);
                }
            }
        }
        Read<Set<String>> readGroupIds = () -> ItemGroups.read(groupsFile.load(), groupsFile.name(), materials,
            defaults(shipped, groupsFile.name())).ids();
        return new Catalog(groups, categories, definitions, parser, folder, validator, readCategories, readGroupIds,
            Collections.unmodifiableSet(arrived), dataFolder.resolve(UNANNOUNCED), logger);
    }

    /**
     * Writes the enchantment files of the plugin jar that this server did not receive yet into {@code folder}, as
     * {@link ShippedFolder} describes, with {@link #RECEIVED} as the record. The names of the files written are
     * added to {@link #UNANNOUNCED} in the data folder; when that file cannot be read or written, the logger is
     * warned and the write goes on.
     *
     * @return the names {@link #UNANNOUNCED} listed before the write and those of the files written, sorted
     */
    private static Set<String> writeShipped(Path dataFolder, Path folder,
                                            Function<String, @Nullable InputStream> shipped, Logger logger)
        throws IOException {
        Path waiting = dataFolder.resolve(UNANNOUNCED);
        Set<String> unannounced = new TreeSet<>();
        try {
            unannounced.addAll(ShippedFolder.names(waiting));
        } catch (IOException failure) {
            logger.warning(UNANNOUNCED + " could not be read, so it counts as empty: "
                + failure.getClass().getSimpleName() + " " + failure.getMessage());
        }
        List<String> written = SHIPPED.write(dataFolder, folder, shipped, files -> {
            if (files.isEmpty()) {
                return;
            }
            unannounced.addAll(files);
            List<String> lines = new ArrayList<>(List.of(
                "# The default enchantment files Glintwork wrote at a start that did not finish. The next start that",
                "# finishes deletes this file."));
            lines.addAll(unannounced);
            try {
                Files.write(waiting, lines, StandardCharsets.UTF_8);
            } catch (IOException failure) {
                logger.warning(UNANNOUNCED + " could not be written, so a start that does not finish forgets the"
                    + " enchantment files it wrote: " + failure.getClass().getSimpleName() + " "
                    + failure.getMessage());
            }
        });
        if (!written.isEmpty()) {
            logger.info("Wrote " + written.size() + " default enchantment "
                + (written.size() == 1 ? "file." : "files."));
        }
        return unannounced;
    }

    /** The file {@code name} of the plugin jar, parsed, or {@code null} when the jar holds none that reads. */
    private static @Nullable YamlConfiguration defaults(Function<String, @Nullable InputStream> shipped,
                                                        String name) {
        try (InputStream stream = shipped.apply(name)) {
            return stream == null ? null
                : StrictYaml.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8), name);
        } catch (IOException | ConfigLoadException unreadable) {
            return null;
        }
    }

    /**
     * Logs which groups of one section come from the defaults of the plugin jar, when there are any and they differ
     * from those of the load before.
     *
     * @param ids the groups of the section that come from the defaults
     * @param noun what the groups of the section are called, such as {@code block groups}
     * @param announced the groups of the section that came from the defaults at the load before, set to {@code ids}
     */
    private static void announce(Set<String> ids, String noun, String fileName,
                                 AtomicReference<Set<String>> announced, Logger logger) {
        Set<String> defaulted = new TreeSet<>(ids);
        if (!defaulted.isEmpty() && !defaulted.equals(announced.get())) {
            logger.info(fileName + " does not define the " + noun + " " + String.join(", ", defaulted)
                + "; the plugin's defaults are used.");
        }
        announced.set(defaulted);
    }

    /** The item groups in effect. */
    public ItemGroups groups() {
        return groups.get();
    }

    /** The categories in effect. */
    public Categories categories() {
        return categories.get();
    }

    /**
     * The ids of the categories a {@link #reload()} would leave in effect: those of {@code categories.yml} as the
     * file now holds it, or those in effect when the file has an error. Puts nothing in effect.
     */
    public Set<String> categoryIdsOnDisk() {
        try {
            return categoriesOnDisk.read().ids();
        } catch (ConfigLoadException failure) {
            return categories.get().ids();
        }
    }

    /**
     * The ids of the item groups a {@link #reload()} would leave in effect: those of {@code groups.yml} as the file
     * now holds it, or those in effect when the file has an error. Puts nothing in effect. Needs the thread the
     * {@link MaterialSource} asks for.
     */
    public Set<String> groupIdsOnDisk() {
        try {
            return groupsOnDisk.read();
        } catch (ConfigLoadException failure) {
            return groups.get().ids();
        }
    }

    /** The enchantments in effect. */
    public EnchantmentRegistry enchantments() {
        return definitions.get();
    }

    /** The {@code enchantments} folder the definition files are read from. */
    public Path folder() {
        return folder;
    }

    /**
     * Reads one definition file as a load would, against the item groups and the categories in effect, and puts
     * nothing in effect. Needs the thread the {@link MaterialSource} asks for, as a load does.
     *
     * @param id the id the file name gives
     * @param fileName the name of the file
     * @param yaml the content of the file
     * @throws ConfigLoadException with the problems of the file when it has an error
     */
    public YamlFolder.Parsed<EnchantmentDefinition> parse(String id, String fileName, YamlConfiguration yaml)
        throws ConfigLoadException {
        return parser.parse(id, fileName, yaml);
    }

    /**
     * What the load that put {@link #enchantments()} in effect made of each definition file, with that snapshot and
     * its problems. Can be called from any thread.
     */
    public DefinitionLoader.Result definitionLoad() {
        return definitions.last();
    }

    /**
     * The ids of the enabled enchantments of the category {@link Originals#CATEGORY} whose default file was written
     * into the data folder and not announced when this catalog was loaded, sorted: the files that load wrote and those
     * of earlier starts that did not reach {@link #announced()}. Empty when there are none.
     */
    public Set<String> arrivedOriginals() {
        return arrivedOriginals;
    }

    /**
     * Records that the default files written so far were announced: deletes {@link #UNANNOUNCED}, so the next load
     * counts none of them in {@link #arrivedOriginals()}. A file that cannot be deleted is named in a warning. Blocks
     * the calling thread on the delete.
     */
    public void announced() {
        try {
            Files.deleteIfExists(unannounced);
        } catch (IOException failure) {
            logger.warning(UNANNOUNCED + " could not be deleted, so the next start names the new enchantments again: "
                + failure.getClass().getSimpleName() + " " + failure.getMessage());
        }
    }

    /**
     * Reads the three sources again, in the order groups, categories, enchantments. A source with an error keeps
     * what it had in effect and the sources after it are still read.
     *
     * @return {@code true} when all three are in effect as the files now hold them
     */
    public boolean reload() {
        boolean groupsLoaded = groups.reload();
        boolean categoriesLoaded = categories.reload();
        boolean definitionsLoaded = definitions.reload();
        return groupsLoaded && categoriesLoaded && definitionsLoaded;
    }

    /**
     * The ids of the enchantments the plugin jar ships, read from {@code enchantments/index.txt}.
     *
     * @param shipped opens a file inside the plugin jar by name, or gives {@code null} when the jar has none
     */
    public static Set<String> shippedIds(Function<String, @Nullable InputStream> shipped) {
        Set<String> ids = new TreeSet<>();
        try {
            for (String name : SHIPPED.index(shipped)) {
                if (name.endsWith(YML)) {
                    ids.add(name.substring(0, name.length() - YML.length()));
                }
            }
        } catch (IOException unreadable) {
            return Set.of();
        }
        return ids;
    }

    /**
     * Reads the three sources as {@link #reload()} would, and puts nothing in effect. The enchantment files are
     * checked against the groups and categories as the files now hold them.
     *
     * @return one line for each error and each warning of an enchantment file, starting with the name of its file,
     *     with {@code warning: } before the message of a warning; holds no error line when a reload would succeed
     */
    public List<String> validate() {
        return check().lines();
    }

    /**
     * Reads the three sources as {@link #validate()} does, and puts nothing in effect.
     *
     * @return the lines of {@link #validate()}, with the enchantments and the item groups a {@link #reload()} would
     *     leave in effect: a source with an error gives what it has in effect
     */
    public Checked check() {
        return validator.check();
    }

    /** Whether the enchantment {@code id} applies to the item type {@code material}. */
    public boolean applies(String id, String material) {
        return enchantments().find(id)
            .map(definition -> groups().matches(definition.groups(), material))
            .orElse(false);
    }

    private interface Read<T> {
        T read() throws ConfigLoadException;
    }

    private static <T> T logged(ShippedYaml file, Logger logger, Read<T> read) throws ConfigLoadException {
        try {
            return read.read();
        } catch (ConfigLoadException failure) {
            Strict.lines(failure, file.name(), logger::severe);
            throw new ConfigLoadException(file.name() + " has errors, listed above", failure);
        }
    }
}
