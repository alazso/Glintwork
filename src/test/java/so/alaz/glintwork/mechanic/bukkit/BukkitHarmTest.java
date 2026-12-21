package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;

@SuppressWarnings("deprecation")
class BukkitHarmTest {

    private final EntityDamageByEntityEvent hit = mock(EntityDamageByEntityEvent.class);

    @Test
    void aHitAShieldOrResistanceStopsHarmsNothing() {
        when(hit.getFinalDamage()).thenReturn(0.0);

        assertThat(BukkitHarm.harmed(hit)).isFalse();
        assertThat(BukkitHarm.harmed((Event) hit)).isFalse();
    }

    @Test
    void aHitAbsorptionTakesHarms() {
        when(hit.getFinalDamage()).thenReturn(0.0);
        when(hit.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)).thenReturn(true);
        when(hit.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION)).thenReturn(-2.0);

        assertThat(BukkitHarm.harmed((Event) hit)).isTrue();
    }

    @Test
    void aHitThatTakesHealthHarms() {
        when(hit.getFinalDamage()).thenReturn(3.0);

        assertThat(BukkitHarm.harmed((Event) hit)).isTrue();
    }

    @Test
    void anEventOfNoDamageCountsAsHarming() {
        assertThat(BukkitHarm.harmed(mock(Event.class))).isTrue();
    }
}
