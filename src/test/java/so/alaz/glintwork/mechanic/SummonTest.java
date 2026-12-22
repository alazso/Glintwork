package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTargets;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

class SummonTest {

    private static final String ID = "pack";
    private static final String GIVEN_BACK = "The cooldown was given back.";
    private static final String THREAD = "it is in a part of the world another thread runs";

    private final AllyRig rig = new AllyRig();
    private final FakeAllyServer server = new FakeAllyServer();
    private final EngineTypes types = EngineTypes.empty();
    private final List<String> errors = new ArrayList<>();
    /** The places spawns were asked for, each as east and south of the origin, such as {@code 2.5 0.5}. */
    private final List<String> asked = new ArrayList<>();
    /** The reason the spawn gives at each place it refuses, by place as {@link #asked} writes it. */
    private final Map<String, String> refused = new HashMap<>();
    /** Whether a plugin cancels each spawn event after the mob was made. */
    private boolean cancelled;
    /** Whether a spawn refuses for the thread and leaves the owner to another thread. */
    private boolean moved;
    private SummonEffects.Caps caps = new SummonEffects.Caps(16, 24);
    private int targets = 64;
    private int made;
    private Player steve;
    private Zombie zombie;
    private DefinitionParser parser;
    private EnchantmentRegistry registry;
    private Pipeline pipeline;

