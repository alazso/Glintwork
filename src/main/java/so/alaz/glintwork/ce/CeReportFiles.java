package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.InstantSource;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import so.alaz.taffy.config.AtomicWriter;

/** The folder of the report files of the import, which keeps the newest of each kind. */
public final class CeReportFiles {

    /** The folder of the report files, inside the data folder. */
    public static final String FOLDER = "imports";

    static final int KEPT_PREVIEWS = 10;
    static final int KEPT_APPLIES = 20;

    private static final String PREVIEW = "preview";
    private static final String APPLY = "apply";
    private static final int MOST = 999;
    private static final DateTimeFormatter STAMP =
        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);
    private static final Pattern NAME =
        Pattern.compile(CeImporter.ID + "-(\\d{8}-\\d{6})(?:-(\\d+))?-(" + PREVIEW + "|" + APPLY + ")\\.txt");
    private static final Object LOCK = new Object();

    private final Path folder;
    private final InstantSource clock;

    /** A report file of the folder by the parts of its name. */
    private record Named(Path file, String stamp, int number) {
    }

    /**
     * @param dataFolder the data folder of Glintwork
     * @param clock gives the time of a file name
     */
    public CeReportFiles(Path dataFolder, InstantSource clock) {
        this.folder = Objects.requireNonNull(dataFolder, "dataFolder").resolve(FOLDER);
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Writes {@code text} to a new file of the folder and deletes the files of the same kind beyond the newest kept.
     * The new file is one of the kept, whatever the time in its name.
     *
     * @param dryRun whether the report is of a preview
     * @return the file
     * @throws IOException when the folder or the file cannot be written
     */
    public Path write(boolean dryRun, String text) throws IOException {
        String kind = dryRun ? PREVIEW : APPLY;
        synchronized (LOCK) {
            Files.createDirectories(folder);
            String stamp = STAMP.format(clock.instant());
            Path written = null;
            FileAlreadyExistsException taken = null;
            for (int number = 1; written == null && number <= MOST; number++) {
                Path file = folder.resolve(CeImporter.ID + "-" + stamp + (number == 1 ? "" : "-" + number) + "-" + kind
                    + ".txt");
                try {
                    AtomicWriter.create(file, text);
                    written = file;
                } catch (FileAlreadyExistsException exists) {
                    taken = exists;
                }
            }
            if (written == null) {
                throw Objects.requireNonNull(taken);
            }
            prune(kind, (dryRun ? KEPT_PREVIEWS : KEPT_APPLIES) - 1, written);
            return written;
        }
    }

    /** Deletes the files of {@code kind} other than {@code written} beyond the newest {@code kept} of them. */
    private void prune(String kind, int kept, Path written) {
        List<Named> files = new ArrayList<>();
        try (Stream<Path> listed = Files.list(folder)) {
            for (Path file : listed.toList()) {
                Matcher name = NAME.matcher(file.getFileName().toString());
                if (name.matches() && name.group(3).equals(kind) && !file.equals(written)
                    && Files.isRegularFile(file)) {
                    files.add(new Named(file, name.group(1), number(name.group(2))));
                }
            }
        } catch (IOException unlisted) {
            return;
        }
        files.sort(Comparator.comparing(Named::stamp).thenComparingInt(Named::number).reversed());
        for (Named old : files.subList(Math.min(kept, files.size()), files.size())) {
            try {
                Files.deleteIfExists(old.file());
            } catch (IOException undeleted) {
                // The file stays and is tried again after the next report.
            }
        }
    }

    private static int number(String digits) {
        if (digits == null) {
            return 1;
        }
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException tooLong) {
            return Integer.MAX_VALUE;
        }
    }
}
