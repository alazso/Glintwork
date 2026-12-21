package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Camel;
import org.bukkit.entity.Cow;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.GlowItemFrame;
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
import org.bukkit.entity.Pig;
import org.bukkit.entity.Piglin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.util.BoundingBox;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInConditions;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInTargets;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DamageBox;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Nearby;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.TestActivations;

/**
 * The shipped combat enchantment files and {@code groups.yml}, loaded through the catalog, against player builds
 * around a fight.
 */
class CombatCatalogTest {

    @TempDir
    Path folder;

    private final EngineTypes types = EngineTypes.empty();
    /** What the host and protection did, in order. */
    private final List<String> calls = new ArrayList<>();
    /** The entities of the world around the fight, living or not. */
    private final List<Entity> around = new ArrayList<>();
    /** The entities a block hides from every place. */
    private final Set<LivingEntity> walled = new HashSet<>();
    /** Where the fight is: the entity Steve hits, or the entity that hits Steve, stands here. */
    private final Location spot = new Location(null, 0.5, 64, 0.5);
    private final Player steve = mob(Player.class, "Steve");
    private final Player alex = mob(Player.class, "Alex");
    private final Relations relations = (actor, other) -> other == alex ? Relations.Relation.FRIENDLY
        : Relations.Relation.NEUTRAL;
    private final RageStore rages = new RageStore(() -> 0L);
    private Catalog catalog;

