package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import java.util.function.Consumer;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Camel;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LeashHitch;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Piglin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.TextDisplay;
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
import so.alaz.glintwork.drop.DeathStats;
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
import so.alaz.glintwork.engine.ProjectileLines;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.Shot;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.glintwork.engine.bukkit.BukkitDeaths;
import so.alaz.glintwork.engine.bukkit.CopiedData;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.engine.bukkit.Extras;
import so.alaz.glintwork.engine.bukkit.FriendTrace;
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
    /** The blocks around the spots where Sticky-Shot's arrows land. */
    private final FakeWebs webs = new FakeWebs();
    private WebLedger ledger;
    private Catalog catalog;

    /**
     * The jar's {@code groups.yml}, {@code categories.yml} and index, and of its enchantment files only Boom's,
     * Lightning's, MultiArrow's, Sticky-Shot's and Doctor's.
     */
    private static InputStream projectiles(String name) {
        return name.startsWith("enchantments/") && !Set.of("enchantments/index.txt", "enchantments/boom.yml",
            "enchantments/lightning.yml", "enchantments/multiarrow.yml", "enchantments/sticky_shot.yml",
            "enchantments/doctor.yml").contains(name)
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
                case "heal" -> {
                    calls.add("heal " + ((LivingEntity) arguments[0]).getName() + " " + arguments[1]);
                    yield arguments[1];
                }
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
                case "placeBlock" -> webs.place((LivingEntity) arguments[0], (Block) arguments[1],
                    (BlockData) arguments[2], (Protection.Use) arguments[3]);
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        BuiltInEffects.register(types, host, names, protection, relations, stats);
        ledger = webs.ledger(stats);
        ProjectileEffects.register(types, new ProjectileEffects.Context(volleys, protection, webs, ledger, stats));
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
        return shoot(id, steve, struck);
    }

    /** As {@link #shoot(String, LivingEntity)}, for an arrow {@code shooter} shot. */
    private List<String> shoot(String id, LivingEntity shooter, LivingEntity struck) {
        TriggerBinding binding = catalog.enchantments().find(id).orElseThrow().triggers().getFirst();
        assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_HIT);
        assertThat(binding.options().get(BuiltInTriggers.PER_HIT)).isEqualTo("shot");
        Activation activation = TestActivations.open(new Activation(BuiltInTriggers.PROJECTILE_HIT, shooter, id, 1,
            null).set(Keys.PLACE, landing.clone()).set(Keys.VICTIM, struck), new Budget(16, 64));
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

    /**
     * Runs the effects of the shipped Sticky-Shot at level 1 for an arrow Steve shot, as the hit of the aimed arrow
     * of a shot, with {@code seed} naming where it struck; returns the places asked for and then the notes.
     */
    private List<String> stick(Consumer<Activation> seed) {
        TriggerBinding binding = catalog.enchantments().find("sticky_shot").orElseThrow().triggers().getFirst();
        assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_HIT);
        assertThat(binding.options().get(BuiltInTriggers.PER_HIT)).isEqualTo("shot");
        Activation activation = new Activation(BuiltInTriggers.PROJECTILE_HIT, steve, "sticky_shot", 1, null);
        seed.accept(activation);
        TestActivations.open(activation, new Budget(16, 64));
        webs.places.clear();
        for (TypeUse use : binding.effects()) {
            types.effects().find(use.type()).orElseThrow().apply(activation, use.options());
        }
        List<String> lines = new ArrayList<>(webs.places());
        lines.addAll(TestActivations.notes(activation));
        return lines;
    }

    /** Sticky-Shot for an arrow that landed on the {@code face} of the block at {@code hit}. */
    private List<String> land(Pos hit, BlockFace face) {
        return stick(activation -> activation.set(Keys.PLACE, webs.feet(hit)).set(Keys.BLOCK, webs.block(hit))
            .set(Keys.FACE, face));
    }

    /** Sticky-Shot for an arrow that struck a zombie standing at {@code feet}. */
    private List<String> strike(Pos feet) {
        Zombie zombie = mob(Zombie.class, "zombie");
        when(zombie.getLocation()).thenReturn(webs.feet(feet));
        return stick(activation -> activation.set(Keys.PLACE, webs.feet(feet)).set(Keys.VICTIM, zombie));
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
    @SuppressWarnings("deprecation")
    void boomAndLightningLeaveKeptMobsTheShootersMountAndOtherPlayersPetsUnlessTheyAttackTheShooter()
        throws Exception {
        load();
        Zombie struck = at(mob(Zombie.class, "struck"), 0);
        Camel camel = at(mob(Camel.class, "camel"), 0.5);
        Player sam = at(mob(Player.class, "Sam"), 0.5);
        at(steve, 0.5);
        when(camel.getPassengers()).thenReturn(List.of(steve, sam));
        when(steve.getVehicle()).thenReturn(camel);
        when(sam.getVehicle()).thenReturn(camel);
        Zombie leashed = at(mob(Zombie.class, "leashed"), 1);
        when(leashed.isLeashed()).thenReturn(true);
        Zombie sailor = at(mob(Zombie.class, "sailor"), 1);
        when(sailor.getVehicle()).thenReturn(mock(Boat.class));
        Zombie miner = at(mob(Zombie.class, "miner"), 1);
        when(miner.getVehicle()).thenReturn(mock(Minecart.class));
        Villager passenger = at(mob(Villager.class, "passenger"), 1);
        when(passenger.getVehicle()).thenReturn(mock(Minecart.class));
        Piglin trader = at(mob(Piglin.class, "trader"), 1);
        when(trader.getRemoveWhenFarAway()).thenReturn(false);
        Wolf stray = at(mob(Wolf.class, "Bob's wolf"), 1);
        UUID bob = UUID.nameUUIDFromBytes("Bob".getBytes(StandardCharsets.UTF_8));
        when(stray.getOwnerUniqueId()).thenReturn(bob);
        Husk guard = at(mob(Husk.class, "guard"), 1.2);
        when(guard.customName()).thenReturn(Component.text("Guard"));
        when(guard.getTarget()).thenReturn(steve);
        at(mob(Zombie.class, "open"), 1.5);
        for (Class<? extends Entity> type : List.of(BlockDisplay.class, ItemDisplay.class, TextDisplay.class,
            Interaction.class, LeashHitch.class)) {
            at(mock(type), 0.5);
        }
        String kept = "area_damage left 4 mobs near the landing spot that are named, leashed, in a boat or minecart,"
            + " converting or kept from despawning.";

        assertThat(shoot("boom", struck)).containsExactly("explosion", "damage guard", "damage open",
            "hit struck 11.0", kept);
        assertThat(shoot("lightning", struck)).containsExactly("lightning", "damage guard", "damage open",
            "hit struck 11.0", kept);
    }

    @Test
    void aBoomInAMobFarmHurtsAtMostTheTargetsOfTheBudget() throws Exception {
        load();
        Zombie struck = at(mob(Zombie.class, "struck"), 0);
        for (int index = 0; index < 20; index++) {
            at(mob(Zombie.class, "zombie " + index), 1 + index * 0.05);
        }

        List<String> lines = shoot("boom", struck);

        assertThat(lines).hasSize(18).startsWith("explosion").endsWith("hit struck 11.0");
        assertThat(lines.subList(1, 17)).allMatch(line -> line.startsWith("damage zombie "));
        assertThat(lines).doesNotContain("damage zombie 16", "damage zombie 19");
    }

    @Test
    void aSkeletonsBoomHurtsOnlyPlayersAndMobsAttackingItNeverOtherMonsters() throws Exception {
        load();
        Skeleton skeleton = mob(Skeleton.class, "skeleton");
        Zombie struck = at(mob(Zombie.class, "struck"), 0);
        at(mob(Zombie.class, "zombie"), 1);
        at(mob(Creeper.class, "creeper"), 1);
        at(mob(Cow.class, "cow"), 1);
        at(mob(Villager.class, "farmer"), 1);
        IronGolem golem = at(mob(IronGolem.class, "golem"), 1.2);
        when(golem.getTarget()).thenReturn(skeleton);
        at(mob(Player.class, "Bob"), 1.5);

        assertThat(shoot("boom", skeleton, struck)).containsExactly("explosion", "damage golem", "damage Bob",
            "The entity struck is not one area_damage reaches with foes: hostile, so it took no area damage.");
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
        Pipeline pipeline = mock(Pipeline.class);
        return new TriggerListener(pipeline, mock(EquipmentReader.class), catalog::enchantments,
            scheduler, (player, block) -> null, mock(BukkitDrops.class),
            new Extras(relations, entity -> true, id -> null), stats,
            new FriendTrace(pipeline, relations, scheduler, catalog::enchantments, stats),
            new BukkitDeaths(), new DeathStats(), id -> false);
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
        assertThat(ProjectileLines.value(stats, "Extra arrows")).isEqualTo("3 of 3 launched, 0 cancelled by a"
            + " plugin, 0 refused on a trident, 45 passed through an entity, 0 block hits cancelled, 0 removed after"
            + " landing");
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
        assertThat(ProjectileLines.value(stats, "Extra arrows")).endsWith("0 passed through an entity, 10 block"
            + " hits cancelled, 10 removed after landing");
    }

    @Test
    void stickyShotWebsGoIntoALawnAndSnowAndComeBackAsTheyWere() throws Exception {
        load();
        webs.fill(new Pos(0, 63, 0), new Pos(12, 63, 4), "grass_block");
        webs.set(new Pos(2, 64, 2), "short_grass").set(new Pos(4, 64, 2), "fern").snow(new Pos(6, 64, 2), 1)
            .snow(new Pos(8, 64, 2), 3).set(new Pos(10, 64, 2), "poppy").set(new Pos(12, 64, 2), "tall_grass");
        String placed = " against ";

        assertThat(land(new Pos(2, 63, 2), BlockFace.UP)).containsExactly(
            "place cobweb at 2 64 2 against 2 63 2 from HAND with the cobweb");
        assertThat(land(new Pos(4, 63, 2), BlockFace.UP)).singleElement().asString().contains(placed);
        assertThat(land(new Pos(6, 63, 2), BlockFace.UP)).singleElement().asString().contains(placed);
        assertThat(strike(new Pos(1, 64, 1))).containsExactly(
            "place cobweb at 1 64 1 against 1 63 1 from HAND with the cobweb");
        assertThat(land(new Pos(8, 63, 2), BlockFace.UP))
            .containsExactly("No web was placed: the spot holds snow of 3 layers, which a web never replaces.");
        assertThat(land(new Pos(10, 63, 2), BlockFace.UP))
            .containsExactly("No web was placed: the spot holds poppy, which a web never replaces.");
        assertThat(land(new Pos(12, 63, 2), BlockFace.UP))
            .containsExactly("No web was placed: the spot holds tall_grass, which a web never replaces.");
        assertThat(ledger.waiting()).isEqualTo(4);

        webs.pass(Duration.ofSeconds(5));

        assertThat(webs.type(new Pos(2, 64, 2))).isEqualTo("short_grass");
        assertThat(webs.type(new Pos(4, 64, 2))).isEqualTo("fern");
        assertThat(webs.type(new Pos(6, 64, 2))).isEqualTo("snow");
        assertThat(webs.layers(new Pos(6, 64, 2))).isEqualTo(1);
        assertThat(webs.type(new Pos(1, 64, 1))).isEqualTo("air");
        assertThat(webs.layers(new Pos(8, 64, 2))).isEqualTo(3);
        assertThat(webs.chunks).isEmpty();
        assertThat(ledger.waiting()).isZero();
    }

    @Test
    void stickyShotKeepsOffChorusTreesAndTheHeadOfABuddedPiston() throws Exception {
        load();
        webs.fill(new Pos(0, 63, 0), new Pos(24, 63, 4), "stone");
        webs.set(new Pos(2, 63, 2), "end_stone").fill(new Pos(2, 64, 2), new Pos(2, 65, 2), "chorus_plant")
            .set(new Pos(3, 65, 2), "chorus_plant").set(new Pos(4, 65, 2), "chorus_flower");
        webs.facing(new Pos(20, 64, 2), "sticky_piston", BlockFace.EAST).facing(new Pos(21, 64, 2), "piston_head",
            BlockFace.EAST);

        assertThat(land(new Pos(2, 65, 2), BlockFace.UP))
            .containsExactly("No web was placed: a chorus_plant beside the spot could break.");
        assertThat(land(new Pos(2, 64, 2), BlockFace.EAST))
            .containsExactly("No web was placed: a chorus_plant beside the spot could break.");
        assertThat(land(new Pos(4, 63, 2), BlockFace.UP))
            .containsExactly("No web was placed: a chorus_flower beside the spot could break.");
        assertThat(land(new Pos(7, 63, 2), BlockFace.UP)).containsExactly(
            "place cobweb at 7 64 2 against 7 63 2 from HAND with the cobweb");
        assertThat(land(new Pos(22, 63, 2), BlockFace.UP))
            .containsExactly("No web was placed: a piston_head beside the spot could fire.");
        assertThat(land(new Pos(21, 64, 2), BlockFace.UP))
            .containsExactly("No web was placed: a piston_head beside the spot could fire.");
        assertThat(land(new Pos(22, 63, 3), BlockFace.UP)).containsExactly(
            "place cobweb at 22 64 3 against 22 63 3 from HAND with the cobweb");
        assertThat(webs.type(new Pos(2, 66, 2))).isEqualTo("air");
        assertThat(ledger.waiting()).isEqualTo(2);
    }

    @Test
    void stickyShotKeepsOffFarmsPathsCactusFarmsAndRedstone() throws Exception {
        load();
        webs.fill(new Pos(0, 63, 0), new Pos(40, 63, 10), "grass_block");
        webs.fill(new Pos(0, 63, 0), new Pos(4, 63, 4), "farmland");
        webs.set(new Pos(1, 64, 1), "wheat");
        webs.fill(new Pos(6, 63, 0), new Pos(6, 63, 10), "dirt_path");
        webs.set(new Pos(10, 63, 5), "sand").set(new Pos(10, 64, 5), "cactus").set(new Pos(10, 65, 5), "cactus");
        webs.facing(new Pos(14, 64, 5), "observer", BlockFace.WEST).set(new Pos(14, 64, 6), "redstone_wire");
        webs.facing(new Pos(18, 64, 5), "observer", BlockFace.EAST);
        webs.facing(new Pos(22, 64, 5), "piston", BlockFace.UP).facing(new Pos(26, 64, 5), "sticky_piston",
            BlockFace.NORTH).facing(new Pos(30, 64, 5), "dispenser", BlockFace.EAST)
            .facing(new Pos(34, 65, 5), "dropper", BlockFace.DOWN);
        webs.set(new Pos(38, 64, 4), "cactus").set(new Pos(38, 63, 4), "sand");

        assertThat(land(new Pos(1, 63, 1), BlockFace.UP))
            .containsExactly("No web was placed: the spot holds wheat, which a web never replaces.");
        assertThat(land(new Pos(2, 63, 2), BlockFace.UP))
            .containsExactly("No web was placed: the block below is farmland, which turns to dirt under a web.");
        assertThat(strike(new Pos(3, 64, 3)))
            .containsExactly("No web was placed: the block below is farmland, which turns to dirt under a web.");
        assertThat(land(new Pos(6, 63, 4), BlockFace.UP))
            .containsExactly("No web was placed: the block below is dirt_path, which turns to dirt under a web.");
        assertThat(land(new Pos(10, 64, 5), BlockFace.WEST))
            .containsExactly("No web was placed: a cactus beside the spot would break.");
        assertThat(land(new Pos(13, 63, 5), BlockFace.UP))
            .containsExactly("No web was placed: an observer watches the spot.");
        assertThat(land(new Pos(17, 63, 5), BlockFace.UP)).singleElement().asString().startsWith("place cobweb");
        assertThat(land(new Pos(22, 63, 4), BlockFace.UP))
            .containsExactly("No web was placed: a piston beside the spot could fire.");
        assertThat(land(new Pos(26, 64, 5), BlockFace.SOUTH))
            .containsExactly("No web was placed: a sticky_piston beside the spot could fire.");
        assertThat(land(new Pos(31, 63, 5), BlockFace.UP))
            .containsExactly("No web was placed: a dispenser beside the spot could fire.");
        assertThat(land(new Pos(34, 63, 5), BlockFace.UP))
            .containsExactly("No web was placed: a dropper beside the spot could fire.");
        assertThat(land(new Pos(37, 63, 5), BlockFace.UP)).singleElement().asString().startsWith("place cobweb");
        assertThat(ledger.waiting()).isEqualTo(2);
    }

    @Test
    void stickyShotStaysOutOfFluidsLightsDoorsTorchesFlowersAndTheSkyAndSitsOnACarpet() throws Exception {
        load();
        webs.fill(new Pos(0, 63, 0), new Pos(24, 63, 4), "stone");
        List<String> builds = List.of("water", "lava", "light", "oak_door", "torch", "lantern", "dandelion",
            "white_carpet", "oak_sign", "rail");
        for (int index = 0; index < builds.size(); index++) {
            webs.set(new Pos(index * 2, 64, 2), builds.get(index));
        }
        webs.set(new Pos(1, 319, 1), "stone").set(new Pos(23, 64, 3), "white_carpet");

        for (int index = 0; index < builds.size(); index++) {
            assertThat(land(new Pos(index * 2, 63, 2), BlockFace.UP)).as(builds.get(index))
                .containsExactly("No web was placed: the spot holds " + builds.get(index)
                    + ", which a web never replaces.");
        }
        assertThat(land(new Pos(1, 319, 1), BlockFace.UP))
            .containsExactly("No web was placed: the spot is outside the build height.");
        assertThat(land(new Pos(23, 64, 3), BlockFace.UP)).containsExactly(
            "place cobweb at 23 65 3 against 23 64 3 from HAND with the cobweb");
        assertThat(builds).allSatisfy(type -> assertThat(webs.type(new Pos(builds.indexOf(type) * 2, 64, 2)))
            .isEqualTo(type));
        assertThat(ledger.waiting()).isEqualTo(1);
    }

    @Test
    void stickyShotPlacesNoWebWhereTheShooterMayNotBuild() throws Exception {
        load();
        webs.fill(new Pos(0, 63, 0), new Pos(4, 63, 4), "grass_block");
        webs.refusals.put(new Pos(2, 64, 2), "WorldGuard denies building here");

        assertThat(land(new Pos(2, 63, 2), BlockFace.UP)).containsExactly(
            "place cobweb at 2 64 2 against 2 63 2 from HAND with the cobweb",
            "Protection stopped cobweb at the landing spot: WorldGuard denies building here.");
        assertThat(webs.type(new Pos(2, 64, 2))).isEqualTo("air");
        assertThat(ledger.waiting()).isZero();
    }

    /**
     * Runs the effects of the shipped Doctor at {@code level} for an arrow Steve shot that reached {@code friend}, as
     * the trace or a hit reports a friend; returns the calls and then the notes.
     */
    private List<String> reach(int level, LivingEntity friend) {
        TriggerBinding binding = catalog.enchantments().find("doctor").orElseThrow().triggers().getFirst();
        assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_FRIEND);
        assertThat(binding.options().get(BuiltInTriggers.PER_FRIEND)).isEqualTo("hit");
        assertThat(binding.chance().at(level)).isEqualTo(100.0);
        assertThat(binding.conditions()).isEmpty();
        Activation activation = TestActivations.open(new Activation(BuiltInTriggers.PROJECTILE_FRIEND, steve, "doctor",
            level, null).set(Keys.PLACE, landing.clone()).set(Keys.VICTIM, friend), new Budget(16, 64));
        calls.clear();
        for (TypeUse use : binding.effects()) {
            types.effects().find(use.type()).orElseThrow().apply(activation, use.options());
        }
        List<String> lines = new ArrayList<>(calls);
        lines.addAll(TestActivations.notes(activation));
        return lines;
    }

    @Test
    void doctorHealsOnlyTheFriendItReachedInADisplayRoom() throws Exception {
        load();
        at(alex, 0);
        List<Object> room = new ArrayList<>(List.of(at(mob(ArmorStand.class, "stand"), 0.5),
            at(mob(Mannequin.class, "mannequin"), 0.5), at(mob(Villager.class, "librarian"), 1),
            at(mob(Zombie.class, "zombie"), 1), at(mob(Player.class, "Bob"), 1.5)));
        for (Class<? extends Entity> type : List.of(ItemFrame.class, Painting.class, EnderCrystal.class, Item.class,
            ExperienceOrb.class, Boat.class, Minecart.class)) {
            room.add(at(mock(type), 0.5));
        }
        Wolf pet = at(mob(Wolf.class, "pet"), 1);
        UUID owner = steve.getUniqueId();
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        room.add(pet);

        assertThat(reach(1, alex)).containsExactly("heal Alex 2.0");
        assertThat(reach(2, alex)).containsExactly("heal Alex 3.0");
        assertThat(reach(3, alex)).containsExactly("heal Alex 4.0");
        verifyNoInteractions(room.toArray());
    }
}
