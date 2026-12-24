package so.alaz.glintwork.ce;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import so.alaz.taffy.platform.ImportReport;

/** Reads the kit cooldowns of the {@code Data.yml} of CrazyEnchantments, which are not imported. */
final class CeKits {

    static final String DATA = "Data.yml";
    static final String NO_COOLDOWNS = "It holds no kit cooldowns.";

    private static final String SECTION = "GKitz";
    private static final String PLAYERS = "Players";

    private CeKits() {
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
            + count(counts[0], "player") + ". They are not imported, so no wait of CrazyEnchantments carries over to"
            + " an imported kit.");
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
