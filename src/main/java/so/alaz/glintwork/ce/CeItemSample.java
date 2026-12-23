package so.alaz.glintwork.ce;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.OwnTokens;

/**
 * The items in the format of CrazyEnchantments counted on the players online.
 *
 * @param online the players that were online, or -1 when no count was taken
 * @param counted the players whose items were counted
 * @param holders the counted players that hold such an item
 * @param enchanted the slots with an enchanted item
 * @param tokens the slots with a book, dust, scroll, crystal, scrambler or bottle
 */
public record CeItemSample(int online, int counted, int holders, int enchanted, int tokens) {

    /** The sample of a count that was not taken. */
    public static final CeItemSample UNKNOWN = new CeItemSample(-1, 0, 0, 0, 0);

    static final String NOT_COUNTED = "The items of the players online could not be counted.";

    /** What a slot holds. */
    public enum Kind {
        /** No item in the format of CrazyEnchantments. */
        NONE,
        /** An item with enchantments or other state of CrazyEnchantments. */
        ENCHANTED,
        /** A book, dust, scroll, crystal, scrambler or bottle of CrazyEnchantments. */
        TOKEN
    }

    /**
     * What the item with {@code data} is to CrazyEnchantments. A token is not counted as enchanted. An item that
     * Glintwork wrote is none, also when it holds the CrazyEnchantments data Glintwork wrote next to its own,
     * unless that data changed since.
     *
     * @param items reads the state of an item with {@code format} as its foreign format
     */
    public static Kind kind(CeItemFormat format, ItemData items, PersistentDataContainerView data) {
        if (format.ceToken(data).isPresent() && !OwnTokens.carries(data)) {
            return Kind.TOKEN;
        }
        return items.foreignLeads(data) ? Kind.ENCHANTED : Kind.NONE;
    }

    /** One sentence for chat. */
    public String sentence() {
        if (online < 0) {
            return NOT_COUNTED;
        }
        if (online == 0) {
            return "No player is online, so no item was counted. Items in the CrazyEnchantments format are read when"
                + " next used.";
        }
        String sentence = "CrazyEnchantments items on the players online, a sample: " + enchanted + " enchanted, "
            + tokens + " stacks of books, dust and other tokens, on " + holders + " of " + counted
            + " players. Items elsewhere are read when next used.";
        return counted < online ? sentence + " " + (online - counted) + " players could not be counted." : sentence;
    }

    /** Counts players from any thread. Thread-safe. */
    public static final class Counter {

        private final int online;
        private final AtomicInteger remaining;
        private final AtomicInteger counted = new AtomicInteger();
        private final AtomicInteger holders = new AtomicInteger();
        private final AtomicInteger enchanted = new AtomicInteger();
        private final AtomicInteger tokens = new AtomicInteger();
        private final CompletableFuture<CeItemSample> result = new CompletableFuture<>();

        /** @param online the players that are online, each of which is counted or gone once */
        public Counter(int online) {
            this.online = online;
            this.remaining = new AtomicInteger(online);
            if (online <= 0) {
                result.complete(partial());
            }
        }

        /** Counts one player with {@code enchanted} enchanted slots and {@code tokens} token slots. */
        public void player(int enchanted, int tokens) {
            this.enchanted.addAndGet(enchanted);
            this.tokens.addAndGet(tokens);
            if (enchanted + tokens > 0) {
                holders.incrementAndGet();
            }
            counted.incrementAndGet();
            done();
        }

        /** Takes note of a player that could not be counted. */
        public void gone() {
            done();
        }

        /** The sample, which completes once every player was counted or is gone. */
        public CompletableFuture<CeItemSample> result() {
            return result;
        }

        /** What is counted so far. */
        public CeItemSample partial() {
            return new CeItemSample(online, counted.get(), holders.get(), enchanted.get(), tokens.get());
        }

        private void done() {
            if (remaining.decrementAndGet() == 0) {
                result.complete(partial());
            }
        }
    }
}
