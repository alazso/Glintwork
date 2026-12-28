package so.alaz.glintwork.service.bukkit;

import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.command.CommandSender;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.api.event.ChangeCause;
import so.alaz.glintwork.api.event.DestroyLoss;
import so.alaz.glintwork.api.event.EnchantmentApplyEvent;
import so.alaz.glintwork.api.event.EnchantmentDestroyEvent;
import so.alaz.glintwork.api.event.EnchantmentUpgradeEvent;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.EnchantGate;

/**
 * Fires the events of the Glintwork API for the gates of the plugin, on the thread each gate is asked on. An event
 * without a registered listener is not built, and its question answers {@code true}.
 */
public final class EventGate implements EnchantGate {

    private final Consumer<Event> call;
    private final CommandSender console;

    /**
     * @param call fires an event to its listeners, as {@code PluginManager.callEvent}
     * @param console the applicant of a change whose applicant has no sender
     */
    public EventGate(Consumer<Event> call, CommandSender console) {
        this.call = Objects.requireNonNull(call, "call");
        this.console = Objects.requireNonNull(console, "console");
    }

    @Override
    public boolean apply(Origin origin, Applicant applicant, ItemStack item, String enchantment, int level,
                         boolean bypassed) {
        if (quiet(EnchantmentApplyEvent.getHandlerList())) {
            return true;
        }
        EnchantmentApplyEvent event = new EnchantmentApplyEvent(cause(origin.route()), origin.holder(),
            sender(applicant), origin.plugin(), item, enchantment, level, bypassed);
        call.accept(event);
        return !event.isCancelled();
    }

    @Override
    public boolean upgrade(Origin origin, Applicant applicant, ItemStack item, String enchantment, int from, int to,
                           boolean bypassed) {
        if (quiet(EnchantmentUpgradeEvent.getHandlerList())) {
            return true;
        }
        EnchantmentUpgradeEvent event = new EnchantmentUpgradeEvent(cause(origin.route()), origin.holder(),
            sender(applicant), origin.plugin(), item, enchantment, from, to, bypassed);
        call.accept(event);
        return !event.isCancelled();
    }

    @Override
    public boolean destroy(Origin origin, Applicant applicant, ItemStack item, String enchantment, int level,
                           Loss loss, @Nullable Loss shielded) {
        if (quiet(EnchantmentDestroyEvent.getHandlerList())) {
            return true;
        }
        EnchantmentDestroyEvent event = new EnchantmentDestroyEvent(cause(origin.route()), origin.holder(),
            sender(applicant), item, enchantment, level, loss(loss), shielded == null ? null : loss(shielded));
        call.accept(event);
        return !event.isCancelled();
    }

    /** Whether no listener is registered on {@code list}, read without {@code hasListeners}, which the floor lacks. */
    private static boolean quiet(HandlerList list) {
        return list.getRegisteredListeners().length == 0;
    }

    private CommandSender sender(Applicant applicant) {
        CommandSender sender = applicant.sender();
        return sender == null ? console : sender;
    }

    private static ChangeCause cause(Route route) {
        return switch (route) {
            case BOOK -> ChangeCause.BOOK;
            case BLACKSMITH -> ChangeCause.BLACKSMITH;
            case ENCHANTING_TABLE -> ChangeCause.ENCHANTING_TABLE;
            case COMMAND -> ChangeCause.COMMAND;
            case PLUGIN -> ChangeCause.PLUGIN;
        };
    }

    private static DestroyLoss loss(Loss loss) {
        return switch (loss) {
            case ITEM -> DestroyLoss.ITEM;
            case ENCHANTMENT -> DestroyLoss.ENCHANTMENT;
            case SLOT -> DestroyLoss.SLOT;
            case WHITE_SCROLL -> DestroyLoss.WHITE_SCROLL;
        };
    }
}
