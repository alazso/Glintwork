package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.info.Cooldown;
import so.alaz.glintwork.info.InfoText;
import so.alaz.taffy.platform.Messages;

/** The book right-click, run with Glintwork's own token listener in the order the server runs them. */
class BookInfoListenerTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final UUID ALEX = UUID.randomUUID();
    private static final Book VIPER = new Book("viper", 3, 50, 10);

    @TempDir
    Path folder;

    private final List<Component> said = new ArrayList<>();
    private final ItemStack held = new HeldBook();
    private final Player player = player();

    /** A stack in a hand, made without a server. */
    private static final class HeldBook extends ItemStack {

        @Override
        public boolean isEmpty() {
            return false;
        }
    }

    private record Handler(Listener listener, Method method, EventHandler annotation) {
    }

    private static <T> T proxy(Class<T> type, BiFunction<String, Object[], @Nullable Object> answer) {
        return type.cast(Proxy.newProxyInstance(BookInfoListenerTest.class.getClassLoader(), new Class<?>[] {type},
            (self, method, arguments) -> {
                Object value = answer.apply(method.getName(), arguments);
                return value == null && method.getReturnType() == boolean.class ? Boolean.FALSE : value;
            }));
    }

    private Player player() {
        PlayerInventory inventory = proxy(PlayerInventory.class,
            (name, arguments) -> name.equals("getItem") ? held : null);
        return proxy(Player.class, (name, arguments) -> switch (name) {
            case "getGameMode" -> GameMode.SURVIVAL;
            case "hasPermission" -> Boolean.TRUE;
            case "getInventory" -> inventory;
            case "getUniqueId" -> ALEX;
            case "locale" -> Locale.ENGLISH;
            case "sendMessage" -> {
                said.add((Component) arguments[0]);
                yield null;
            }
            default -> null;
        });
    }

    private InfoText text() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        return new InfoText(Messages.load(folder, () -> BookInfoListenerTest.class.getResourceAsStream("/lang/en.yml"),
            logger, "en", true));
    }

    private BookInfoListener books(@Nullable EnchantmentDefinition definition) {
        return new BookInfoListener(item -> item == held ? Optional.of(VIPER) : Optional.empty(),
            id -> Optional.ofNullable(definition), () -> true, () -> false, "glintwork.player.info", text(),
            new Cooldown(() -> Instant.EPOCH, Duration.ofSeconds(1)));
    }

    private static EnchantmentDefinition viper(boolean enabled) {
        return new EnchantmentDefinition("viper", enabled, 3, Set.of("sword"), Set.of(), Set.of("common"), Set.of(),
            List.of(), List.of(), null);
    }

    private PlayerInteractEvent click() {
        return new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR, held, null, null, EquipmentSlot.HAND);
    }

    /** Runs the handlers of {@code listeners} for {@code event} as the server runs them: by priority. */
    private static void fire(Event event, Listener... listeners) throws Exception {
        List<Handler> handlers = new ArrayList<>();
        for (Listener listener : listeners) {
            for (Method method : listener.getClass().getMethods()) {
                EventHandler annotation = method.getAnnotation(EventHandler.class);
                if (annotation != null && method.getParameterTypes()[0].isInstance(event)) {
                    handlers.add(new Handler(listener, method, annotation));
                }
            }
        }
        handlers.sort(Comparator.comparing((Handler handler) -> handler.annotation().priority()));
        for (Handler handler : handlers) {
            if (!(handler.annotation().ignoreCancelled() && event instanceof Cancellable cancellable
                && cancellable.isCancelled())) {
                handler.method().invoke(handler.listener(), event);
            }
        }
    }

    private List<String> said() {
        return said.stream().map(PLAIN::serialize).toList();
    }

    @Test
    void aRightClickWithABookTellsItThoughGlintworkDeniesTheUseOfEveryBook() throws Exception {
        TokenUseListener tokens = new TokenUseListener(item -> true, item -> true, () -> false, (at, task) -> { });
        PlayerInteractEvent click = click();

        fire(click, books(viper(true)), tokens);

        assertThat(said()).containsExactly("Viper III: A hit may poison the victim for 5 seconds.");
        assertThat(click.useItemInHand()).isEqualTo(Event.Result.DENY);
        assertThat(BookInfoListener.class.getMethod("onInteract", PlayerInteractEvent.class)
            .getAnnotation(EventHandler.class).priority()).isEqualTo(EventPriority.HIGH);
    }

    @Test
    void aDenialMadeBeforeTheBookIsReadSilencesIt() throws Exception {
        PlayerInteractEvent click = click();
        click.setUseItemInHand(Event.Result.DENY);

        fire(click, books(viper(true)));

        assertThat(said).isEmpty();
    }

    @Test
    void aBookOfAnUnknownOrSwitchedOffEnchantmentSaysSo() throws Exception {
        fire(click(), books(viper(false)));
        fire(click(), books(null));

        assertThat(said()).containsExactly("Viper is switched off.", "There is no enchantment Viper.");
    }

    @Test
    void aPlayerWhoLeavesIsForgottenByTheCooldown() throws Exception {
        BookInfoListener books = books(viper(true));

        fire(click(), books);
        fire(click(), books);
        assertThat(said).hasSize(1);

        fire(new PlayerQuitEvent(player, (Component) null, PlayerQuitEvent.QuitReason.DISCONNECTED), books);
        fire(click(), books);

        assertThat(said).hasSize(2);
    }
}
