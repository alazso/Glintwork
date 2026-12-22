package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Cow;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Husk;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Spider;
import org.bukkit.entity.Strider;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Host.Standing;
import so.alaz.glintwork.engine.Host.Standing.Kind;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.platform.DiagnosticReport;

class AreaDamageTest {

    private static final String KEPT_ONE = "area_damage left 1 mob near the landing spot that is named, leashed, in a"
        + " boat or minecart, converting or kept from despawning.";

    private final RecordingHost host = new RecordingHost();
    private final RecordingProtection protection = new RecordingProtection(host);
    private final ProjectileStats stats = new ProjectileStats();
    private final EngineTypes types = EngineTypes.empty();
    private final List<String> errors = new ArrayList<>();
    private final Map<String, Relations.Relation> relationOf = new HashMap<>();
    private final Relations relations =
        (actor, other) -> relationOf.getOrDefault(other.getName(), Relations.Relation.NEUTRAL);
    private final DefinitionParser parser;
    private final Player alex = living(Player.class, "Alex");
    private final Player sam = living(Player.class, "Sam");
    private final Zombie zombie = living(Zombie.class, "zombie");
    private final Location landing = host.spot("landing");
    private LivingEntity actor = alex;
    private int targets = 8;
    private Attempt last;
    private Pipeline pipeline;
    private Held held;
    /** The damage of the hit of the last {@link #shot}: 6 before any effect. */
    private DamageBox hit = new DamageBox(6);

