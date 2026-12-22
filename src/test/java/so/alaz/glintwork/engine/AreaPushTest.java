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
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Husk;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Strider;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class AreaPushTest {

    private static final String NOT_PUSHED = "The entity struck is not one area_push reaches with foes: hostile, so it"
        + " was not pushed.";

    private final RecordingHost host = new RecordingHost();
    private final RecordingProtection protection = new RecordingProtection(host);
    private final EngineTypes types = EngineTypes.empty();
    private final List<String> errors = new ArrayList<>();
    private final Map<String, Relations.Relation> relationOf = new HashMap<>();
    private final Relations relations =
        (actor, other) -> relationOf.getOrDefault(other.getName(), Relations.Relation.NEUTRAL);
    private final DefinitionParser parser;
    private final Player alex = living(Player.class, "Alex");
    private final Player sam = living(Player.class, "Sam");
    private final Zombie zombie = living(Zombie.class, "zombie");
    private LivingEntity actor = alex;
    private int level = 1;
    private int targets = 8;
    private Attempt last;
    private Pipeline pipeline;
    private Held held;

    AreaPushTest() {
        Names names = new Names(List::<String>of, List::<String>of, List::<String>of, List::<String>of,
            List::<String>of, List::<String>of, List::<String>of);
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, host, names, protection, relations, new ProjectileStats());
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
        held = new Held(Slot.MAIN_HAND, StoredEnchant.of(ItemState.EMPTY.with("sample", level), registry));
        host.calls.clear();
        host.rays.clear();
        protection.asked.clear();
    }

    /** Fires {@code effect} on {@code trigger} at {@link #level} with {@code seed}; returns the calls of the host. */
    private List<String> fire(String trigger, String effect, Consumer<Activation> seed) throws Exception {
        load(trigger, effect);
        pipeline.fire(trigger, actor, List.of(held), seed);
        assertThat(errors).isEmpty();
        last = pipeline.trace().of(actor.getUniqueId()).getLast();
        return List.copyOf(host.calls);
    }

    /** Fires {@code effect} as a melee hit of the holder on {@code victim}. */
    private List<String> hit(LivingEntity victim, String effect) throws Exception {
        return fire("melee_hit", effect, activation -> activation.set(Keys.VICTIM, victim)
            .set(Keys.DAMAGE, new DamageBox(6)));
    }

    /** Fires {@code effect} on a trigger that struck no entity. */
    private List<String> around(String effect) throws Exception {
        return fire("sneak", effect, activation -> {
        });
    }

    private List<String> notes() {
        return last.notes();
    }

    private void near(LivingEntity... entities) {
        host.nearby.clear();
        host.nearby.addAll(List.of(entities));
    }

    @Test
    void theFoesAroundTheHolderArePushedAwayFromIt() throws Exception {
        near(zombie, sam);

        assertThat(around("{type: area_push}")).containsExactly("near Alex 3.0", "knock zombie from Alex 0.7 0.4",
            "knock Sam from Alex 0.7 0.4");
        assertThat(protection.asked).containsExactly("move_entity zombie", "move_entity Sam");
        assertThat(host.rays).containsExactly("Alex > zombie", "Alex > Sam");
        assertThat(notes()).isEmpty();
        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void theVictimOfTheHitIsPushedWithoutAskingProtection() throws Exception {
        targets = 1;
        near(zombie, sam, living(Zombie.class, "second"));

        assertThat(hit(zombie, "{type: area_push}")).containsExactly("knock zombie from Alex 0.7 0.4",
            "near Alex 3.0", "knock Sam from Alex 0.7 0.4");
        assertThat(protection.asked).containsExactly("move_entity Sam");
        assertThat(notes()).containsExactly("The budget of targets or blocks ran out, so the effect stopped early.");

        near(zombie);
        assertThat(hit(zombie, "{type: area_push}")).containsExactly("knock zombie from Alex 0.7 0.4",
            "near Alex 3.0");
        assertThat(protection.asked).isEmpty();
        assertThat(notes()).containsExactly("No entity within 3 blocks of the holder was reached besides the one"
            + " struck.");
    }

    @Test
    void aHeldHitPushesOnlyOnceItStands() throws Exception {
        near(sam);
        for (boolean cancelled : List.of(false, true)) {
            load("melee_hit", "{type: area_push}");
            Pending pending = pipeline.pending("hit");
            pipeline.fire("melee_hit", actor, List.of(held), pending, activation -> activation
                .set(Keys.VICTIM, zombie).set(Keys.DAMAGE, new DamageBox(6)));
            assertThat(host.calls).isEmpty();

            pending.settle(cancelled);
            assertThat(errors).isEmpty();
            assertThat(host.calls).as("cancelled %s", cancelled).isEqualTo(cancelled ? List.of()
                : List.of("knock zombie from Alex 0.7 0.4", "near Alex 3.0", "knock Sam from Alex 0.7 0.4"));
        }
    }

    @Test
    void aKeptOrFriendlyVictimIsPushedAsTheHelpSays() throws Exception {
        when(zombie.customName()).thenReturn(Component.text("Bob"));
        assertThat(hit(zombie, "{type: area_push}")).containsExactly("knock zombie from Alex 0.7 0.4",
            "near Alex 3.0");
        Skeleton leashed = living(Skeleton.class, "leashed");
        when(leashed.isLeashed()).thenReturn(true);
        assertThat(hit(leashed, "{type: area_push}")).first().isEqualTo("knock leashed from Alex 0.7 0.4");
        relationOf.put("Sam", Relations.Relation.FRIENDLY);
        assertThat(hit(sam, "{type: area_push}")).first().isEqualTo("knock Sam from Alex 0.7 0.4");
        assertThat(protection.asked).isEmpty();

        Effect effect = types.effects().find(AreaPush.ID).orElseThrow();
        assertThat(effect.description()).contains("The entity a hit struck is pushed too when foes reaches it, a named"
            + " or leashed mob or a friend included, unless it is the holder, a statue or the holder's pet or mount.");
        assertThat(effect.options().options()).filteredOn(option -> option.name().equals("foes")).singleElement()
            .extracting(Option::description).asString().contains("The entity a hit struck is pushed when its kind is"
                + " reached, also when it is kept or a friend, unless it is the holder, a statue or the holder's own"
                + " pet or mount.");
    }

    @Test
    void theVictimIsLeftWithANoteWhenFoesDoesNotReachItsKind() throws Exception {
        Wolf own = living(Wolf.class, "wolf");
        when(own.getOwnerUniqueId()).thenReturn(id("Alex"));
        for (LivingEntity struck : List.of(living(Villager.class, "villager"), living(ArmorStand.class, "stand"),
            own)) {
            assertThat(hit(struck, "{type: area_push}")).as(struck.getName()).containsExactly("near Alex 3.0");
            assertThat(notes()).first().isEqualTo(NOT_PUSHED);
        }
        assertThat(hit(living(Mannequin.class, "mannequin"), "{type: area_push, foes: all}"))
            .containsExactly("near Alex 3.0");
        assertThat(notes()).first().isEqualTo("The entity struck is not one area_push reaches with foes: all, so it"
            + " was not pushed.");
        assertThat(hit(living(Cow.class, "cow"), "{type: area_push, foes: all}")).first()
            .isEqualTo("knock cow from Alex 0.7 0.4");

        actor = living(Skeleton.class, "skeleton");
        assertThat(hit(zombie, "{type: area_push}")).containsExactly("near skeleton 3.0");
        assertThat(notes()).first().isEqualTo(NOT_PUSHED);
        assertThat(hit(sam, "{type: area_push}")).first().isEqualTo("knock Sam from skeleton 0.7 0.4");

        actor = alex;
        assertThat(fire("projectile_hit", "{type: area_push, foes: all}", activation -> activation
            .set(Keys.VICTIM, alex))).containsExactly("near Alex 3.0");
        assertThat(notes()).first().isEqualTo("The entity struck is the holder, whom area_push never reaches, so it"
            + " was not pushed.");

        host.foreign.add("zombie");
        assertThat(hit(zombie, "{type: area_push}")).containsExactly("near Alex 3.0");
        assertThat(notes()).first().isEqualTo("The victim is in a part of the world another thread runs, so nothing"
            + " happened to it.");
    }

    @Test
    void hostileLeavesVillagersAnimalsAndOtherPetsWhileAllReachesThem() throws Exception {
        Cat cat = living(Cat.class, "cat");
        when(cat.getOwnerUniqueId()).thenReturn(id("Sam"));
        IronGolem golem = living(IronGolem.class, "golem");
        IronGolem guard = living(IronGolem.class, "guard");
        when(guard.getTarget()).thenReturn(alex);
        near(living(Villager.class, "villager"), living(Cow.class, "cow"), cat, golem, guard, zombie, sam);

        around("{type: area_push}");
        assertThat(protection.asked).containsExactly("move_entity guard", "move_entity zombie", "move_entity Sam");
        assertThat(notes()).isEmpty();

        around("{type: area_push, foes: all}");
        assertThat(protection.asked).containsExactly("move_entity villager", "move_entity cow", "move_entity cat",
            "move_entity golem", "move_entity guard", "move_entity zombie", "move_entity Sam");

        actor = living(Skeleton.class, "skeleton");
        when(guard.getTarget()).thenReturn(actor);
        around("{type: area_push}");
        assertThat(protection.asked).containsExactly("move_entity guard", "move_entity Sam");
    }

    @Test
    void statuesOwnPetsMountAndRidersAreNeverPushed() throws Exception {
        Wolf wolf = living(Wolf.class, "wolf");
        when(wolf.getOwnerUniqueId()).thenReturn(id("Alex"));
        Strider strider = living(Strider.class, "strider");
        when(strider.getPassengers()).thenReturn(List.of(alex));
        Boat boat = mock(Boat.class);
        when(boat.getPassengers()).thenReturn(List.of(alex, sam));
        when(sam.getVehicle()).thenReturn(boat);
        near(living(ArmorStand.class, "stand"), living(Mannequin.class, "mannequin"), wolf, strider, sam);

        assertThat(around("{type: area_push, foes: all}")).containsExactly("near Alex 3.0");
        assertThat(protection.asked).isEmpty();
        assertThat(host.rays).isEmpty();
        assertThat(notes()).containsExactly("No entity within 3 blocks of the holder was reached.");
    }

    @Test
    void keptMobsStayUnlessAttacking() throws Exception {
        Zombie named = living(Zombie.class, "named");
        when(named.customName()).thenReturn(Component.text("Bob"));
        Skeleton leashed = living(Skeleton.class, "leashed");
        when(leashed.isLeashed()).thenReturn(true);
        Zombie carted = living(Zombie.class, "carted");
        when(carted.getVehicle()).thenReturn(mock(Minecart.class));
        Husk persistent = living(Husk.class, "persistent");
        persist(persistent);
        Zombie attacking = living(Zombie.class, "attacking");
        when(attacking.customName()).thenReturn(Component.text("Rex"));
        when(attacking.getTarget()).thenReturn(alex);
        near(named, leashed, carted, persistent, attacking, zombie);

        around("{type: area_push}");
        assertThat(protection.asked).containsExactly("move_entity attacking", "move_entity zombie");
        assertThat(notes()).containsExactly("area_push left 4 mobs near the holder that are named, leashed, in a boat"
            + " or minecart, converting or kept from despawning.");
    }

    @SuppressWarnings("deprecation")
    private static void persist(LivingEntity entity) {
        when(entity.getRemoveWhenFarAway()).thenReturn(false);
    }

    @Test
    void friendsAreSparedWithTheNote() throws Exception {
        near(sam, zombie);
        relationOf.put("Sam", Relations.Relation.FRIENDLY);

        assertThat(around("{type: area_push}")).containsExactly("near Alex 3.0", "knock zombie from Alex 0.7 0.4");
        assertThat(protection.asked).containsExactly("move_entity zombie");
        assertThat(notes()).containsExactly("1 friend near the holder was spared.");
    }

    @Test
    void anEntityBehindABlockIsNotPushed() throws Exception {
        near(living(Zombie.class, "walled"), sam);
        host.behind.add("walled");

        assertThat(around("{type: area_push}")).containsExactly("near Alex 3.0", "knock Sam from Alex 0.7 0.4");
        assertThat(protection.asked).containsExactly("move_entity Sam");
        assertThat(notes()).containsExactly("1 entity near the holder was behind a block, so area_push did not reach"
            + " it.");
    }

    @Test
    void aDeniedMoveIsNotedWithCountsAndTheFirstReason() throws Exception {
        near(sam, zombie);
        protection.answers.put(Protection.Action.MOVE_ENTITY,
            Protection.Decision.deny(Protection.Action.MOVE_ENTITY, "the region denies pvp"));

        assertThat(around("{type: area_push}")).containsExactly("near Alex 3.0");
        assertThat(protection.asked).containsExactly("move_entity Sam", "move_entity zombie");
        assertThat(notes()).containsExactly("Protection stopped area_push on 2 of 2 entities near the holder; the"
            + " first: the region denies pvp.");

        near(zombie);
        around("{type: area_push}");
        assertThat(notes()).containsExactly("Protection stopped area_push on 1 of 1 entity near the holder; the"
            + " first: the region denies pvp.");
    }

    @Test
    void theBudgetStopsThePushWithItsNote() throws Exception {
        targets = 2;
        near(living(Zombie.class, "z1"), living(Zombie.class, "z2"), living(Zombie.class, "z3"),
            living(Zombie.class, "z4"));

        assertThat(around("{type: area_push}")).containsExactly("near Alex 3.0", "knock z1 from Alex 0.7 0.4",
            "knock z2 from Alex 0.7 0.4");
        assertThat(notes()).containsExactly("The budget of targets or blocks ran out, so the effect stopped early.");
    }

    @Test
    void foreignEntitiesAreLeftWithTheNote() throws Exception {
        near(sam, zombie);
        host.foreign.add("zombie");

        assertThat(around("{type: area_push}")).containsExactly("near Alex 3.0", "knock Sam from Alex 0.7 0.4");
        assertThat(notes()).containsExactly("Part of the area near the holder is in a part of the world another"
            + " thread runs, so the effect did not reach it.");
    }

    @Test
    void atAttackerPushesTheAttackerAwayFromTheHolderAndTheRestAwayFromTheAttacker() throws Exception {
        near(alex, zombie, sam);
        assertThat(fire("damage_taken", "{type: area_push, at: attacker}",
            activation -> activation.set(Keys.ATTACKER, zombie))).containsExactly("near zombie 3.0",
            "knock zombie from Alex 0.7 0.4", "knock Sam from zombie 0.7 0.4");
        assertThat(protection.asked).containsExactly("move_entity zombie", "move_entity Sam");
        assertThat(host.rays).containsExactly("zombie > zombie", "zombie > Sam");
        assertThat(notes()).isEmpty();

        near(zombie, sam);
        assertThat(hit(zombie, "{type: area_push, at: victim}")).containsExactly("knock zombie from Alex 0.7 0.4",
            "near zombie 3.0", "knock Sam from zombie 0.7 0.4");
        assertThat(protection.asked).containsExactly("move_entity Sam");

        assertThat(hit(zombie, "{type: area_push, at: attacker}")).isEmpty();
        assertThat(protection.asked).isEmpty();
        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(notes()).containsExactly("The trigger melee_hit has no attacker, so nothing happened to it.");
    }

    @Test
    void theRadiusPowerAndLiftGrowWithTheLevel() throws Exception {
        level = 3;
        near(zombie);

        assertThat(around("{type: area_push, radius: {base: 2, per-level: 1}, power: {base: 0.5, per-level: 0.25},"
            + " lift: 0}")).containsExactly("near Alex 4.0", "knock zombie from Alex 1.0 0.0");
    }

    @Test
    void theEffectRefusesOnGeneratedAndOptionsOutOfBounds() throws Exception {
        Effect effect = types.effects().find(AreaPush.ID).orElseThrow();
        assertThat(effect.triggers()).isEmpty();
        assertThat(effect.onGenerated()).isFalse();
        assertThat(effect.stage()).isEqualTo(Effect.Stage.OUTCOME);
        assertThat(effect.description()).startsWith("Pushes the entities around a target away from it");
        assertThat(effect.options().options()).extracting(Option::name)
            .containsExactly("at", "radius", "power", "lift", "foes");

        YamlConfiguration generated = yaml("config-version: 1\nmax-level: 10\ngroups: [armor]\ntriggers:\n"
            + "  - trigger: melee_hit\n    on-generated: true\n    effects: [{type: area_push}]\n");
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("sample", "sample.yml", generated));
        assertThat(failure.problems()).extracting(ConfigProblem::path).containsExactly("triggers[0].on-generated");

        Map<String, String> wrong = Map.of("{type: area_push, power: 11}", "power",
            "{type: area_push, lift: -1}", "lift", "{type: area_push, radius: 17}", "radius",
            "{type: area_push, radius: 0}", "radius", "{type: area_push, foes: none}", "foes",
            "{type: area_push, at: place}", "at");
        for (Map.Entry<String, String> use : wrong.entrySet()) {
            YamlConfiguration file = yaml(file("melee_hit", use.getKey()));
            assertThat(catchThrowableOfType(ConfigLoadException.class,
                () -> parser.parse("sample", "sample.yml", file)).problems()).as(use.getKey())
                .extracting(ConfigProblem::path).containsExactly("triggers[0].effects[0]." + use.getValue());
        }
    }
}
