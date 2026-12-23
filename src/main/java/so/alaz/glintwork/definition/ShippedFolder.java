package so.alaz.glintwork.definition;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jetbrains.annotations.Nullable;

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
            List<String> lines = new ArrayList<>(header);
            lines.addAll(received);
            Files.write(recordFile, lines, StandardCharsets.UTF_8);
        }
        return List.copyOf(written);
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
            Files.readAllLines(file, StandardCharsets.UTF_8).stream().map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("#")).forEach(names::add);
        }
        return names;
    }
}
