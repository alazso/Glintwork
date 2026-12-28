package so.alaz.glintwork.api;

import java.util.List;
import java.util.Optional;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The entry point of the Glintwork API. The plugin registers one instance with the server's services manager while it
 * is enabled:
 *
 * <pre>{@code
 * Glintwork glintwork = Bukkit.getServicesManager().load(Glintwork.class);
 * }</pre>
 *
 * <p>The result is {@code null} when Glintwork is not installed or not enabled. A plugin that uses it lists Glintwork
 * as a dependency, so that Glintwork enables first, and lets the instance go when Glintwork disables: from then on
 * every method throws {@link IllegalStateException}.
 *
 * <p>Threads. {@link #version()}, {@link #standby()}, {@link #enchantment(String)} and {@link #enchantments()} may be
 * called from any thread. A method that reads an item runs on a thread that may read it: for an item in a world or an
 * inventory, the thread that owns it, which is the main thread on Paper and the thread of its region on Folia; for a
 * stack in no world and no inventory, any thread. Each method names its rule.
 */
public interface Glintwork {

    /**
     * Returns the version of the running plugin, as written in its descriptor.
     *
     * @return the plugin version, never empty
     */
    String version();

    /**
     * Whether Glintwork stands by because CrazyEnchantments is enabled on the server. While it does, no enchantment
     * acts and no item is changed, and {@link #active} gives every enchantment {@link InactiveReason#STANDBY}. Reads of
     * items still work. Any thread.
     */
    boolean standby();

    /**
     * The Glintwork enchantments {@code item} stores, as Glintwork reads them: its own data, or the data of
     * CrazyEnchantments, which it reads in place. Does not change the item. Runs on a thread that may read the item:
     * the thread that owns it for an item in a world or an inventory, any thread for a stack in neither. The calling
     * thread is not checked.
     *
     * @param item the item; an absent or empty item stores nothing, with {@link ItemSource#NONE}
     */
    StoredEnchantments stored(@Nullable ItemStack item);

    /**
     * The Glintwork enchantments in the six slots of {@code holder}, its hands and its four armor slots, each with
     * whether it acts there and, when it does not, why. The answer is the one {@code /glintwork inspect} gives, and it
     * follows what the enchantment engine runs for {@code holder} at this moment.
     *
     * @throws IllegalStateException if the calling thread does not own {@code holder}
     */
    ActiveEnchantments active(LivingEntity holder);

    /** The enchantment {@code id} as the files in effect define it, or empty when no file does. Any thread. */
    Optional<EnchantmentInfo> enchantment(String id);

    /** Every enchantment the files in effect define, in the order of their ids. Any thread. */
    List<EnchantmentInfo> enchantments();
}
