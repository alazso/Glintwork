package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.config.AtomicWriter;
import so.alaz.taffy.platform.ImportReport;
import so.alaz.taffy.platform.Importer;

/**
 * An import from CrazyEnchantments that also sets {@code import.ce-aliases} of the {@code config.yml} of Glintwork
 * to true, so that the command names of CrazyEnchantments run Glintwork commands. The key is set only while the
 * folder of CrazyEnchantments is there, and only when the file does not hold true already. It is set in the write
 * of the import it wraps when that import writes the file, and in a write of its own after that import ended when
 * it does not, so one run writes the file once and keeps one copy of it in {@code backups/import}.
 */
public final class CeAliasSwitch implements Importer {

    static final String KEY = "import.ce-aliases";
    static final String ON = KEY + " is on: once the server has restarted without CrazyEnchantments, /ce,"
        + " /enchanter, /tinkerer, /blacksmith, /bs and /gkitz run Glintwork commands, unless another plugin has the"
        + " name. They ask for Glintwork permissions, which /glintwork import crazyenchantments permissions lists.";
    static final String NOT_EDITED = "config.yml could not be edited, so " + KEY + " is not set. For /ce, /tinkerer"
        + " and /blacksmith to run Glintwork commands, set " + KEY + " to true in config.yml.";
    static final String CHANGED = "config.yml changed while the import ran, so " + KEY + " is not set. Import again.";

    private static final String FILE = "config.yml";
    private static final String LINE = FILE + ": " + KEY + " ";
    private static final int KEPT = 20;

    private final Importer importer;
    private final Detailed runs;
    private final Path source;
    private final Path dataFolder;
    private final Executor async;

    /** Runs an import with another file in place of the {@code config.yml} of Glintwork. */
    @FunctionalInterface
    interface Runs {

        /**
         * @param dryRun whether nothing is written
         * @param config gives the file the run reads and writes in place of the {@code config.yml} of Glintwork
         */
        CompletableFuture<ImportReport> run(boolean dryRun, UnaryOperator<ImportFile> config);
    }

    /** Runs an import that reports file by file with another file in place of the {@code config.yml} of Glintwork. */
    @FunctionalInterface
    private interface Detailed {

        CompletableFuture<CeReport> run(boolean dryRun, UnaryOperator<ImportFile> config);
    }

    /** What setting the key does to one text of the file. */
    private sealed interface Edit permits Changed, Held, Refused {
    }

    /**
     * The key is set.
     *
     * @param text the text with the key set
     * @param old the value the key had, or {@code none}
     */
    private record Changed(String text, String old) implements Edit {
    }

    /** The text holds true already. */
    private record Held() implements Edit {
    }

    /** The text does not load, or writes the key in a form the edit does not change. */
    private record Refused() implements Edit {
    }

    /** One text, which a write replaces. */
    private static final class Text implements ImportFile {

        private String text;

        private Text(String text) {
            this.text = text;
        }

        @Override
        public String name() {
            return FILE;
        }

        @Override
        public String read() {
            return text;
        }

        @Override
        public boolean write(String before, String after) {
            text = after;
            return true;
        }
    }

    /** The edit one run made in the write of the import it wraps. */
    private final class Joined {

        private volatile @Nullable Edit written;

        /** {@code file}, with the key set in each text written to it while the folder of CrazyEnchantments is there. */
        private ImportFile over(ImportFile file) {
            return new ImportFile() {
                @Override
                public String name() {
                    return file.name();
                }

                @Override
                public @Nullable String read() throws IOException {
                    return file.read();
                }

                @Override
                public boolean write(String before, String after) throws IOException {
                    if (!Files.isDirectory(source)) {
                        return file.write(before, after);
                    }
                    Edit edit = edit(after);
                    boolean wrote = file.write(before, edit instanceof Changed changed ? changed.text() : after);
                    if (wrote) {
                        written = edit;
                    }
                    return wrote;
                }
            };
        }
    }

    /**
     * @param importer the import from CrazyEnchantments
     * @param source the folder of CrazyEnchantments
     * @param dataFolder the data folder of Glintwork
     * @param async runs the file work off the server threads
     */
    public CeAliasSwitch(CeImporter importer, Path source, Path dataFolder, Executor async) {
        this(importer, source, dataFolder, async, importer::detailed);
    }

    /**
     * @param importer names the import
     * @param runs runs the import
     * @param source the folder of CrazyEnchantments
     * @param dataFolder the data folder of Glintwork
     * @param async runs the file work off the server threads
     */
    CeAliasSwitch(Importer importer, Runs runs, Path source, Path dataFolder, Executor async) {
        this(importer, source, dataFolder, async, flat(Objects.requireNonNull(runs, "runs")));
    }

    private CeAliasSwitch(Importer importer, Path source, Path dataFolder, Executor async, Detailed runs) {
        this.importer = Objects.requireNonNull(importer, "importer");
        this.runs = Objects.requireNonNull(runs, "runs");
        this.source = Objects.requireNonNull(source, "source");
        this.dataFolder = Objects.requireNonNull(dataFolder, "dataFolder");
        this.async = Objects.requireNonNull(async, "async");
    }

    /** {@code runs} with each report as the one section of {@code config.yml}. */
    private static Detailed flat(Runs runs) {
        return (dryRun, config) -> runs.run(dryRun, config).thenApply(report ->
            new CeReport(List.of(new CeSection(FILE, true, report, CeSection.NOTHING))));
    }

    /**
     * Whether an apply run with {@code report} changed a value that {@code /glintwork reload} puts in effect.
     * {@code import.ce-aliases} is none: it is read when the server starts. Imported kit cooldowns are none either:
     * they go into the kit cooldowns the server runs with.
     */
    public static boolean reloads(ImportReport report) {
        long switched = report.imported().stream().filter(line -> line.startsWith(LINE)).count();
        long cooldowns = report.imported().stream().mapToLong(CeKitCooldowns::imported).sum();
        return report.importedCount() > switched + cooldowns;
    }

