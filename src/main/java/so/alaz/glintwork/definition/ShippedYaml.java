package so.alaz.glintwork.definition;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.StrictYaml;

/**
 * Reads one settings file of the data folder that has a default inside the plugin jar. When the file does not
 * exist, the default is written byte for byte first. A file of a newer layout version is not read.
 *
 * <p>A load blocks the calling thread on file reads and writes. Loads of one file must not overlap.
 */
public final class ShippedYaml {

    private final Path file;
    private final String name;
    private final Supplier<@Nullable InputStream> shipped;
    private final String versionKey;
    private final int version;
    private final Logger logger;

    /**
     * @param folder the data folder, which is created when the default is written
     * @param name the name of the file, such as {@code groups.yml}
     * @param shipped opens the default inside the plugin jar, or gives {@code null} when the jar has none
     * @param versionKey the key that holds the layout version of the file
     * @param version the layout version this build reads
     * @param logger receives one line when the default is written
     */
    public ShippedYaml(Path folder, String name, Supplier<@Nullable InputStream> shipped, String versionKey,
                       int version, Logger logger) {
        this.file = folder.resolve(name);
        this.name = Objects.requireNonNull(name, "name");
        this.shipped = Objects.requireNonNull(shipped, "shipped");
        this.versionKey = Objects.requireNonNull(versionKey, "versionKey");
        this.version = version;
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    /** The name of the file. */
    public String name() {
        return name;
    }

    /**
     * Reads the file, after writing the default when there is none.
     *
     * @throws ConfigLoadException when the default cannot be written, when the file cannot be read or is not
     *     valid YAML, or when its layout version is above the one this build reads
     */
    public YamlConfiguration load() throws ConfigLoadException {
        if (Files.notExists(file)) {
            writeDefault();
        }
        YamlConfiguration yaml = StrictYaml.read(file, name);
        if (yaml.getInt(versionKey, version) > version) {
            throw new ConfigLoadException(name + ": " + versionKey + " is " + yaml.getInt(versionKey)
                + ", newer than the version " + version + " this build knows, so the file is not read");
        }
        return yaml;
    }

    private void writeDefault() throws ConfigLoadException {
        try (InputStream stream = shipped.get()) {
            if (stream == null) {
                throw new ConfigLoadException(name + " does not exist and the plugin jar holds no default for it");
            }
            Files.createDirectories(file.getParent());
            Files.copy(stream, file);
            logger.info("Wrote the default " + name + ".");
        } catch (IOException failure) {
            throw new ConfigLoadException("cannot write the default " + name + ": "
                + failure.getClass().getSimpleName() + " " + failure.getMessage(), failure);
        }
    }
}
