package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.enchanter.KitLoader;
import so.alaz.glintwork.gui.ShopFile;
import so.alaz.taffy.config.AtomicWriter;
import so.alaz.taffy.platform.ImportReport;
import so.alaz.taffy.platform.Importer;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.Scheduler;

/**
 * The import from the folder of CrazyEnchantments, which it only reads. It changes nine targets in the data folder
 * of Glintwork: {@code categories.yml}, {@code config.yml}, {@code menus/shop.yml}, the definition files in the
 * {@code enchantments} folder, the language file of the default locale in the {@code lang} folder,
 * {@code groups.yml}, {@code tinkerer.yml}, the kit files in the {@code kits} folder and {@code received-kits.txt}.
 * It keeps a copy of each file it changes in {@code backups/import}; a kit file is only ever created, never changed.
 * {@code config.yml}, {@code Enchantments.yml}, {@code Enchantment-Types.yml}, {@code BlockList.yml},
 * {@code Tinker.yml}, {@code HeadMap.yml} and {@code GKitz.yml} are imported apart and in that order, so that one of
 * them missing or broken does not keep the others from being imported. {@code groups.yml} is written once for
 * {@code Enchantment-Types.yml} and {@code BlockList.yml} together, and the language file once for the texts of
 * {@code config.yml}, {@code Enchantments.yml}, {@code Tinker.yml} and {@code GKitz.yml}. When the language file is
 * not written, each of the four whose texts were staged for it gets a skipped line. The running kit cooldowns of
 * {@code Data.yml} go into the kit cooldowns of Glintwork, for the kits the import of {@code GKitz.yml} kept; they
 * are no file and have no copy.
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
    private final BooleanSupplier standby;
    private final Scheduler scheduler;

    /**
     * @param source the folder of CrazyEnchantments
     * @param dataFolder the data folder of Glintwork
     * @param enchantments imports the values of {@code Enchantments.yml}
     * @param text imports the names and descriptions of {@code Enchantments.yml}
     * @param groups imports {@code Enchantment-Types.yml}
     * @param config imports {@code config.yml}
     * @param files imports {@code Tinker.yml}, {@code BlockList.yml}, {@code HeadMap.yml}, {@code GKitz.yml} and
     *     {@code Data.yml}
     * @param locale gives the default locale as the settings write it
     * @param standby whether CrazyEnchantments is running beside Glintwork, read once per run
     * @param scheduler runs the file work off the server threads
     */
    public CeImporter(Path source, Path dataFolder, CeEnchantmentImport enchantments, CeTextImport text,
                      CeGroupImport groups, CeConfigImport config, CeFilesImport files, Supplier<String> locale,
                      BooleanSupplier standby, Scheduler scheduler) {
        this.source = Objects.requireNonNull(source, "source");
        this.dataFolder = Objects.requireNonNull(dataFolder, "dataFolder");
        this.enchantments = Objects.requireNonNull(enchantments, "enchantments");
        this.text = Objects.requireNonNull(text, "text");
        this.groups = Objects.requireNonNull(groups, "groups");
        this.config = Objects.requireNonNull(config, "config");
        this.files = Objects.requireNonNull(files, "files");
        this.locale = Objects.requireNonNull(locale, "locale");
        this.standby = Objects.requireNonNull(standby, "standby");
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
        return run(dryRun, UnaryOperator.identity());
    }

    /**
     * Runs the import off the server threads.
     *
     * @param dryRun whether nothing is written
     * @param config gives the file the run reads and writes in place of the {@code config.yml} of Glintwork
     */
    CompletableFuture<ImportReport> run(boolean dryRun, UnaryOperator<ImportFile> config) {
        return detailed(dryRun, config).thenApply(CeReport::flat);
    }

    /**
     * Runs the import off the server threads and gives its report file by file.
     *
     * @param dryRun whether nothing is written
     */
    public CompletableFuture<CeReport> detailed(boolean dryRun) {
        return detailed(dryRun, UnaryOperator.identity());
    }

    /**
     * Runs the import off the server threads and gives its report file by file.
     *
     * @param dryRun whether nothing is written
     * @param config gives the file the run reads and writes in place of the {@code config.yml} of Glintwork
     */
    CompletableFuture<CeReport> detailed(boolean dryRun, UnaryOperator<ImportFile> config) {
        Objects.requireNonNull(config, "config");
        CompletableFuture<CeReport> result = new CompletableFuture<>();
        boolean started = scheduler.async(() -> {
            try {
                result.complete(sections(dryRun, config));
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

    /**
     * The {@code Enchantments} section of the parsed {@code Enchantments.yml}, and whether the file was read as
     * Latin-1 because it is not UTF-8.
     */
    private record Nodes(ConfigurationSection section, boolean latin1) {
    }

    /**
     * What the import of {@code config.yml} leaves for the later steps.
     *
     * @param onDisk the ids of the categories {@code categories.yml} holds once the step is over, or none when the
     *     step did not come to read it
     * @param yaml the parsed {@code config.yml} of CrazyEnchantments, or {@code null} when it is missing or cannot be
     *     read
     */
    private record Settings(Set<String> onDisk, @Nullable YamlConfiguration yaml) {
    }

    /**
     * Whether a staged file holds what the import staged.
     *
     * @param written whether the file was written, or would be on a dry run
     * @param failed the skipped line of a file that was not written though it changed, or {@code null}
     * @param stale whether the file was not written because it changed while the import ran
     */
    private record Committed(boolean written, @Nullable String failed, boolean stale) {

        /**
         * The skipped line of a step whose lines for the file were not written, or {@code null} when the file
         * holds what was staged.
         *
         * @param what what the step stages for the file, such as {@code text of config.yml}
         */
        @Nullable String lost(String name, String what) {
            return failed == null || !stale ? failed
                : name + " changed while the import ran, so no " + what + " was written. Import again.";
        }
    }

    /** Runs the import on the calling thread, which may block on files. */
    ImportReport work(boolean dryRun) {
        return work(dryRun, UnaryOperator.identity());
    }

    /**
     * Runs the import on the calling thread, which may block on files.
     *
     * @param config gives the file the run reads and writes in place of the {@code config.yml} of Glintwork
     */
    ImportReport work(boolean dryRun, UnaryOperator<ImportFile> config) {
        return sections(dryRun, config).flat();
    }

    /** Runs the import on the calling thread, which may block on files, and gives its report file by file. */
    CeReport sections(boolean dryRun) {
        return sections(dryRun, UnaryOperator.identity());
    }

    /**
     * Runs the import on the calling thread, which may block on files, and gives its report file by file.
     *
     * @param config gives the file the run reads and writes in place of the {@code config.yml} of Glintwork
     */
    CeReport sections(boolean dryRun, UnaryOperator<ImportFile> config) {
        Path backups = dataFolder.resolve(BACKUPS);
        ImportReport.Builder settings = ImportReport.builder();
        ImportReport.Builder settingsTexts = ImportReport.builder();
        ImportReport.Builder definitions = ImportReport.builder();
        ImportReport.Builder definitionTexts = ImportReport.builder();
        ImportReport.Builder tinker = ImportReport.builder();
        ImportReport.Builder tinkerTexts = ImportReport.builder();
        ImportReport.Builder kits = ImportReport.builder();
        ImportReport.Builder kitTexts = ImportReport.builder();
        StagedFile language = null;
        boolean others = false;
        String code = Messages.normalizeLocale(locale.get());
        try {
            List<Path> files = languages();
            List<Path> matches = files.stream().filter(path -> code(path).equals(code)).toList();
            String name = LANG + "/" + (matches.size() == 1 ? matches.getFirst().getFileName() : code + ".yml");
            language = new StagedFile(matches.size() == 1 ? file(matches.getFirst(), name, backups)
                : absent(name, matches.isEmpty() ? null : code));
            others = files.size() > matches.size();
        } catch (IOException failure) {
            settings.skipped(LANG + " could not be read: " + failure.getMessage());
        }
        Nodes parsed = nodes(definitions);
        Function<String, OptionalInt> maxLevel = id -> parsed == null ? OptionalInt.empty()
            : enchantments.maxLevel(parsed.section(), id);
        Settings read = config(lang(language, others, settingsTexts), dryRun, backups, config, maxLevel, settings);
        ConfigurationSection nodes = enchantments(lang(language, others, definitionTexts), dryRun, read.onDisk(),
            parsed, backups, definitions);
        StagedFile staged = new StagedFile(file(dataFolder.resolve(GROUPS), GROUPS, backups));
        ImportReport.Builder types = ImportReport.builder();
        types(staged, types);
        ImportReport.Builder blocks = ImportReport.builder();
        blocks(staged, backups, blocks);
        Committed committed = commit(staged, dryRun);
        tinker(lang(language, others, tinkerTexts), dryRun, backups, tinker);
        String name = language == null ? LANG + "/" + code + ".yml" : language.name();
        CeKitImport.Kits kept = kits(read.yaml(), nodes, lang(language, others, kitTexts), name, dryRun, kits);
        Committed texts = language == null ? new Committed(false, null, false) : commit(language, dryRun);
        String held = language == null ? LANG : language.name();
        Set<String> shown = new LinkedHashSet<>();
        List<CeSection> sections = new ArrayList<>();
        sections.add(section(CONFIG, texts(settings.build(), settingsTexts.build(), texts.written(),
            texts.lost(held, "text of " + CONFIG), shown)));
        sections.add(section(FILE, texts(definitions.build(), definitionTexts.build(), texts.written(),
            texts.lost(held, "name or description"), shown)));
        sections.add(section(TYPES, kept(types.build(), committed.written(), null)));
        sections.add(section(CeKeys.BLOCKS, kept(blocks.build(), committed.written(), committed.failed())));
        sections.add(section(CeKeys.TINKER, texts(tinker.build(), tinkerTexts.build(), texts.written(),
            texts.lost(held, "text of " + CeKeys.TINKER), shown)));
        ImportReport.Builder part = ImportReport.builder();
        heads(part);
        sections.add(section(CeKeys.HEADS, part.build()));
        sections.add(section(CeKeys.KITS, texts(kits.build(), kitTexts.build(), texts.written(),
            texts.lost(held, "text of " + CeKeys.KITS), shown)));
        part = ImportReport.builder();
        Parsed data = optional(CeKitCooldowns.FILE, "no kit cooldown", part);
        String nothing = data == null ? CeKitCooldowns.NONE : files.cooldowns(data.yaml(), kept, dryRun, part);
        if (standby.getAsBoolean() && !kept.ids().isEmpty()) {
            part.warning(CeKitCooldowns.STANDBY);
        }
        sections.add(new CeSection(CeKitCooldowns.FILE, Files.isRegularFile(source.resolve(CeKitCooldowns.FILE)),
            part.build(), nothing));
        part = ImportReport.builder();
        if (Files.isRegularFile(source.resolve(MESSAGES))) {
            part.warning(MESSAGES + " of CrazyEnchantments is not imported. Glintwork words its messages in the"
                + " files of its lang folder.");
        }
        sections.add(section(MESSAGES, part.build()));
        return new CeReport(sections);
    }

    /** Where a step puts its texts, or {@code null} when there is no language file to stage them in. */
    private static CeLangImport.@Nullable Lang lang(@Nullable StagedFile language, boolean others,
                                                   ImportReport.Builder texts) {
        return language == null ? null : new CeLangImport.Lang(language, others, texts);
    }

    private CeSection section(String name, ImportReport lines) {
        return new CeSection(name, Files.isRegularFile(source.resolve(name)), lines,
            name.equals(CeKeys.KITS) ? CeKitImport.NOTHING : CeSection.NOTHING);
    }

    /** Writes the staged file {@code staged} unless the run is a dry run. */
    private static Committed commit(StagedFile staged, boolean dryRun) {
        boolean written = dryRun;
        boolean stale = true;
        String failed = staged.name() + " changed while the import ran, so nothing was written to it. Import again.";
        try {
            written = dryRun || staged.commit();
        } catch (IOException failure) {
            failed = staged.name() + " could not be read or written: " + failure.getMessage();
            stale = false;
        }
        return new Committed(written, !written && staged.changed() ? failed : null, stale);
    }

    /**
     * The lines of a step that staged {@code groups.yml}. The imported lines and the warnings that name the groups
     * that follow a change are left out when the file was not written.
     *
     * @param failed a skipped line to add after those of the step, or {@code null}
     */
    private static ImportReport kept(ImportReport lines, boolean written, @Nullable String failed) {
        ImportReport.Builder report = ImportReport.builder().read(lines.read());
        if (written) {
            lines.imported().forEach(report::imported);
        }
        lines.skipped().forEach(report::skipped);
        if (failed != null) {
            report.skipped(failed);
        }
        lines.warnings().stream().filter(warning -> written || !(warning.startsWith(CeGroupImport.FOLLOWING)
            || warning.startsWith(CeBlockImport.FOLLOWING))).forEach(report::warning);
        return report.build();
    }

    /**
     * The lines of a step with the lines it staged for the language file. The imported lines and the warnings of
     * the language file are left out when the file was not written.
     *
     * @param texts the lines the step staged for the language file
     * @param failed a skipped line to add after those of the step when it staged a line for the language file, or
     *     {@code null}
     * @param shown the warnings of the language file the sections before this one hold, which are not repeated
     */
    private static ImportReport texts(ImportReport lines, ImportReport texts, boolean written,
                                      @Nullable String failed, Set<String> shown) {
        ImportReport.Builder report = ImportReport.builder().read(lines.read() + texts.read());
        lines.imported().forEach(report::imported);
        report.imported(lines.importedCount() - lines.imported().size());
        lines.skipped().forEach(report::skipped);
        report.skipped(lines.skippedCount() - lines.skipped().size());
        texts.skipped().forEach(report::skipped);
        lines.warnings().forEach(report::warning);
        if (written) {
            texts.imported().forEach(report::imported);
            texts.warnings().stream().filter(shown::add).forEach(report::warning);
        }
        if (failed != null && !texts.imported().isEmpty()) {
            report.skipped(failed);
        }
        return report.build();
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
     * Imports {@code GKitz.yml} into the {@code kits} folder.
     *
     * @param settings the parsed {@code config.yml} of CrazyEnchantments, or {@code null}
     * @param nodes the {@code Enchantments} section of its {@code Enchantments.yml}, or {@code null}
     * @param lang where the texts go, which the step changes without writing the file, or {@code null} when no text
     *     is imported
     * @param name the name of the language file, such as {@code lang/en.yml}
     * @return the kits of the run, none when {@code GKitz.yml} is missing or cannot be read
     */
    private CeKitImport.Kits kits(@Nullable YamlConfiguration settings, @Nullable ConfigurationSection nodes,
                                  CeLangImport.@Nullable Lang lang, String name, boolean dryRun,
                                  ImportReport.Builder report) {
        Parsed parsed = optional(CeKeys.KITS, "no kit", report);
        if (parsed == null) {
            return CeKitImport.Kits.NONE;
        }
        Path folder = dataFolder.resolve(KitLoader.FOLDER);
        Path definitions = dataFolder.resolve("enchantments");
        CeKitImport.Store store = new CeKitImport.Store() {
            @Override
            public @Nullable String read(String id) throws IOException {
                Path kit = folder.resolve(id + ".yml");
                return Files.exists(kit) ? Files.readString(kit) : null;
            }

            @Override
            public boolean create(String id, String text) throws IOException {
                Files.createDirectories(folder);
                try {
                    AtomicWriter.create(folder.resolve(id + ".yml"), text);
                    return true;
                } catch (FileAlreadyExistsException taken) {
                    return false;
                }
            }

            @Override
            public Set<String> received() throws IOException {
                return KitLoader.received(dataFolder);
            }

            @Override
            public void record(Collection<String> names) throws IOException {
                KitLoader.record(dataFolder, names, dataFolder.resolve(BACKUPS), KEPT);
            }
        };
        String file = name.substring(name.lastIndexOf('/') + 1);
        String code = file.endsWith(".yml") ? file.substring(0, file.length() - ".yml".length()) : file;
        return files.kits(new CeKitImport.Source(parsed.yaml(), parsed.latin1(), settings, nodes),
            new CeKitImport.Target(store, id -> Files.isRegularFile(definitions.resolve(id + ".yml")), lang, code),
            dryRun, report);
    }

    /**
     * Imports the {@code config.yml} of CrazyEnchantments, then those of its options that go to the definition files.
     * Both run before {@code Enchantments.yml} is imported.
     *
     * @param lang where the texts go, which the step changes without writing the file, or {@code null} when no
     *     text is imported
     * @param wrap gives the file the step reads and writes in place of the {@code config.yml} of Glintwork
     * @param maxLevel gives the max-level the import of {@code Enchantments.yml} sets in the definition of an id, or
     *     empty when it sets none
     */
    private Settings config(CeLangImport.@Nullable Lang lang, boolean dryRun, Path backups,
                            UnaryOperator<ImportFile> wrap, Function<String, OptionalInt> maxLevel,
                            ImportReport.Builder report) {
        Path file = source.resolve(CONFIG);
        if (!Files.isRegularFile(file)) {
            report.warning(file + " does not exist, so no setting or category is imported.");
            return new Settings(Set.of(), null);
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
            return new Settings(Set.of(), null);
        } catch (IOException failure) {
            report.skipped(CONFIG + " of CrazyEnchantments could not be read: " + failure.getMessage());
            return new Settings(Set.of(), null);
        }
        Set<String> onDisk;
        try {
            onDisk = config.run(yaml, latin1, new CeConfigImport.Targets(
                file(dataFolder.resolve(CATEGORIES), CATEGORIES, backups),
                wrap.apply(file(dataFolder.resolve(CONFIG), CONFIG, backups)),
                file(dataFolder.resolve(SHOP), SHOP, backups)), lang, dryRun, report);
        } catch (IOException failure) {
            report.skipped(CATEGORIES + ", " + CONFIG + (lang == null ? " or " + SHOP
                : ", " + SHOP + " or " + lang.file().name()) + " could not be read or written: "
                + failure.getMessage());
            onDisk = Set.of();
        }
        config.definitions(yaml, maxLevel, definitions(backups), dryRun, report);
        return new Settings(onDisk, yaml);
    }

    /** The definition files under {@code enchantments/}, each written with a copy under {@code backups}. */
    private CeEnchantmentImport.Store definitions(Path backups) {
        Path folder = dataFolder.resolve("enchantments");
        return new CeEnchantmentImport.Store() {
            @Override
            public @Nullable String read(String id) throws IOException {
                Path definition = folder.resolve(id + ".yml");
                return Files.isRegularFile(definition) ? Files.readString(definition) : null;
            }

            @Override
            public boolean write(String id, String before, String after) throws IOException {
                return replace(folder.resolve(id + ".yml"), before, after, backups);
            }
        };
    }

    /**
     * Reads {@code Enchantments.yml}.
     *
     * @param report receives a warning or a skipped line when the file is missing, cannot be read or has no
     *     {@code Enchantments} section
     * @return the file, or {@code null} when it is missing, cannot be read or has no such section
     */
    private @Nullable Nodes nodes(ImportReport.Builder report) {
        Path file = source.resolve(FILE);
        if (!Files.isRegularFile(file)) {
            report.warning(file + " does not exist, so no enchantment is imported.");
            return null;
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
            return null;
        } catch (IOException failure) {
            report.skipped(FILE + " could not be read or written: " + failure.getMessage());
            return null;
        }
        if (section == null) {
            report.warning(FILE + " of CrazyEnchantments has no Enchantments section.");
            return null;
        }
        return new Nodes(section, latin1);
    }

    /**
     * Imports {@code Enchantments.yml}.
     *
     * @param lang where the names and descriptions go, which the step changes without writing the file, or
     *     {@code null} when no text is imported
     * @param onDisk the ids of the categories {@code categories.yml} holds
     * @param nodes the file as {@link #nodes} read it, or {@code null} when it could not
     * @return the {@code Enchantments} section of the file, or {@code null} when it is missing or cannot be read
     */
    private @Nullable ConfigurationSection enchantments(CeLangImport.@Nullable Lang lang, boolean dryRun,
                                                        Set<String> onDisk, @Nullable Nodes nodes, Path backups,
                                                        ImportReport.Builder report) {
        if (nodes == null) {
            return null;
        }
        ConfigurationSection section = nodes.section();
        enchantments.run(section, definitions(backups), onDisk, dryRun, report);
        if (lang == null) {
            return section;
        }
        try {
            text.run(section, nodes.latin1(), lang.file(), lang.others(), dryRun, lang.report());
        } catch (IOException failure) {
            report.skipped(lang.file().name() + " could not be read or written: " + failure.getMessage());
        }
        return section;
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
