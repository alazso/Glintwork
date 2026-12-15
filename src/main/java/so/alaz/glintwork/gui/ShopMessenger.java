package so.alaz.glintwork.gui;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.taffy.platform.EntityThread;
import so.alaz.taffy.platform.Messages;

/** Tells a player in chat how a purchase ended, in the language of the player. */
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
        return entity.call(player, online -> {
            online.sendMessage(messages.render(online.locale(), notice.key(), ShopText.resolvers(
                ShopText.values(messages, online.locale(), notice.tags(), notice.named()))));
            return true;
        });
    }
}
