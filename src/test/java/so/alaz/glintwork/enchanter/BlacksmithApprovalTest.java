package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.state;

import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.EnchantGate;
import so.alaz.glintwork.item.GateLog;

class BlacksmithApprovalTest {

    private final GateLog gate = new GateLog();
    private final Player player = mock(Player.class);
    private final ItemStack first = mock(ItemStack.class);
    private final BlacksmithForge.Smith<ItemStack> smith;

    @SuppressWarnings("unchecked")
    BlacksmithApprovalTest() {
        when(player.getName()).thenReturn("Steve");
        smith = new BlacksmithForge.Smith<>(new UUID(1, 2), "Steve", Applicant.of(player), mock(Slots.class));
    }

    /** Viper 1 and rekt 1 on the first sword, viper 2 and blindness 1 on the second. */
    private static BlacksmithPlan plan() {
        BlacksmithPlan plan = BlacksmithPlan.of(BlacksmithFixtures.sword(state("viper", 1, "rekt", 1)),
            BlacksmithFixtures.sword(state("viper", 2, "blindness", 1)), BlacksmithFixtures.rules(10));
        assertThat(plan.kind()).isEqualTo(BlacksmithPlan.Kind.ITEMS);
        assertThat(plan.changes()).extracting(BlacksmithPlan.Change::enchantment, BlacksmithPlan.Change::from,
            BlacksmithPlan.Change::to).containsExactly(tuple("viper", 1, 2), tuple("blindness", 0, 1));
        return plan;
    }

    @Test
    void eachChangeIsAskedInPlanOrderUntilOneIsRefused() {
        BlacksmithApproval approval = new BlacksmithApproval(gate);

        assertThat(approval.allows(smith, first, plan())).isTrue();

        assertThat(gate.calls()).extracting(GateLog.Call::kind, GateLog.Call::enchantment, GateLog.Call::from,
            GateLog.Call::level, GateLog.Call::bypassed).containsExactly(tuple("upgrade", "viper", 1, 2, false),
                tuple("apply", "blindness", 0, 1, false));
        assertThat(gate.calls()).allSatisfy(call -> {
            assertThat(call.origin().route()).isEqualTo(EnchantGate.Route.BLACKSMITH);
            assertThat(call.origin().holder()).isSameAs(player);
            assertThat(call.origin().plugin()).isNull();
            assertThat(call.applicant()).isSameAs(smith.applicant());
            assertThat(call.item()).isSameAs(first);
        });

        GateLog refusing = new GateLog();
        refusing.answer(call -> false);

        assertThat(new BlacksmithApproval(refusing).allows(smith, first, plan())).isFalse();

        assertThat(refusing.calls()).extracting(GateLog.Call::enchantment).containsExactly("viper");
    }
}
