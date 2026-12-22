package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.bukkit.entity.LivingEntity;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Condition;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.Types;
import so.alaz.glintwork.item.StoredEnchant;

/**
 * The effect {@value #ID}: gives durability back to each item of the trigger, as {@link Keys#HELD} lists them, that
 * carries the active enchantment of the activation in a slot where it counts, each by {@code amount} at the level
 * that item holds, never past full. Items that do not carry it are never repaired. It reads each item in its slot
 * again right before the write and leaves alone one that no longer carries the enchantment there, is unbreakable or
 * has no durability. It repairs only the items of a connected player in survival or adventure mode. When no item
 * regained durability it reports that it changed nothing, with the reason. It acts only under {@code interval}, on
 * the wearer's own items, so it asks no protection and takes nothing from the budget.
 */
public final class Repair implements Effect {

    /** The id definition files use. */
    public static final String ID = "repair";
    /** The id of the condition that holds when this effect has an item to repair. */
    public static final String REPAIRABLE = "repairable";

    private static final Option<Scaled> AMOUNT = Option.required("amount", OptionTypes.scaled(1, 1000),
        "The durability each item regains, read at the level that item holds and rounded to a whole number.");
    private static final OptionSchema SCHEMA = OptionSchema.of(AMOUNT);

    private final RepairServer server;
    private final RepairStats stats;

    /**
     * @param server reads and writes the items of the wearer
     * @param stats counts what the effect did
     */
    Repair(RepairServer server, RepairStats stats) {
        this.server = server;
        this.stats = stats;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String description() {
        return "Gives durability back to each worn or held item that carries the enchantment in a slot where it"
            + " counts, by the amount at the level that item holds. Other items, unbreakable items and items without"
            + " durability are left alone, and so are the items of a player in creative or spectator mode. It acts"
            + " only under the trigger interval.";
    }

    @Override
    public OptionSchema options() {
        return SCHEMA;
    }

    @Override
    public Set<String> triggers() {
        return Set.of(BuiltInTriggers.INTERVAL);
    }

    @Override
    public void apply(Activation activation, Options options) {
        LivingEntity actor = activation.actor();
        String id = activation.enchantment();
        List<Carrier> carriers = carriers(activation);
        if (carriers.isEmpty()) {
            activation.unchanged(noCarrier(id));
            return;
        }
        if (!server.repairs(actor)) {
            carriers.forEach(carrier -> stats.skipped());
            activation.unchanged(notRepaired());
            return;
        }
        Scaled amount = options.get(AMOUNT);
        int repaired = 0;
        boolean changed = false;
        for (Carrier carrier : carriers) {
            int lost = server.wear(actor, carrier.slot(), id);
            int points = (int) Math.round(amount.at(carrier.level()));
            int restored = lost > 0 ? server.repair(actor, carrier.slot(), id, Math.min(lost, points)) : 0;
            if (restored > 0) {
                stats.repaired(restored);
                repaired++;
            } else {
                stats.skipped();
                changed |= lost != 0;
            }
        }
        if (repaired == 0) {
            activation.unchanged(changed ? "An item that carried " + id + " changed before the repair, so it was"
                + " left alone." : nothingLost(id));
        }
    }

    /**
     * The condition {@value #REPAIRABLE}: holds when an item of the trigger that carries the active enchantment of
     * the activation, in a slot where it counts, has lost durability it can regain, for a player whose items
     * {@code server} repairs. When it fails it notes why, for explain.
     */
    static Condition repairable(RepairServer server) {
        return Types.condition(REPAIRABLE, "Holds when an item that carries the enchantment, in a slot where it"
            + " counts, has lost durability it can regain, for a player in survival or adventure mode.",
            OptionSchema.NONE, (activation, options) -> {
                LivingEntity actor = activation.actor();
                String id = activation.enchantment();
                List<Carrier> carriers = carriers(activation);
                String why = null;
                if (carriers.isEmpty()) {
                    why = noCarrier(id);
                } else if (!server.repairs(actor)) {
                    why = notRepaired();
                } else if (carriers.stream().noneMatch(carrier -> server.wear(actor, carrier.slot(), id) > 0)) {
                    why = nothingLost(id);
                }
                if (why != null) {
                    activation.note(why);
                }
                return why == null;
            });
    }

    /**
     * The items of the trigger that carry the active enchantment of {@code activation} in a slot, in the order of
     * {@link Keys#HELD}, each with the level it holds; none when the trigger gave no items.
     */
    private static List<Carrier> carriers(Activation activation) {
        List<Carrier> carriers = new ArrayList<>();
        for (Held held : activation.get(Keys.HELD).orElse(List.of())) {
            Slot slot = held.slot();
            if (slot == null) {
                continue;
            }
            for (StoredEnchant stored : held.enchants()) {
                if (stored.active() && stored.id().equals(activation.enchantment())) {
                    carriers.add(new Carrier(slot, stored.level()));
                }
            }
        }
        return carriers;
    }

    private static String noCarrier(String id) {
        return "No item carries " + id + " in a slot where it counts.";
    }

    private static String notRepaired() {
        return "Only a connected player in survival or adventure mode has items repaired.";
    }

    private static String nothingLost(String id) {
        return "No item that carries " + id + " has lost durability it can regain.";
    }

    /**
     * An item of the trigger that carries the enchantment.
     *
     * @param slot the slot it is in
     * @param level the level it holds
     */
    private record Carrier(Slot slot, int level) {
    }
}
