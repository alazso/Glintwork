package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.gui.ShopFile;
import so.alaz.taffy.config.AtomicWriter;
import so.alaz.taffy.platform.ImportReport;
import so.alaz.taffy.platform.Importer;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.Scheduler;

/**
 * The import from the folder of CrazyEnchantments, which it only reads. It changes seven targets in the data folder
 * of Glintwork: {@code categories.yml}, {@code config.yml}, {@code menus/shop.yml}, the definition files in the
 * {@code enchantments} folder, the language file of the default locale in the {@code lang} folder,
 * {@code groups.yml} and {@code tinkerer.yml}.
 * It keeps a copy of each file it changes in {@code backups/import}. {@code config.yml}, {@code Enchantments.yml},
 * {@code Enchantment-Types.yml}, {@code BlockList.yml}, {@code Tinker.yml} and {@code HeadMap.yml} are imported
 * apart and in that order, so that one of them missing or broken does not keep the others from being imported.
 * {@code groups.yml} is written once for {@code Enchantment-Types.yml} and {@code BlockList.yml} together, and the
 * language file once for the texts of {@code config.yml}, {@code Enchantments.yml} and {@code Tinker.yml}.
 */
public final class CeImporter implements Importer {

    /** The id of the import, as the command names it. */
    public static final String ID = "crazyenchantments";
    /** The folder of the copies, inside the data folder. */
    public static final String BACKUPS = "backups/import";

    private static final String FILE = "Enchantments.yml";
    private static final String TYPES = "Enchantment-Types.yml";
    private static final String CONFIG = "config.yml";
    private static final String CATEGORIES = "categories.yml";
    private static final String SHOP = ShopFile.NAME;
    private static final String GROUPS = "groups.yml";
    private static final String BLAST = "enchantments/blast.yml";
    private static final String MESSAGES = "Messages.yml";
    private static final String LANG = "lang";
    private static final int KEPT = 20;

    private final Path source;
    private final Path dataFolder;
    private final CeEnchantmentImport enchantments;
    private final CeTextImport text;
    private final CeGroupImport groups;
    private final CeConfigImport config;
    private final CeFilesImport files;
    private final Supplier<String> locale;
    private final Scheduler scheduler;

