package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LightningStrike;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.bukkit.ProtectionProbe;
import so.alaz.glintwork.mechanic.FakeRageView;
import so.alaz.glintwork.mechanic.Rage;
import so.alaz.glintwork.mechanic.RageStore;

@SuppressWarnings("deprecation")
class RageListenerTest {

    private final AtomicLong clock = new AtomicLong(1_000);
    private final RageStore rages = new RageStore(clock::get);
    private final FakeRageView view = new FakeRageView();
    private final RageListener listener = new RageListener(rages, view);
    private final Player steve = player("Steve");
    private final Zombie zombie = mock(Zombie.class);

    RageListenerTest() {
        when(zombie.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes("zombie".getBytes(StandardCharsets.UTF_8)));
    }

    private static Player player(String name) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
        when(player.getName()).thenReturn(name);
        return player;
    }

    /** Gives {@code holder} a rage of one hit that ends on the damage {@code reset} names. */
    private void rage(LivingEntity holder, String reset) {
        rages.raise(holder.getUniqueId(), 5, Duration.ofSeconds(5), Rage.ACTION_BAR, reset);
    }

    /** Damage to {@code holder} with no entity behind it, as a fall, that takes {@code dealt} after armor. */
    private static EntityDamageEvent damage(Entity holder, double dealt) {
        EntityDamageEvent event = mock(EntityDamageEvent.class);
        when(event.getEntity()).thenReturn(holder);
        when(event.getFinalDamage()).thenReturn(dealt);
        return event;
    }

    /** Damage {@code causing} caused to {@code holder}, which takes {@code dealt} after armor and absorption. */
    private static EntityDamageByEntityEvent hit(Entity holder, @Nullable Entity causing, double dealt) {
        EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
        DamageSource source = mock(DamageSource.class);
        when(source.getCausingEntity()).thenReturn(causing);
        when(event.getDamageSource()).thenReturn(source);
        when(event.getEntity()).thenReturn(holder);
        when(event.getFinalDamage()).thenReturn(dealt);
        return event;
    }

    /**
     * Damage {@code damager} dealt to {@code holder} whose source names no causing entity, as for an ender pearl, which
     * takes {@code dealt} after armor and absorption.
     */
    private static EntityDamageByEntityEvent dealtBy(Entity holder, Entity damager, double dealt) {
        EntityDamageByEntityEvent event = hit(holder, null, dealt);
        when(event.getDamager()).thenReturn(damager);
        return event;
    }

    /** A projectile of {@code type} shot by {@code shooter}, or by no entity when it is {@code null}. */
    private static <T extends Projectile> T shot(Class<T> type, @Nullable LivingEntity shooter) {
        T projectile = mock(type);
        when(projectile.getShooter()).thenReturn(shooter);
        return projectile;
    }

    /** The value of the line labelled {@code label}. */
    private String line(String label) {
        return rages.lines(() -> 0).stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow()
            .value();
    }

    @Test
    void theHandlersRunAtMonitorAndSkipCancelledEvents() throws NoSuchMethodException {
        EventHandler damage = RageListener.class.getMethod("onDamage", EntityDamageEvent.class)
            .getAnnotation(EventHandler.class);
        EventHandler death = RageListener.class.getMethod("onDeath", EntityDeathEvent.class)
            .getAnnotation(EventHandler.class);
        EventHandler world = RageListener.class.getMethod("onWorld", PlayerChangedWorldEvent.class)
            .getAnnotation(EventHandler.class);

        assertThat(damage.priority()).isEqualTo(EventPriority.MONITOR);
        assertThat(damage.ignoreCancelled()).isTrue();
        assertThat(death.priority()).isEqualTo(EventPriority.MONITOR);
        assertThat(death.ignoreCancelled()).isTrue();
        assertThat(world.priority()).isEqualTo(EventPriority.MONITOR);
    }

    @Test
    void aHitFromAnEntityEndsRageAndShowsItLost() {
        rage(steve, Rage.ATTACKED);

        listener.onDamage(hit(steve, zombie, 2));

        assertThat(rages.hits(steve.getUniqueId())).isZero();
        assertThat(view.calls).containsExactly("lost Steve " + Rage.ACTION_BAR);
        assertThat(line("Rage ended by damage")).isEqualTo("1");
    }

    @Test
    void damageAnEntityDealtWithNoOneBehindItEndsRage() {
        rage(steve, Rage.ATTACKED);

        listener.onDamage(hit(steve, null, 2));

        assertThat(rages.hits(steve.getUniqueId())).isZero();
        assertThat(view.calls).containsExactly("lost Steve " + Rage.ACTION_BAR);
    }

    @Test
    void theHoldersOwnEnderPearlLeavesRageThatEndsWhenAttacked() {
        rage(steve, Rage.ATTACKED);

        listener.onDamage(dealtBy(steve, shot(EnderPearl.class, steve), 5));
        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(view.calls).isEmpty();

        rage(steve, Rage.ANY);
        listener.onDamage(dealtBy(steve, shot(EnderPearl.class, steve), 5));
        assertThat(rages.hits(steve.getUniqueId())).isZero();
        assertThat(view.calls).containsExactly("lost Steve " + Rage.ACTION_BAR);
    }

    @Test
    void lightningTheHolderCausedLeavesRageThatEndsWhenAttacked() {
        LightningStrike strike = mock(LightningStrike.class);
        when(strike.getCausingEntity()).thenReturn(steve);
        rage(steve, Rage.ATTACKED);

        listener.onDamage(dealtBy(steve, strike, 5));

        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(view.calls).isEmpty();
    }

    @Test
    void anotherEntitysArrowOrLightningWithNoCausingEntityEndsRage() {
        LightningStrike weather = mock(LightningStrike.class);
        for (Entity damager : List.of(shot(Arrow.class, zombie), shot(Arrow.class, null), weather)) {
            rage(steve, Rage.ATTACKED);

            listener.onDamage(dealtBy(steve, damager, 2));

            assertThat(rages.hits(steve.getUniqueId())).isZero();
        }
        assertThat(view.calls).containsExactly("lost Steve " + Rage.ACTION_BAR, "lost Steve " + Rage.ACTION_BAR,
            "lost Steve " + Rage.ACTION_BAR);
    }

    @Test
    void fallDamageLeavesRageThatEndsWhenAttacked() {
        rage(steve, Rage.ATTACKED);

        listener.onDamage(damage(steve, 3));
        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(view.calls).isEmpty();

        rage(steve, Rage.ANY);
        listener.onDamage(damage(steve, 3));
        assertThat(rages.hits(steve.getUniqueId())).isZero();
        assertThat(view.calls).containsExactly("lost Steve " + Rage.ACTION_BAR);
    }

    @Test
    void damageTheHolderCausesToThemselvesLeavesRage() {
        rage(steve, Rage.ATTACKED);

        listener.onDamage(hit(steve, steve, 4));
        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(view.calls).isEmpty();

        rage(steve, Rage.ANY);
        listener.onDamage(hit(steve, steve, 4));
        assertThat(rages.hits(steve.getUniqueId())).isZero();
        assertThat(view.calls).containsExactly("lost Steve " + Rage.ACTION_BAR);
    }

    @Test
    void aHitAShieldOrResistanceStopsLeavesRage() {
        rage(steve, Rage.ANY);

        listener.onDamage(hit(steve, zombie, 0));

        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(view.calls).isEmpty();
        assertThat(line("Rage ended by damage")).isEqualTo("0");
    }

    @Test
    void aHitAbsorptionTakesEndsRage() {
        rage(steve, Rage.ATTACKED);
        EntityDamageByEntityEvent absorbed = hit(steve, zombie, 0);
        when(absorbed.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)).thenReturn(true);
        when(absorbed.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION)).thenReturn(-2.0);

        listener.onDamage(absorbed);

        assertThat(rages.hits(steve.getUniqueId())).isZero();
        assertThat(view.calls).containsExactly("lost Steve " + Rage.ACTION_BAR);
    }

    @Test
    void aProbeEndsNothing() {
        rage(steve, Rage.ANY);
        ProtectionProbe probe = mock(ProtectionProbe.class);
        when(probe.getEntity()).thenReturn(steve);
        when(probe.getFinalDamage()).thenReturn(1.0);

        listener.onDamage(probe);

        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(view.calls).isEmpty();
    }

    @Test
    void damageToAnEntityWithoutRageShowsNothing() {
        Player alex = player("Alex");

        listener.onDamage(hit(alex, zombie, 5));
        listener.onDamage(hit(zombie, steve, 5));

        assertThat(view.calls).isEmpty();
        assertThat(line("Rage ended by damage")).isEqualTo("0");
    }

    @Test
    void deathAndAWorldChangeEndRageAndHideTheBar() {
        Player alex = player("Alex");
        rage(steve, Rage.ATTACKED);
        rage(alex, Rage.ATTACKED);
        EntityDeathEvent death = mock(EntityDeathEvent.class);
        when(death.getEntity()).thenReturn(steve);
        PlayerChangedWorldEvent portal = mock(PlayerChangedWorldEvent.class);
        when(portal.getPlayer()).thenReturn(alex);

        listener.onDeath(death);
        listener.onWorld(portal);

        assertThat(rages.hits(steve.getUniqueId())).isZero();
        assertThat(rages.hits(alex.getUniqueId())).isZero();
        assertThat(view.calls).containsExactly("ended Steve", "ended Alex");
        assertThat(line("Rage ended by death, world change or leaving")).isEqualTo("2");
        assertThat(line("Rage ended by damage")).isEqualTo("0");
    }
}
