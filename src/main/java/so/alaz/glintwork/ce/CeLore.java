package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.item.Roman;

/**
 * Recognises the lore lines CrazyEnchantments writes on an item: one line for each enchantment, made of its name
 * and its level, and one line for each protection. The names and the protection texts come from the files in the
 * CrazyEnchantments folder of the server, and from the file {@code crazyenchantments.lore.yml} of the plugin
 * folder once that folder is gone. A name or text no file gives is the one CrazyEnchantments falls back to: the
 * enchantment key, and its two built-in protection texts. Immutable.
 */
public final class CeLore {

    /** The name of the file that remembers the names and the protection texts. */
    public static final String FILE = "crazyenchantments.lore.yml";

    private static final Pattern MARKUP = Pattern.compile("<[^<>]*>|[\u00a7&]#[0-9A-Fa-f]{6}|[\u00a7&][0-9A-Za-z]");
    private static final Pattern NOT_NAME = Pattern.compile("[^\\p{L}\\p{N}]");

    private static final String WHITE_SCROLL = "&b&lPROTECTED";
    private static final String CRYSTAL = "&6Ancient Protection";
    private static final String ENCHANTMENTS = "Enchantments";
    private static final String WHITE_SCROLL_KEY = "Settings.WhiteScroll.ProtectedName";
    private static final String CRYSTAL_KEY = "Settings.ProtectionCrystal.Protected";
    private static final List<String> HEADER = List.of(
        "The names and protection texts of CrazyEnchantments that Glintwork recognises in the lore of items.",
        "Glintwork writes this file. It is read when the files of CrazyEnchantments are gone.");

    private final Map<String, Set<String>> names;
    private final @Nullable String whiteScroll;
    private final @Nullable String crystal;

    private CeLore(Map<String, Set<String>> names, @Nullable String whiteScroll, @Nullable String crystal) {
        this.names = names;
        this.whiteScroll = whiteScroll;
        this.crystal = crystal;
    }

    /** Recognises lines that use the enchantment keys of {@code aliases} as names, and no protection line. */
    public static CeLore of(CeAliases aliases) {
        return new CeLore(keys(aliases), null, null);
    }

    /**
     * Reads the names from {@code Enchantments.yml} and the protection texts from {@code config.yml} in
     * {@code folder}. A file that is absent is skipped.
     *
     * @param failure gets the reason when a file cannot be read
     */
    public static CeLore load(CeAliases aliases, Path folder, Consumer<Exception> failure) {
        return load(aliases, folder, null, failure);
    }

    /**
     * Reads the names from {@code Enchantments.yml} and the protection texts from {@code config.yml} in
     * {@code folder}, and stores them in {@code kept}. What a file that is absent or unreadable would give is
     * read from {@code kept}. {@code kept} is written only when its content changes.
     *
     * @param kept the file that remembers the names and texts, or {@code null} to remember nothing
     * @param failure gets the reason when a file cannot be read or written
     */
    public static CeLore load(CeAliases aliases, Path folder, @Nullable Path kept, Consumer<Exception> failure) {
        YamlConfiguration old = new YamlConfiguration();
        String stored = null;
        if (kept != null) {
            try {
                if (Files.isRegularFile(kept)) {
                    stored = Files.readString(kept, StandardCharsets.UTF_8);
                    old.loadFromString(stored);
                }
            } catch (IOException | InvalidConfigurationException error) {
                failure.accept(error);
                old = new YamlConfiguration();
                stored = null;
            }
        }
        YamlConfiguration enchantments = null;
        try {
            enchantments = yaml(folder.resolve("Enchantments.yml"));
        } catch (IOException | InvalidConfigurationException error) {
            failure.accept(error);
        }
        YamlConfiguration config = null;
        try {
            config = yaml(folder.resolve("config.yml"));
        } catch (IOException | InvalidConfigurationException error) {
            failure.accept(error);
        }
        YamlConfiguration known = new YamlConfiguration();
        ConfigurationSection given = (enchantments == null ? old : enchantments).getConfigurationSection(ENCHANTMENTS);
        for (String key : given == null ? Set.<String>of() : given.getKeys(false)) {
            String name = given.getString(key + ".Name");
            if (name != null && key.indexOf('.') < 0) {
                known.set(ENCHANTMENTS + "." + key + ".Name", name);
            }
        }
        known.set(WHITE_SCROLL_KEY, (config == null ? old : config).getString(WHITE_SCROLL_KEY));
        known.set(CRYSTAL_KEY, (config == null ? old : config).getString(CRYSTAL_KEY));
        if (kept != null) {
            keep(known, kept, stored, failure);
        }
        Map<String, Set<String>> names = keys(aliases);
        ConfigurationSection section = known.getConfigurationSection(ENCHANTMENTS);
        if (section != null) {
            for (String key : section.getKeys(false)) {
                String name = section.getString(key + ".Name");
                if (name != null && !name(name).isEmpty()) {
                    names.computeIfAbsent(key.toLowerCase(Locale.ROOT), absent -> new HashSet<>()).add(name(name));
                }
            }
        }
        return new CeLore(names, text(known.getString(WHITE_SCROLL_KEY, WHITE_SCROLL)),
            text(known.getString(CRYSTAL_KEY, CRYSTAL)));
    }

