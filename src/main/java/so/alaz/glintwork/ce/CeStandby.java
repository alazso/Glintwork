package so.alaz.glintwork.ce;

import java.util.List;
import java.util.function.Predicate;

/**
 * Whether Glintwork stands by because CrazyEnchantments is on the same server. On standby no enchantment runs
 * and no item is written, and reading items still works. Standby lasts until the server stops.
 */
public final class CeStandby {

    /** The name of the CrazyEnchantments plugin. */
    public static final String PLUGIN = "CrazyEnchantments";

    private volatile boolean active;

    /** Whether Glintwork stands by. */
    public boolean active() {
        return active;
    }

    /**
     * Starts standby when {@code present} knows the CrazyEnchantments plugin.
     *
     * @param present whether the server has a plugin of the given name
     * @return {@code true} when this call started standby
     */
    public boolean detect(Predicate<String> present) {
        if (active || !present.test(PLUGIN)) {
            return false;
        }
        active = true;
        return true;
    }

    /** The console lines that say why Glintwork stands by and what ends it. */
    public static List<String> warning() {
        return List.of(
            "CrazyEnchantments is on this server, so Glintwork stands by: no enchantment runs and no item is"
                + " changed. Both plugins would otherwise act on the same items.",
            "/glintwork inspect still works. To run Glintwork, remove CrazyEnchantments and restart the server.");
    }
}
