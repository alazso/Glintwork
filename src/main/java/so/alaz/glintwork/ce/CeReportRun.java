package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.file.Path;
import java.time.InstantSource;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.ImportReport;

/** One run of the import as the command starts it: the count of the items, the import and its report file. */
public final class CeReportRun {

    private final Source importer;
    private final CeReportFiles files;
    private final Supplier<CompletableFuture<CeItemSample>> sample;
    private final InstantSource clock;
    private final String version;

    /** Runs the import and gives its report file by file. */
    @FunctionalInterface
    public interface Source {

        /** @param dryRun whether nothing is written */
        CompletableFuture<CeReport> detailed(boolean dryRun);
    }

    /**
     * What a run gives the sender.
     *
     * @param report the flat report
     * @param items the sentence about the items on the players online
     * @param file the report file inside the data folder with / between its names, or null when it was not written
     * @param problem why the file was not written, or null
     * @param open whether a line names something to fix before the import can write a value
     */
    public record Result(ImportReport report, String items, @Nullable String file, @Nullable String problem,
                         boolean open) {
    }

    /**
     * @param importer the import
     * @param files writes the report file
     * @param sample counts the items on the players online
     * @param clock gives the time the report names
     * @param version the version of Glintwork
     */
    public CeReportRun(CeImporter importer, CeReportFiles files, Supplier<CompletableFuture<CeItemSample>> sample,
                       InstantSource clock, String version) {
        this(Objects.requireNonNull(importer, "importer")::detailed, files, sample, clock, version);
    }

    /**
     * @param importer runs the import
     * @param files writes the report file
     * @param sample counts the items on the players online
     * @param clock gives the time the report names
     * @param version the version of Glintwork
     */
    public CeReportRun(Source importer, CeReportFiles files, Supplier<CompletableFuture<CeItemSample>> sample,
                       InstantSource clock, String version) {
        this.importer = Objects.requireNonNull(importer, "importer");
        this.files = Objects.requireNonNull(files, "files");
        this.sample = Objects.requireNonNull(sample, "sample");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.version = Objects.requireNonNull(version, "version");
    }

    /**
     * Counts the items, runs the import and writes the report file. A count that fails gives
     * {@link CeItemSample#UNKNOWN} and a report file that cannot be written gives a result with a problem. The
     * future fails only as the import fails.
     *
     * @param dryRun whether the import writes nothing but the report file
     */
    public CompletableFuture<Result> run(boolean dryRun) {
        CompletableFuture<CeItemSample> counted;
        try {
            counted = sample.get().exceptionally(failure -> CeItemSample.UNKNOWN);
        } catch (RuntimeException failure) {
            counted = CompletableFuture.completedFuture(CeItemSample.UNKNOWN);
        }
        return counted.thenCompose(items -> importer.detailed(dryRun)
            .thenApply(report -> finish(dryRun, report, items)));
    }

    private Result finish(boolean dryRun, CeReport report, CeItemSample items) {
        ImportReport flat = report.flat();
        try {
            String text = CeReportText.file(new CeReportText.Head(dryRun, clock.instant(), version), report, items);
            Path written = files.write(dryRun, text);
            return new Result(flat, items.sentence(), CeReportFiles.FOLDER + "/" + written.getFileName(), null,
                report.open());
        } catch (IOException | RuntimeException failure) {
            return new Result(flat, items.sentence(), null, String.valueOf(failure.getMessage()), report.open());
        }
    }
}
