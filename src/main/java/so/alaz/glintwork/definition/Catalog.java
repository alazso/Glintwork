package so.alaz.glintwork.definition;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.taffy.config.ConfigHolder;
import so.alaz.taffy.config.ConfigLoadException;

/**
 * The item groups, the categories and the enchantments in effect, read from {@code groups.yml},
 * {@code categories.yml} and the {@code enchantments} folder of the data folder.
 *
 * <p>The getters may be called from any thread. {@link #load} and {@link #reload()} block the calling thread on
 * file reads, and need the thread the {@link MaterialSource} asks for.
 */
public final class Catalog {

    private static final String SHIPPED_FOLDER = "enchantments/";
    private static final int VERSION = 1;

    private final ConfigHolder<ItemGroups> groups;
    private final ConfigHolder<Categories> categories;
    private final DefinitionStore definitions;

    private Catalog(ConfigHolder<ItemGroups> groups, ConfigHolder<Categories> categories,
                    DefinitionStore definitions) {
        this.groups = groups;
        this.categories = categories;
        this.definitions = definitions;
    }

    /**
     * Runs the first load. When there is no {@code enchantments} folder, it is made and filled with the enchantment
     * files of the plugin jar; an existing folder is left as it is, so a deleted file stays deleted.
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
        ConfigHolder<ItemGroups> groups = ConfigHolder.load(
            () -> logged(groupsFile, logger, () -> ItemGroups.read(groupsFile.load(), groupsFile.name(), materials)),
            logger::warning);
        groupsLoaded.accept(groups::get);
        ConfigHolder<Categories> categories = ConfigHolder.load(
            () -> logged(categoriesFile, logger, () -> Categories.read(categoriesFile.load(), categoriesFile.name())),
            logger::warning);
        Path folder = dataFolder.resolve("enchantments");
        try {
            boolean fresh = !Files.isDirectory(folder);
            Files.createDirectories(folder);
            if (fresh) {
                writeShipped(folder, shipped, logger);
            }
        } catch (IOException failure) {
            throw new ConfigLoadException("cannot create the enchantments folder: "
                + failure.getClass().getSimpleName() + " " + failure.getMessage(), failure);
        }
        DefinitionParser parser =
            new DefinitionParser(types, () -> Vocabulary.of(groups.get(), categories.get()));
        return new Catalog(groups, categories,
            DefinitionStore.load(new DefinitionLoader(folder, parser, logger), logger));
    }

    /**
     * Writes the enchantment files of the plugin jar into {@code folder}. {@code enchantments/index.txt} in the jar
     * names them, one file name a line.
     */
    private static void writeShipped(Path folder, Function<String, @Nullable InputStream> shipped, Logger logger)
        throws IOException {
        int written = 0;
        try (InputStream index = shipped.apply(SHIPPED_FOLDER + "index.txt")) {
            if (index == null) {
                return;
            }
            for (String name : new String(index.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                if (name.isBlank()) {
                    continue;
                }
                try (InputStream file = shipped.apply(SHIPPED_FOLDER + name.strip())) {
                    if (file != null) {
                        Files.write(folder.resolve(name.strip()), file.readAllBytes());
                        written++;
                    }
                }
            }
        }
        if (written > 0) {
            logger.info("Wrote " + written + " default enchantment " + (written == 1 ? "file." : "files."));
        }
    }

    /** The item groups in effect. */
    public ItemGroups groups() {
        return groups.get();
    }

    /** The categories in effect. */
    public Categories categories() {
        return categories.get();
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
