package so.alaz.glintwork.example;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.api.ChangeResult;
import so.alaz.glintwork.api.EnchantmentInfo;
import so.alaz.glintwork.api.Glintwork;
import so.alaz.glintwork.api.InactiveReason;
import so.alaz.glintwork.api.SlotEnchantment;

/**
 * {@code /disenchant} lists the Glintwork enchantments of the held item, each with whether it acts and why not,
 * {@code /disenchant remove <id>} takes one off and pays its level back in experience levels,
 * {@code /disenchant toggle <id>} switches an enchantment off for the player, or on again, and
 * {@code /disenchant team [name]} puts the player on a team whose members are friends, or on none.
 */
final class DisenchantCommand implements BasicCommand {

    private final Plugin plugin;
    private final Glintwork glintwork;
    private final Switches switches;
    private final ChosenTeams teams;

    DisenchantCommand(Plugin plugin, Glintwork glintwork, Switches switches, ChosenTeams teams) {
        this.plugin = plugin;
        this.glintwork = glintwork;
        this.switches = switches;
        this.teams = teams;
    }

    @Override
    public void execute(CommandSourceStack source, String[] args) {
        if (!(source.getSender() instanceof Player player)) {
            source.getSender().sendMessage(Component.text("Only a player can use /disenchant."));
            return;
        }
        // The held item belongs to the player's thread: the main thread on Paper, the player's region on Folia.
        player.getScheduler().run(plugin, task -> run(player, args), null);
    }

    @Override
    public String permission() {
        return "disenchanter.use";
    }

    private void run(Player player, String[] args) {
        if (args.length == 0) {
            list(player);
        } else if (args.length == 2 && args[0].equals("remove")) {
            remove(player, args[1]);
        } else if (args.length == 2 && args[0].equals("toggle")) {
            boolean off = switches.toggle(player.getUniqueId(), args[1]);
            player.sendMessage(Component.text(args[1] + (off ? " is off for you." : " is on for you.")));
        } else if (args.length <= 2 && args[0].equals("team")) {
            @Nullable String team = args.length == 2 ? args[1] : null;
            teams.choose(player.getUniqueId(), team);
            player.sendMessage(Component.text(team == null ? "You left your team." : "You are on team " + team + "."));
        } else {
            player.sendMessage(Component.text("/disenchant [remove <id> | toggle <id> | team [name]]"));
        }
    }

    private void list(Player player) {
        List<SlotEnchantment> held = glintwork.active(player).slot(EquipmentSlot.HAND);
        if (held.isEmpty()) {
            player.sendMessage(Component.text("The item in your hand holds no Glintwork enchantment."));
            return;
        }
        for (SlotEnchantment enchantment : held) {
            EnchantmentInfo info = enchantment.info();
            Component name = info == null ? Component.text(enchantment.id()) : info.name();
            InactiveReason reason = enchantment.inactiveReason();
            String state = reason == null ? "active" : "inactive: " + reason.name().toLowerCase(Locale.ROOT);
            player.sendMessage(name.append(Component.text(" " + enchantment.level() + ", " + state)));
        }
    }

    private void remove(Player player, String id) {
        ItemStack item = player.getInventory().getItemInMainHand();
        int level = glintwork.stored(item).level(id);
        ChangeResult result = glintwork.remove(plugin, item, id);
        if (!result.changed()) {
            player.sendMessage(Component.text("Nothing was removed: " + result.status() + "."));
            return;
        }
        player.getInventory().setItemInMainHand(item);
        player.giveExpLevels(level);
        player.sendMessage(Component.text("Removed " + id + " " + level + " for " + level + " levels."));
    }
}
