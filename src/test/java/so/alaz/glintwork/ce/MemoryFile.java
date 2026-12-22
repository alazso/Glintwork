package so.alaz.glintwork.ce;

import java.io.IOException;
import org.jspecify.annotations.Nullable;

/** A file of the import held in memory, which counts how often it is read and written. */
final class MemoryFile implements ImportFile {

    private final String name;
    @Nullable String text;
    @Nullable IOException failure;
    boolean stale;
    int reads;
    int writes;

    MemoryFile(String name, @Nullable String text) {
        this.name = name;
        this.text = text;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public @Nullable String read() throws IOException {
        reads++;
        if (failure != null) {
            throw failure;
        }
        return text;
    }

    @Override
    public boolean write(String before, String after) {
        writes++;
        if (stale || !before.equals(text)) {
            return false;
        }
        text = after;
        return true;
    }
}