    /**
     * @param source the folder of CrazyEnchantments
     * @param dataFolder the data folder of Glintwork
     * @param enchantments imports the values of {@code Enchantments.yml}
     * @param text imports the names and descriptions of {@code Enchantments.yml}
     * @param groups imports {@code Enchantment-Types.yml}
     * @param config imports {@code config.yml}
     * @param files imports {@code Tinker.yml}, {@code BlockList.yml} and {@code HeadMap.yml}
     * @param locale gives the default locale as the settings write it
     * @param scheduler runs the file work off the server threads
     */
    public CeImporter(Path source, Path dataFolder, CeEnchantmentImport enchantments, CeTextImport text,
                      CeGroupImport groups, CeConfigImport config, CeFilesImport files, Supplier<String> locale,
                      Scheduler scheduler) {
        this.source = Objects.requireNonNull(source, "source");
        this.dataFolder = Objects.requireNonNull(dataFolder, "dataFolder");
        this.enchantments = Objects.requireNonNull(enchantments, "enchantments");
        this.text = Objects.requireNonNull(text, "text");
        this.groups = Objects.requireNonNull(groups, "groups");
        this.config = Objects.requireNonNull(config, "config");
        this.files = Objects.requireNonNull(files, "files");
        this.locale = Objects.requireNonNull(locale, "locale");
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

    /** The text of a file of CrazyEnchantments, and whether it was read as Latin-1 because it is not UTF-8. */
    private record Source(String text, boolean latin1) {
    }

    /** A parsed file of CrazyEnchantments, and whether it was read as Latin-1 because it is not UTF-8. */
    private record Parsed(YamlConfiguration yaml, boolean latin1) {
    }

    /** Runs the import on the calling thread, which may block on files. */
    ImportReport work(boolean dryRun) {
        ImportReport.Builder report = ImportReport.builder();
        Path backups = dataFolder.resolve(BACKUPS);
        ImportReport.Builder texts = ImportReport.builder();
        StagedFile language = null;
        CeLangImport.Lang lang = null;
        String code = Messages.normalizeLocale(locale.get());
        try {
            List<Path> files = languages();
            List<Path> matches = files.stream().filter(path -> code(path).equals(code)).toList();
            String name = LANG + "/" + (matches.size() == 1 ? matches.getFirst().getFileName() : code + ".yml");
            language = new StagedFile(matches.size() == 1 ? file(matches.getFirst(), name, backups)
                : absent(name, matches.isEmpty() ? null : code));
            lang = new CeLangImport.Lang(language, files.size() > matches.size(), texts);
        } catch (IOException failure) {
            report.skipped(LANG + " could not be read: " + failure.getMessage());
        }
        Set<String> onDisk = config(lang, dryRun, backups, report);
        enchantments(lang, dryRun, onDisk, backups, report);
        StagedFile staged = new StagedFile(file(dataFolder.resolve(GROUPS), GROUPS, backups));
        ImportReport.Builder part = ImportReport.builder();
        types(staged, part);
        blocks(staged, backups, part);
        commit(staged, part, dryRun, report);
        tinker(lang, dryRun, backups, report);
        heads(report);
        if (language != null) {
            texts(language, texts, dryRun, report);
        }
        if (Files.isRegularFile(source.resolve(MESSAGES))) {
            report.warning(MESSAGES + " of CrazyEnchantments is not imported. Glintwork words its messages in the"
                + " files of its lang folder.");
        }
        return report.build();
    }

    /**
     * Writes the staged {@code groups.yml} unless the run is a dry run, and adds the lines of {@code part} to
     * {@code report}. The imported lines and the warnings that name the groups that follow a change are left out
     * when the file was not written.
     */
    private static void commit(StagedFile groups, ImportReport.Builder part, boolean dryRun,
                               ImportReport.Builder report) {
        ImportReport lines = part.build();
        boolean written = dryRun;
        String failed = GROUPS + " changed while the import ran, so nothing was written to it. Import again.";
        try {
            written = dryRun || groups.commit();
        } catch (IOException failure) {
            failed = GROUPS + " could not be read or written: " + failure.getMessage();
        }
        report.read(lines.read());
        if (written) {
            lines.imported().forEach(report::imported);
        }
        lines.skipped().forEach(report::skipped);
        if (!written && groups.changed()) {
            report.skipped(failed);
        }
        boolean kept = written;
        lines.warnings().stream().filter(warning -> kept || !(warning.startsWith(CeGroupImport.FOLLOWING)
            || warning.startsWith(CeBlockImport.FOLLOWING))).forEach(report::warning);
    }

    /**
     * Writes the staged language file unless the run is a dry run, and adds the lines of {@code part} to
     * {@code report}. The imported lines and the warnings are left out when the file was not written.
     */
    private static void texts(StagedFile language, ImportReport.Builder part, boolean dryRun,
                              ImportReport.Builder report) {
        ImportReport lines = part.build();
        boolean written = dryRun;
        String failed = language.name() + " changed while the import ran, so nothing was written to it. Import"
            + " again.";
        try {
            written = dryRun || language.commit();
        } catch (IOException failure) {
            failed = language.name() + " could not be read or written: " + failure.getMessage();
        }
        report.read(lines.read());
        lines.skipped().forEach(report::skipped);
        if (written) {
            lines.imported().forEach(report::imported);
            new LinkedHashSet<>(lines.warnings()).forEach(report::warning);
        } else {
            report.skipped(failed);
        }
    }

    /**
     * The parsed file {@code name} of CrazyEnchantments, or {@code null} when there is none or it cannot be read. A
     * file with errors gets a warning, and a missing file no line.
     *
     * @param nothing what is not imported without the file, such as {@code no block list}
     */
    private @Nullable Parsed optional(String name, String nothing, ImportReport.Builder report) {
        Path file = source.resolve(name);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            Source read = text(file, name, report);
            yaml.loadFromString(read.text());
            return new Parsed(yaml, read.latin1());
        } catch (InvalidConfigurationException failure) {
            report.warning(name + " of CrazyEnchantments has errors, so " + nothing + " is imported: "
                + failure.getMessage());
        } catch (IOException failure) {
            report.skipped(name + " of CrazyEnchantments could not be read: " + failure.getMessage());
        }
        return null;
    }

