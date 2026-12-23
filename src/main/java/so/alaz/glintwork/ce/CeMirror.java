package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Consumer;

/**
 * Whether Glintwork keeps the CrazyEnchantments data of the items it writes in step. Mirroring starts at the
 * first start that finds a CrazyEnchantments folder and is remembered in the file {@code crazyenchantments.state}
 * of the plugin folder, so it stays on after that folder is gone. The stored word {@code finalized} ends
 * mirroring for good. Safe to call from any thread.
 */
public final class CeMirror {

    /** The name of the file that remembers the mode. */
    public static final String FILE = "crazyenchantments.state";

    private static final String MIRROR = "mirror";
    private static final String FINALIZED = "finalized";

    private final Path file;
    private volatile boolean active;
    private volatile boolean finalized;

    private CeMirror(Path file, boolean active, boolean finalized) {
        this.file = file;
        this.active = active;
        this.finalized = finalized;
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
                return new CeMirror(file, MIRROR.equals(mode), FINALIZED.equals(mode));
            }
            if (!Files.isDirectory(ceFolder)) {
                return new CeMirror(file, false, false);
            }
            Files.createDirectories(folder);
            Files.writeString(file, MIRROR + "\n", StandardCharsets.UTF_8);
            return new CeMirror(file, true, false);
        } catch (IOException error) {
            failure.accept(error);
            return new CeMirror(file, stored || Files.isDirectory(ceFolder), false);
        }
    }

    /** Whether a write keeps the CrazyEnchantments data in step. Never true once finalized. */
    public boolean active() {
        return active;
    }

    /** Whether the import was finalized. */
    public boolean finalized() {
        return finalized;
    }

    /**
     * Stores that the import is finalized and ends mirroring.
     *
     * @param failure gets the reason when the file cannot be written
     * @return {@code false} when the file could not be written, in which case nothing changed
     */
    public synchronized boolean finish(Consumer<IOException> failure) {
        Path temporary = file.resolveSibling(FILE + ".tmp");
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(temporary, FINALIZED + "\n", StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException error) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException ignored) {
                error.addSuppressed(ignored);
            }
            failure.accept(error);
            return false;
        }
        finalized = true;
        active = false;
        return true;
    }
}