    /** Whether an apply run with {@code report} turned {@code import.ce-aliases} on, which a restart puts in effect. */
    public static boolean restarts(ImportReport report) {
        return report.imported().stream().anyMatch(line -> line.startsWith(LINE));
    }

    @Override
    public String id() {
        return importer.id();
    }

    @Override
    public String displayName() {
        return importer.displayName();
    }

    @Override
    public boolean present() {
        return importer.present();
    }

    /** The future fails with the failure of the import it wraps. */
    @Override
    public CompletableFuture<ImportReport> run(boolean dryRun) {
        return run(dryRun, CeReport::flat);
    }

    /**
     * Runs the import and gives its report file by file, with the lines of the key in the section of
     * {@code config.yml}. The future fails with the failure of the import it wraps.
     *
     * @param dryRun whether nothing is written
     */
    public CompletableFuture<CeReport> detailed(boolean dryRun) {
        return run(dryRun, Function.identity());
    }

    private <T> CompletableFuture<T> run(boolean dryRun, Function<CeReport, T> shape) {
        Joined joined = new Joined();
        CompletableFuture<T> result = new CompletableFuture<>();
        runs.run(dryRun, joined::over).whenComplete((report, failure) -> {
            if (failure != null) {
                result.completeExceptionally(failure instanceof CompletionException && failure.getCause() != null
                    ? failure.getCause() : failure);
                return;
            }
            try {
                async.execute(() -> {
                    try {
                        result.complete(shape.apply(add(report, dryRun, joined.written)));
                    } catch (Throwable thrown) {
                        result.completeExceptionally(thrown);
                    }
                });
            } catch (RuntimeException rejected) {
                result.completeExceptionally(rejected);
            }
        });
        return result;
    }

    /**
     * The report of the import with the lines of the key added. Runs on the calling thread, which may block on
     * files.
     *
     * @param dryRun whether nothing is written
     * @param written the edit made in the write of the import, or {@code null} when the import did not write the
     *     file
     */
    private CeReport add(CeReport report, boolean dryRun, @Nullable Edit written) {
        Edit edit = written;
        if (edit == null) {
            if (!Files.isDirectory(source)) {
                return report;
            }
            try {
                ImportFile file = file();
                String text = file.read();
                edit = text == null ? new Refused() : edit(text);
                if (edit instanceof Changed changed && !dryRun && !file.write(text, changed.text())) {
                    return with(report, null, CHANGED);
                }
            } catch (IOException failure) {
                return with(report, null, NOT_EDITED);
            }
        }
        return switch (edit) {
            case Changed changed -> with(report, LINE + changed.old() + " to true", null);
            case Held held -> report;
            case Refused refused -> with(report, null, NOT_EDITED);
        };
    }

    /** What setting the key does to {@code text}. */
    private static Edit edit(String text) {
        Text held = new Text(text);
        try {
            YamlTarget target = YamlTarget.open(held, CeSettingsImport::problem, "no setting", ImportReport.builder());
            if (target == null) {
                return new Refused();
            }
            if (CeSettingsImport.settings(target.yaml()).imports().ceAliases()) {
                return new Held();
            }
            String old = target.yaml().contains(KEY) ? String.valueOf(target.yaml().get(KEY)) : "none";
            if (!(target.apply(List.of(new YamlTarget.Change(KEY, "true"))) instanceof YamlTarget.Done)
                || !target.write(false)) {
                return new Refused();
            }
            return new Changed(held.read(), old);
        } catch (IOException failure) {
            return new Refused();
        }
    }

    /**
     * {@code report} with one more imported line and the warning that goes with it, or with one more skipped line,
     * in its section of {@code config.yml}. A report without that section gets one.
     */
    private static CeReport with(CeReport report, @Nullable String imported, @Nullable String skipped) {
        List<CeSection> sections = new ArrayList<>(report.sections());
        int index = 0;
        while (index < sections.size() && !sections.get(index).file().equals(FILE)) {
            index++;
        }
        if (index == sections.size()) {
            sections.add(new CeSection(FILE, false, ImportReport.builder().build(), CeSection.NOTHING));
        }
        CeSection section = sections.get(index);
        ImportReport lines = section.lines();
        ImportReport.Builder all = ImportReport.builder().read(lines.read());
        lines.imported().forEach(all::imported);
        lines.skipped().forEach(all::skipped);
        lines.warnings().forEach(all::warning);
        all.imported(lines.importedCount() - lines.imported().size());
        all.skipped(lines.skippedCount() - lines.skipped().size());
        if (imported != null) {
            all.imported(imported).warning(ON);
        }
        if (skipped != null) {
            all.skipped(skipped);
        }
        sections.set(index, new CeSection(section.file(), section.present(), all.build(), section.nothing()));
        return new CeReport(sections);
    }

    /** The {@code config.yml} of Glintwork, read as UTF-8 and written with a copy in the backups folder. */
    private ImportFile file() {
        Path path = dataFolder.resolve(FILE);
        return new ImportFile() {
            @Override
            public String name() {
                return FILE;
            }

            @Override
            public @Nullable String read() throws IOException {
                return Files.isRegularFile(path) ? Files.readString(path) : null;
            }

            @Override
            public boolean write(String before, String after) throws IOException {
                return AtomicWriter.replace(path, after,
                    AtomicWriter.revision(before.getBytes(StandardCharsets.UTF_8)),
                    dataFolder.resolve(CeImporter.BACKUPS), KEPT) instanceof AtomicWriter.Written;
            }
        };
    }
}
