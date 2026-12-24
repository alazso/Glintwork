package so.alaz.glintwork.definition;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import org.jetbrains.annotations.Nullable;
import so.alaz.taffy.config.AtomicWriter;

/**
 * A folder of the data folder that gets each file of a folder of the plugin jar once. {@code index.txt} in the jar
 * folder names the files, one file name a line. A record file in the data folder lists the names the server
 * received: a name listed there is never written again, so a deleted file stays deleted, and a file that exists is
 * never replaced.
 *
 * <p>A write blocks the calling thread on file reads and writes. Writes of one folder must not overlap.
 */
public final class ShippedFolder {

    private static final String INDEX = "index.txt";

    private final String jarFolder;
    private final String record;
    private final List<String> header;

    /**
     * @param jarFolder the folder inside the plugin jar, ending in a slash, such as {@code enchantments/}
     * @param record the name of the record file in the data folder
     * @param header the comment lines at the top of the record file, each starting with {@code #}
     */
    public ShippedFolder(String jarFolder, String record, List<String> header) {
        this.jarFolder = Objects.requireNonNull(jarFolder, "jarFolder");
        this.record = Objects.requireNonNull(record, "record");
        this.header = List.copyOf(header);
    }

    /**
     * Writes the files of the jar folder that this server did not receive yet into {@code folder}, which exists.
     *
     * @param dataFolder the plugin's data folder, which holds the record file
     * @param shipped opens a file inside the plugin jar by name, or gives {@code null} when the jar has none
     * @return the names of the files written, in the order of the index
     * @throws IOException when the record file cannot be read or written, or a file cannot be written
     */
    public List<String> write(Path dataFolder, Path folder, Function<String, @Nullable InputStream> shipped)
        throws IOException {
        return write(dataFolder, folder, shipped, written -> { });
    }

    /**
     * Writes as {@link #write(Path, Path, Function)} does.
     *
     * @param beforeRecord receives the names of the files written, after the last of them is written and before
     *     the record file is
     */
    public List<String> write(Path dataFolder, Path folder, Function<String, @Nullable InputStream> shipped,
                              Consumer<List<String>> beforeRecord) throws IOException {
        Path recordFile = dataFolder.resolve(record);
        Set<String> received = names(recordFile);
        int before = received.size();
        List<String> written = new ArrayList<>();
        for (String name : index(shipped)) {
            if (received.contains(name)) {
                continue;
            }
            try (InputStream file = shipped.apply(jarFolder + name)) {
                if (file == null) {
                    continue;
                }
                if (!Files.exists(folder.resolve(name))) {
                    Files.write(folder.resolve(name), file.readAllBytes());
                    written.add(name);
                }
                received.add(name);
            }
        }
        beforeRecord.accept(List.copyOf(written));
        if (received.size() != before) {
            save(recordFile, received);
        }
        return List.copyOf(written);
    }

    /**
     * The names the record file in {@code dataFolder} lists, sorted; none when there is no record file.
     *
     * @throws IOException when the record file cannot be read
     */
    public Set<String> received(Path dataFolder) throws IOException {
        return names(dataFolder.resolve(record));
    }

    /**
     * Adds {@code names} to the record file in {@code dataFolder}, which is written with its header and the names
     * sorted, through a temporary file, after a copy of the record file as it was is put in {@code backups}. A record
     * file that lists every name already is not written.
     *
     * @param keep the number of copies of the record file kept in {@code backups}, 1 to 1000
     * @throws IOException when the record file cannot be read, copied or written, or changed while it was read
     */
    public void record(Path dataFolder, Collection<String> names, Path backups, int keep) throws IOException {
        Path recordFile = dataFolder.resolve(record);
        byte[] before = Files.isRegularFile(recordFile) ? Files.readAllBytes(recordFile) : null;
        Set<String> received = new TreeSet<>();
        if (before != null) {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(before)).toString();
            lines(text).forEach(received::add);
        }
        if (received.addAll(names) && AtomicWriter.replace(recordFile, text(received),
            before == null ? AtomicWriter.ABSENT : AtomicWriter.revision(before), backups, keep)
            instanceof AtomicWriter.Conflict) {
            throw new IOException(record + " changed while it was read");
        }
    }

    private void save(Path recordFile, Set<String> received) throws IOException {
        AtomicWriter.write(recordFile, text(received));
    }

    /** The text of the record file that lists {@code received}: the header, then one name a line. */
    private String text(Set<String> received) {
        List<String> lines = new ArrayList<>(header);
        lines.addAll(received);
        return String.join("\n", lines) + "\n";
    }

    /**
     * The file names the index of the jar folder lists, in its order, without empty lines. None when the jar has no
     * index.
     *
     * @throws IOException when the index cannot be read
     */
    public List<String> index(Function<String, @Nullable InputStream> shipped) throws IOException {
        try (InputStream index = shipped.apply(jarFolder + INDEX)) {
            if (index == null) {
                return List.of();
            }
            return new String(index.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip)
                .filter(name -> !name.isEmpty()).toList();
        }
    }

    /** The lines of {@code file} that are neither empty nor a comment, stripped and sorted; none when it is no file. */
    public static Set<String> names(Path file) throws IOException {
        Set<String> names = new TreeSet<>();
        if (Files.isRegularFile(file)) {
            lines(Files.readString(file, StandardCharsets.UTF_8)).forEach(names::add);
        }
        return names;
    }

    /** The lines of {@code text} that are neither empty nor a comment, stripped. */
    private static Stream<String> lines(String text) {
        return text.lines().map(String::strip).filter(line -> !line.isEmpty() && !line.startsWith("#"));
    }
}
