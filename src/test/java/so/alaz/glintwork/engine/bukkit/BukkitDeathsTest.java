package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.destroystokyo.paper.profile.PlayerProfile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.DeathBox;

class BukkitDeathsTest {

    private final Player steve = entity(Player.class, EntityType.PLAYER, "Steve");
    private final Zombie zombie = entity(Zombie.class, EntityType.ZOMBIE, "zombie");
    private final PlayerProfile steveProfile = profile(steve.getUniqueId());
    /** The items {@link #deaths} made, in order. */
    private final List<ItemStack> made = new ArrayList<>();
    /** The meta every item {@link #deaths} made is edited through. */
    private final SkullMeta edited = mock(SkullMeta.class);
    private final BukkitDeaths deaths = new BukkitDeaths(this::item);

    BukkitDeathsTest() {
        when(steve.getPlayerProfile()).thenReturn(steveProfile);
    }

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private static <T extends LivingEntity> T entity(Class<T> type, EntityType entityType, String name) {
        T entity = mock(type);
        when(entity.getType()).thenReturn(entityType);
        when(entity.getUniqueId()).thenReturn(id(name));
        return entity;
    }

    /** A profile with the id {@code id}, or with a name alone when it is {@code null}. */
    private static PlayerProfile profile(@Nullable UUID id) {
        PlayerProfile profile = mock(PlayerProfile.class);
        when(profile.getId()).thenReturn(id);
        return profile;
    }

    /** A player head whose meta holds {@code profile}, or no profile when it is {@code null}. */
    private static ItemStack playerHead(@Nullable PlayerProfile profile) {
        SkullMeta skull = mock(SkullMeta.class);
        when(skull.getPlayerProfile()).thenReturn(profile);
        ItemStack head = mock(ItemStack.class);
        when(head.getType()).thenReturn(Material.PLAYER_HEAD);
        when(head.getItemMeta()).thenReturn(skull);
        return head;
    }

    /** An item of {@code type} whose skull meta is edited through {@link #edited}. */
    private ItemStack item(Material type) {
        ItemStack item = mock(ItemStack.class);
        when(item.getType()).thenReturn(type);
        when(item.editMeta(eq(SkullMeta.class), any())).thenAnswer(call -> {
            call.<Consumer<SkullMeta>>getArgument(1).accept(edited);
            return true;
        });
        made.add(item);
        return item;
    }

    private static EntityDeathEvent death(LivingEntity dead, ItemStack... drops) {
        return new EntityDeathEvent(dead, mock(DamageSource.class), new ArrayList<>(List.of(drops)));
    }

    @Test
    void theHeadOfThePlayerKilledInTheDropsIsHeld() {
        DeathBox box = deaths.box(death(steve, playerHead(steveProfile)));

        assertThat(box.player()).isEqualTo(steve.getUniqueId());
        assertThat(box.holds(DeathBox.PLAYER_HEAD)).isTrue();
    }

    @Test
    void theHeadOfAnotherPlayerInTheDropsIsNotHeld() {
        DeathBox box = deaths.box(death(steve, playerHead(profile(id("Alex")))));

        assertThat(box.holds(DeathBox.PLAYER_HEAD)).isFalse();
    }

    @Test
    void aPlayerHeadThatNamesNoPlayerCountsAsAHeadOfItsKind() {
        ItemStack withoutMeta = mock(ItemStack.class);
        when(withoutMeta.getType()).thenReturn(Material.PLAYER_HEAD);
        for (ItemStack nameless : List.of(playerHead(profile(null)), playerHead(null), withoutMeta)) {
            assertThat(deaths.box(death(steve, nameless)).holds(DeathBox.PLAYER_HEAD)).isFalse();
            assertThat(deaths.box(death(zombie, nameless)).holds(DeathBox.PLAYER_HEAD)).isTrue();
        }
    }

    @Test
    void aPlayerHeadForThePlayerKilledTakesTheirProfile() {
        EntityDeathEvent death = death(steve);
        DeathBox box = deaths.box(death);
        box.head(DeathBox.PLAYER_HEAD);

        deaths.apply(death, box);

        assertThat(made).extracting(ItemStack::getType).containsExactly(Material.PLAYER_HEAD);
        assertThat(death.getDrops()).containsExactlyElementsOf(made);
        verify(edited).setPlayerProfile(steveProfile);
    }

    @Test
    void aHeadForAMobTakesNoProfile() {
        EntityDeathEvent mob = death(zombie);
        DeathBox mobHead = deaths.box(mob);
        mobHead.head("zombie_head");
        EntityDeathEvent asked = death(zombie);
        DeathBox playerHead = deaths.box(asked);
        playerHead.head(DeathBox.PLAYER_HEAD);

        deaths.apply(mob, mobHead);
        deaths.apply(asked, playerHead);

        assertThat(made).extracting(ItemStack::getType).containsExactly(Material.ZOMBIE_HEAD, Material.PLAYER_HEAD);
        assertThat(mob.getDrops()).containsExactly(made.getFirst());
        assertThat(asked.getDrops()).containsExactly(made.getLast());
        for (ItemStack head : made) {
            verify(head, never()).editMeta(eq(SkullMeta.class), any());
        }
        verify(edited, never()).setPlayerProfile(any());
    }
}
