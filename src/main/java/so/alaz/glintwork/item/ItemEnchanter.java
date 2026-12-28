package so.alaz.glintwork.item;

import java.util.Objects;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.ServerMaterials;

/**
 * Puts an enchantment on an item after asking {@link Eligibility}. Every route that adds or raises an
 * enchantment goes through {@link #add} or {@link #change}, except a route that only adds one the item does not
 * hold, beside the vanilla enchantments of the same step, which goes through {@link #addAlongside}.
 */
public final class ItemEnchanter {

    private final ItemAccess items;
    private final Eligibility eligibility;
    private volatile EnchantGate gate = EnchantGate.OPEN;

    /**
     * @param items reads and writes the stored enchantments
     * @param eligibility decides whether an enchantment may go on an item
     */
    public ItemEnchanter(ItemAccess items, Eligibility eligibility) {
        this.items = Objects.requireNonNull(items, "items");
        this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
    }

    /** Sets what {@link #change} and {@link #cancelled} ask; until it is set, every change goes ahead. */
    public void gate(EnchantGate gate) {
        this.gate = Objects.requireNonNull(gate, "gate");
    }

    /**
     * The outcome of {@link #add}.
     *
     * @param verdict what the policy said
     * @param written whether the item now holds the enchantment at the level
     */
    public record Outcome(Verdict verdict, boolean written) {
    }

    /** How a change through {@link #change} ended. */
    public enum Status {
        /** The item changed. */
        CHANGED,
        /** The item held the enchantment at the level already. */
        UNCHANGED,
        /** A rule refuses the change. */
        REFUSED,
        /** A plugin on the server cancelled the change. */
        CANCELLED,
        /** The item is absent or empty. */
        NO_ITEM,
        /** Every write is stopped, as during standby. */
        STANDBY,
        /** The item holds data of a newer layout. */
        NEWER
    }

    /**
     * The result of {@link #change}.
     *
     * @param status how the change ended
     * @param verdict what the rules said, or {@code null} for {@link Status#NO_ITEM}, {@link Status#STANDBY} and
     *     {@link Status#NEWER}, also when the write found standby or newer data after the rules were asked
     */
    public record Result(Status status, @Nullable Verdict verdict) {
    }

    /** What the policy says about {@code enchantment} at {@code level} on {@code item}, without changing the item. */
    public Verdict check(@Nullable ItemStack item, String enchantment, int level, Applicant applicant) {
        return eligibility.check(request(item, enchantment, level, applicant));
    }

    /**
     * What the policy says about {@code enchantment} at {@code level} on {@code item}, with the bypass when
     * {@code bypass} is set, without changing the item and without logging.
     */
    public Verdict check(@Nullable ItemStack item, String enchantment, int level, Applicant applicant,
                         boolean bypass) {
        return eligibility.check(request(item, enchantment, level, applicant), bypass);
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
     * Puts {@code enchantment} at {@code level} on {@code item}, or sets that level when the item holds it: the checks
     * of the item, then the rules, with the bypass when {@code bypass} is set, then the level the item holds, then
     * the plugins on the server through the gate, then the write. A bypass is logged once the item changed.
     *
     * @param origin where the change comes from, for the gate
     * @param bypass whether an applicant with the bypass permission is let past the rules
     */
    public Result change(EnchantGate.Origin origin, @Nullable ItemStack item, String enchantment, int level,
                         Applicant applicant, boolean bypass) {
        if (item == null || item.isEmpty()) {
            return new Result(Status.NO_ITEM, null);
        }
        if (items.stoodDown()) {
            return new Result(Status.STANDBY, null);
        }
        ItemView view = items.view(item);
        if (!view.writable()) {
            return new Result(Status.NEWER, null);
        }
        Eligibility.Request request = request(item, enchantment, level, applicant);
        Verdict verdict = eligibility.check(request, bypass);
        if (!verdict.allowed()) {
            return new Result(Status.REFUSED, verdict);
        }
        int held = view.state().level(enchantment);
        if (held == level) {
            return new Result(Status.UNCHANGED, verdict);
        }
        boolean stands = held == 0
            ? gate.apply(origin, applicant, item, enchantment, level, verdict.bypassed())
            : gate.upgrade(origin, applicant, item, enchantment, held, level, verdict.bypassed());
        if (!stands) {
            return new Result(Status.CANCELLED, verdict);
        }
        return switch (items.edit(item, state -> state.with(enchantment, level))) {
            case CHANGED -> {
                eligibility.record(request, verdict);
                yield new Result(Status.CHANGED, verdict);
            }
            case UNCHANGED -> new Result(Status.UNCHANGED, verdict);
            // Standby turned on, or the data changed, between the checks above and the write.
            case REFUSED -> new Result(items.stoodDown() ? Status.STANDBY : Status.NEWER, null);
        };
    }

    /**
     * Whether a plugin on the server cancels {@code enchantment} at {@code level} going on {@code item} as a new
     * enchantment, for {@code origin}. Asks only for an item Glintwork may write now that does not hold
     * {@code enchantment}, so no plugin is asked about a change that cannot happen, and answers {@code false}
     * without asking otherwise. Never bypasses.
     */
    public boolean cancelled(EnchantGate.Origin origin, @Nullable ItemStack item, String enchantment, int level,
                             Applicant applicant) {
        if (item == null || item.isEmpty() || items.stoodDown()) {
            return false;
        }
        ItemView view = items.view(item);
        if (!view.writable() || view.state().level(enchantment) > 0) {
            return false;
        }
        return !gate.apply(origin, applicant, item, enchantment, level, false);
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
