package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.entity.SpectralArrow;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.engine.Shot;
import so.alaz.glintwork.engine.bukkit.CopiedData;
import so.alaz.glintwork.engine.bukkit.TestShots;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

class BukkitVolleyServerTest {

    private static final EnchantmentRegistry REGISTRY = EnchantmentRegistry.of(List.of(new EnchantmentDefinition(
        "multiarrow", true, 5, Set.of("bow"), Set.of(), Set.of(), Set.of(), List.of(), List.of(), null)));

    private final BukkitVolleyServer server = new BukkitVolleyServer();
    private final Player steve = mock(Player.class);
    private final ItemStack bow = mock(ItemStack.class);
    private final ItemStack tipped = mock(ItemStack.class);
    private final Vector velocity = new Vector(0.5, 0.2, 2.9);

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * An arrow of {@code type} Steve shot from {@link #bow} with MultiArrow II: critical, with 2.5 damage, pierce level
     * 2 and {@link #tipped} as its item.
     */
    private <T extends AbstractArrow> T shot(Class<T> type) {
        T arrow = mock(type);
        when(arrow.getUniqueId()).thenReturn(id("arrow"));
        when(arrow.getPersistentDataContainer()).thenReturn(new CopiedData());
        when(arrow.getWeapon()).thenReturn(bow);
        when(arrow.getItemStack()).thenReturn(tipped);
        when(arrow.isCritical()).thenReturn(true);
        when(arrow.getDamage()).thenReturn(2.5);
        when(arrow.getPierceLevel()).thenReturn(2);
        TestShots.write(arrow, StoredEnchant.of(ItemState.EMPTY.with("multiarrow", 2), REGISTRY),
            new Shot(id("arrow"), id("arrow"), false, false, "minecraft:bow"), EquipmentSlot.HAND);
        return arrow;
    }

    /** An extra arrow of {@code type} the server makes for Steve, removed at once when {@code cancelled}. */
    private <T extends AbstractArrow> T made(Class<T> type, boolean cancelled) {
        T extra = mock(type);
        when(extra.getUniqueId()).thenReturn(id("extra"));
        when(extra.getPersistentDataContainer()).thenReturn(new CopiedData());
        when(extra.isDead()).thenReturn(cancelled);
        when(steve.launchProjectile(eq(type), any(Vector.class), any())).thenAnswer(call -> {
            Consumer<? super T> setup = call.getArgument(2);
            setup.accept(extra);
            return extra;
        });
        return extra;
    }

    @Test
    void anExtraArrowTakesTheArrowsValuesAndRecordAndCannotBePickedUp() {
        Arrow arrow = shot(Arrow.class);
        Arrow extra = made(Arrow.class, false);

        assertThat(server.launch(steve, arrow, velocity, 2000)).isTrue();

        verify(steve).launchProjectile(eq(Arrow.class), eq(velocity), any());
        verify(extra).setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        verify(extra).setWeapon(bow);
        verify(extra).setItemStack(tipped);
        verify(extra).setCritical(true);
        verify(extra).setDamage(2.5);
        verify(extra).setPierceLevel(2);
        verify(extra).setFireTicks(2000);
        assertThat(TestShots.made(extra)).isTrue();
        assertThat(TestShots.made(arrow)).isFalse();
    }

    @Test
    void anExtraArrowOfASpectralArrowIsSpectralAndOneWithoutFireDoesNotBurn() {
        SpectralArrow arrow = shot(SpectralArrow.class);
        SpectralArrow extra = made(SpectralArrow.class, false);

        assertThat(server.launch(steve, arrow, velocity, -1)).isTrue();

        verify(extra).setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        verify(extra, never()).setFireTicks(anyInt());
        assertThat(TestShots.made(extra)).isTrue();
    }

    @Test
    void anExtraArrowOfAnArrowWithoutAWeaponNamesNone() {
        Arrow arrow = shot(Arrow.class);
        when(arrow.getWeapon()).thenReturn(null);
        Arrow extra = made(Arrow.class, false);

        server.launch(steve, arrow, velocity, 0);

        verify(extra, never()).setWeapon(any());
        verify(extra, never()).setFireTicks(anyInt());
    }

    @Test
    void anExtraArrowWhoseLaunchAPluginCancelledIsReported() {
        Arrow arrow = shot(Arrow.class);
        made(Arrow.class, true);

        assertThat(server.launch(steve, arrow, velocity, 0)).isFalse();
    }

    @Test
    void theFacingIsLevelAndFollowsTheYaw() {
        when(steve.getLocation()).thenReturn(new Location(null, 0, 64, 0, 90, -60));
        Vector west = server.facing(steve);
        when(steve.getLocation()).thenReturn(new Location(null, 0, 64, 0, 0, 89));
        Vector south = server.facing(steve);

        assertThat(west).isEqualTo(new Vector(-1, 0, 0));
        assertThat(south).isEqualTo(new Vector(0, 0, 1));
    }

    @Test
    void aShooterWhoLeftIsGone() {
        when(steve.isOnline()).thenReturn(true, false);

        assertThat(server.gone(steve)).isFalse();
        assertThat(server.gone(steve)).isTrue();
    }
}
