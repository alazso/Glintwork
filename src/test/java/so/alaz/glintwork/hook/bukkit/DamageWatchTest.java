package so.alaz.glintwork.hook.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.concurrent.CompletableFuture;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.bukkit.ProtectionProbe;
import so.alaz.glintwork.hook.ProtectionServer.Dealt;

class DamageWatchTest {

    private final DamageWatch watch = new DamageWatch();
    private final LivingEntity actor = Fakes.living("actor");
    private final LivingEntity target = Fakes.living("target");
    private final LivingEntity other = Fakes.living("other");

    @AfterEach
    void clearMocks() {
        Mockito.framework().clearInlineMocks();
    }

    private static EntityDamageByEntityEvent event(LivingEntity damager, LivingEntity victim, boolean cancelled) {
        EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
        when(event.getDamager()).thenReturn(damager);
        when(event.getEntity()).thenReturn(victim);
        when(event.isCancelled()).thenReturn(cancelled);
        return event;
    }

    @Test
    void aDamageWithoutAnEventWasRefused() {
        watch.arm(target, actor);
        watch.onDamage(event(other, target, false));
        watch.onDamage(event(actor, other, false));

        assertThat(watch.disarm()).isEqualTo(Dealt.REFUSED);
    }

    @Test
    void theEventOfTheWatchedPairIsReadWhenTheWatchStops() {
        watch.arm(target, actor);
        watch.onDamage(event(actor, target, false));
        assertThat(watch.disarm()).isEqualTo(Dealt.DEALT);

        watch.arm(target, actor);
        EntityDamageByEntityEvent later = event(actor, target, false);
        watch.onDamage(later);
        when(later.isCancelled()).thenReturn(true);
        assertThat(watch.disarm()).isEqualTo(Dealt.CANCELLED);
    }

    @Test
    void onlyTheFirstEventOfThePairIsCaptured() {
        watch.arm(target, actor);
        watch.onDamage(event(actor, target, true));
        watch.onDamage(event(actor, target, false));

        assertThat(watch.disarm()).isEqualTo(Dealt.CANCELLED);
    }

    @Test
    void aProbeIsNeverCaptured() {
        ProtectionProbe probe = mock(ProtectionProbe.class);
        when(probe.getDamager()).thenReturn(actor);
        when(probe.getEntity()).thenReturn(target);
        when(probe.isCancelled()).thenReturn(true);

        watch.arm(target, actor);
        watch.onDamage(probe);

        assertThat(watch.disarm()).isEqualTo(Dealt.REFUSED);
    }

    @Test
    void onlyTheNewestWatchCapturesAndEachStopsInTurn() {
        watch.arm(target, actor);
        watch.arm(actor, target);
        watch.onDamage(event(actor, target, false));
        watch.onDamage(event(target, actor, false));
        assertThat(watch.disarm()).isEqualTo(Dealt.DEALT);

        watch.onDamage(event(actor, target, true));
        assertThat(watch.disarm()).isEqualTo(Dealt.CANCELLED);
    }

    @Test
    void aWatchOnOneThreadIsNotSeenOnAnother() throws Exception {
        watch.arm(target, actor);
        EntityDamageByEntityEvent event = event(actor, target, false);

        CompletableFuture.runAsync(() -> watch.onDamage(event)).get();

        assertThat(watch.disarm()).isEqualTo(Dealt.REFUSED);
    }
}
