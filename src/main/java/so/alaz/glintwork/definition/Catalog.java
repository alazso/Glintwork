package so.alaz.glintwork.definition;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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

/**
 * The item groups, the categories and the enchantments in effect, read from {@code groups.yml},
 * {@code categories.yml} and the {@code enchantments} folder of the data folder.
 *
 * <p>A block group the server's {@code groups.yml} does not define keeps the default of the plugin jar, and the
 * logger is told which ones.
 *
 * <p>The getters may be called from any thread. {@link #load} and {@link #reload()} block the calling thread on
 * file reads, and need the thread the {@link MaterialSource} asks for.
 */
public final class Catalog {

    /** The file in the data folder that lists the default enchantment files the server received. */
    public static final String RECEIVED = "received-enchantments.txt";

    private static final String SHIPPED_FOLDER = "enchantments/";
    private static final int VERSION = 1;

    private final ConfigHolder<ItemGroups> groups;
    private final ConfigHolder<Categories> categories;
    private final DefinitionStore definitions;
    private final Validator validator;
    private final Read<Categories> categoriesOnDisk;

    private Catalog(ConfigHolder<ItemGroups> groups, ConfigHolder<Categories> categories,
                    DefinitionStore definitions, Validator validator, Read<Categories> categoriesOnDisk) {
        this.categoriesOnDisk = categoriesOnDisk;
        this.groups = groups;
        this.categories = categories;
        this.definitions = definitions;
        this.validator = validator;
    }

    private interface Validator {
        List<String> lines();
    }

    /**
     * Runs the first load. The {@code enchantments} folder gets each enchantment file of the plugin jar once: a
     * file the server received before is not written again, so a deleted file stays deleted.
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
        ConfigHolder<ItemGroups> groups = ConfigHolder.load(
            () -> logged(groupsFile, logger, () -> announce(ItemGroups.read(groupsFile.load(), groupsFile.name(),
                materials, defaults(shipped)), groupsFile.name(), announced, logger)),
            logger::warning);
        groupsLoaded.accept(groups::get);
        ConfigHolder<Categories> categories = ConfigHolder.load(
            () -> logged(categoriesFile, logger, () -> Categories.read(categoriesFile.load(), categoriesFile.name())),
            logger::warning);
        Path folder = dataFolder.resolve("enchantments");
        try {
            Files.createDirectories(folder);
            writeShipped(dataFolder, folder, shipped, logger);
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
            Categories readCategories = categories.get();
            try {
                readGroups = ItemGroups.read(groupsFile.load(), groupsFile.name(), materials, defaults(shipped));
            } catch (ConfigLoadException failure) {
                Strict.lines(failure, groupsFile.name(), lines::add);
            }
            try {
                readCategories = Categories.read(categoriesFile.load(), categoriesFile.name());
            } catch (ConfigLoadException failure) {
                Strict.lines(failure, categoriesFile.name(), lines::add);
            }
            Vocabulary vocabulary = Vocabulary.of(readGroups, readCategories);
            try {
                lines.addAll(new DefinitionLoader(folder, new DefinitionParser(types, () -> vocabulary), logger)
                    .load(definitions.get()).lines());
            } catch (ConfigLoadException failure) {
                lines.add(failure.getMessage());
            }
            return lines;
        };
        return new Catalog(groups, categories, definitions, validator,
            () -> Categories.read(categoriesFile.load(), categoriesFile.name()));
    }

    /**
     * Writes the enchantment files of the plugin jar that this server did not receive yet into {@code folder}.
     * {@code enchantments/index.txt} in the jar names them, one file name a line. {@link #RECEIVED} in the data
     * folder lists the names already received; a name listed there is never written again, and a file that exists
     * is never replaced.
     */
    private static void writeShipped(Path dataFolder, Path folder, Function<String, @Nullable InputStream> shipped,
                                     Logger logger) throws IOException {
        Path record = dataFolder.resolve(RECEIVED);
        Set<String> received = new TreeSet<>();
        if (Files.isRegularFile(record)) {
            Files.readAllLines(record, StandardCharsets.UTF_8).stream().map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("#")).forEach(received::add);
        }
        int before = received.size();
        int written = 0;
        try (InputStream index = shipped.apply(SHIPPED_FOLDER + "index.txt")) {
            if (index == null) {
                return;
            }
            for (String line : new String(index.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String name = line.strip();
                if (name.isEmpty() || received.contains(name)) {
                    continue;
                }
                try (InputStream file = shipped.apply(SHIPPED_FOLDER + name)) {
                    if (file == null) {
                        continue;
                    }
                    if (!Files.exists(folder.resolve(name))) {
                        Files.write(folder.resolve(name), file.readAllBytes());
                        written++;
                    }
                    received.add(name);
                }
            }
        }
        if (received.size() != before) {
            List<String> lines = new ArrayList<>(List.of(
                "# The default enchantment files this server received. Glintwork writes each of them once, so a",
                "# file you delete stays deleted. Remove a line to get that file back on the next start."));
            lines.addAll(received);
            Files.write(record, lines, StandardCharsets.UTF_8);
        }
        if (written > 0) {
            logger.info("Wrote " + written + " default enchantment " + (written == 1 ? "file." : "files."));
        }
    }

    /** The {@code groups.yml} of the plugin jar, or {@code null} when the jar holds none that reads. */
    private static @Nullable YamlConfiguration defaults(Function<String, @Nullable InputStream> shipped) {
        try (InputStream stream = shipped.apply("groups.yml")) {
            return stream == null ? null
                : StrictYaml.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8), "groups.yml");
        } catch (IOException | ConfigLoadException unreadable) {
            return null;
        }
    }

    /**
     * Logs which block groups come from the defaults of the plugin jar, when there are any and they differ from
     * those of the load before.
     */
    private static ItemGroups announce(ItemGroups groups, String fileName, AtomicReference<Set<String>> announced,
                                       Logger logger) {
        Set<String> defaulted = new TreeSet<>(groups.defaulted());
        if (!defaulted.isEmpty() && !defaulted.equals(announced.get())) {
            logger.info(fileName + " does not define the block groups " + String.join(", ", defaulted)
                + "; the plugin's defaults are used.");
        }
        announced.set(defaulted);
        return groups;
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

    /** The enchantments in effect. */
    public EnchantmentRegistry enchantments() {
        return definitions.get();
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
        try (InputStream index = shipped.apply(SHIPPED_FOLDER + "index.txt")) {
            if (index != null) {
                for (String line : new String(index.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    String name = line.strip();
                    if (name.endsWith(".yml")) {
                        ids.add(name.substring(0, name.length() - ".yml".length()));
                    }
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
        return validator.lines();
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
