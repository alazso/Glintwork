package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Cow;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Husk;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LeashHitch;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.drop.bukkit.BukkitDrops;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInTargets;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DamageBox;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Nearby;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.Shot;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.glintwork.engine.bukkit.CopiedData;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.engine.bukkit.Extras;
import so.alaz.glintwork.engine.bukkit.TestShots;
import so.alaz.glintwork.engine.bukkit.TriggerListener;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.platform.Scheduler;

/**
 * The shipped projectile enchantment files and {@code groups.yml}, loaded through the catalog, against player builds
 * around the spot an arrow struck.
 */
class ProjectileCatalogTest {

    @TempDir
    Path folder;

    private final EngineTypes types = EngineTypes.empty();
    /** What the host and protection did, in order. */
    private final List<String> calls = new ArrayList<>();
    /** The entities of the world around the landing spot, living or not. */
    private final List<Entity> around = new ArrayList<>();
    /** The entities a block hides from the landing spot. */
    private final Set<LivingEntity> walled = new HashSet<>();
    private final Location landing = new Location(null, 0.5, 64, 0.5);
    private final Player steve = mob(Player.class, "Steve");
    private final Player alex = mob(Player.class, "Alex");
    private final Relations relations = (actor, other) -> other == alex ? Relations.Relation.FRIENDLY
        : Relations.Relation.NEUTRAL;
    private final FakeVolleys volleys = new FakeVolleys();
    private final ProjectileStats stats = new ProjectileStats();
    private Catalog catalog;

    /**
     * The jar's {@code groups.yml}, {@code categories.yml} and index, and of its enchantment files only Boom's,
     * Lightning's and MultiArrow's.
     */
    private static InputStream projectiles(String name) {
        return name.startsWith("enchantments/") && !Set.of("enchantments/index.txt", "enchantments/boom.yml",
            "enchantments/lightning.yml", "enchantments/multiarrow.yml").contains(name)
            ? null : ProjectileCatalogTest.class.getResourceAsStream("/" + name);
    }

