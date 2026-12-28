package so.alaz.glintwork.example;

import org.bukkit.plugin.java.JavaPlugin;
import so.alaz.glintwork.api.Glintwork;

/**
 * An example of the Glintwork API: /disenchant lists the Glintwork enchantments of the held item and takes one off for
 * experience levels, and a listener keeps a failed book from costing the item of a player with disenchanter.keep.
 */
public final class DisenchanterPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        Glintwork glintwork = getServer().getServicesManager().load(Glintwork.class);
        if (glintwork == null) {
            getLogger().warning("Glintwork is not enabled, so the example does nothing.");
            return;
        }
        registerCommand("disenchant", new DisenchantCommand(this, glintwork));
        getServer().getPluginManager().registerEvents(new KeepOnFail(), this);
    }
}
