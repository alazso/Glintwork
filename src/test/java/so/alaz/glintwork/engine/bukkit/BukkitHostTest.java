package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.potion.PotionEffect;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.Scheduler;

class BukkitHostTest {

    /** A potion effect of {@code amplifier} with {@code ticks} left, {@code -1} for one without end. */
    private static PotionEffect effect(int amplifier, int ticks, @Nullable PotionEffect hidden) {
        PotionEffect effect = mock(PotionEffect.class);
        when(effect.getAmplifier()).thenReturn(amplifier);
        when(effect.getDuration()).thenReturn(ticks);
        when(effect.isInfinite()).thenReturn(ticks == PotionEffect.INFINITE_DURATION);
        when(effect.getHiddenPotionEffect()).thenReturn(hidden);
        return effect;
    }

    @Test
    void whatIsLeftIsTheMostAtThatLevelOrHigherHiddenEffectsIncluded() {
        PotionEffect strong = effect(1, 100, effect(0, 400, null));

        assertThat(BukkitHost.left(strong, 0)).isEqualTo(400);
        assertThat(BukkitHost.left(strong, 1)).isEqualTo(100);
        assertThat(BukkitHost.left(strong, 2)).isZero();
        assertThat(BukkitHost.left(effect(0, PotionEffect.INFINITE_DURATION, null), 0)).isEqualTo(Integer.MAX_VALUE);
        assertThat(BukkitHost.left(effect(2, 50, effect(1, PotionEffect.INFINITE_DURATION, null)), 1))
            .isEqualTo(Integer.MAX_VALUE);
        assertThat(BukkitHost.left(null, 0)).isZero();
    }

    /** Gives {@code given} to a target whose effect of that type reads {@code before}, then {@code after}. */
    private boolean give(PotionEffect given, @Nullable PotionEffect before, @Nullable PotionEffect after) {
        LivingEntity target = mock(LivingEntity.class);
        when(target.getPotionEffect(any())).thenReturn(before, after);
        boolean changed = BukkitHost.give(target, given);
        verify(target).addPotionEffect(given);
        return changed;
    }

    @Test
    void aPotionIsGivenOnlyWhenTheEffectOfThatTypeChanged() {
        PotionEffect given = effect(0, 320, null);
        PotionEffect had = effect(0, 220, null);
        PotionEffect stronger = effect(1, 220, null);
        PotionEffect hiding = effect(1, 220, given);

        assertThat(give(given, null, given)).isTrue();
        assertThat(give(given, had, given)).isTrue();
        assertThat(give(given, stronger, hiding)).isTrue();
        assertThat(give(given, had, had)).isFalse();
        assertThat(give(given, null, null)).isFalse();
    }

    @Test
    void aFireBurnsForItsTicksTimesTheBurningTimeRoundedUp() {
        assertThat(BukkitHost.burned(80, 1)).isEqualTo(80);
        assertThat(BukkitHost.burned(80, 0.85)).isEqualTo(68);
        assertThat(BukkitHost.burned(81, 0.5)).isEqualTo(41);
        assertThat(BukkitHost.burned(80, 0)).isZero();
    }

    @Test
    void aPermissionCountsOnlyForAPlayerForWhomItIsSetToTrue() {
        BukkitHost host = new BukkitHost(mock(Scheduler.class), () -> null);
        Player given = mock(Player.class);
        when(given.isPermissionSet("node")).thenReturn(true);
        when(given.hasPermission("node")).thenReturn(true);
        Player negated = mock(Player.class);
        when(negated.isPermissionSet("node")).thenReturn(true);
        Player operator = mock(Player.class);
        when(operator.hasPermission("node")).thenReturn(true);
        Zombie zombie = mock(Zombie.class);
        when(zombie.isPermissionSet("node")).thenReturn(true);
        when(zombie.hasPermission("node")).thenReturn(true);

        assertThat(host.permitted(given, "node")).isTrue();
        assertThat(host.permitted(negated, "node")).isFalse();
        assertThat(host.permitted(operator, "node")).isFalse();
        assertThat(host.permitted(zombie, "node")).isFalse();
    }

    @Test
    void aCharacterIsAnEntityWithTheMetadataCitizensSets() {
        BukkitHost host = new BukkitHost(mock(Scheduler.class), () -> null);
        Player npc = mock(Player.class);
        when(npc.hasMetadata("NPC")).thenReturn(true);
        Zombie guard = mock(Zombie.class);
        when(guard.hasMetadata("NPC")).thenReturn(true);

        assertThat(host.character(npc)).isTrue();
        assertThat(host.character(guard)).isTrue();
        assertThat(host.character(mock(Player.class))).isFalse();
    }
}
