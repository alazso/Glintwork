package so.alaz.glintwork.item;

import java.util.Objects;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.ServerMaterials;

/**
 * Puts an enchantment on an item after asking {@link Eligibility}. Every route that adds or raises an
 * enchantment goes through {@link #add}, except a route that only adds one the item does not hold, beside the
 * vanilla enchantments of the same step, which goes through {@link #addAlongside}.
 */
public final class ItemEnchanter {

    private final ItemAccess items;
    private final Eligibility eligibility;

    /**
     * @param items reads and writes the stored enchantments
     * @param eligibility decides whether an enchantment may go on an item
     */
    public ItemEnchanter(ItemAccess items, Eligibility eligibility) {
        this.items = Objects.requireNonNull(items, "items");
        this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
    }


    /**
     * The outcome of {@link #add}.
     *
     * @param verdict what the policy said
     * @param written whether the item now holds the enchantment at the level
     */
    public record Outcome(Verdict verdict, boolean written) {
    }

    /** What the policy says about {@code enchantment} at {@code level} on {@code item}, without changing the item. */
    public Verdict check(@Nullable ItemStack item, String enchantment, int level, Applicant applicant) {
        return eligibility.check(request(item, enchantment, level, applicant));
    }

    /**
     * Puts {@code enchantment} at {@code level} on {@code item} when the policy allows it.
     *
     * @param bypass whether the route lets an applicant with the bypass permission past the rules
     * @return the verdict, and whether the item was written; an item whose data is of a newer layout is not. A
     *     bypass is logged only when the item was changed
     */
    public Outcome add(@Nullable ItemStack item, String enchantment, int level, Applicant applicant, boolean bypass) {
        return add(item, enchantment, level, applicant, bypass, true);
    }

    /**
     * Puts {@code enchantment} at {@code level} on {@code item} when the policy allows it.
     *
     * @param bypass whether the route lets an applicant with the bypass permission past the rules
     * @param logged whether a bypass that changed the item is logged; {@code false} for a route that logs what it
     *     sets aside itself
     * @return the verdict, and whether the item was written; an item whose data is of a newer layout is not
     */
    public Outcome add(@Nullable ItemStack item, String enchantment, int level, Applicant applicant, boolean bypass,
                       boolean logged) {
        Eligibility.Request request = request(item, enchantment, level, applicant);
        Verdict verdict = eligibility.check(request, bypass);
        if (!verdict.allowed() || item == null || item.isEmpty()) {
            return new Outcome(verdict, false);
        }
        ItemAccess.Edit edit = items.edit(item, state -> state.with(enchantment, level));
        if (logged && edit == ItemAccess.Edit.CHANGED) {
            eligibility.record(request, verdict);
        }
        return new Outcome(verdict, edit != ItemAccess.Edit.REFUSED);
    }

    /**
     * Whether {@code enchantment} at {@code level} may go on {@code item} as a new enchantment: the item does not
     * hold it at any level, and the rules allow it, counting {@code vanilla} vanilla enchantments in place of those
     * the item holds. For an item that gets vanilla enchantments in the same step. Never bypasses.
     *
     * @param vanilla the number of vanilla enchantments the item has once the step is done
     */
    public boolean fitsNew(@Nullable ItemStack item, String enchantment, int level, Applicant applicant,
                           int vanilla) {
        Eligibility.Request request = request(item, enchantment, level, applicant, vanilla);
        return request.state().level(enchantment) == 0 && eligibility.check(request).allowed();
    }

    /**
     * Adds {@code enchantment} at {@code level} to {@code item} when {@link #fitsNew} allows it. Never bypasses, so
     * it logs nothing.
     *
     * @param vanilla the number of vanilla enchantments the item has once the step is done
     * @return whether the item was changed: {@code false} when {@link #fitsNew} refuses, for an item that holds
     *     {@code enchantment} at any level, and for an item whose data is of a newer layout
     */
    public boolean addAlongside(@Nullable ItemStack item, String enchantment, int level, Applicant applicant,
                                int vanilla) {
        if (item == null || item.isEmpty() || !fitsNew(item, enchantment, level, applicant, vanilla)) {
            return false;
        }
        return items.edit(item, state -> state.level(enchantment) > 0 ? state : state.with(enchantment, level))
            == ItemAccess.Edit.CHANGED;
    }

    private Eligibility.Request request(@Nullable ItemStack item, String enchantment, int level,
                                        Applicant applicant) {
        boolean empty = item == null || item.isEmpty();
        return request(item, enchantment, level, applicant, empty ? 0 : item.getEnchantments().size());
    }

    private Eligibility.Request request(@Nullable ItemStack item, String enchantment, int level,
                                        Applicant applicant, int vanilla) {
        boolean empty = item == null || item.isEmpty();
        return new Eligibility.Request(enchantment, level, items.view(item).state(),
            empty ? "air" : ServerMaterials.id(item.getType()), vanilla, applicant);
    }
}