    private void blocks(ImportFile groups, Path backups, ImportReport.Builder report) {
        Parsed parsed = optional(CeKeys.BLOCKS, "no block list", report);
        if (parsed == null) {
            return;
        }
        try {
            files.blocks(parsed.yaml(), groups, file(dataFolder.resolve(BLAST), BLAST, backups), report);
        } catch (IOException failure) {
            report.skipped(GROUPS + " could not be read or written: " + failure.getMessage());
        }
    }

    private void tinker(CeLangImport.@Nullable Lang lang, boolean dryRun, Path backups,
                        ImportReport.Builder report) {
        Parsed parsed = optional(CeKeys.TINKER, "no tinkerer amount", report);
        if (parsed == null) {
            return;
        }
        try {
            files.tinker(parsed.yaml(), parsed.latin1(),
                file(dataFolder.resolve(TinkererFile.NAME), TinkererFile.NAME, backups), lang, dryRun, report);
        } catch (IOException failure) {
            report.skipped(TinkererFile.NAME + " could not be read or written: " + failure.getMessage());
        }
    }

    private void heads(ImportReport.Builder report) {
        Parsed parsed = optional(CeKeys.HEADS, "no head", report);
        if (parsed != null) {
            files.heads(parsed.yaml(), report);
        }
    }

    /**
     * Imports the {@code config.yml} of CrazyEnchantments.
     *
     * @param lang where the texts go, which the step changes without writing the file, or {@code null} when no
     *     text is imported
     * @return the ids of the categories {@code categories.yml} holds once the step is over, or none when the step
     *     did not come to read it
     */
    private Set<String> config(CeLangImport.@Nullable Lang lang, boolean dryRun, Path backups,
                               ImportReport.Builder report) {
        Path file = source.resolve(CONFIG);
        if (!Files.isRegularFile(file)) {
            report.warning(file + " does not exist, so no setting or category is imported.");
            return Set.of();
        }
        YamlConfiguration yaml = new YamlConfiguration();
        boolean latin1;
        try {
            Source read = text(file, CONFIG, report);
            latin1 = read.latin1();
            yaml.loadFromString(read.text());
        } catch (InvalidConfigurationException failure) {
            report.warning(CONFIG + " of CrazyEnchantments has errors, so no setting or category is imported: "
                + failure.getMessage());
            return Set.of();
        } catch (IOException failure) {
            report.skipped(CONFIG + " of CrazyEnchantments could not be read: " + failure.getMessage());
            return Set.of();
        }
        try {
            return config.run(yaml, latin1, new CeConfigImport.Targets(
                file(dataFolder.resolve(CATEGORIES), CATEGORIES, backups),
                file(dataFolder.resolve(CONFIG), CONFIG, backups), file(dataFolder.resolve(SHOP), SHOP, backups)),
                lang, dryRun, report);
        } catch (IOException failure) {
            report.skipped(CATEGORIES + ", " + CONFIG + (lang == null ? " or " + SHOP
                : ", " + SHOP + " or " + lang.file().name()) + " could not be read or written: "
                + failure.getMessage());
            return Set.of();
        }
    }