    private static void keep(YamlConfiguration known, Path kept, @Nullable String stored,
                             Consumer<Exception> failure) {
        if (stored == null && known.getKeys(false).isEmpty()) {
            return;
        }
        known.options().setHeader(HEADER);
        String content = known.saveToString();
        if (content.equals(stored)) {
            return;
        }
        Path temporary = kept.resolveSibling(FILE + ".tmp");
        try {
            Files.createDirectories(kept.toAbsolutePath().getParent());
            Files.writeString(temporary, content, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, kept, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, kept, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException error) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException ignored) {
                error.addSuppressed(ignored);
            }
            failure.accept(error);
        }
    }

    /**
     * Whether {@code line} is the line CrazyEnchantments writes for the enchantment {@code key} at {@code level}:
     * its name, a space, and the level as a roman numeral or as a number.
     */
    public boolean enchantLine(String line, String key, int level) {
        String plain = plain(line);
        int space = plain.lastIndexOf(' ');
        if (space < 1) {
            return false;
        }
        String shown = plain.substring(space + 1);
        return (shown.equals(Roman.of(level)) || shown.equals(Integer.toString(level)))
            && names.getOrDefault(key.toLowerCase(Locale.ROOT), Set.of()).contains(name(plain.substring(0, space)));
    }

    /** Whether {@code line} is the line of white scroll protection. */
    public boolean whiteScrollLine(String line) {
        return whiteScroll != null && whiteScroll.equals(text(line));
    }

    /** Whether {@code line} is the line of crystal protection. */
    public boolean crystalLine(String line) {
        return crystal != null && crystal.equals(text(line));
    }

    private static Map<String, Set<String>> keys(CeAliases aliases) {
        Map<String, Set<String>> names = new HashMap<>();
        aliases.all().keySet().forEach(key -> names.computeIfAbsent(key, absent -> new HashSet<>()).add(name(key)));
        return names;
    }

    private static @Nullable YamlConfiguration yaml(Path file) throws IOException, InvalidConfigurationException {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(file));
        return yaml;
    }

    private static String plain(String text) {
        return MARKUP.matcher(text).replaceAll("").strip();
    }

    private static String name(String text) {
        return NOT_NAME.matcher(plain(text).toLowerCase(Locale.ROOT)).replaceAll("");
    }

    private static @Nullable String text(@Nullable String text) {
        if (text == null) {
            return null;
        }
        String plain = plain(text).toLowerCase(Locale.ROOT);
        return plain.isEmpty() ? null : plain;
    }
}