    /** A living entity of {@code type} named {@code name}; a hostile one despawns when far away, as most do. */
    @SuppressWarnings("deprecation")
    private static <T extends LivingEntity> T mob(Class<T> type, String name) {
        T entity = mock(type);
        when(entity.getName()).thenReturn(name);
        when(entity.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
        when(entity.toString()).thenReturn(name);
        if (entity instanceof Enemy) {
            when(entity.getRemoveWhenFarAway()).thenReturn(true);
        }
        return entity;
    }

    /** {@code entity}, standing {@code distance} blocks east of the landing spot, added to the world. */
    private <T extends Entity> T at(T entity, double distance) {
        when(entity.getBoundingBox()).thenReturn(new BoundingBox(landing.getX() + distance, 64, 0.2,
            landing.getX() + distance + 0.6, 65.8, 0.8));
        around.add(entity);
        return entity;
    }

    private void load() throws Exception {
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        Names names = new Names(List::of, List::of, List::of, List::of, List::of,
            () -> Vocabulary.parsing().map(Vocabulary::groups).orElse(Set.of()),
            () -> Vocabulary.parsing().map(Vocabulary::blockGroups).orElse(Set.of()));
        Host host = (Host) Proxy.newProxyInstance(ProjectileCatalogTest.class.getClassLoader(),
            new Class<?>[] {Host.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "owned" -> true;
                case "spectating", "hidden", "vanished" -> false;
                case "standing" -> Nearby.standing((LivingEntity) arguments[0], (LivingEntity) arguments[1]);
                case "near" -> Nearby.within((Location) arguments[0], (Double) arguments[1], around, entity -> true);
                case "clear" -> !walled.contains(arguments[1]);
                case "damage" -> calls.add("struck " + ((LivingEntity) arguments[0]).getName());
                case "explosion", "lightning" -> calls.add(method.getName());
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        Protection protection = (Protection) Proxy.newProxyInstance(ProjectileCatalogTest.class.getClassLoader(),
            new Class<?>[] {Protection.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "damage" -> {
                    calls.add("damage " + ((LivingEntity) arguments[1]).getName());
                    yield Protection.Decision.allow(Protection.Action.DAMAGE_ENTITY);
                }
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        BuiltInEffects.register(types, host, names, protection, relations, stats);
        ProjectileEffects.register(types, new ProjectileEffects.Context(volleys, stats));
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        catalog = Catalog.load(folder, ProjectileCatalogTest::projectiles, types, new TestMaterials(), logger);
    }

    /**
     * Runs the effects of the shipped {@code id} at level 1 for an arrow Steve shot that struck {@code struck} at the
     * landing spot, as the hit of the aimed arrow of a shot, whose damage is 6; returns the calls, then
     * {@code hit <struck> <damage>} when an effect changed the damage of the hit, and then the notes.
     */
    private List<String> shoot(String id, LivingEntity struck) {
        TriggerBinding binding = catalog.enchantments().find(id).orElseThrow().triggers().getFirst();
        assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_HIT);
        assertThat(binding.options().get(BuiltInTriggers.PER_HIT)).isEqualTo("shot");
        Activation activation = TestActivations.open(new Activation(BuiltInTriggers.PROJECTILE_HIT, steve, id, 1, null)
            .set(Keys.PLACE, landing.clone()).set(Keys.VICTIM, struck), new Budget(16, 64));
        calls.clear();
        DamageBox hit = new DamageBox(6);
        activation.set(Keys.DAMAGE, hit);
        for (TypeUse use : binding.effects()) {
            types.effects().find(use.type()).orElseThrow().apply(activation, use.options());
        }
        List<String> lines = new ArrayList<>(calls);
        if (hit.changed()) {
            lines.add("hit " + struck.getName() + " " + hit.result());
        }
        lines.addAll(TestActivations.notes(activation));
        return lines;
    }

    @Test
    void boomAndLightningHurtOnlyTheLivingFoesInTheOpenAroundADisplayRoomAVillageAndACureStation() throws Exception {
        load();
        Zombie struck = at(mob(Zombie.class, "struck"), 0);
        at(mob(ArmorStand.class, "stand"), 0.5);
        at(mob(Mannequin.class, "mannequin"), 0.5);
        for (Class<? extends Entity> type : List.of(ItemFrame.class, Painting.class, EnderCrystal.class, Item.class,
            ExperienceOrb.class, Boat.class, Minecart.class)) {
            at(mock(type), 0.5);
        }
        at(mob(Villager.class, "farmer"), 1);
        at(mob(Cow.class, "cow"), 1);
        at(mob(IronGolem.class, "golem"), 1);
        ZombieVillager patient = at(mob(ZombieVillager.class, "patient"), 1);
        when(patient.isConverting()).thenReturn(true);
        Husk named = at(mob(Husk.class, "named"), 1);
        when(named.customName()).thenReturn(Component.text("Bob"));
        Wolf pet = at(mob(Wolf.class, "pet"), 1);
        UUID owner = steve.getUniqueId();
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        at(alex, 1);
        walled.add(at(mob(Zombie.class, "walled"), 1.2));
        at(mob(Zombie.class, "open"), 1.5);
        at(mob(Player.class, "Bob"), 1.8);
        at(mob(Zombie.class, "far"), 2.5);
        String kept = "area_damage left 2 mobs near the landing spot that are named, leashed, in a boat or minecart,"
            + " converting or kept from despawning.";
        String friend = "1 friend near the landing spot was spared.";
        String behind = "1 entity near the landing spot was behind a block, so area_damage did not reach it.";

        assertThat(shoot("boom", struck)).containsExactly("explosion", "damage open", "damage Bob", "damage far",
            "hit struck 11.0", kept, friend, behind);
        assertThat(shoot("lightning", struck)).containsExactly("lightning", "damage open", "damage Bob",
            "hit struck 11.0", kept, friend, behind);
    }

    @Test
    void anArrowInAnArmorStandHurtsNothing() throws Exception {
        load();
        ArmorStand stand = at(mob(ArmorStand.class, "stand"), 0);
        at(mob(Mannequin.class, "mannequin"), 0.5);
        at(mock(ItemFrame.class), 0.5);
        at(mob(Villager.class, "librarian"), 1);

        assertThat(shoot("boom", stand)).containsExactly("explosion", "The entity struck is not one area_damage"
            + " reaches with foes: hostile, so it took no area damage.", "No entity within 3 blocks of the landing"
            + " spot was reached besides the one struck.");
    }

    /**
     * Runs the shipped MultiArrow at level 3 for the arrow Steve's shot began with, an arrow with MultiArrow III of
     * the catalog, and gives the extra arrows it made.
     */
    private List<AbstractArrow> loose(Arrow arrow) {
        TriggerBinding binding = catalog.enchantments().find("multiarrow").orElseThrow().triggers().getFirst();
        assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_LAUNCH);
        assertThat(binding.options().get(BuiltInTriggers.PER_LAUNCH)).isEqualTo("shot");
        when(arrow.getVelocity()).thenReturn(new Vector(0, 0, 3));
        TestShots.write(arrow, StoredEnchant.of(ItemState.EMPTY.with("multiarrow", 3), catalog.enchantments()),
            new Shot(arrow.getUniqueId(), arrow.getUniqueId(), false, false, "minecraft:bow"), EquipmentSlot.HAND);
        Activation activation = TestActivations.open(new Activation(BuiltInTriggers.PROJECTILE_LAUNCH, steve,
            "multiarrow", 3, Slot.MAIN_HAND).set(Keys.PROJECTILE, arrow), new Budget(16, 64));
        for (TypeUse use : binding.effects()) {
            types.effects().find(use.type()).orElseThrow().apply(activation, use.options());
        }
        assertThat(TestActivations.notes(activation)).isEmpty();
        return volleys.extras();
    }

    /** An arrow of Steve's with its own id and an empty persistent data container. */
    private Arrow anArrow(String name) {
        Arrow arrow = mock(Arrow.class);
        when(arrow.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
        when(arrow.getShooter()).thenReturn(steve);
        when(arrow.getPersistentDataContainer()).thenReturn(new CopiedData());
        return arrow;
    }

    /** The hit handlers of the trigger listener, which remove extra arrows through {@code scheduler}. */
    private TriggerListener listener(Scheduler scheduler) {
        return new TriggerListener(mock(Pipeline.class), mock(EquipmentReader.class), catalog::enchantments,
            scheduler, (player, block) -> null, mock(BukkitDrops.class), new Extras(relations, entity -> true), stats);
    }

    @Test
    void multiArrowsExtrasFlyThroughADisplayRoomAVillageAndPetsAndStrikeOnlyFoes() throws Exception {
        load();
        List<AbstractArrow> extras = loose(anArrow("aimed"));
        assertThat(extras).hasSize(3).allMatch(TestShots::made);
        Wolf pet = mob(Wolf.class, "pet");
        UUID owner = steve.getUniqueId();
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        Husk named = mob(Husk.class, "named");
        when(named.customName()).thenReturn(Component.text("Bob"));
        List<Entity> passed = List.of(mock(ItemFrame.class), mock(Painting.class), mock(LeashHitch.class),
            mock(EnderCrystal.class), mock(Boat.class), mock(Minecart.class), mob(ArmorStand.class, "stand"),
            mob(Mannequin.class, "mannequin"), mob(Villager.class, "farmer"), mob(Cow.class, "cow"),
            mob(IronGolem.class, "golem"), pet, named, alex, steve);
        List<Entity> struck = List.of(mob(Zombie.class, "zombie"), mob(Player.class, "Bob"));
        TriggerListener listener = listener(mock(Scheduler.class));

        for (AbstractArrow extra : extras) {
            for (Entity entity : passed) {
                ProjectileHitEvent hit = new ProjectileHitEvent(extra, entity, null, null);
                listener.onExtraHit(hit);
                assertThat(hit.isCancelled()).as(entity.toString()).isTrue();
            }
            for (Entity entity : struck) {
                ProjectileHitEvent hit = new ProjectileHitEvent(extra, entity, null, null);
                listener.onExtraHit(hit);
                assertThat(hit.isCancelled()).as(entity.toString()).isFalse();
            }
        }
        assertThat(stats.lines().getFirst().value()).isEqualTo("3 of 3 launched, 0 cancelled by a plugin, 0 refused"
            + " on a trident, 45 passed through an entity, 0 block hits cancelled, 0 removed after landing");
    }

    @Test
    void multiArrowsExtrasChangeNoBlockAndVanishOnceTheyStickWhileTheAimedArrowHitsAsAnyArrow() throws Exception {
        load();
        Arrow aimed = anArrow("aimed");
        AbstractArrow extra = loose(aimed).getFirst();
        Scheduler scheduler = mock(Scheduler.class);
        TriggerListener listener = listener(scheduler);
        List<Material> builds = List.of(Material.TNT, Material.TARGET, Material.BELL, Material.STONE_BUTTON,
            Material.OAK_PRESSURE_PLATE, Material.CAMPFIRE, Material.CANDLE, Material.DECORATED_POT,
            Material.CHORUS_FLOWER, Material.BIG_DRIPLEAF);

        for (Material type : builds) {
            Block block = mock(Block.class);
            when(block.getType()).thenReturn(type);
            ProjectileHitEvent stuck = new ProjectileHitEvent(extra, null, block, BlockFace.UP);
            ProjectileHitEvent landed = new ProjectileHitEvent(aimed, null, block, BlockFace.UP);
            for (ProjectileHitEvent hit : List.of(stuck, landed)) {
                listener.onExtraHit(hit);
                listener.onProjectileHitOutcome(hit);
            }
            assertThat(stuck.isCancelled()).as(type.name()).isTrue();
            assertThat(landed.isCancelled()).as(type.name()).isFalse();
        }

        verify(scheduler, times(builds.size())).delayedEntity(eq(extra), any(), any(), eq(Duration.ofMillis(50)));
        verify(scheduler, never()).delayedEntity(eq(aimed), any(), any(), any());
        assertThat(stats.lines().getFirst().value()).endsWith("0 passed through an entity, 10 block hits cancelled,"
            + " 10 removed after landing");
    }
}
