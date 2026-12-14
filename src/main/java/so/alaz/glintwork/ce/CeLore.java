package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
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
 * CrazyEnchantments folder of the server. A name or text a file does not give is the one CrazyEnchantments falls
 * back to: the enchantment key, and its two built-in protection texts. Immutable.
 */
public final class CeLore {

    private static final Pattern MARKUP = Pattern.compile("<[^<>]*>|[\u00a7&]#[0-9A-Fa-f]{6}|[\u00a7&][0-9A-Za-z]");
    private static final Pattern NOT_NAME = Pattern.compile("[^\\p{L}\\p{N}]");

    private static final String WHITE_SCROLL = "&b&lPROTECTED";
    private static final String CRYSTAL = "&6Ancient Protection";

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
        Map<String, Set<String>> names = keys(aliases);
        String whiteScroll = text(WHITE_SCROLL);
        String crystal = text(CRYSTAL);
        try {
            YamlConfiguration enchantments = yaml(folder.resolve("Enchantments.yml"));
            ConfigurationSection section = enchantments == null ? null
                : enchantments.getConfigurationSection("Enchantments");
            if (section != null) {
                for (String key : section.getKeys(false)) {
                    String name = section.getString(key + ".Name");
                    if (name != null && !name(name).isEmpty()) {
                        names.computeIfAbsent(key.toLowerCase(Locale.ROOT), absent -> new HashSet<>()).add(name(name));
                    }
                }
            }
        } catch (IOException | InvalidConfigurationException error) {
            failure.accept(error);
        }
        try {
            YamlConfiguration config = yaml(folder.resolve("config.yml"));
            if (config != null) {
                whiteScroll = text(config.getString("Settings.WhiteScroll.ProtectedName", WHITE_SCROLL));
                crystal = text(config.getString("Settings.ProtectionCrystal.Protected", CRYSTAL));
            }
        } catch (IOException | InvalidConfigurationException error) {
            failure.accept(error);
        }
        return new CeLore(names, whiteScroll, crystal);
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
