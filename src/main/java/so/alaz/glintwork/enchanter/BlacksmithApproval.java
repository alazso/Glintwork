package so.alaz.glintwork.enchanter;

import java.util.Objects;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.item.EnchantGate;

/** Asks an {@link EnchantGate} about each change of a plan, in plan order, until one is refused. */
public final class BlacksmithApproval implements BlacksmithForge.Approval<ItemStack> {

    private final EnchantGate gate;

    /** @param gate asked about each change */
    public BlacksmithApproval(EnchantGate gate) {
        this.gate = Objects.requireNonNull(gate, "gate");
    }

    @Override
    public boolean allows(BlacksmithForge.Smith<ItemStack> smith, ItemStack first, BlacksmithPlan plan) {
        EnchantGate.Origin origin = EnchantGate.Origin.of(EnchantGate.Route.BLACKSMITH, smith.applicant());
        for (BlacksmithPlan.Change change : plan.changes()) {
            boolean stands = change.added()
                ? gate.apply(origin, smith.applicant(), first, change.enchantment(), change.to(), false)
                : gate.upgrade(origin, smith.applicant(), first, change.enchantment(), change.from(), change.to(),
                    false);
            if (!stands) {
                return false;
            }
        }
        return true;
    }
}