    /**
     * Imports {@code Enchantments.yml}.
     *
     * @param lang where the names and descriptions go, which the step changes without writing the file, or
     *     {@code null} when no text is imported
     * @param onDisk the ids of the categories {@code categories.yml} holds
     */
    private void enchantments(CeLangImport.@Nullable Lang lang, boolean dryRun, Set<String> onDisk, Path backups,
                              ImportReport.Builder report) {
        Path file = source.resolve(FILE);
        if (!Files.isRegularFile(file)) {
            report.warning(file + " does not exist, so no enchantment is imported.");
            return;
        }
        ConfigurationSection section;
        boolean latin1;
        try {
            Source read = text(file, FILE, report);
            latin1 = read.latin1();
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(read.text());
            section = yaml.getConfigurationSection("Enchantments");
        } catch (InvalidConfigurationException failure) {
            report.warning(FILE + " of CrazyEnchantments has errors, so no enchantment is imported: "
                + failure.getMessage());
            return;
        } catch (IOException failure) {
            report.skipped(FILE + " could not be read or written: " + failure.getMessage());
            return;
        }
        if (section == null) {
            report.warning(FILE + " of CrazyEnchantments has no Enchantments section.");
            return;
        }
        Path folder = dataFolder.resolve("enchantments");
        enchantments.run(section, new CeEnchantmentImport.Store() {
            @Override
            public @Nullable String read(String id) throws IOException {
                Path definition = folder.resolve(id + ".yml");
                return Files.isRegularFile(definition) ? Files.readString(definition) : null;
            }

            @Override
            public boolean write(String id, String before, String after) throws IOException {
                return replace(folder.resolve(id + ".yml"), before, after, backups);
            }
        }, onDisk, dryRun, report);
        if (lang == null) {
            return;
        }
        try {
            text.run(section, latin1, lang.file(), lang.others(), dryRun, lang.report());
        } catch (IOException failure) {
            report.skipped(lang.file().name() + " could not be read or written: " + failure.getMessage());
        }
    }

    /**
     * A language file that is not there.
     *
     * @param twice the code of the language when two files stand for it, or {@code null} when none does
     */
    private static ImportFile absent(String name, @Nullable String twice) {
        return new ImportFile() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public @Nullable String read() throws IOException {
                if (twice != null) {
                    throw new CeTextImport.TwoFiles(twice);
                }
                return null;
            }

            @Override
            public boolean write(String before, String after) {
                return false;
            }
        };
    }

    private void types(ImportFile staged, ImportReport.Builder report) {
        Path file = source.resolve(TYPES);
        if (!Files.isRegularFile(file)) {
            report.warning(file + " does not exist, so no item type is imported.");
            return;
        }
        ConfigurationSection section;
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(text(file, TYPES, report).text());
            section = yaml.getConfigurationSection("Types");
        } catch (InvalidConfigurationException failure) {
            report.warning(TYPES + " of CrazyEnchantments has errors, so no item type is imported: "
                + failure.getMessage());
            return;
        } catch (IOException failure) {
            report.skipped(TYPES + " could not be read or written: " + failure.getMessage());
            return;
        }
        if (section == null) {
            report.warning(TYPES + " of CrazyEnchantments has no Types section.");
            return;
        }
        try {
            groups.run(section, staged, false, report);
        } catch (IOException failure) {
            report.skipped(GROUPS + " could not be read or written: " + failure.getMessage());
        }
    }

    /** The language files of the data folder, sorted by name. */
    private List<Path> languages() throws IOException {
        Path folder = dataFolder.resolve(LANG);
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(path -> Files.isRegularFile(path)
                && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".yml")).sorted().toList();
        }
    }

    /** The code of the language the language file {@code file} stands for. */
    private static String code(Path file) {
        String name = file.getFileName().toString();
        return name.substring(0, name.length() - ".yml".length()).toLowerCase(Locale.ROOT).replace('-', '_');
    }

    /** The file {@code path} of Glintwork, read as UTF-8 and written with a copy in {@code backups}. */
    private static ImportFile file(Path path, String name, Path backups) {
        return new ImportFile() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public @Nullable String read() throws IOException {
                return Files.isRegularFile(path) ? Files.readString(path) : null;
            }

            @Override
            public boolean write(String before, String after) throws IOException {
                return replace(path, before, after, backups);
            }
        };
    }

    private static boolean replace(Path path, String before, String after, Path backups) throws IOException {
        return AtomicWriter.replace(path, after, AtomicWriter.revision(before.getBytes(StandardCharsets.UTF_8)),
            backups, KEPT) instanceof AtomicWriter.Written;
    }

    /** The text of {@code file}, read as Latin-1 with a warning when it is not UTF-8. */
    private static Source text(Path file, String name, ImportReport.Builder report) throws IOException {
        try {
            return new Source(Files.readString(file), false);
        } catch (CharacterCodingException failure) {
            report.warning(name + " of CrazyEnchantments is not UTF-8 text. It is read as Latin-1, so check the"
                + " letters outside English.");
            return new Source(Files.readString(file, StandardCharsets.ISO_8859_1), true);
        }
    }
}
