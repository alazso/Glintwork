package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Camel;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.Zombie;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.BoundingBox;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.engine.Host.Standing;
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
    void fullHealthIsExactlyAHundredPercentAlsoForAMaximumAFloatCannotHold() {
        assertThat(BukkitHost.percent((float) 20.3, 20.3)).isEqualTo(100);
        assertThat(BukkitHost.percent((float) 0.1, 0.1)).isEqualTo(100);
        assertThat(BukkitHost.percent(20, 20)).isEqualTo(100);
        assertThat(BukkitHost.percent(10, 20)).isEqualTo(50);
        assertThat(BukkitHost.percent(Math.nextDown((float) 20.3), 20.3)).isLessThan(100);
        assertThat(BukkitHost.percent(5, 0)).isZero();
        assertThat(BukkitHost.percent(5, -1)).isZero();
    }

    @ParameterizedTest(name = "sneaking {0}, {1}, riding {2}")
    @CsvSource({
        "true, SNEAKING, false, true",
        "true, FALL_FLYING, false, false",
        "true, SWIMMING, false, false",
        "true, STANDING, false, false",
        "false, SNEAKING, false, false",
        "true, SNEAKING, true, false",
        "true, SLEEPING, false, false",
        "true, SPIN_ATTACK, false, false",
    })
    void crouchingNeedsTheSneakKeyTheCrouchPoseAndNoVehicle(boolean sneaking, Pose pose, boolean riding,
                                                             boolean crouching) {
        BukkitHost host = new BukkitHost(mock(Scheduler.class), () -> null, id -> null);
        Player player = mock(Player.class);
        when(player.isSneaking()).thenReturn(sneaking);
        when(player.getPose()).thenReturn(pose);
        when(player.isInsideVehicle()).thenReturn(riding);

        assertThat(host.crouching(player)).isEqualTo(crouching);
    }

    /** A world of air, with {@code block} at {@code x}, {@code y} and {@code z}. */
    private static World world(Material block, int x, int y, int z) {
        World world = mock(World.class);
        when(world.getType(anyInt(), anyInt(), anyInt())).thenReturn(Material.AIR);
        when(world.getType(x, y, z)).thenReturn(block);
        return world;
    }

    @Test
    void fireIsAFireSoulFireLavaOrLavaCauldronSpaceTheBoxReaches() {
        BoundingBox player = new BoundingBox(0.2, 64.0, 0.2, 0.8, 65.8, 0.8);

        assertThat(BukkitHost.fireIn(world(Material.FIRE, 0, 64, 0), player, (cx, cz) -> true)).isTrue();
        assertThat(BukkitHost.fireIn(world(Material.SOUL_FIRE, 0, 65, 0), player, (cx, cz) -> true)).isTrue();
        assertThat(BukkitHost.fireIn(world(Material.LAVA, 0, 64, 0), player, (cx, cz) -> true)).isTrue();
        assertThat(BukkitHost.fireIn(world(Material.LAVA_CAULDRON, 0, 64, 0), player, (cx, cz) -> true)).isTrue();
        for (Material block : List.of(Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.MAGMA_BLOCK, Material.AIR,
            Material.CAULDRON, Material.WATER_CAULDRON)) {
            assertThat(BukkitHost.fireIn(world(block, 0, 64, 0), player, (cx, cz) -> true)).as(block.name())
                .isFalse();
        }
        assertThat(BukkitHost.fireIn(world(Material.FIRE, 0, 63, 0), player, (cx, cz) -> true)).isFalse();
        assertThat(BukkitHost.fireIn(world(Material.FIRE, 0, 66, 0), player, (cx, cz) -> true)).isFalse();
        assertThat(BukkitHost.fireIn(world(Material.FIRE, 1, 64, 0), player, (cx, cz) -> true)).isFalse();
        assertThat(BukkitHost.fireIn(world(Material.FIRE, 0, 64, 0), player, (cx, cz) -> cx != 0)).isFalse();
    }

    @Test
    void aSpaceTheBoxOnlyTouchesOnAFaceDoesNotCount() {
        BoundingBox againstTheWall = new BoundingBox(-0.6, 64.0, 0.2, 0.0, 66.0, 0.8);

        assertThat(BukkitHost.fireIn(world(Material.FIRE, -1, 65, 0), againstTheWall, (cx, cz) -> true)).isTrue();
        assertThat(BukkitHost.fireIn(world(Material.FIRE, 0, 65, 0), againstTheWall, (cx, cz) -> true)).isFalse();
        assertThat(BukkitHost.fireIn(world(Material.FIRE, -1, 66, 0), againstTheWall, (cx, cz) -> true)).isFalse();
        assertThat(BukkitHost.fireIn(world(Material.FIRE, -1, 63, 0), againstTheWall, (cx, cz) -> true)).isFalse();
    }

    @Test
    void aBoxAcrossChunksSkipsOnlyTheChunksItMayNotRead() {
        BoundingBox across = new BoundingBox(15.7, 64.0, 0.2, 16.3, 65.8, 0.8);

        assertThat(BukkitHost.fireIn(world(Material.FIRE, 16, 64, 0), across, (cx, cz) -> cx == 1)).isTrue();
        assertThat(BukkitHost.fireIn(world(Material.FIRE, 16, 64, 0), across, (cx, cz) -> cx == 0)).isFalse();
        assertThat(BukkitHost.fireIn(world(Material.FIRE, 15, 64, 0), across, (cx, cz) -> cx == 0)).isTrue();
        assertThat(BukkitHost.fireIn(world(Material.FIRE, -1, 64, -1), new BoundingBox(-0.3, 64.0, -0.3, 0.3, 65.8,
            0.3), (cx, cz) -> cx == -1 && cz == -1)).isTrue();
    }

    @Test
    void anEntityInLavaIsInFire() {
        BukkitHost host = new BukkitHost(mock(Scheduler.class), () -> null, id -> null);
        LivingEntity bathing = mock(LivingEntity.class);
        when(bathing.isInLava()).thenReturn(true);

        assertThat(host.inFire(bathing)).isTrue();
    }

    @Test
    void aPermissionCountsOnlyForAPlayerForWhomItIsSetToTrue() {
        BukkitHost host = new BukkitHost(mock(Scheduler.class), () -> null, id -> null);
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

    /** A mock of {@code type} with an id of its own. */
    private static <T extends LivingEntity> T living(Class<T> type) {
        T entity = mock(type);
        when(entity.getUniqueId()).thenReturn(UUID.randomUUID());
        return entity;
    }

    @Test
    void anAllyASummonCalledForTheActorIsItsOwnAndAnyOtherKeepsItsKind() {
        Player steve = living(Player.class);
        Player alex = living(Player.class);
        Zombie own = living(Zombie.class);
        when(own.customName()).thenReturn(Component.text("Kept"));
        when(own.getTarget()).thenReturn(steve);
        Zombie theirs = living(Zombie.class);
        Zombie wild = living(Zombie.class);
        Map<UUID, UUID> owners = Map.of(own.getUniqueId(), steve.getUniqueId(), theirs.getUniqueId(),
            alex.getUniqueId());
        BukkitHost host = new BukkitHost(mock(Scheduler.class), () -> null, owners::get);

        assertThat(host.standing(steve, own)).isEqualTo(new Standing(Standing.Kind.OWN, false));
        verify(own, atLeastOnce()).getUniqueId();
        verifyNoMoreInteractions(own);

        assertThat(host.standing(alex, own)).isEqualTo(new Standing(Standing.Kind.HOSTILE, true));
        assertThat(host.standing(steve, theirs).kind()).isEqualTo(Standing.Kind.HOSTILE);
        assertThat(host.standing(alex, theirs).kind()).isEqualTo(Standing.Kind.OWN);
        assertThat(host.standing(steve, wild).kind()).isEqualTo(Standing.Kind.HOSTILE);
        when(wild.getTarget()).thenReturn(steve);
        assertThat(host.standing(steve, wild).kind()).isEqualTo(Standing.Kind.ATTACKING);
    }

    @Test
    void aCharacterIsAnEntityWithTheMetadataCitizensSets() {
        BukkitHost host = new BukkitHost(mock(Scheduler.class), () -> null, id -> null);
        Player npc = mock(Player.class);
        when(npc.hasMetadata("NPC")).thenReturn(true);
        Zombie guard = mock(Zombie.class);
        when(guard.hasMetadata("NPC")).thenReturn(true);

        assertThat(host.character(npc)).isTrue();
        assertThat(host.character(guard)).isTrue();
        assertThat(host.character(mock(Player.class))).isFalse();
    }

    @Test
    void anEntityTypeIsInAnEntityGroupInEffectThatHoldsIt() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("groups:\n  sword: {materials: [diamond_sword]}\nentity-groups:\n"
            + "  nether_mobs: {types: [blaze, ghast]}\n  end_mobs: {types: [enderman]}\n");
        ItemGroups groups = ItemGroups.read(yaml, "groups.yml", new TestMaterials());
        BukkitHost host = new BukkitHost(mock(Scheduler.class), () -> groups, id -> null);

        assertThat(host.entityIn("blaze", List.of("nether_mobs"))).isTrue();
        assertThat(host.entityIn("enderman", List.of("nether_mobs", "end_mobs"))).isTrue();
        assertThat(host.entityIn("zombie", List.of("nether_mobs", "end_mobs"))).isFalse();
        assertThat(host.entityIn("blaze", List.of("end_mobs"))).isFalse();
        assertThat(host.entityIn("blaze", List.of("overworld_mobs"))).isFalse();
        assertThat(host.entityIn("blaze", List.of())).isFalse();
    }

    /** A mock of {@code type} whose entity type is {@code kind}, ridden by {@code riders}. */
    private static <T extends Entity> T ridden(Class<T> type, EntityType kind, Entity... riders) {
        T entity = mock(type);
        when(entity.getType()).thenReturn(kind);
        when(entity.getPassengers()).thenReturn(List.of(riders));
        return entity;
    }

    @Test
    void theRidersOfAnEntityAreItsPassengersAndTheirsEachBeforeItsOwnRiders() {
        BukkitHost host = new BukkitHost(mock(Scheduler.class), () -> null, id -> null);
        Horse horse = ridden(Horse.class, EntityType.HORSE,
            ridden(Player.class, EntityType.PLAYER, ridden(ArmorStand.class, EntityType.ARMOR_STAND)));
        Camel camel = ridden(Camel.class, EntityType.CAMEL,
            ridden(Player.class, EntityType.PLAYER, ridden(ArmorStand.class, EntityType.ARMOR_STAND)),
            ridden(Zombie.class, EntityType.ZOMBIE));

        assertThat(host.riderTypes(horse)).containsExactly("player", "armor_stand");
        assertThat(host.riderTypes(camel)).containsExactly("player", "armor_stand", "zombie");
        assertThat(host.riderTypes(ridden(Zombie.class, EntityType.ZOMBIE))).isEmpty();
        assertThat(host.riderTypes(mock(Zombie.class))).isEmpty();
    }

    @Test
    void theRidersAreReadAtMostEightDeep() {
        BukkitHost host = new BukkitHost(mock(Scheduler.class), () -> null, id -> null);
        List<EntityType> chain = List.of(EntityType.CHICKEN, EntityType.PIG, EntityType.COW, EntityType.SHEEP,
            EntityType.ZOMBIE, EntityType.SKELETON, EntityType.CREEPER, EntityType.SPIDER, EntityType.SLIME,
            EntityType.WITCH);
        Entity top = ridden(Entity.class, chain.getLast());
        for (EntityType kind : chain.reversed().subList(1, chain.size())) {
            top = ridden(Entity.class, kind, top);
        }

        assertThat(host.riderTypes(ridden(Camel.class, EntityType.CAMEL, top)))
            .containsExactly("chicken", "pig", "cow", "sheep", "zombie", "skeleton", "creeper", "spider");
    }

    /**
     * An entity type tag that lists {@code types}. Mockito cannot mock {@link Tag}, whose initialization needs a
     * running server.
     */
    private static Tag<EntityType> tag(EntityType... types) {
        Set<EntityType> listed = Set.of(types);
        return new Tag<>() {
            @Override
            public boolean isTagged(EntityType item) {
                return listed.contains(item);
            }

            @Override
            public Set<EntityType> getValues() {
                return listed;
            }

            @Override
            public NamespacedKey getKey() {
                return NamespacedKey.minecraft("listed");
            }
        };
    }

    /** The entity type tags of a server, by their keys in the {@code minecraft} namespace. */
    private static Function<NamespacedKey, @Nullable Tag<EntityType>> server(Map<String, Tag<EntityType>> tags) {
        return key -> NamespacedKey.MINECRAFT.equals(key.getNamespace()) ? tags.get(key.getKey()) : null;
    }

    @Test
    void onPaper263PoisonAndRegenerationAreReadFromTheirSharedTagAndWeaknessAndFreezingFromNone() {
        Tag<EntityType> shared = tag(EntityType.ZOMBIE);
        Tag<EntityType> infested = tag(EntityType.SILVERFISH);
        Function<NamespacedKey, @Nullable Tag<EntityType>> paper263 = server(Map.of(
            "ignores_poison_and_regen", shared, "immune_to_infested", infested, "immune_to_oozing", tag()));

        assertThat(BukkitHost.immunity("poison", paper263)).isSameAs(shared);
        assertThat(BukkitHost.immunity("regeneration", paper263)).isSameAs(shared);
        assertThat(BukkitHost.immunity("infested", paper263)).isSameAs(infested);
        assertThat(BukkitHost.immunity("weakness", paper263)).isNull();
        assertThat(BukkitHost.immunity("freezing", paper263)).isNull();
        assertThat(BukkitHost.immunity("wither", paper263)).isNull();
        assertThat(BukkitHost.immunity("speed", paper263)).isNull();
    }

    @Test
    void onPaper2641EachEffectIsReadFromItsOwnTagAndWitherIsLeftToTheServer() {
        Tag<EntityType> poison = tag(EntityType.ZOMBIE);
        Tag<EntityType> regeneration = tag(EntityType.SKELETON);
        Tag<EntityType> weakness = tag(EntityType.ZOMBIE);
        Tag<EntityType> freezing = tag(EntityType.POLAR_BEAR);
        Function<NamespacedKey, @Nullable Tag<EntityType>> paper2641 = server(Map.of(
            "immune_to_poison", poison, "immune_to_regeneration", regeneration, "immune_to_weakness", weakness,
            "immune_to_freezing", freezing, "immune_to_wither", tag(EntityType.WITHER_SKELETON),
            "immune_to_infested", tag(), "immune_to_oozing", tag()));

        assertThat(BukkitHost.immunity("poison", paper2641)).isSameAs(poison);
        assertThat(BukkitHost.immunity("regeneration", paper2641)).isSameAs(regeneration);
        assertThat(BukkitHost.immunity("weakness", paper2641)).isSameAs(weakness);
        assertThat(BukkitHost.immunity("freezing", paper2641)).isSameAs(freezing);
        assertThat(BukkitHost.immunity("wither", paper2641)).isNull();
    }

    @Test
    void theNewerTagIsReadWhenTheServerHasBoth() {
        Tag<EntityType> poison = tag(EntityType.ZOMBIE);
        Function<NamespacedKey, @Nullable Tag<EntityType>> both = server(Map.of(
            "immune_to_poison", poison, "ignores_poison_and_regen", tag(EntityType.SKELETON)));

        assertThat(BukkitHost.immunity("poison", both)).isSameAs(poison);
    }

    @Test
    void anEntityIgnoresWhatItsTypeIsListedForAndEachTypeIsLookedUpOnce() {
        List<NamespacedKey> asked = new ArrayList<>();
        Function<NamespacedKey, @Nullable Tag<EntityType>> paper263 = server(Map.of(
            "ignores_poison_and_regen", tag(EntityType.ZOMBIE)));
        BukkitHost host = new BukkitHost(mock(Scheduler.class), () -> null, id -> null, key -> {
            asked.add(key);
            return paper263.apply(key);
        });
        Zombie zombie = mock(Zombie.class);
        when(zombie.getType()).thenReturn(EntityType.ZOMBIE);
        LivingEntity cow = mock(LivingEntity.class);
        when(cow.getType()).thenReturn(EntityType.COW);

        assertThat(host.ignores(zombie, "poison")).isTrue();
        assertThat(host.ignores(cow, "poison")).isFalse();
        assertThat(host.ignores(zombie, "regeneration")).isTrue();
        assertThat(host.ignores(zombie, "weakness")).isFalse();
        assertThat(host.ignores(zombie, "weakness")).isFalse();
        assertThat(host.ignores(zombie, "wither")).isFalse();
        assertThat(host.ignores(zombie, "speed")).isFalse();

        assertThat(asked).containsExactly(NamespacedKey.minecraft("immune_to_poison"),
            NamespacedKey.minecraft("ignores_poison_and_regen"), NamespacedKey.minecraft("immune_to_regeneration"),
            NamespacedKey.minecraft("ignores_poison_and_regen"), NamespacedKey.minecraft("immune_to_weakness"));
    }
}
