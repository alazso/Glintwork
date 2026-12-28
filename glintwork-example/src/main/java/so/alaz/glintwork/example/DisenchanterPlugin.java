package so.alaz.glintwork.example;

import org.bukkit.plugin.java.JavaPlugin;
import so.alaz.glintwork.api.Glintwork;

/**
 * An example of the Glintwork API: /disenchant lists the Glintwork enchantments of the held item and takes one off for
 * experience levels, /disenchant toggle switches one off for its player, and /disenchant team puts its player on a
 * team. Small listeners show the events: a failed book never costs the item of a player with disenchanter.keep, a
 * sneaking player breaks one block at a time, and a switched off enchantment does not act. The chosen teams are a
 * relation source: two players on the same team are friends, whom a harmful enchantment spares and an ally
 * enchantment reaches.
 */
public final class DisenchanterPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        Glintwork glintwork = getServer().getServicesManager().load(Glintwork.class);
        if (glintwork == null) {
            getLogger().warning("Glintwork is not enabled, so the example does nothing.");
            return;
        }
        Switches switches = new Switches();
        ChosenTeams teams = new ChosenTeams();
        registerCommand("disenchant", new DisenchantCommand(this, glintwork, switches, teams));
        getServer().getPluginManager().registerEvents(new KeepOnFail(), this);
        getServer().getPluginManager().registerEvents(new SneakOneBlock(), this);
        getServer().getPluginManager().registerEvents(switches, this);
        glintwork.registerRelationSource(this, teams);
    }
}
