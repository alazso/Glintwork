package so.alaz.glintwork.api;

import java.util.List;
import java.util.Optional;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.api.relation.RelationRegistration;
import so.alaz.glintwork.api.relation.RelationSource;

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
 * <p>Threads. {@link #version()}, {@link #standby()}, {@link #enchantment(String)}, {@link #enchantments()} and
 * {@link #registerRelationSource} may be called from any thread. A method that reads an item runs on a thread that may
 * read it: for an item in a world or an inventory, the thread that owns it, which is the main thread on Paper and the
 * thread of its region on Folia; for a stack in no world and no inventory, any thread. A method that changes an item
 * runs on a server tick thread. Each method names its rule.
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

    /**
     * What the enchantment rules of Glintwork say about {@code id} at {@code level} on {@code item} for
     * {@code applicant}: the rules {@code /glintwork add} and {@link #apply} follow, without setting any aside. A book
     * adds checks of its own on top: of a stacked book or item, of creative mode, and of a raise, which needs
     * upgrades on and a book above the level the item holds; so an allowed verdict does not mean a book would apply.
     * Does not change the item. Runs on a thread that may read the item and the permissions of {@code applicant};
     * for a player, the thread that owns it. The calling thread is not checked.
     *
     * @param item the item; an absent or empty item is checked as air
     * @param id the id of the enchantment, such as {@code lifesteal}
     * @param level the level it would have on the item
     * @param applicant whose permissions the rules read: {@code glintwork.enchant.<id>} when {@code config.yml} asks
     *     for it, and the limit permissions
     */
    Verdict check(@Nullable ItemStack item, String id, int level, CommandSender applicant);

    /**
     * Puts {@code id} at {@code level} on {@code item}, or sets that level when the item stores {@code id}, when the
     * rules allow it. Changes {@code item} itself, every item of the stack; a caller that took the stack from an
     * inventory sets it back, as {@code /glintwork add} does. In order: an empty item ends with
     * {@link ChangeStatus#NO_ITEM}, standby with {@link ChangeStatus#STANDBY}, data of a newer Glintwork with
     * {@link ChangeStatus#NEWER_DATA}; a rule may refuse with {@link ChangeStatus#REFUSED}, also for a level below 1
     * or above 255; the level the item stores already ends with {@link ChangeStatus#UNCHANGED}; then the
     * {@link so.alaz.glintwork.api.event.EnchantmentApplyEvent}, or the
     * {@link so.alaz.glintwork.api.event.EnchantmentUpgradeEvent} for an item that stores {@code id}, fires with
     * {@link so.alaz.glintwork.api.event.ChangeCause#PLUGIN}, and a listener that cancels it ends with
     * {@link ChangeStatus#CANCELLED}; otherwise the item changes. To take an enchantment off, use {@link #remove}.
     *
     * <p>Runs on a server tick thread that may read the item and the permissions of {@code applicant}: on Folia, the
     * thread that owns the holder of the item and the applicant.
     *
     * @param caller the plugin that asks; a change that sets a rule aside is logged with its name and the applicant's
     * @param item the item to change
     * @param id the id of the enchantment, such as {@code lifesteal}
     * @param level the level the item stores once it changed
     * @param applicant whose permissions the rules read, as for {@link #check}
     * @param bypass whether an applicant who holds {@code glintwork.bypass.policy} may pass every rule except an
     *     unknown enchantment and a level outside 1 to 255; the verdict then names the rule set aside. The console
     *     holds that permission always
     * @throws IllegalStateException if the calling thread is not a server tick thread
     */
    ChangeResult apply(Plugin caller, ItemStack item, String id, int level, CommandSender applicant, boolean bypass);

    /**
     * Takes {@code id} off {@code item}, as {@code /glintwork remove} does: no rule is asked, no event fires and
     * nothing is logged. Changes {@code item} itself; a caller that took it from an inventory sets it back. Ends as
     * {@link #apply} does for an empty item, standby and newer data, with {@link ChangeStatus#UNCHANGED} when the item
     * does not store {@code id}, and with {@link ChangeStatus#CHANGED} otherwise. The result has no verdict.
     *
     * <p>Runs on a server tick thread, which on Folia is the thread that owns the holder of the item.
     *
     * @param caller the plugin that asks
     * @param item the item to change
     * @param id the id of the enchantment, such as {@code lifesteal}
     * @throws IllegalStateException if the calling thread is not a server tick thread
     */
    ChangeResult remove(Plugin caller, ItemStack item, String id);

    /**
     * Adds {@code source}, which tells Glintwork who is friendly, after scoreboard teams and the sources added before
     * it. It stays until {@link RelationRegistration#unregister()}, until {@code owner} disables, or until Glintwork
     * disables. Logs one line. Any thread.
     *
     * @throws IllegalStateException if {@code owner} is not enabled
     * @throws IllegalArgumentException if the name of {@code source} is blank, or equals, ignoring case, the name of
     *     scoreboard teams or of a source that is registered
     */
    RelationRegistration registerRelationSource(Plugin owner, RelationSource source);
}
