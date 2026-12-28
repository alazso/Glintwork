package so.alaz.glintwork.service.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import so.alaz.glintwork.api.event.ChangeCause;
import so.alaz.glintwork.api.event.DestroyLoss;
import so.alaz.glintwork.api.event.EnchantmentApplyEvent;
import so.alaz.glintwork.api.event.EnchantmentDestroyEvent;
import so.alaz.glintwork.api.event.EnchantmentItemEvent;
import so.alaz.glintwork.api.event.EnchantmentUpgradeEvent;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.EnchantGate;
import so.alaz.glintwork.item.MemoryItem;

class EventGateTest {

    private final List<Event> fired = new ArrayList<>();
    private final List<Registration> registered = new ArrayList<>();
    private final CommandSender console = mock(CommandSender.class);
    private final Player player = mock(Player.class);
    private final Plugin plugin = mock(Plugin.class);
    private boolean cancel;
    private final EventGate gate = new EventGate(event -> {
        fired.add(event);
        if (cancel) {
            ((Cancellable) event).setCancelled(true);
        }
    }, console);

    private record Registration(HandlerList list, RegisteredListener listener) {
    }

    EventGateTest() {
        when(player.getName()).thenReturn("Alex");
    }

    /** Registers a listener of no use on {@code list}, so that the list is not empty. */
    private void listen(HandlerList list) {
        RegisteredListener listener = new RegisteredListener(new Listener() { }, (owner, event) -> { },
            EventPriority.NORMAL, plugin, false);
        list.register(listener);
        registered.add(new Registration(list, listener));
    }

    private void listenToAll() {
        listen(EnchantmentApplyEvent.getHandlerList());
        listen(EnchantmentUpgradeEvent.getHandlerList());
        listen(EnchantmentDestroyEvent.getHandlerList());
    }

    @AfterEach
    void unregister() {
        registered.forEach(registration -> registration.list().unregister(registration.listener()));
    }

    private static MemoryItem sword() {
        MemoryItem item = new MemoryItem();
        item.data().set(new NamespacedKey("glintwork", "mark"), PersistentDataType.INTEGER, 7);
        return item;
    }

