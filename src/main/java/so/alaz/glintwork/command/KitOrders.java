package so.alaz.glintwork.command;

import java.util.Collection;
import java.util.function.Consumer;
import so.alaz.glintwork.enchanter.ShopNotice;

/**
 * What the {@code kits} subcommands run. An answer is the line the sender reads: the key of its message, its plain
 * values and the keys of the values the language file holds.
 *
 * @param <P> the type of a player on the server
 */
public interface KitOrders<P> {

    /** The ids of the kits in effect, switched-off ones included, sorted. May be called from any thread. */
    Collection<String> ids();

    /** Whether a kit with the id {@code kit} is in effect, switched off or not. May be called from any thread. */
    boolean known(String kit);

    /**
     * Gives {@code kit} to {@code receiver} without the kit permission and without a wait. Call it on the thread of
     * the receiver.
     *
     * @param own whether the sender is the receiver, who then gets no answer for an end the receiver is told of
     * @param answer takes the line for the sender, at most once, on the thread the give ended on
     */
    void give(P receiver, String kit, boolean own, Consumer<ShopNotice> answer);

    /**
     * Claims {@code kit} for {@code receiver}, whose kit permission and wait decide. Call it on the thread of the
     * receiver.
     *
     * @param own whether the sender is the receiver, who then gets no answer for an end the receiver is told of
     * @param answer takes the line for the sender, at most once, on the thread the claim ended on
     */
    void claim(P receiver, String kit, boolean own, Consumer<ShopNotice> answer);

    /**
     * Ends the wait of the player {@code player} for {@code kit}. May be called from any thread.
     *
     * @param player the name of a player the server knows, or the id of a player
     * @return the line for the sender; {@link ShopNotice#bought()} says whether a wait was ended
     */
    ShopNotice reset(String kit, String player);
}