    @BeforeEach
    void setUp() {
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        Protection spawning = (Protection) Proxy.newProxyInstance(SummonTest.class.getClassLoader(),
            new Class<?>[] {Protection.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "spawn" -> spawn((Location) arguments[1], (Class<?>) arguments[2], arguments[3]);
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        SummonEffects.register(types, new SummonEffects.Context(rig.host, spawning, rig.guard, rig.allies, server,
            () -> caps, rig.stats));
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("armor"), Set.of(), Set.of("common")));
        steve = rig.player("Steve");
        zombie = AllyRig.mob(Zombie.class, "zombie");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Protection.Spawned<?> spawn(Location place, Class<?> type, Object setup) {
        String where = place.getX() + " " + place.getZ();
        asked.add(where);
        if (moved) {
            rig.elsewhere.add(steve);
            return new Protection.Spawned<>(Protection.Decision.deny(Protection.Action.SPAWN_ENTITY, THREAD), null);
        }
        String reason = refused.get(where);
        if (reason != null) {
            return new Protection.Spawned<>(Protection.Decision.deny(Protection.Action.SPAWN_ENTITY, reason), null);
        }
        Mob mob = (Mob) AllyRig.mob((Class) type, "ally" + ++made);
        ((Consumer) setup).accept(mob);
        if (cancelled) {
            return new Protection.Spawned<>(Protection.Decision.deny(Protection.Action.SPAWN_ENTITY,
                "a plugin cancelled the spawn"), null);
        }
        return new Protection.Spawned<>(Protection.Decision.allow(Protection.Action.SPAWN_ENTITY), mob);
    }

    private void load(String cooldown, String effect) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("config-version: 1\nmax-level: 5\ngroups: [armor]\ntriggers:\n  - trigger: damage_taken\n"
            + cooldown + "    effects: [" + effect + "]\n");
        registry = EnchantmentRegistry.of(List.of(parser.parse(ID, ID + ".yml", yaml).entry()));
        pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> false,
            () -> new Budget(targets, 64), (source, error) -> errors.add(source + ": " + error),
            new ProjectileStats());
    }

    private void load(String effect) throws Exception {
        load("    cooldown: 30s\n", effect);
    }

    private Attempt hit(LivingEntity wearer, LivingEntity attacker, int level) {
        server.calls().clear();
        asked.clear();
        pipeline.fire(BuiltInTriggers.DAMAGE_TAKEN, wearer, List.of(new Held(Slot.CHEST,
            StoredEnchant.of(ItemState.EMPTY.with(ID, level), registry))),
            activation -> activation.set(Keys.ATTACKER, attacker));
        assertThat(errors).isEmpty();
        return pipeline.trace().of(wearer.getUniqueId()).getLast();
    }

    private Attempt hit(int level) {
        return hit(steve, zombie, level);
    }

    @Test
    void countFollowsTheLevel() throws Exception {
        load("{type: summon, mob: wolf, count: {base: 1, per-level: 1}, lifetime: 10s}");

        Attempt attempt = hit(3);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(attempt.notes()).isEmpty();
        assertThat(server.calls()).containsExactly("fight wolf zombie 10s", "fight wolf zombie 10s",
            "fight wolf zombie 10s");
        assertThat(server.preparing).containsExactly("wolf for Steve 10s", "wolf for Steve 10s",
            "wolf for Steve 10s");
        assertThat(rig.allies.of(steve.getUniqueId())).hasSize(3);
        assertThat(asked).containsExactly("2.5 0.5", "2.5 2.5", "0.5 2.5");
    }

    @Test
    void onlyPlayersSummon() throws Exception {
        load("{type: summon, mob: wolf, count: 2}");
        Zombie wearer = AllyRig.mob(Zombie.class, "wearer");

        Attempt attempt = hit(wearer, zombie, 1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(attempt.notes()).containsExactly("Only players summon allies.", GIVEN_BACK);
        assertThat(asked).isEmpty();
        assertThat(rig.allies.size()).isZero();
    }

    @Test
    void aCreativeWearerSummonsNothing() throws Exception {
        load("{type: summon, mob: wolf, count: 2}");
        server.idle.add("Steve");

        Attempt attempt = hit(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(attempt.notes()).containsExactly("The wearer is in creative or spectator mode, so no ally came.",
            GIVEN_BACK);
        assertThat(asked).isEmpty();
    }

    @Test
    void peacefulSummonsNoZombieAndGivesTheCooldownBack() throws Exception {
        server.peaceful = true;
        load("{type: summon, mob: zombie, count: 2}");

        Attempt attempt = hit(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(attempt.notes()).containsExactly("Peaceful difficulty removes zombies at once, so none came.",
            GIVEN_BACK);
        assertThat(asked).isEmpty();
        assertThat(rig.line("Allies not summoned")).contains("peaceful 2");

        load("{type: summon, mob: wolf, count: 2}");
        assertThat(hit(1).outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(server.calls()).containsExactly("fight wolf zombie 30s", "fight wolf zombie 30s");
    }

    @Test
    void aFriendAttackerSummonsNothingAndGivesTheCooldownBack() throws Exception {
        load("{type: summon, mob: wolf, count: 2}");
        Player alex = rig.player("Alex");
        rig.relations = (actor, other) -> Relations.Relation.FRIENDLY;

        Attempt attempt = hit(steve, alex, 1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(attempt.notes()).containsExactly("Allies never attack a friend, so none came.", GIVEN_BACK);
        assertThat(asked).isEmpty();

        rig.relations = Relations.NONE;
        assertThat(hit(steve, alex, 1).outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(server.calls()).containsExactly("fight wolf Alex 30s", "fight wolf Alex 30s");
    }

    @Test
    void aSelfTargetSummonsNothing() throws Exception {
        load("{type: summon, mob: wolf, count: 2, target: self}");

        Attempt attempt = hit(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(attempt.notes()).containsExactly("Allies never attack the wearer, so none came.", GIVEN_BACK);
        assertThat(asked).isEmpty();
    }

    @Test
    void aProtectedTargetSummonsNothing() throws Exception {
        load("{type: summon, mob: wolf, count: 2}");
        Player alex = rig.player("Alex");
        rig.denied.put("Alex", "PvP is off here");

        Attempt attempt = hit(steve, alex, 1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(attempt.notes()).containsExactly("Protection stopped allies from attacking Alex: PvP is off here.",
            GIVEN_BACK);
        assertThat(rig.asked).containsExactly("Steve Alex");
        assertThat(asked).isEmpty();
    }

    @Test
    void theCapPerPlayerLimitsAndNotes() throws Exception {
        load("{type: summon, mob: wolf, count: 6}");
        for (int alive = 0; alive < 14; alive++) {
            rig.ally(steve, AllyProfile.WOLF, "old" + alive);
        }

        Attempt attempt = hit(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(attempt.notes()).containsExactly("Only 2 of 6 wolves came: the wearer has the most allies one"
            + " player may have (16).");
        assertThat(server.calls()).hasSize(2);
        assertThat(rig.allies.of(steve.getUniqueId())).hasSize(16);
    }

    @Test
    void theCapPerPlayerGivesTheCooldownBackWhenFull() throws Exception {
        load("{type: summon, mob: wolf, count: 2}");
        for (int alive = 0; alive < 16; alive++) {
            rig.ally(steve, AllyProfile.WOLF, "old" + alive);
        }

        Attempt attempt = hit(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(attempt.notes()).containsExactly("The wearer has the most allies one player may have (16), so"
            + " none came.", GIVEN_BACK);
        assertThat(asked).isEmpty();
    }

    @Test
    void repeatedSummonsNeverPassTheCap() throws Exception {
        load("", "{type: summon, mob: wolf, count: 3}");

        for (int round = 0; round < 40; round++) {
            hit(1);
            assertThat(rig.allies.of(steve.getUniqueId())).hasSizeLessThanOrEqualTo(16);
        }

        assertThat(rig.allies.of(steve.getUniqueId())).hasSize(16);
        assertThat(rig.allies.reserve(steve.getUniqueId(), FakeAllyServer.HOME, 1, 16, 24).granted()).isZero();
    }

    @Test
    void theChunkCapLimitsAndNamesIt() throws Exception {
        caps = new SummonEffects.Caps(16, 4);
        load("{type: summon, mob: wolf, count: 6}");

        Attempt attempt = hit(1);

        assertThat(attempt.notes()).containsExactly("Only 4 of 6 wolves came: the allies called from this chunk and"
            + " the chunks around it are at the most there may be (4).");
        assertThat(server.calls()).hasSize(4);

        Player alex = rig.player("Alex");
        Attempt other = hit(alex, zombie, 1);
        assertThat(other.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(other.notes()).containsExactly("The allies called from this chunk and the chunks around it are at"
            + " the most there may be (4), so none came.", GIVEN_BACK);
    }

    @Test
    void noSpotGivesTheCooldownBack() throws Exception {
        load("{type: summon, mob: wolf, count: 3}");
        server.free.clear();

        Attempt attempt = hit(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(attempt.notes()).containsExactly("No free spot near the wearer, so no ally came.", GIVEN_BACK);
        assertThat(rig.allies.reserve(steve.getUniqueId(), FakeAllyServer.HOME, 16, 16, 24).granted())
            .isEqualTo(16);
    }

    @Test
    void aRefusedSpotIsSkippedAndTheNextTried() throws Exception {
        load("{type: summon, mob: wolf, count: 3}");
        refused.put("2.5 0.5", "it is in a claim of Alex");

        Attempt attempt = hit(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(attempt.notes()).isEmpty();
        assertThat(asked).containsExactly("2.5 0.5", "2.5 2.5", "0.5 2.5", "-1.5 2.5");
        assertThat(server.calls()).hasSize(3);
    }

    @Test
    void aSpawnRefusedEverywhereGivesTheCooldownBack() throws Exception {
        load("{type: summon, mob: wolf, count: 3}");
        for (Location spot : server.free) {
            refused.put(spot.getX() + " " + spot.getZ(), "it is in a claim of Alex");
        }

        Attempt attempt = hit(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(attempt.notes()).containsExactly("Protection stopped the spawn: it is in a claim of Alex.",
            GIVEN_BACK);
        assertThat(asked).hasSize(8);
        assertThat(rig.allies.reserve(steve.getUniqueId(), FakeAllyServer.HOME, 16, 16, 24).granted())
            .isEqualTo(16);
    }

    @Test
    void aThreadRefusalStopsTheLoop() throws Exception {
        load("{type: summon, mob: wolf, count: 3}");
        moved = true;

        Attempt attempt = hit(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(attempt.notes()).first().isEqualTo("Protection stopped the spawn: " + THREAD + ".");
        assertThat(asked).hasSize(1);
        assertThat(rig.allies.size()).isZero();
    }

    @Test
    void aCancelledSpawnLeavesNoRecord() throws Exception {
        load("{type: summon, mob: wolf, count: 3}");
        cancelled = true;

        Attempt attempt = hit(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(attempt.notes()).containsExactly("Protection stopped the spawn: a plugin cancelled the spawn.",
            GIVEN_BACK);
        assertThat(server.prepared).hasSize(8);
        assertThat(server.calls()).isEmpty();
        assertThat(rig.allies.size()).isZero();
        assertThat(rig.allies.reserve(steve.getUniqueId(), FakeAllyServer.HOME, 16, 16, 24).granted())
            .isEqualTo(16);
    }

    @Test
    void eachAllyTakesOneBudgetTarget() throws Exception {
        targets = 2;
        load("{type: summon, mob: wolf, count: 5}");

        Attempt attempt = hit(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(attempt.notes()).contains("Only 2 of 5 wolves came: the budget of targets ran out.");
        assertThat(server.calls()).hasSize(2);
        assertThat(rig.allies.reserve(steve.getUniqueId(), FakeAllyServer.HOME, 16, 16, 24).granted())
            .isEqualTo(14);
    }

    @Test
    void aRefusedSpawnGivesItsBudgetTargetBack() throws Exception {
        targets = 3;
        load("{type: summon, mob: wolf, count: 3}");
        refused.put("2.5 0.5", "it is in a claim of Alex");

        Attempt attempt = hit(1);

        assertThat(attempt.notes()).isEmpty();
        assertThat(server.calls()).hasSize(3);
    }

    @Test
    void theFirstTargetIsTheAttacker() throws Exception {
        load("{type: summon, mob: zombie, count: 1}");
        Wolf wolf = AllyRig.mob(Wolf.class, "wolf");

        hit(steve, wolf, 1);

        assertThat(server.calls()).containsExactly("fight zombie wolf 30s");
    }

    @Test
    void theFoeIsRemembered() throws Exception {
        load("{type: summon, mob: wolf, count: 1}");

        hit(1);

        assertThat(rig.allies.isFoe(steve.getUniqueId(), zombie.getUniqueId())).isTrue();
        assertThat(rig.line("Allies summoned")).contains("wolf 1");
    }

    @Test
    void aSummonThatCalledNoneRemembersNoFoe() throws Exception {
        load("{type: summon, mob: wolf, count: 1}");
        server.free.clear();

        hit(1);

        assertThat(rig.allies.isFoe(steve.getUniqueId(), zombie.getUniqueId())).isFalse();
    }
}