    private static void copies(EnchantmentItemEvent event, MemoryItem item) {
        ItemStack copy = event.getItem();
        assertThat(copy).isInstanceOf(MemoryItem.class).isNotSameAs(item).isNotSameAs(event.getItem());
        assertThat(((MemoryItem) copy).data().snapshot()).isEqualTo(item.data().snapshot());
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(EnchantGate.Route.class)
    void eachRouteFiresItsEventWithACopyOfTheItemAndItsOrigin(EnchantGate.Route route) {
        listenToAll();
        MemoryItem item = sword();
        Applicant applicant = Applicant.of(player);
        Plugin asking = route == EnchantGate.Route.PLUGIN ? plugin : null;
        EnchantGate.Origin origin = new EnchantGate.Origin(route, player, asking);

        assertThat(gate.apply(origin, applicant, item, "viper", 2, true)).isTrue();
        assertThat(gate.upgrade(origin, applicant, item, "viper", 2, 3, false)).isTrue();

        assertThat(fired).hasSize(2);
        EnchantmentApplyEvent applied = (EnchantmentApplyEvent) fired.get(0);
        EnchantmentUpgradeEvent upgraded = (EnchantmentUpgradeEvent) fired.get(1);
        for (EnchantmentItemEvent event : List.of(applied, upgraded)) {
            assertThat(event.getCause()).isEqualTo(ChangeCause.valueOf(route.name()));
            assertThat(event.getPlayer()).isSameAs(player);
            assertThat(event.getApplicant()).isSameAs(player);
            assertThat(event.getPlugin()).isSameAs(asking);
            assertThat(event.getEnchantment()).isEqualTo("viper");
            assertThat(event.isCancelled()).isFalse();
            assertThat(event.isAsynchronous()).isFalse();
            copies(event, item);
        }
        assertThat(applied.getLevel()).isEqualTo(2);
        assertThat(applied.isBypassed()).isTrue();
        assertThat(upgraded.getPreviousLevel()).isEqualTo(2);
        assertThat(upgraded.getLevel()).isEqualTo(3);
        assertThat(upgraded.isBypassed()).isFalse();
        assertThat(applied.getHandlers()).isSameAs(EnchantmentApplyEvent.getHandlerList());
        assertThat(upgraded.getHandlers()).isSameAs(EnchantmentUpgradeEvent.getHandlerList());
    }

    @Test
    void theRoutesAndLossesAreTheCausesAndLossesOfTheSameName() {
        assertThat(List.of(EnchantGate.Route.values())).extracting(Enum::name)
            .containsExactlyElementsOf(List.of(ChangeCause.values()).stream().map(Enum::name).toList());
        assertThat(List.of(EnchantGate.Loss.values())).extracting(Enum::name)
            .containsExactlyElementsOf(List.of(DestroyLoss.values()).stream().map(Enum::name).toList());
    }

    @Test
    void aDestroyCarriesItsLossAndForAWhiteScrollTheLossItStandsIn() {
        listenToAll();
        MemoryItem item = sword();
        EnchantGate.Origin origin = new EnchantGate.Origin(EnchantGate.Route.BOOK, player, null);
        Applicant applicant = Applicant.of(player);
        Map<EnchantGate.Loss, EnchantGate.Loss> shields = new java.util.LinkedHashMap<>();
        shields.put(EnchantGate.Loss.ITEM, null);
        shields.put(EnchantGate.Loss.ENCHANTMENT, null);
        shields.put(EnchantGate.Loss.SLOT, null);

        shields.forEach((loss, shielded) -> gate.destroy(origin, applicant, item, "viper", 4, loss, shielded));
        gate.destroy(origin, applicant, item, "viper", 4, EnchantGate.Loss.WHITE_SCROLL, EnchantGate.Loss.ITEM);
        gate.destroy(origin, applicant, item, "viper", 4, EnchantGate.Loss.WHITE_SCROLL,
            EnchantGate.Loss.ENCHANTMENT);

        assertThat(fired).hasSize(5).allSatisfy(event -> {
            EnchantmentDestroyEvent destroy = (EnchantmentDestroyEvent) event;
            assertThat(destroy.getCause()).isEqualTo(ChangeCause.BOOK);
            assertThat(destroy.getPlayer()).isSameAs(player);
            assertThat(destroy.getApplicant()).isSameAs(player);
            assertThat(destroy.getPlugin()).isNull();
            assertThat(destroy.isBypassed()).isFalse();
            assertThat(destroy.getEnchantment()).isEqualTo("viper");
            assertThat(destroy.getLevel()).isEqualTo(4);
            assertThat(destroy.getHandlers()).isSameAs(EnchantmentDestroyEvent.getHandlerList());
            copies(destroy, item);
        });
        assertThat(fired).extracting(event -> ((EnchantmentDestroyEvent) event).getLoss()).containsExactly(
            DestroyLoss.ITEM, DestroyLoss.ENCHANTMENT, DestroyLoss.SLOT, DestroyLoss.WHITE_SCROLL,
            DestroyLoss.WHITE_SCROLL);
        assertThat(fired).extracting(event -> ((EnchantmentDestroyEvent) event).getProtectedLoss())
            .containsExactly(null, null, null, DestroyLoss.ITEM, DestroyLoss.ENCHANTMENT);
    }

    @Test
    void anApplicantWithoutASenderIsTheConsoleAndAnOriginWithoutAHolderHasNoPlayer() {
        listenToAll();
        EnchantGate.Origin origin = new EnchantGate.Origin(EnchantGate.Route.COMMAND, null, null);

        gate.apply(origin, Applicant.SYSTEM, sword(), "viper", 1, false);

        EnchantmentApplyEvent event = (EnchantmentApplyEvent) fired.getFirst();
        assertThat(event.getApplicant()).isSameAs(console);
        assertThat(event.getPlayer()).isNull();
        assertThat(event.getCause()).isEqualTo(ChangeCause.COMMAND);
    }

    @Test
    void aCancelledEventAnswersFalseAndAnOtherOneTrue() {
        listenToAll();
        EnchantGate.Origin origin = new EnchantGate.Origin(EnchantGate.Route.BOOK, player, null);
        Applicant applicant = Applicant.of(player);
        MemoryItem item = sword();

        cancel = true;

        assertThat(gate.apply(origin, applicant, item, "viper", 1, false)).isFalse();
        assertThat(gate.upgrade(origin, applicant, item, "viper", 1, 2, false)).isFalse();
        assertThat(gate.destroy(origin, applicant, item, "viper", 2, EnchantGate.Loss.ITEM, null)).isFalse();
        assertThat(fired).hasSize(3).allSatisfy(event -> assertThat(((Cancellable) event).isCancelled()).isTrue());

        cancel = false;

        assertThat(gate.apply(origin, applicant, item, "viper", 1, false)).isTrue();
        assertThat(gate.upgrade(origin, applicant, item, "viper", 1, 2, false)).isTrue();
        assertThat(gate.destroy(origin, applicant, item, "viper", 2, EnchantGate.Loss.ITEM, null)).isTrue();
        assertThat(fired).hasSize(6);
    }

    @Test
    void withoutAListenerNoEventIsBuiltAndTheItemIsNotCopied() {
        ItemStack item = mock(ItemStack.class);
        EnchantGate.Origin origin = new EnchantGate.Origin(EnchantGate.Route.BOOK, player, null);
        Applicant applicant = Applicant.of(player);
        cancel = true;

        assertThat(gate.apply(origin, applicant, item, "viper", 1, false)).isTrue();
        assertThat(gate.upgrade(origin, applicant, item, "viper", 1, 2, false)).isTrue();
        assertThat(gate.destroy(origin, applicant, item, "viper", 2, EnchantGate.Loss.ITEM, null)).isTrue();

        listen(EnchantmentApplyEvent.getHandlerList());

        assertThat(gate.upgrade(origin, applicant, item, "viper", 1, 2, false)).isTrue();
        assertThat(gate.destroy(origin, applicant, item, "viper", 2, EnchantGate.Loss.ITEM, null)).isTrue();

        assertThat(fired).isEmpty();
        verify(item, never()).clone();
    }
}