    /** The jar's {@code groups.yml}, {@code categories.yml} and index, and of its enchantment files only these. */
    private static InputStream combat(String name) {
        return name.startsWith("enchantments/") && !Set.of("enchantments/index.txt", "enchantments/battlecry.yml",
            "enchantments/paralyze.yml", "enchantments/rage.yml", "enchantments/selfdestruct.yml",
            "enchantments/stormcaller.yml").contains(name) ? null
            : CombatCatalogTest.class.getResourceAsStream("/" + name);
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

    /** {@code entity}, standing {@code distance} blocks east of the spot of the fight, added to the world. */
    private <T extends Entity> T at(T entity, double distance) {
        when(entity.getBoundingBox()).thenReturn(new BoundingBox(spot.getX() + distance, 64, 0.2,
            spot.getX() + distance + 0.6, 65.8, 0.8));
        around.add(entity);
        return entity;
    }

    /** The middle of the bounding box of {@code entity}, as the server gives it. */
    private static Location middle(Entity entity) {
        return entity.getBoundingBox().getCenter().toLocation(null);
    }

    /** The name of the living entity whose middle {@code place} is, or the place itself. */
    private String named(Location place) {
        return around.stream().filter(entity -> entity instanceof LivingEntity && middle(entity).equals(place))
            .map(Entity::getName).findFirst().orElse(place.toString());
    }

    private void load() throws Exception {
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        Names names = new Names(() -> List.of("slowness", "mining_fatigue"), () -> List.of("player"), List::of,
            List::of,
            () -> List.of("entity_attack", "entity_sweep_attack", "projectile"),
            () -> Vocabulary.parsing().map(Vocabulary::groups).orElse(Set.of()),
            () -> Vocabulary.parsing().map(Vocabulary::blockGroups).orElse(Set.of()));
        Host host = (Host) Proxy.newProxyInstance(CombatCatalogTest.class.getClassLoader(),
            new Class<?>[] {Host.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "owned" -> true;
                case "spectating", "hidden", "vanished", "beneficial" -> false;
                case "standing" -> Nearby.standing((LivingEntity) arguments[0], (LivingEntity) arguments[1]);
                case "near" -> Nearby.within(arguments[0] instanceof Location place ? place
                    : middle((Entity) arguments[0]), (Double) arguments[1], around, entity -> true);
                case "middle" -> middle((Entity) arguments[0]);
                case "clear" -> !walled.contains(arguments[1]);
                case "potion" -> calls.add("potion " + ((LivingEntity) arguments[0]).getName() + " " + arguments[1]
                    + " " + arguments[2] + " " + arguments[3]);
                case "lightning" -> calls.add("lightning at " + (arguments[0] instanceof Location place
                    ? named(place) : ((LivingEntity) arguments[0]).getName()));
                case "explosion" -> calls.add("explosion at " + named((Location) arguments[0]));
                case "knock" -> calls.add("knock " + ((LivingEntity) arguments[0]).getName() + " from "
                    + ((LivingEntity) arguments[1]).getName() + " " + arguments[2] + " " + arguments[3]);
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        Protection protection = (Protection) Proxy.newProxyInstance(CombatCatalogTest.class.getClassLoader(),
            new Class<?>[] {Protection.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "damage" -> {
                    calls.add("damage " + ((LivingEntity) arguments[1]).getName() + (arguments.length > 3
                        && arguments[3] instanceof Location from ? " from " + named(from) : ""));
                    yield Protection.Decision.allow(Protection.Action.DAMAGE_ENTITY);
                }
                case "allows" -> {
                    Protection.Action action = (Protection.Action) arguments[0];
                    calls.add(action.name().toLowerCase(Locale.ROOT) + " " + ((LivingEntity) arguments[2]).getName());
                    yield Protection.Decision.allow(action);
                }
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        BuiltInEffects.register(types, host, names, protection, relations, new ProjectileStats());
        BuiltInConditions.register(types, host, names, relations);
        RageEffects.register(types, new RageEffects.Context(host, rages, new FakeRageView(), event -> true));
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        catalog = Catalog.load(folder, CombatCatalogTest::combat, types, new TestMaterials(), logger);
    }

    /** The only binding of the shipped {@code id}, which answers {@code trigger}. */
    private TriggerBinding binding(String id, String trigger) {
        TriggerBinding binding = catalog.enchantments().find(id).orElseThrow().triggers().getFirst();
        assertThat(catalog.enchantments().find(id).orElseThrow().triggers()).hasSize(1);
        assertThat(binding.trigger()).isEqualTo(trigger);
        assertThat(binding.onGenerated()).isFalse();
        return binding;
    }

    /**
     * Tests the conditions of {@code binding}, which must hold, and runs its effects for {@code activation} with a
     * budget of 16 targets; returns the calls, then {@code hit <hurt> <damage>} when an effect changed {@code hit},
     * the damage {@code hurt} takes, and then the notes. A trigger that carries no damage passes no {@code hit}.
     */
    private List<String> run(TriggerBinding binding, Activation activation, LivingEntity hurt,
                             @Nullable DamageBox hit) {
        TestActivations.open(activation, new Budget(16, 64));
        calls.clear();
        for (TypeUse use : binding.conditions()) {
            assertThat(types.conditions().find(use.type()).orElseThrow().test(activation, use.options()))
                .as(use.type()).isTrue();
        }
        for (TypeUse use : binding.effects()) {
            types.effects().find(use.type()).orElseThrow().apply(activation, use.options());
        }
        List<String> lines = new ArrayList<>(calls);
        if (hit != null && hit.changed()) {
            lines.add("hit " + hurt.getName() + " " + hit.result());
        }
        lines.addAll(TestActivations.notes(activation));
        return lines;
    }

    /**
     * Runs the shipped Paralyze at level 1 for a sword hit of Steve's on {@code struck} whose damage is 6, seeded as
     * the listener seeds {@code melee_hit}.
     */
    private List<String> paralyze(LivingEntity struck) {
        DamageBox hit = new DamageBox(6);
        return run(binding("paralyze", BuiltInTriggers.MELEE_HIT), new Activation(BuiltInTriggers.MELEE_HIT, steve,
            "paralyze", 1, Slot.MAIN_HAND).set(Keys.VICTIM, struck).set(Keys.DAMAGE, hit)
            .set(Keys.CAUSE, "entity_attack").set(Keys.PLACE, middle(struck)), struck, hit);
    }

    /** Runs the shipped StormCaller at level 1 on Steve's chestplate for a melee hit of {@code attacker} of 6. */
    private List<String> stormCaller(LivingEntity attacker) {
        DamageBox hit = new DamageBox(6);
        return run(binding("stormcaller", "damage_taken"), new Activation("damage_taken", steve, "stormcaller", 1,
            Slot.CHEST).set(Keys.ATTACKER, attacker).set(Keys.DAMAGE, hit).set(Keys.CAUSE, "entity_attack"), steve,
            hit);
    }

    /**
     * Runs the shipped BattleCry at level 1 for an axe hit of Steve's on {@code struck} whose damage is 6, seeded as
     * the listener seeds {@code melee_hit}.
     */
    private List<String> battleCry(LivingEntity struck) {
        DamageBox hit = new DamageBox(6);
        return run(binding("battlecry", BuiltInTriggers.MELEE_HIT), new Activation(BuiltInTriggers.MELEE_HIT, steve,
            "battlecry", 1, Slot.MAIN_HAND).set(Keys.VICTIM, struck).set(Keys.DAMAGE, hit)
            .set(Keys.CAUSE, "entity_attack").set(Keys.PLACE, middle(struck)), struck, hit);
    }

    /**
     * Runs the shipped SelfDestruct at level 1 on Steve's chestplate for his death at the hand of {@code killer},
     * seeded as the listener seeds {@code death} for a killer on the thread of the death.
     */
    private List<String> selfDestruct(Player killer) {
        return run(binding("selfdestruct", BuiltInTriggers.DEATH), new Activation(BuiltInTriggers.DEATH, steve,
            "selfdestruct", 1, Slot.CHEST).set(Keys.ATTACKER, killer).set(Keys.ATTACKER_TYPE, "player"), steve, null);
    }

    /**
     * Runs the shipped Rage at level 1 for a sword hit of Steve's on {@code struck} whose damage is 7, as the listener
     * runs it for a hit that stands: the multiplier when the trigger fires and the build once the hit landed. Gives
     * the damage the hit landed with.
     */
    private double rage(LivingEntity struck) {
        TriggerBinding binding = binding("rage", BuiltInTriggers.MELEE_HIT);
        assertThat(binding.conditions()).isEmpty();
        DamageBox hit = new DamageBox(7);
        Activation activation = TestActivations.open(new Activation(BuiltInTriggers.MELEE_HIT, steve, "rage", 1,
            Slot.MAIN_HAND).set(Keys.VICTIM, struck).set(Keys.DAMAGE, hit).set(Keys.CAUSE, "entity_attack"),
            new Budget(16, 64));
        for (TypeUse use : binding.effects()) {
            types.effects().find(use.type()).orElseThrow().prepare(activation, use.options());
        }
        hit.settle(hit.result());
        for (TypeUse use : binding.effects()) {
            types.effects().find(use.type()).orElseThrow().apply(activation, use.options());
        }
        return hit.result();
    }

    /** The value of the line on rage labelled {@code label}. */
    private String rageLine(String label) {
        return rages.lines(() -> 0).stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow()
            .value();
    }

    @Test
    void paralyzeAndStormCallerHurtOnlyTheLivingFoesBesideADisplayRoomATradingHallAndAPen() throws Exception {
        load();
        Zombie zombie = at(mob(Zombie.class, "zombie"), 0);
        when(zombie.getTarget()).thenReturn(steve);
        at(steve, 0.4);
        at(mob(ArmorStand.class, "stand"), 0.5);
        at(mob(Mannequin.class, "mannequin"), 0.5);
        List<Entity> things = new ArrayList<>();
        for (Class<? extends Entity> type : List.of(ItemFrame.class, GlowItemFrame.class, Painting.class,
            EnderCrystal.class, Item.class, ExperienceOrb.class, Boat.class, Minecart.class)) {
            things.add(at(mock(type), 0.5));
        }
        at(mob(Villager.class, "farmer"), 1);
        at(mob(Villager.class, "librarian"), 1);
        at(mob(Cow.class, "cow"), 1);
        at(mob(Sheep.class, "sheep"), 1);
        at(mob(Pig.class, "pig"), 1);
        at(mob(IronGolem.class, "golem"), 1);
        at(alex, 1);
        walled.add(at(mob(Zombie.class, "walled"), 1.2));
        at(mob(Zombie.class, "open"), 1.5);
        at(mob(Player.class, "Bob"), 1.8);
        at(mob(Zombie.class, "far"), 2.5);

        assertThat(paralyze(zombie)).containsExactly("potion zombie slowness 0 60", "potion zombie mining_fatigue 0 60",
            "lightning at zombie", "damage open from zombie", "damage Bob from zombie", "hit zombie 11.0",
            "1 friend near the victim was spared.",
            "1 entity near the victim was behind a block, so area_damage did not reach it.");
        assertThat(stormCaller(zombie)).containsExactly("lightning at zombie", "damage zombie from Steve",
            "damage open from zombie", "damage Bob from zombie", "1 friend near the attacker was spared.",
            "1 entity near the attacker was behind a block, so area_damage did not reach it.");
        verifyNoInteractions(things.toArray());
    }

    @Test
    @SuppressWarnings("deprecation")
    void paralyzeAndStormCallerLeaveKeptMobsOwnPetsTheMountAndRiders() throws Exception {
        load();
        Husk leader = at(mob(Husk.class, "leader"), 0);
        when(leader.customName()).thenReturn(Component.text("Leader"));
        when(leader.getTarget()).thenReturn(steve);
        Camel camel = at(mob(Camel.class, "camel"), 0.5);
        Player sam = at(mob(Player.class, "Sam"), 0.6);
        at(steve, 0.7);
        when(camel.getPassengers()).thenReturn(List.of(steve, sam));
        when(steve.getVehicle()).thenReturn(camel);
        when(sam.getVehicle()).thenReturn(camel);
        Wolf pet = at(mob(Wolf.class, "pet"), 1);
        UUID owner = steve.getUniqueId();
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        Wolf stray = at(mob(Wolf.class, "Bob's wolf"), 1);
        UUID bob = UUID.nameUUIDFromBytes("Bob".getBytes(StandardCharsets.UTF_8));
        when(stray.getOwnerUniqueId()).thenReturn(bob);
        Zombie leashed = at(mob(Zombie.class, "leashed"), 1);
        when(leashed.isLeashed()).thenReturn(true);
        Zombie sailor = at(mob(Zombie.class, "sailor"), 1);
        when(sailor.getVehicle()).thenReturn(mock(Boat.class));
        Zombie miner = at(mob(Zombie.class, "miner"), 1);
        when(miner.getVehicle()).thenReturn(mock(Minecart.class));
        Villager passenger = at(mob(Villager.class, "passenger"), 1);
        when(passenger.getVehicle()).thenReturn(mock(Minecart.class));
        ZombieVillager patient = at(mob(ZombieVillager.class, "patient"), 1);
        when(patient.isConverting()).thenReturn(true);
        Piglin trader = at(mob(Piglin.class, "trader"), 1);
        when(trader.getRemoveWhenFarAway()).thenReturn(false);
        Husk guard = at(mob(Husk.class, "guard"), 1.2);
        when(guard.customName()).thenReturn(Component.text("Guard"));
        when(guard.getTarget()).thenReturn(steve);
        at(mob(Zombie.class, "open"), 1.5);
        for (Class<? extends Entity> type : List.of(BlockDisplay.class, ItemDisplay.class, TextDisplay.class,
            Interaction.class, LeashHitch.class)) {
            at(mock(type), 0.5);
        }

        assertThat(paralyze(leader)).containsExactly("potion leader slowness 0 60",
            "potion leader mining_fatigue 0 60", "lightning at leader", "damage guard from leader",
            "damage open from leader", "hit leader 11.0", "area_damage left 5 mobs near the victim that are named,"
                + " leashed, in a boat or minecart, converting or kept from despawning.");
        assertThat(stormCaller(leader)).containsExactly("lightning at leader", "damage leader from Steve",
            "damage guard from leader", "damage open from leader", "area_damage left 5 mobs near the attacker that"
                + " are named, leashed, in a boat or minecart, converting or kept from despawning.");
    }

    @Test
    void stormCallerInAMobFarmHurtsAtMostTheBudget() throws Exception {
        load();
        Zombie attacker = at(mob(Zombie.class, "attacker"), 0);
        when(attacker.getTarget()).thenReturn(steve);
        at(steve, 0.4);
        for (int index = 0; index < 20; index++) {
            at(mob(Zombie.class, "zombie " + index), 0.6 + index * 0.05);
        }

        List<String> lines = stormCaller(attacker);

        assertThat(lines).hasSize(17).startsWith("lightning at attacker", "damage attacker from Steve");
        assertThat(lines.subList(2, 17)).allMatch(line -> line.startsWith("damage zombie ")
            && line.endsWith(" from attacker"));
        assertThat(lines).contains("damage zombie 14 from attacker").doesNotContain("damage zombie 15 from attacker",
            "damage zombie 19 from attacker");
    }

    @Test
    void battleCryPushesOnlyHostileMobsAndPlayersBesideATradingHallAPenAndADisplayRoom() throws Exception {
        load();
        Zombie zombie = at(mob(Zombie.class, "zombie"), 0);
        at(steve, 0.4);
        at(mob(ArmorStand.class, "stand"), 0.5);
        at(mob(Mannequin.class, "mannequin"), 0.5);
        List<Entity> things = new ArrayList<>();
        for (Class<? extends Entity> type : List.of(ItemFrame.class, GlowItemFrame.class, Painting.class,
            EnderCrystal.class, Item.class, ExperienceOrb.class, Boat.class, Minecart.class)) {
            things.add(at(mock(type), 0.5));
        }
        at(mob(Villager.class, "farmer"), 1);
        at(mob(Villager.class, "librarian"), 1.5);
        at(mob(Cow.class, "cow"), 1);
        at(mob(Sheep.class, "sheep"), 2);
        at(mob(Pig.class, "pig"), 2);
        at(mob(IronGolem.class, "golem"), 1);
        at(alex, 1);
        walled.add(at(mob(Zombie.class, "walled"), 1.2));
        at(mob(Zombie.class, "open"), 1.5);
        at(mob(Player.class, "Bob"), 2.5);
        at(mob(Zombie.class, "far"), 4);

        assertThat(battleCry(zombie)).containsExactly("knock zombie from Steve 0.7 0.4", "move_entity open",
            "knock open from Steve 0.7 0.4", "move_entity Bob", "knock Bob from Steve 0.7 0.4",
            "1 friend near the holder was spared.",
            "1 entity near the holder was behind a block, so area_push did not reach it.");
        verifyNoInteractions(things.toArray());
    }

    @Test
    @SuppressWarnings("deprecation")
    void battleCryLeavesMinecartAndBoatRidersNamedAndLeashedMobs() throws Exception {
        load();
        Husk leader = at(mob(Husk.class, "leader"), 0);
        when(leader.customName()).thenReturn(Component.text("Leader"));
        Camel camel = at(mob(Camel.class, "camel"), 0.5);
        Player sam = at(mob(Player.class, "Sam"), 0.6);
        at(steve, 0.7);
        when(camel.getPassengers()).thenReturn(List.of(steve, sam));
        when(steve.getVehicle()).thenReturn(camel);
        when(sam.getVehicle()).thenReturn(camel);
        Wolf pet = at(mob(Wolf.class, "pet"), 1);
        UUID owner = steve.getUniqueId();
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        Wolf stray = at(mob(Wolf.class, "Bob's wolf"), 1);
        UUID bob = UUID.nameUUIDFromBytes("Bob".getBytes(StandardCharsets.UTF_8));
        when(stray.getOwnerUniqueId()).thenReturn(bob);
        Zombie named = at(mob(Zombie.class, "named"), 1);
        when(named.customName()).thenReturn(Component.text("Bert"));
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
        Husk guard = at(mob(Husk.class, "guard"), 1.2);
        when(guard.customName()).thenReturn(Component.text("Guard"));
        when(guard.getTarget()).thenReturn(steve);
        at(mob(Zombie.class, "open"), 1.5);

        assertThat(battleCry(leader)).containsExactly("knock leader from Steve 0.7 0.4", "move_entity guard",
            "knock guard from Steve 0.7 0.4", "move_entity open", "knock open from Steve 0.7 0.4", "area_push left"
                + " 5 mobs near the holder that are named, leashed, in a boat or minecart, converting or kept from"
                + " despawning.");
    }

    @Test
    void battleCryInAMobFarmPushesAtMostTheBudget() throws Exception {
        load();
        Zombie struck = at(mob(Zombie.class, "struck"), 0);
        at(steve, 0.4);
        for (int index = 0; index < 20; index++) {
            at(mob(Zombie.class, "zombie " + index), 0.6 + index * 0.05);
        }

        List<String> lines = battleCry(struck);

        assertThat(lines).hasSize(33).startsWith("knock struck from Steve 0.7 0.4");
        assertThat(lines.subList(1, 33)).allMatch(line -> line.startsWith("move_entity zombie ")
            || line.startsWith("knock zombie ") && line.endsWith(" from Steve 0.7 0.4"));
        assertThat(lines).contains("knock zombie 15 from Steve 0.7 0.4").doesNotContain("move_entity zombie 16",
            "knock zombie 16 from Steve 0.7 0.4", "knock zombie 19 from Steve 0.7 0.4");
    }

    @Test
    @SuppressWarnings("deprecation")
    void selfDestructHurtsOnlyTheFreeZombieAndTheKillerInADisplayRoomAndATradingHall() throws Exception {
        load();
        at(steve, 0);
        at(mob(ArmorStand.class, "stand"), 0.5);
        at(mob(Mannequin.class, "mannequin"), 0.5);
        List<Entity> things = new ArrayList<>();
        for (Class<? extends Entity> type : List.of(Item.class, ItemFrame.class, GlowItemFrame.class, Painting.class,
            ExperienceOrb.class)) {
            things.add(at(mock(type), 0.5));
        }
        Player killer = at(mob(Player.class, "Kai"), 1);
        Villager librarian = at(mob(Villager.class, "librarian"), 1);
        when(librarian.customName()).thenReturn(Component.text("Librarian"));
        at(mob(Villager.class, "farmer"), 1.5);
        Wolf pet = at(mob(Wolf.class, "pet"), 1);
        UUID owner = steve.getUniqueId();
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        Zombie rider = at(mob(Zombie.class, "rider"), 1.5);
        when(rider.getVehicle()).thenReturn(mock(Minecart.class));
        at(mob(Zombie.class, "zombie"), 2);
        at(mob(Zombie.class, "far"), 3.5);

        assertThat(selfDestruct(killer)).containsExactly("explosion at Steve", "damage Kai from Steve",
            "damage zombie from Steve", "area_damage left 1 mob near the holder that is named, leashed, in a boat or"
                + " minecart, converting or kept from despawning.");
        verifyNoInteractions(things.toArray());
    }

    @Test
    void selfDestructSparesAFriendlyKillerAndAKillerBehindAWall() throws Exception {
        load();
        at(steve, 0);
        at(alex, 1);

        assertThat(selfDestruct(alex)).containsExactly("explosion at Steve", "1 friend near the holder was spared.",
            "No entity within 3 blocks of the holder was reached.");

        Player killer = at(mob(Player.class, "Kai"), 1.5);
        walled.add(killer);

        assertThat(selfDestruct(killer)).containsExactly("explosion at Steve", "1 friend near the holder was spared.",
            "1 entity near the holder was behind a block, so area_damage did not reach it.",
            "No entity within 3 blocks of the holder was reached.");
    }

    @Test
    void aMobBehindGlassIsNeitherHurtNorPushed() throws Exception {
        load();
        Zombie zombie = at(mob(Zombie.class, "zombie"), 0);
        at(steve, 0.4);
        walled.add(at(mob(Zombie.class, "glassed"), 1));
        at(mob(Zombie.class, "open"), 1.5);

        assertThat(paralyze(zombie)).containsExactly("potion zombie slowness 0 60", "potion zombie mining_fatigue 0 60",
            "lightning at zombie", "damage open from zombie", "hit zombie 11.0",
            "1 entity near the victim was behind a block, so area_damage did not reach it.");
        assertThat(battleCry(zombie)).containsExactly("knock zombie from Steve 0.7 0.4", "move_entity open",
            "knock open from Steve 0.7 0.4",
            "1 entity near the holder was behind a block, so area_push did not reach it.");
    }

    @Test
    @SuppressWarnings("deprecation")
    void rageInADisplayRoomTradingHallAndPenNeitherBoostsNorBuilds() throws Exception {
        load();
        Villager librarian = mob(Villager.class, "librarian");
        when(librarian.customName()).thenReturn(Component.text("Librarian"));
        Villager farmer = mob(Villager.class, "farmer");
        Wolf pet = mob(Wolf.class, "pet");
        UUID owner = steve.getUniqueId();
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        Camel camel = mob(Camel.class, "camel");
        when(camel.getPassengers()).thenReturn(List.of(steve));
        Zombie leashed = mob(Zombie.class, "leashed");
        when(leashed.isLeashed()).thenReturn(true);
        Zombie zombie = mob(Zombie.class, "zombie");
        List<LivingEntity> spared = List.of(mob(ArmorStand.class, "stand"), mob(Mannequin.class, "mannequin"),
            librarian, farmer, mob(Cow.class, "cow"), mob(Sheep.class, "sheep"), mob(Pig.class, "pig"),
            mob(IronGolem.class, "golem"), pet, camel);

        for (LivingEntity struck : spared) {
            assertThat(rage(struck)).as(struck.getName()).isEqualTo(7);
        }
        assertThat(rages.hits(steve.getUniqueId())).isZero();
        assertThat(rage(zombie)).isEqualTo(7);
        assertThat(rage(leashed)).isCloseTo(7.7, within(1e-9));
        assertThat(rage(farmer)).isEqualTo(7);
        assertThat(rage(zombie)).isCloseTo(8.4, within(1e-9));

        assertThat(rages.hits(steve.getUniqueId())).isEqualTo(3);
        assertThat(rageLine("Hits that built rage")).isEqualTo("3");
        assertThat(rageLine("Hits rage made stronger")).isEqualTo("2");
        assertThat(rageLine("Hits rage left alone")).isEqualTo(Integer.toString(spared.size() + 1));
    }
}
