package so.alaz.glintwork.example;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import so.alaz.glintwork.api.EnchantmentInfo;
import so.alaz.glintwork.api.Glintwork;
import so.alaz.glintwork.api.InactiveReason;
import so.alaz.glintwork.api.SlotEnchantment;

/** /disenchant: lists the Glintwork enchantments of the held item, each with whether it acts and why not. */
final class DisenchantCommand implements BasicCommand {

    private final Plugin plugin;
    private final Glintwork glintwork;

    DisenchantCommand(Plugin plugin, Glintwork glintwork) {
        this.plugin = plugin;
        this.glintwork = glintwork;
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
        } else {
            player.sendMessage(Component.text("/disenchant"));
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
}
