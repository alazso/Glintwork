package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);
    private static final Pattern NAME =
        Pattern.compile(CeImporter.ID + "-(\\d{8}-\\d{6})(?:-(\\d+))?-(" + PREVIEW + "|" + APPLY + ")\\.txt");
    private static final Object LOCK = new Object();

    private final Path folder;
    private final DateTimeFormatter stamp;

    /** A report file of the folder by the time it was last written and the parts of its name. */
    private record Named(Path file, FileTime written, String stamp, int number) {
    }

    /**
     * @param dataFolder the data folder of Glintwork
     * @param zone the time zone of the time in a file name
     */
    public CeReportFiles(Path dataFolder, ZoneId zone) {
        this.folder = Objects.requireNonNull(dataFolder, "dataFolder").resolve(FOLDER);
        this.stamp = STAMP.withZone(Objects.requireNonNull(zone, "zone"));
    }

    /**
     * Writes {@code text} to a new file of the folder named by {@code time} and deletes the files of the same kind
     * beyond the newest kept. The newest are those written last, whatever the time in their names, and the new file
     * is one of them.
     *
     * @param dryRun whether the report is of a preview
     * @param time the time the name of the file gives
     * @return the file
     * @throws IOException when the folder or the file cannot be written
     */
    public Path write(boolean dryRun, Instant time, String text) throws IOException {
        String kind = dryRun ? PREVIEW : APPLY;
        synchronized (LOCK) {
            Files.createDirectories(folder);
            String named = stamp.format(time);
            Path written = null;
            FileAlreadyExistsException taken = null;
            for (int number = 1; written == null && number <= MOST; number++) {
                Path file = folder.resolve(CeImporter.ID + "-" + named + (number == 1 ? "" : "-" + number) + "-" + kind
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

    /**
     * Deletes the files of {@code kind} other than {@code written} beyond the {@code kept} of them written last. Files
     * written in the same tick of the file system are ordered by the time and the number in their names.
     */
    private void prune(String kind, int kept, Path written) {
        List<Named> files = new ArrayList<>();
        try (Stream<Path> listed = Files.list(folder)) {
            for (Path file : listed.toList()) {
                Matcher name = NAME.matcher(file.getFileName().toString());
                if (!name.matches() || !name.group(3).equals(kind) || file.equals(written)) {
                    continue;
                }
                BasicFileAttributes attributes;
                try {
                    attributes = Files.readAttributes(file, BasicFileAttributes.class);
                } catch (IOException unread) {
                    // A file whose time cannot be read is kept.
                    continue;
                }
                if (attributes.isRegularFile()) {
                    files.add(new Named(file, attributes.lastModifiedTime(), name.group(1), number(name.group(2))));
                }
            }
        } catch (IOException unlisted) {
            return;
        }
        files.sort(Comparator.comparing(Named::written).thenComparing(Named::stamp).thenComparingInt(Named::number)
            .reversed());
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
