package so.alaz.glintwork.ce;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.TreeMap;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import so.alaz.taffy.platform.ImportReport;

/** Reads the kits of {@code GKitz.yml} and the kit cooldowns of {@code Data.yml}, which are not imported. */
final class CeKits {

    static final String KITS = "GKitz.yml";
    static final String DATA = "Data.yml";
    static final String NO_COOLDOWNS = "It holds no kit cooldowns.";

    /** {@link #digest} of the default {@code GKitz.yml} of CrazyEnchantments 2.9.0. */
    static final String SHIPPED = "0adb07d53e06151d83a89b0a281721e5b5630fa6ca9f6a8cdc1ed2965ada0a92";

    private static final String SECTION = "GKitz";
    private static final String PLAYERS = "Players";

    private CeKits() {
    }

    /**
     * Reports the kits of the parsed {@code GKitz.yml}: one read for each kit and one skipped line, or one warning
     * for a file without kits. Kits that are those of the default file give a warning in place of the skipped line.
     */
    static void kits(YamlConfiguration source, ImportReport.Builder report) {
        kits(source, SHIPPED, report);
    }

    /** {@link #kits(YamlConfiguration, ImportReport.Builder)} with {@code shipped} as the digest of the default. */
    static void kits(YamlConfiguration source, String shipped, ImportReport.Builder report) {
        List<String> names = names(source);
        if (names.isEmpty()) {
            report.warning(KITS + " of CrazyEnchantments holds no kits.");
            return;
        }
        report.read(names.size());
        String rest = ": " + String.join(", ", names) + ". Kits are not imported in this version: Glintwork has no"
            + " kits.";
        if (digest(source).equals(shipped)) {
            report.warning(KITS + " of CrazyEnchantments holds the " + count(names.size(), "kit") + " it ships with"
                + rest);
        } else {
            report.skipped(KITS + " of CrazyEnchantments holds " + count(names.size(), "kit") + rest);
        }
    }

    /**
     * The SHA-256 of every value under the section {@code GKitz}, as lines of path and value in the order of the
     * paths. Comments, the order of the keys and anything outside the section play no part.
     */
    static String digest(YamlConfiguration source) {
        ConfigurationSection kits = source.getConfigurationSection(SECTION);
        StringBuilder text = new StringBuilder();
        if (kits != null) {
            new TreeMap<>(kits.getValues(true)).forEach((path, value) -> {
                if (!(value instanceof ConfigurationSection)) {
                    text.append(path).append('=').append(value).append('\n');
                }
            });
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }

    /**
     * Reports the kit cooldowns of the parsed {@code Data.yml}: one read for each and one skipped line, or nothing.
     * A cooldown is a key of the section {@code GKitz} of a player, who is a key of the file or of its section
     * {@code Players}.
     */
    static void cooldowns(YamlConfiguration source, ImportReport.Builder report) {
        int[] counts = new int[2];
        for (String key : source.getKeys(false)) {
            if (!key.equals(PLAYERS)) {
                player(source.getConfigurationSection(key), counts);
            }
        }
        ConfigurationSection players = source.getConfigurationSection(PLAYERS);
        if (players != null) {
            for (String key : players.getKeys(false)) {
                player(players.getConfigurationSection(key), counts);
            }
        }
        if (counts[1] == 0) {
            return;
        }
        report.read(counts[1]);
        report.skipped(DATA + " of CrazyEnchantments holds " + count(counts[1], "kit cooldown") + " of "
            + count(counts[0], "player") + ". They are not imported, since kits are not.");
    }

    /** The names of the kits, in the order of the file. */
    static List<String> names(YamlConfiguration source) {
        ConfigurationSection kits = source.getConfigurationSection(SECTION);
        return kits == null ? List.of() : List.copyOf(kits.getKeys(false));
    }

    /** Adds the player {@code section} to the players and its cooldowns to the cooldowns of {@code counts}. */
    private static void player(ConfigurationSection section, int[] counts) {
        ConfigurationSection kits = section == null ? null : section.getConfigurationSection(SECTION);
        int cooldowns = kits == null ? 0 : kits.getKeys(false).size();
        if (cooldowns > 0) {
            counts[0]++;
            counts[1] += cooldowns;
        }
    }

    private static String count(int number, String noun) {
        return number + " " + noun + (number == 1 ? "" : "s");
    }
}
