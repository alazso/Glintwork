package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Whether Glintwork keeps the CrazyEnchantments data of the items it writes in step. Mirroring starts at the
 * first start that finds a CrazyEnchantments folder and is remembered in the file {@code crazyenchantments.state}
 * of the plugin folder, so it stays on after that folder is gone.
 */
public final class CeMirror {

    /** The name of the file that remembers the mode. */
    public static final String FILE = "crazyenchantments.state";

    private static final String MIRROR = "mirror";

    private final boolean active;

    private CeMirror(boolean active) {
        this.active = active;
    }

    /**
     * Reads the mode, and starts mirroring when {@code ceFolder} exists and no mode is stored.
     *
     * @param folder the folder of this plugin
     * @param ceFolder the folder CrazyEnchantments keeps its files in
     * @param failure gets the reason when the file cannot be read or written
     */
    public static CeMirror detect(Path folder, Path ceFolder, Consumer<IOException> failure) {
        Path file = folder.resolve(FILE);
        boolean stored = Files.isRegularFile(file);
        try {
            String mode = stored ? Files.readString(file, StandardCharsets.UTF_8).strip() : "";
            if (!mode.isEmpty()) {
                return new CeMirror(MIRROR.equals(mode));
            }
            if (!Files.isDirectory(ceFolder)) {
                return new CeMirror(false);
            }
            Files.createDirectories(folder);
            Files.writeString(file, MIRROR + "\n", StandardCharsets.UTF_8);
            return new CeMirror(true);
        } catch (IOException error) {
            failure.accept(error);
            return new CeMirror(stored || Files.isDirectory(ceFolder));
        }
    }

    /** Whether a write keeps the CrazyEnchantments data in step. */
    public boolean active() {
        return active;
    }
}
