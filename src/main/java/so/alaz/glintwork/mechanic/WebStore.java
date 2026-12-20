package so.alaz.glintwork.mechanic;

import java.time.Duration;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.mechanic.WebLedger.Replaced;
import so.alaz.glintwork.mechanic.WebLedger.Spot;

/**
 * What the webs of Sticky-Shot need from the server: the blocks around a spot, the records in the persistent data of
 * a chunk, the block of a web and the tasks that remove it. Nothing here loads a chunk. Every method but
 * {@link #cobweb}, {@link #item} and {@link #later} runs on the thread that owns the spot; {@link #type},
 * {@link #records}, {@link #supports} and {@link #set} only when {@link #ready} holds.
 */
public interface WebStore {

    /**
     * The block {@code spot} and the blocks on its six faces. A block whose chunk is not loaded or that the calling
     * thread does not own is {@link WebView.Cell#UNREAD}; a block outside the build height is {@code void_air}.
     */
    WebView view(Block spot);

    /** The block data of a cobweb. */
    BlockData cobweb();

    /** A new stack of one cobweb, the item the place event of a web names. */
    ItemStack item();

    /** Whether the chunk of {@code spot} is loaded and the calling thread owns it. */
    boolean ready(Spot spot);

    /** The id of the type of the block at {@code spot}, such as {@code cobweb}. */
    String type(Spot spot);

    /** The records of webs the chunk of {@code spot} holds, empty when it holds none. */
    long[] records(Spot spot);

    /** Stores {@code records} in the chunk of {@code spot}; an empty array removes them. */
    void records(Spot spot, long[] records);

    /** Whether {@code replaced} can stand at {@code spot}, on the block below it. */
    boolean supports(Spot spot, Replaced replaced);

    /**
     * Sets the block at {@code spot} to {@code replaced} with block updates, so sand on it falls, when the chunks
     * on its six faces are loaded and owned by the calling thread, and without them otherwise.
     */
    void set(Spot spot, Replaced replaced);

    /**
     * Runs {@code task} on the thread that owns {@code spot} after {@code delay}, one tick at least. Callable from any
     * thread. When the world of the spot is gone the task runs at once.
     */
    void later(Spot spot, Duration delay, Runnable task);
}
