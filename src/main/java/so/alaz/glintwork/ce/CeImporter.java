package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.config.AtomicWriter;
import so.alaz.taffy.platform.ImportReport;
import so.alaz.taffy.platform.Importer;
import so.alaz.taffy.platform.Scheduler;

/**
 * The import from the folder of CrazyEnchantments, which it only reads. It changes definition files in the
 * {@code enchantments} folder of Glintwork, and keeps a copy of each file it changes in {@code backups/import}.
 */
public final class CeImporter implements Importer {

    /** The id of the import, as the command names it. */
    public static final String ID = "crazyenchantments";
    /** The folder of the copies, inside the data folder. */
    public static final String BACKUPS = "backups/import";

    private static final String FILE = "Enchantments.yml";
    private static final int KEPT = 20;

    private final Path source;
    private final Path dataFolder;
    private final CeEnchantmentImport enchantments;
    private final Scheduler scheduler;

    /**
     * @param source the folder of CrazyEnchantments
     * @param dataFolder the data folder of Glintwork
     * @param enchantments imports {@code Enchantments.yml}
     * @param scheduler runs the file work off the server threads
     */
    public CeImporter(Path source, Path dataFolder, CeEnchantmentImport enchantments, Scheduler scheduler) {
        this.source = Objects.requireNonNull(source, "source");
        this.dataFolder = Objects.requireNonNull(dataFolder, "dataFolder");
        this.enchantments = Objects.requireNonNull(enchantments, "enchantments");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "CrazyEnchantments";
    }

    @Override
    public boolean present() {
        return Files.isDirectory(source);
    }

    @Override
    public CompletableFuture<ImportReport> run(boolean dryRun) {
        CompletableFuture<ImportReport> result = new CompletableFuture<>();
        boolean started = scheduler.async(() -> {
            try {
                result.complete(work(dryRun));
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        if (!started) {
            result.completeExceptionally(new RejectedExecutionException("the plugin is not enabled"));
        }
        return result;
    }

    /** Runs the import on the calling thread, which may block on files. */
    ImportReport work(boolean dryRun) throws IOException {
        ImportReport.Builder report = ImportReport.builder();
        Path file = source.resolve(FILE);
        if (!Files.isRegularFile(file)) {
            return report.warning(file + " does not exist, so no enchantment is imported.").build();
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text(file, report));
        } catch (InvalidConfigurationException failure) {
            return report.warning(FILE + " of CrazyEnchantments has errors, so no enchantment is imported: "
                + failure.getMessage()).build();
        }
        ConfigurationSection section = yaml.getConfigurationSection("Enchantments");
        if (section == null) {
            return report.warning(FILE + " of CrazyEnchantments has no Enchantments section.").build();
        }
        Path folder = dataFolder.resolve("enchantments");
        Path backups = dataFolder.resolve(BACKUPS);
        enchantments.run(section, new CeEnchantmentImport.Store() {
            @Override
            public @Nullable String read(String id) throws IOException {
                Path definition = folder.resolve(id + ".yml");
                return Files.isRegularFile(definition) ? Files.readString(definition) : null;
            }

            @Override
            public boolean write(String id, String before, String after) throws IOException {
                return AtomicWriter.replace(folder.resolve(id + ".yml"), after,
                    AtomicWriter.revision(before.getBytes(StandardCharsets.UTF_8)), backups, KEPT)
                    instanceof AtomicWriter.Written;
            }
        }, dryRun, report);
        return report.build();
    }

    /** The text of {@code file}, read as Latin-1 with a warning when it is not UTF-8. */
    private static String text(Path file, ImportReport.Builder report) throws IOException {
        try {
            return Files.readString(file);
        } catch (CharacterCodingException failure) {
            report.warning(FILE + " of CrazyEnchantments is not UTF-8 text. It is read as Latin-1, so check the"
                + " letters outside English.");
            return Files.readString(file, StandardCharsets.ISO_8859_1);
        }
    }
}