    AreaDamageTest() {
        Names names = new Names(List::<String>of, List::<String>of, List::<String>of, List::<String>of,
            List::<String>of, List::<String>of, List::<String>of);
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, host, names, protection, relations, stats);
        BuiltInConditions.register(types, host, names, relations);
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("armor"), Set.of(), Set.of("common")));
        host.classify = true;
    }

    /** The id of the entity named {@code name}. */
    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    /** A living entity of {@code type} named {@code name}; a hostile one despawns when far away, as most do. */
    @SuppressWarnings("deprecation")
    private static <T extends LivingEntity> T living(Class<T> type, String name) {
        T entity = mock(type);
        when(entity.getName()).thenReturn(name);
        when(entity.getUniqueId()).thenReturn(id(name));
        when(entity.toString()).thenReturn(name);
        if (entity instanceof Enemy) {
            when(entity.getRemoveWhenFarAway()).thenReturn(true);
        }
        return entity;
    }

    private static String file(String trigger, String effect) {
        return "config-version: 1\nmax-level: 10\ngroups: [armor]\ntriggers:\n  - trigger: " + trigger + "\n"
            + "    effects: [" + effect + "]\n";
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    /** Makes the pipeline and the held item for {@code effect} on {@code trigger}, and clears what was recorded. */
    private void load(String trigger, String effect) throws Exception {
        EnchantmentDefinition definition = parser.parse("sample", "sample.yml", yaml(file(trigger, effect))).entry();
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition));
        pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> false,
            () -> new Budget(targets, 4), (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        held = new Held(Slot.CHEST, StoredEnchant.of(ItemState.EMPTY.with("sample", 1), registry));
        host.calls.clear();
        host.rays.clear();
        protection.asked.clear();
    }

    /** Fires {@code effect} on {@code trigger} at level 1 with {@code seed} and returns the calls of the host. */
    private List<String> fire(String trigger, String effect, Consumer<Activation> seed) throws Exception {
        load(trigger, effect);
        pipeline.fire(trigger, actor, List.of(held), seed);
        assertThat(errors).isEmpty();
        last = pipeline.trace().of(actor.getUniqueId()).getLast();
        return List.copyOf(host.calls);
    }

    /** Fires {@code effect} as a shot that struck {@code struck} at the landing spot with a new {@link #hit}. */
    private List<String> shot(LivingEntity struck, String effect) throws Exception {
        hit = new DamageBox(6);
        return fire("projectile_hit", effect, activation -> activation.set(Keys.VICTIM, struck)
            .set(Keys.PLACE, landing.clone()).set(Keys.DAMAGE, hit));
    }

    /**
     * Fires {@code effect} at level 1 as the listener fires projectile_hit for a shot that struck {@code struck} at the
     * landing spot with a new {@link #hit}: what waits for the outcome of the hit is held in the pending returned.
     */
    private Pending heldShot(LivingEntity struck, String effect) throws Exception {
        load("projectile_hit", effect);
        hit = new DamageBox(6);
        Pending pending = pipeline.pending("hit");
        pipeline.fire("projectile_hit", actor, List.of(held), pending, activation -> activation
            .set(Keys.VICTIM, struck).set(Keys.PLACE, landing.clone()).set(Keys.DAMAGE, hit));
        assertThat(errors).isEmpty();
        return pending;
    }

    /** The value of the Area damage line of the diagnostics. */
    private String areaLine() {
        return stats.lines().stream().filter(line -> line.label().equals("Area damage")).findFirst().orElseThrow()
            .value();
    }

    /** Ends the hit of the last {@link #heldShot} as the listener does at its MONITOR handler. */
    private void outcome(Pending pending, boolean cancelled) {
        hit.settle(hit.result());
        pending.settle(cancelled);
        assertThat(errors).isEmpty();
        last = pipeline.trace().of(actor.getUniqueId()).getLast();
    }

    /** Fires {@code effect} as a shot that landed on a block at the landing spot. */
    private List<String> landed(String effect) throws Exception {
        return fire("projectile_hit", effect, activation -> activation.set(Keys.PLACE, landing.clone()));
    }

    private List<String> notes() {
        return last.notes();
    }

    private void near(LivingEntity... entities) {
        host.nearby.clear();
        host.nearby.addAll(List.of(entities));
    }

    @Test
    void theStruckEntityTakesTheDamageWithItsHitAndNoDamageOfItsOwn() throws Exception {
        assertThat(shot(zombie, "{type: area_damage}")).containsExactly("near landing 3.0");
        assertThat(hit.result()).isEqualTo(11);
        assertThat(protection.asked).isEmpty();
        assertThat(notes()).containsExactly("No entity within 3 blocks of the landing spot was reached besides the one"
            + " struck.");
        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void everyOtherFoeGoesThroughProtectionWithTheCentre() throws Exception {
        Zombie second = living(Zombie.class, "second");
        near(zombie, alex, second, sam);

        assertThat(shot(zombie, "{type: area_damage, amount: 4, radius: 5}")).containsExactly("near landing 5.0",
            "damage second 4.0 by Alex from landing", "damage Sam 4.0 by Alex from landing");
        assertThat(hit.result()).isEqualTo(10);
        assertThat(protection.asked).containsExactly("damage second", "damage Sam");
        assertThat(host.rays).containsExactly("landing > second", "landing > Sam");
        assertThat(notes()).isEmpty();
    }

    @Test
    void theStruckEntityTakesNothingWhenFoesDoesNotReachItsKind() throws Exception {
        Wolf own = living(Wolf.class, "wolf");
        when(own.getOwnerUniqueId()).thenReturn(id("Alex"));
        String note = "The entity struck is not one area_damage reaches with foes: hostile, so it took no area"
            + " damage.";
        for (LivingEntity struck : List.of(living(Villager.class, "villager"), living(ArmorStand.class, "stand"),
            own)) {
            assertThat(shot(struck, "{type: area_damage}")).as(struck.getName()).containsExactly("near landing 3.0");
            assertThat(hit.changed()).isFalse();
            assertThat(notes()).first().isEqualTo(note);
        }
        assertThat(shot(living(Mannequin.class, "mannequin"), "{type: area_damage, foes: all}"))
            .containsExactly("near landing 3.0");
        assertThat(notes()).first().isEqualTo("The entity struck is not one area_damage reaches with foes: all, so it"
            + " took no area damage.");
        assertThat(shot(living(Cow.class, "cow"), "{type: area_damage, foes: all}"))
            .containsExactly("near landing 3.0");
        assertThat(hit.result()).isEqualTo(11);
    }

    @Test
    void aKeptStruckEntityStillTakesIt() throws Exception {
        when(zombie.customName()).thenReturn(Component.text("Bob"));
        assertThat(shot(zombie, "{type: area_damage}")).containsExactly("near landing 3.0");
        assertThat(hit.result()).isEqualTo(11);
    }

    @Test
    void anArrowThatFallsBackOnItsShooterAddsNothingToItsHit() throws Exception {
        near(sam);
        assertThat(shot(alex, "{type: area_damage}")).containsExactly("near landing 3.0",
            "damage Sam 5.0 by Alex from landing");
        assertThat(hit.changed()).isFalse();
        assertThat(protection.asked).containsExactly("damage Sam");
        assertThat(notes()).containsExactly("The entity struck is the holder, whom area_damage never reaches, so it"
            + " took no area damage.");

        assertThat(shot(alex, "{type: area_damage, foes: all}")).doesNotContain("damage Alex 5.0 by Alex from landing");
        assertThat(hit.changed()).isFalse();
    }

    @Test
    void aMobsArrowThatFallsBackOnItUnderFoesAllAddsNothingToItsHit() throws Exception {
        Skeleton skeleton = living(Skeleton.class, "skeleton");
        actor = skeleton;
        near(sam);

        assertThat(shot(skeleton, "{type: area_damage, foes: all}")).containsExactly("near landing 3.0",
            "damage Sam 5.0 by skeleton from landing");
        assertThat(hit.changed()).isFalse();
        assertThat(protection.asked).containsExactly("damage Sam");
        assertThat(notes()).containsExactly("The entity struck is the holder, whom area_damage never reaches, so it"
            + " took no area damage.");

        Pending pending = heldShot(skeleton, "{type: area_damage, foes: all}");
        assertThat(hit.changed()).isFalse();
        outcome(pending, false);
        assertThat(hit.changed()).isFalse();
        assertThat(notes()).containsExactly("The entity struck is the holder, whom area_damage never reaches, so it"
            + " took no area damage.");
    }

    @Test
    void aHeldHitAddsTheShareWhenItFiresAndDealsTheEntityStruckNoDamageOfItsOwnOnceItStands() throws Exception {
        Player low = living(Player.class, "Low");
        when(low.getHealth()).thenReturn(4.0);
        near(low, sam);

        Pending pending = heldShot(low, "{type: area_damage}");
        assertThat(hit.result()).isEqualTo(11);
        assertThat(host.calls).isEmpty();
        assertThat(protection.asked).isEmpty();

        outcome(pending, false);
        assertThat(host.calls).containsExactly("near landing 3.0", "damage Sam 5.0 by Alex from landing");
        assertThat(protection.asked).containsExactly("damage Sam");
        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(areaLine()).startsWith("1 runs, 2 of 2 entities damaged");
    }

    @Test
    void aHeldHitThatEndsCancelledDealsNothingAroundAndCountsNoRun() throws Exception {
        near(sam);

        Pending pending = heldShot(zombie, "{type: area_damage}");
        assertThat(hit.result()).isEqualTo(11);
        outcome(pending, true);

        assertThat(host.calls).isEmpty();
        assertThat(protection.asked).isEmpty();
        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.CANCELLED);
        assertThat(areaLine()).startsWith("0 runs, 0 of 0 entities damaged");
    }

    @Test
    void aHeldHitWhoseEntityStruckIsSparedAddsNothingAndNotesItOnce() throws Exception {
        Pending pending = heldShot(living(Villager.class, "villager"), "{type: area_damage}");
        assertThat(hit.changed()).isFalse();
        outcome(pending, false);

        assertThat(host.calls).containsExactly("near landing 3.0");
        assertThat(notes()).containsExactly("The entity struck is not one area_damage reaches with foes: hostile, so it"
            + " took no area damage.", "No entity within 3 blocks of the landing spot was reached besides the one"
            + " struck.");
        assertThat(areaLine()).startsWith("1 runs, 0 of 0 entities damaged");
    }

    @Test
    void aHitWithoutTheCentreAtNamesAddsNothingToTheEntityStruckHeldOrNot() throws Exception {
        String none = "The trigger projectile_hit has no attacker, so nothing happened to it.";
        near(sam);

        Pending pending = heldShot(zombie, "{type: area_damage, at: attacker}");
        assertThat(hit.changed()).isFalse();
        assertThat(hit.result()).isEqualTo(6);
        outcome(pending, false);
        assertThat(hit.result()).isEqualTo(6);
        assertThat(host.calls).isEmpty();
        assertThat(protection.asked).isEmpty();
        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(notes()).containsExactly(none);
        assertThat(areaLine()).startsWith("1 runs, 0 of 0 entities damaged");

        assertThat(shot(zombie, "{type: area_damage, at: attacker}")).isEmpty();
        assertThat(hit.changed()).isFalse();
        assertThat(protection.asked).isEmpty();
        assertThat(notes()).containsExactly(none);
        assertThat(areaLine()).startsWith("2 runs, 0 of 0 entities damaged");
    }

    @Test
    void aStruckFriendTakesItWithTheHitAsTheHelpSaysWhileTheFriendsAroundAreSpared() throws Exception {
        relationOf.put("Sam", Relations.Relation.FRIENDLY);
        Player friend = living(Player.class, "Kim");
        relationOf.put("Kim", Relations.Relation.FRIENDLY);
        near(friend);

        assertThat(shot(sam, "{type: area_damage}")).containsExactly("near landing 3.0");
        assertThat(hit.result()).isEqualTo(11);
        assertThat(protection.asked).isEmpty();
        assertThat(notes()).containsExactly("1 friend near the landing spot was spared.",
            "No entity within 3 blocks of the landing spot was reached besides the one struck.");

        Effect effect = types.effects().find(AreaDamage.ID).orElseThrow();
        assertThat(effect.description()).contains("The entity a hit struck takes it with the hit when foes reaches"
            + " it, a named or leashed mob or a friend included, unless it is the holder, a statue or the holder's pet"
            + " or mount. Around the centre, the holder, statues, the holder's pets and mount, named or leashed mobs"
            + " that do not attack the holder, friends and entities behind a block are spared");
        assertThat(effect.options().options()).filteredOn(option -> option.name().equals("foes")).singleElement()
            .extracting(Option::description).asString().contains("Around the centre, the holder, statues, the"
                + " holder's own pets and mount, kept mobs that do not attack the holder, friends and entities behind"
                + " a block are never reached. The entity a hit struck takes it with the hit when its kind is reached,"
                + " also when it is kept or a friend, unless it is the holder, a statue or the holder's own pet or"
                + " mount.");
    }

    @Test
    void hostileReachesPlayersEnemiesAndAttackersForAPlayer() throws Exception {
        IronGolem golem = living(IronGolem.class, "golem");
        when(golem.getTarget()).thenReturn(alex);
        near(sam, zombie, living(Cow.class, "cow"), golem, living(Villager.class, "villager"));

        landed("{type: area_damage}");
        assertThat(protection.asked).containsExactly("damage Sam", "damage zombie", "damage golem");
        assertThat(notes()).isEmpty();
    }

    @Test
    void hostileReachesPlayersAndAttackersOnlyForAMob() throws Exception {
        actor = living(Skeleton.class, "skeleton");
        IronGolem golem = living(IronGolem.class, "golem");
        when(golem.getTarget()).thenReturn(actor);
        near(sam, zombie, living(Cow.class, "cow"), golem);

        landed("{type: area_damage}");
        assertThat(protection.asked).containsExactly("damage Sam", "damage golem");

        landed("{type: area_damage, foes: all}");
        assertThat(protection.asked).containsExactly("damage Sam", "damage zombie", "damage cow", "damage golem");
    }

    @Test
    void allReachesEveryLivingEntityButStatuesOwnAndKept() throws Exception {
        Wolf own = living(Wolf.class, "wolf");
        when(own.getOwnerUniqueId()).thenReturn(id("Alex"));
        Cow named = living(Cow.class, "Daisy");
        when(named.customName()).thenReturn(Component.text("Daisy"));
        near(living(Villager.class, "villager"), living(Cow.class, "cow"), zombie, sam,
            living(ArmorStand.class, "stand"), own, named);

        landed("{type: area_damage, foes: all}");
        assertThat(protection.asked).containsExactly("damage villager", "damage cow", "damage zombie", "damage Sam");
        assertThat(notes()).containsExactly(KEPT_ONE);
    }

    @Test
    void statuesAreNeverReached() throws Exception {
        near(living(ArmorStand.class, "stand"), living(Mannequin.class, "mannequin"));

        assertThat(shot(zombie, "{type: area_damage, foes: all}")).containsExactly("near landing 3.0");
        assertThat(hit.result()).isEqualTo(11);
        assertThat(protection.asked).isEmpty();
        assertThat(host.rays).isEmpty();
        assertThat(notes()).containsExactly("No entity within 3 blocks of the landing spot was reached besides the one"
            + " struck.");
    }

    @Test
    void theOwnPetMountAndFellowRidersAreNeverReached() throws Exception {
        Wolf wolf = living(Wolf.class, "wolf");
        when(wolf.getOwnerUniqueId()).thenReturn(id("Alex"));
        Strider strider = living(Strider.class, "strider");
        when(strider.getPassengers()).thenReturn(List.of(alex));
        HappyGhast ghast = living(HappyGhast.class, "ghast");
        Zombie rider = living(Zombie.class, "rider");
        when(ghast.getPassengers()).thenReturn(List.of(rider));
        when(rider.getPassengers()).thenReturn(List.of(alex));
        Boat boat = mock(Boat.class);
        when(boat.getPassengers()).thenReturn(List.of(alex, sam));
        when(sam.getVehicle()).thenReturn(boat);
        Villager passenger = living(Villager.class, "passenger");
        when(passenger.getVehicle()).thenReturn(boat);
        near(wolf, strider, ghast, sam, passenger);

        landed("{type: area_damage, foes: all}");
        assertThat(protection.asked).isEmpty();
        assertThat(notes()).containsExactly("No entity within 3 blocks of the landing spot was reached.");

        actor = living(Skeleton.class, "skeleton");
        Spider spider = living(Spider.class, "spider");
        when(spider.getPassengers()).thenReturn(List.of(actor));
        Wolf wild = living(Wolf.class, "wild");
        when(wild.getOwnerUniqueId()).thenReturn(id("Sam"));
        near(spider, wild, wolf);
        landed("{type: area_damage, foes: all}");
        assertThat(protection.asked).containsExactly("damage wild", "damage wolf");
    }

    @Test
    void keptMobsAreLeftUnlessAttacking() throws Exception {
        Zombie named = living(Zombie.class, "named");
        when(named.customName()).thenReturn(Component.text("Bob"));
        Skeleton leashed = living(Skeleton.class, "leashed");
        when(leashed.isLeashed()).thenReturn(true);
        Zombie boated = living(Zombie.class, "boated");
        when(boated.getVehicle()).thenReturn(mock(Boat.class));
        Zombie carted = living(Zombie.class, "carted");
        when(carted.getVehicle()).thenReturn(mock(Minecart.class));
        ZombieVillager converting = living(ZombieVillager.class, "converting");
        when(converting.isConverting()).thenReturn(true);
        Husk persistent = persistent(living(Husk.class, "persistent"));
        Zombie attacking = living(Zombie.class, "attacking");
        when(attacking.customName()).thenReturn(Component.text("Rex"));
        when(attacking.getTarget()).thenReturn(alex);
        near(named, leashed, boated, carted, converting, persistent, attacking, zombie);

        landed("{type: area_damage}");
        assertThat(protection.asked).containsExactly("damage attacking", "damage zombie");
        assertThat(notes()).containsExactly("area_damage left 6 mobs near the landing spot that are named, leashed,"
            + " in a boat or minecart, converting or kept from despawning.");
    }

    @SuppressWarnings("deprecation")
    private static <T extends LivingEntity> T persistent(T entity) {
        when(entity.getRemoveWhenFarAway()).thenReturn(false);
        return entity;
    }

    @Test
    void anEntityBehindABlockIsNotReached() throws Exception {
        Zombie walled = living(Zombie.class, "walled");
        near(walled, sam);
        host.behind.add("walled");

        landed("{type: area_damage}");
        assertThat(protection.asked).containsExactly("damage Sam");
        assertThat(notes()).containsExactly("1 entity near the landing spot was behind a block, so area_damage did not"
            + " reach it.");

        host.behind.add("Sam");
        landed("{type: area_damage}");
        assertThat(protection.asked).isEmpty();
        assertThat(notes()).containsExactly("2 entities near the landing spot were behind a block, so area_damage did"
            + " not reach them.", "No entity within 3 blocks of the landing spot was reached.");
    }

    @Test
    void theRayStartsOffTheFaceHit() throws Exception {
        near(zombie);
        Location wall = new Location(null, 10, 64, 5);
        fire("projectile_hit", "{type: area_damage}", activation -> activation.set(Keys.PLACE, wall)
            .set(Keys.BLOCK, mock(Block.class)).set(Keys.FACE, BlockFace.UP));
        assertThat(host.rays).containsExactly("(10.00, 64.10, 5.00) > zombie");
        assertThat(wall.getY()).isEqualTo(64);

        fire("projectile_hit", "{type: area_damage}", activation -> activation.set(Keys.PLACE, wall)
            .set(Keys.BLOCK, mock(Block.class)).set(Keys.FACE, BlockFace.WEST));
        assertThat(host.rays).containsExactly("(9.90, 64.00, 5.00) > zombie");

        fire("projectile_hit", "{type: area_damage}", activation -> activation.set(Keys.PLACE, wall)
            .set(Keys.FACE, BlockFace.UP));
        assertThat(host.rays).containsExactly("(10.00, 64.00, 5.00) > zombie");
        fire("projectile_hit", "{type: area_damage}", activation -> activation.set(Keys.PLACE, wall)
            .set(Keys.BLOCK, mock(Block.class)));
        assertThat(host.rays).containsExactly("(10.00, 64.00, 5.00) > zombie");
    }

    @Test
    void friendsAreSparedWithTheNote() throws Exception {
        near(sam, zombie);
        relationOf.put("Sam", Relations.Relation.FRIENDLY);

        landed("{type: area_damage}");
        assertThat(protection.asked).containsExactly("damage zombie");
        assertThat(notes()).containsExactly("1 friend near the landing spot was spared.");
    }

    @Test
    void aFailedRelationSparesWithTheNote() throws Exception {
        near(sam, zombie, living(Zombie.class, "other"));
        relationOf.put("Sam", Relations.Relation.UNKNOWN);
        relationOf.put("zombie", Relations.Relation.UNKNOWN);

        landed("{type: area_damage}");
        assertThat(protection.asked).containsExactly("damage other");
        assertThat(notes()).containsExactly("The relation check failed for 2 entities near the landing spot, so they"
            + " were spared.");
    }

    @Test
    void foreignEntitiesAreLeftWithTheNote() throws Exception {
        near(sam, zombie);
        host.foreign.add("zombie");

        landed("{type: area_damage}");
        assertThat(protection.asked).containsExactly("damage Sam");
        assertThat(notes()).containsExactly("Part of the area near the landing spot is in a part of the world another"
            + " thread runs, so the effect did not reach it.");
    }

    @Test
    void theBudgetStopsTheDamageWithItsNote() throws Exception {
        targets = 2;
        near(living(Zombie.class, "z1"), living(Zombie.class, "z2"), living(Zombie.class, "z3"),
            living(Zombie.class, "z4"), living(Zombie.class, "z5"));

        assertThat(shot(zombie, "{type: area_damage}")).containsExactly("near landing 3.0",
            "damage z1 5.0 by Alex from landing", "damage z2 5.0 by Alex from landing");
        assertThat(hit.result()).isEqualTo(11);
        assertThat(notes()).containsExactly("The budget of targets or blocks ran out, so the effect stopped early.");
    }

    @Test
    void refusalsAndDealtNothingAreNotedWithCountsAndTheFirstReason() throws Exception {
        near(sam, zombie);
        protection.answers.put(Protection.Action.DAMAGE_ENTITY,
            Protection.Decision.deny(Protection.Action.DAMAGE_ENTITY, "a plugin cancelled the damage"));

        assertThat(landed("{type: area_damage}")).containsExactly("near landing 3.0");
        assertThat(notes()).containsExactly("Protection stopped area_damage on 2 of 2 entities near the landing spot;"
            + " the first: a plugin cancelled the damage.");

        near(zombie);
        protection.answers.put(Protection.Action.DAMAGE_ENTITY,
            Protection.Decision.noEffect(Protection.Action.DAMAGE_ENTITY, "the target is dead or gone"));
        assertThat(landed("{type: area_damage}")).containsExactly("near landing 3.0");
        assertThat(notes()).containsExactly("The area_damage effect dealt nothing to 1 of 1 entity near the landing"
            + " spot; the first: the target is dead or gone.");
    }

    @Test
    void theLookIsShownOnceAndNoneShowsNothing() throws Exception {
        near(sam, zombie);
        assertThat(landed("{type: area_damage, look: explosion}")).startsWith("explosion at landing",
            "near landing 3.0").filteredOn(call -> call.startsWith("explosion")).hasSize(1);
        assertThat(landed("{type: area_damage, look: lightning}")).startsWith("lightning at landing",
            "near landing 3.0").filteredOn(call -> call.startsWith("lightning")).hasSize(1);
        assertThat(landed("{type: area_damage, look: none}")).noneMatch(call -> call.startsWith("lightning")
            || call.startsWith("explosion"));
        assertThat(landed("{type: area_damage}")).first().isEqualTo("near landing 3.0");
    }

    @Test
    void underMeleeHitTheNotesNameTheVictim() throws Exception {
        near(sam);
        relationOf.put("Sam", Relations.Relation.FRIENDLY);
        fire("melee_hit", "{type: area_damage}", activation -> activation.set(Keys.VICTIM, zombie)
            .set(Keys.PLACE, landing.clone()).set(Keys.DAMAGE, new DamageBox(6)));
        assertThat(notes()).containsExactly("1 friend near the victim was spared.",
            "No entity within 3 blocks of the victim was reached besides the one struck.");

        fire("damage_taken", "{type: area_damage}", activation -> activation.set(Keys.PLACE, landing.clone()));
        assertThat(notes()).containsExactly("1 friend near the place was spared.",
            "No entity within 3 blocks of the place was reached.");
    }

    @Test
    void atSelfAndAtAttackerCentreOnTheTarget() throws Exception {
        near(alex, zombie, sam);
        assertThat(fire("damage_taken", "{type: area_damage, at: attacker, radius: 4}",
            activation -> activation.set(Keys.ATTACKER, zombie))).containsExactly("near zombie 4.0",
            "damage zombie 5.0 by Alex from Alex", "damage Sam 5.0 by Alex from zombie");
        assertThat(host.rays).containsExactly("zombie > zombie", "zombie > Sam");
        assertThat(notes()).isEmpty();

        relationOf.put("Sam", Relations.Relation.FRIENDLY);
        DamageBox melee = new DamageBox(6);
        assertThat(fire("melee_hit", "{type: area_damage, at: self}", activation -> activation.set(Keys.VICTIM, zombie)
            .set(Keys.PLACE, landing.clone()).set(Keys.DAMAGE, melee))).containsExactly("near Alex 3.0");
        assertThat(melee.result()).isEqualTo(11);
        assertThat(notes()).containsExactly("1 friend near the holder was spared.",
            "No entity within 3 blocks of the holder was reached besides the one struck.");

        fire("melee_hit", "{type: area_damage, at: attacker}", activation -> activation.set(Keys.VICTIM, zombie));
        assertThat(notes()).containsExactly("The trigger melee_hit has no attacker, so nothing happened to it.");
        fire("damage_taken", "{type: area_damage, at: victim}", activation -> activation.set(Keys.VICTIM, sam)
            .set(Keys.ATTACKER, zombie));
        assertThat(notes()).first().isEqualTo("1 friend near the victim was spared.");
    }

    @Test
    void theEntityAtTheCentreIsKnockedAwayFromTheHolder() throws Exception {
        Skeleton skeleton = living(Skeleton.class, "skeleton");
        actor = skeleton;
        near(sam, zombie);
        assertThat(fire("damage_taken", "{type: area_damage, at: attacker, foes: all}",
            activation -> activation.set(Keys.ATTACKER, sam))).containsExactly("near Sam 3.0",
            "damage Sam 5.0 by skeleton from skeleton", "damage zombie 5.0 by skeleton from Sam");

        actor = alex;
        near(zombie, sam);
        assertThat(fire("melee_hit", "{type: area_damage, at: victim}", activation -> {
            activation.set(Keys.VICTIM, zombie).set(Keys.PLACE, landing.clone());
            activation.cancelStood();
        })).containsExactly("near zombie 3.0", "damage zombie 5.0 by Alex from Alex",
            "damage Sam 5.0 by Alex from zombie");
        assertThat(protection.asked).containsExactly("damage zombie", "damage Sam");
    }

    @Test
    void aVictimCentreWithoutAPlaceKnocksTheVictimAwayFromTheHolder() throws Exception {
        near(sam, zombie);
        assertThat(fire("fish", "{type: area_damage}", activation -> activation.set(Keys.VICTIM, sam)))
            .containsExactly("near Sam 3.0", "damage Sam 5.0 by Alex from Alex", "damage zombie 5.0 by Alex from Sam");
        assertThat(notes()).isEmpty();
    }

    @Test
    void atPlaceWithoutAPlaceUsesTheVictim() throws Exception {
        near(sam);
        DamageBox melee = new DamageBox(6);
        assertThat(fire("melee_hit", "{type: area_damage}", activation -> activation.set(Keys.VICTIM, zombie)
            .set(Keys.DAMAGE, melee))).containsExactly("near zombie 3.0", "damage Sam 5.0 by Alex from zombie");
        assertThat(melee.result()).isEqualTo(11);
        assertThat(notes()).isEmpty();

        assertThat(fire("melee_hit", "{type: area_damage}", activation -> activation.set(Keys.VICTIM, zombie)))
            .containsExactly("near zombie 3.0", "damage Sam 5.0 by Alex from zombie");
        assertThat(notes()).containsExactly("The trigger melee_hit has no damage to add to, so the entity struck took"
            + " no area damage.");

        host.foreign.add("Sam");
        assertThat(fire("damage_taken", "{type: area_damage}", activation -> activation.set(Keys.VICTIM, sam)))
            .isEmpty();
        assertThat(notes()).containsExactly("The victim is in a part of the world another thread runs, so nothing"
            + " happened to it.");
    }

    @Test
    void atPlaceWithNeitherDoesNothingWithTheNote() throws Exception {
        near(sam);
        assertThat(fire("damage_taken", "{type: area_damage, look: explosion}",
            activation -> activation.set(Keys.ATTACKER, zombie))).isEmpty();
        assertThat(notes()).containsExactly("The trigger damage_taken has no place or victim, so area_damage did"
            + " nothing.");
    }

    @Test
    void anOwnCancelMakesTheVictimASecondaryTarget() throws Exception {
        near(zombie);
        assertThat(fire("projectile_hit", "{type: area_damage}", activation -> {
            activation.set(Keys.VICTIM, zombie).set(Keys.PLACE, landing.clone());
            activation.cancelStood();
        })).containsExactly("near landing 3.0", "damage zombie 5.0 by Alex from landing");
        assertThat(protection.asked).containsExactly("damage zombie");
    }

    @Test
    void aStruckEntityAnotherThreadOwnsTakesNothing() throws Exception {
        host.foreign.add("zombie");
        assertThat(shot(zombie, "{type: area_damage}")).containsExactly("near landing 3.0");
        assertThat(hit.changed()).isFalse();
        assertThat(notes()).first().isEqualTo("The victim is in a part of the world another thread runs, so nothing"
            + " happened to it.");
    }

    @Test
    void aBoomInADisplayRoomTouchesOnlyLivingFoes() throws Exception {
        ArmorStand stand = boxed(living(ArmorStand.class, "stand"), 1);
        Mannequin mannequin = boxed(living(Mannequin.class, "mannequin"), 2);
        boxed(zombie, 1.5);
        List<Entity> room = List.of(mock(ItemFrame.class), mock(Painting.class), mock(EnderCrystal.class),
            mock(Boat.class), mock(Minecart.class), mock(Item.class), mock(ExperienceOrb.class), mannequin, stand,
            zombie);
        near(Nearby.within(landing, 3, room, entity -> true).toArray(LivingEntity[]::new));
        assertThat(host.nearby).containsExactly(stand, zombie, mannequin);

        landed("{type: area_damage, foes: all, look: explosion}");
        assertThat(protection.asked).containsExactly("damage zombie");
    }

    /** {@code entity} with a box of one block whose nearest side lies {@code distance} blocks east of the landing. */
    private <T extends LivingEntity> T boxed(T entity, double distance) {
        when(entity.getBoundingBox()).thenReturn(new BoundingBox(landing.getX() + distance, 64, 0,
            landing.getX() + distance + 1, 65, 1));
        return entity;
    }

    @Test
    void aBoomBesideAVillageSparesVillagersAndAnimals() throws Exception {
        Cat cat = living(Cat.class, "cat");
        when(cat.getOwnerUniqueId()).thenReturn(id("Sam"));
        near(living(Villager.class, "farmer"), living(Villager.class, "librarian"), living(Cow.class, "cow"),
            living(IronGolem.class, "golem"), cat, zombie);

        landed("{type: area_damage, look: explosion}");
        assertThat(protection.asked).containsExactly("damage zombie");
        assertThat(notes()).isEmpty();
    }

    @Test
    void aBoomBesideACureStationSparesTheConvertingZombieVillager() throws Exception {
        ZombieVillager patient = living(ZombieVillager.class, "patient");
        when(patient.isConverting()).thenReturn(true);
        near(patient, zombie);

        landed("{type: area_damage}");
        assertThat(protection.asked).containsExactly("damage zombie");
        assertThat(notes()).containsExactly(KEPT_ONE);
    }

    @Test
    void eachRunIsCountedForTheDiagnostics() throws Exception {
        Zombie named = living(Zombie.class, "named");
        when(named.customName()).thenReturn(Component.text("Bob"));
        Zombie boated = living(Zombie.class, "boated");
        when(boated.getVehicle()).thenReturn(mock(Boat.class));
        Zombie second = living(Zombie.class, "second");
        relationOf.put("Sam", Relations.Relation.FRIENDLY);
        host.behind.add("walled");
        near(named, boated, living(Zombie.class, "walled"), sam, second, living(Villager.class, "villager"));
        shot(zombie, "{type: area_damage}");

        near(zombie, second);
        protection.answers.put(Protection.Action.DAMAGE_ENTITY,
            Protection.Decision.deny(Protection.Action.DAMAGE_ENTITY, "a plugin cancelled the damage"));
        landed("{type: area_damage}");
        protection.answers.put(Protection.Action.DAMAGE_ENTITY,
            Protection.Decision.noEffect(Protection.Action.DAMAGE_ENTITY, "the target is dead or gone"));
        landed("{type: area_damage}");
        near();
        shot(living(Villager.class, "struck"), "{type: area_damage}");
        fire("damage_taken", "{type: area_damage}", activation -> activation.set(Keys.ATTACKER, zombie));

        assertThat(stats.lines()).extracting(Object::toString).contains(new DiagnosticReport.Line(
            "Area damage", "5 runs, 2 of 6 entities damaged, 1 spared, 2 kept, 1 behind blocks, 2 refused by"
                + " protection, 2 dealt nothing").toString());
    }

    @Test
    void theEffectHasNoTriggerLimitAndRefusesOnGenerated() throws Exception {
        Effect effect = types.effects().find(AreaDamage.ID).orElseThrow();
        assertThat(effect.triggers()).isEmpty();
        assertThat(effect.onGenerated()).isFalse();
        assertThat(effect.stage()).isEqualTo(Effect.Stage.OUTCOME);
        assertThat(effect.description()).startsWith("Deals damage around a centre");
        assertThat(effect.options().options()).extracting(Option::name)
            .containsExactly("amount", "radius", "at", "look", "foes");

        parser.parse("sample", "sample.yml", yaml(file("damage_taken", "{type: area_damage, at: attacker}")));
        YamlConfiguration generated = yaml("config-version: 1\nmax-level: 10\ngroups: [armor]\ntriggers:\n"
            + "  - trigger: damage_taken\n    on-generated: true\n    effects: [{type: area_damage}]\n");
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("sample", "sample.yml", generated));
        assertThat(failure.problems()).extracting(ConfigProblem::path).containsExactly("triggers[0].on-generated");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "{type: area_damage, at: nowhere} | triggers[0].effects[0].at",
        "{type: area_damage, look: smoke} | triggers[0].effects[0].look",
        "{type: area_damage, foes: everyone} | triggers[0].effects[0].foes",
        "{type: area_damage, radius: 17} | triggers[0].effects[0].radius",
        "{type: area_damage, radius: 0} | triggers[0].effects[0].radius",
        "{type: area_damage, amount: 2000} | triggers[0].effects[0].amount",
    })
    void anOptionOutsideItsChoicesIsRefused(String effect, String path) throws Exception {
        YamlConfiguration wrong = yaml(file("projectile_hit", effect));
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("sample", "sample.yml", wrong));
        assertThat(failure.problems()).extracting(ConfigProblem::path).containsExactly(path);
    }

    @ParameterizedTest
    @CsvSource({
        "STATUE, false, false, false, false",
        "OWN, false, false, false, false",
        "PLAYER, true, true, true, true",
        "ATTACKING, true, true, true, true",
        "HOSTILE, true, false, true, true",
        "OTHER, false, false, true, true",
    })
    void foesReachesTheKindsOfItsTable(Kind kind, boolean hostileForAPlayer, boolean hostileForAMob,
                                       boolean allForAPlayer, boolean allForAMob) {
        Standing standing = new Standing(kind, false);
        LivingEntity mob = living(Skeleton.class, "skeleton");
        assertThat(AreaDamage.reach("hostile", alex).test(standing)).isEqualTo(hostileForAPlayer);
        assertThat(AreaDamage.reach("hostile", mob).test(standing)).isEqualTo(hostileForAMob);
        assertThat(AreaDamage.reach(AreaDamage.ALL, alex).test(standing)).isEqualTo(allForAPlayer);
        assertThat(AreaDamage.reach(AreaDamage.ALL, mob).test(standing)).isEqualTo(allForAMob);
    }
}
