package so.alaz.glintwork.gui;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.taffy.platform.EntityThread;
import so.alaz.taffy.platform.Messages;

/** Tells a player in chat how a purchase or another exchange ended, in the language of the player. */
public final class ShopMessenger {

    private final EntityThread entity;
    private final Messages messages;

    /**
     * @param entity runs a task on the thread of a player
     * @param messages the language files
     */
    public ShopMessenger(EntityThread entity, Messages messages) {
        this.entity = entity;
        this.messages = messages;
    }

    /**
     * Sends {@code notice} to {@code player} on the thread of the player. Can be called on any thread. Nothing is
     * sent to a player who left.
     *
     * @return a future that completes once the message is sent, and with a failure when it cannot be
     */
    public CompletableFuture<?> tell(UUID player, ShopNotice notice) {
        return tell(player, notice.key(), notice.tags(), notice.named(), online -> { });
    }

    /**
     * Sends the message {@code key} to {@code player} and then runs {@code then} with the player, both on the
     * thread of the player. Can be called on any thread. Nothing is sent or run for a player who left.
     *
     * @param tags the plain values the message names, by placeholder
     * @param named the keys of the language file whose text the message names, by placeholder
     * @return a future that completes once the message is sent and {@code then} ran, and with a failure when
     *     that cannot be
     */
    public CompletableFuture<?> tell(UUID player, String key, Map<String, String> tags, Map<String, String> named,
                                     Consumer<Player> then) {
        return entity.call(player, online -> {
            send(online, key, tags, named);
            then.accept(online);
            return true;
        });
    }

    /**
     * Sends the message {@code key} to {@code online} in the language of the player. Call it on the thread of the
     * player.
     *
     * @param tags the plain values the message names, by placeholder
     * @param named the keys of the language file whose text the message names, by placeholder
     */
    public void send(Player online, String key, Map<String, String> tags, Map<String, String> named) {
        online.sendMessage(messages.render(online.locale(), key, ShopText.resolvers(
            ShopText.values(messages, online.locale(), tags, named))));
    }
}
