package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.ProtectionSettings;
import so.alaz.glintwork.config.RelationSettings;
import so.alaz.glintwork.config.RelationSettings.Teams;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.hook.ProbeCache;
import so.alaz.glintwork.hook.ProtectionCheck;
import so.alaz.glintwork.hook.RegionSource;
import so.alaz.glintwork.hook.RelationProvider;
import so.alaz.glintwork.hook.TeamBoard;
import so.alaz.glintwork.hook.TeamRelations;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

/**
 * An ally effect, a harmful aura and the built-in effects that count friends, built on {@link Nearby}, through the
 * real relation provider over scoreboard teams and the real protection check on a server without protection plugins.
 */
class FriendsReachTest {

    private static final TeamBoard.Team RED = new TeamBoard.Team("red", false);

    private final RecordingHost host = new RecordingHost();
    private final Board board = new Board();
    private final List<String> errors = new ArrayList<>();
    private final Player alex = Fakes.player("Alex");
    private final Player sam = Fakes.player("Sam");
    private final Player kim = Fakes.player("Kim");
    private RelationSettings settings = RelationSettings.DEFAULTS;
    private final RelationProvider relations = new RelationProvider(
        List.of(new TeamRelations(board, () -> settings)), (source, error) -> errors.add(source), Clock.systemUTC());
    private final Protection protection = new ProtectionCheck(new ServerWithoutPlugins(host), RegionSource.NONE,
        relations, new ProbeCache(() -> 0L), () -> ProtectionSettings.DEFAULTS, (source, error) -> errors.add(source));
    private final Pipeline pipeline;
    private final EnchantmentRegistry registry;
    private List<String> notes = List.of();
    private Attempt.Outcome outcome = Attempt.Outcome.FIRED;

    FriendsReachTest() throws Exception {
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        host.beneficial.addAll(Set.of("speed", "regeneration", "haste"));
        Names names = new Names(() -> List.of("speed", "regeneration", "haste", "poison"), () -> List.of("player"),
            List::<String>of, List::<String>of, List::<String>of, List::<String>of, List::<String>of);
        BuiltInEffects.register(types, host, names, protection, relations, new ProjectileStats());
        BuiltInConditions.register(types, host, names, relations);
        types.effects().register(Types.effect("test_ally_potion", "Gives each friend nearby speed.",
            OptionSchema.NONE, (activation, options) -> {
                for (LivingEntity friend : Nearby.friends(host, relations, activation, 5)) {
                    if (!activation.budget().takeTarget()) {
                        return;
                    }
                    host.potion(friend, "speed", 0, 20);
                }
            }));
        types.effects().register(Types.effect("test_aura_potion", "Gives each foe nearby slowness.",
            OptionSchema.NONE, (activation, options) -> {
                LivingEntity actor = activation.actor();
                for (LivingEntity foe : Nearby.foes(host, relations, activation, actor, 5, "the player",
                    "test_aura_potion")) {
                    if (protection.allows(Protection.Action.APPLY_EFFECT, actor, foe).allowed()) {
                        host.potion(foe, "slowness", 0, 20);
                    }
                }
            }));
        DefinitionParser parser = new DefinitionParser(types,
            () -> new Vocabulary(Set.of("armor", "sword"), Set.of(), Set.of("common", "rare", "legendary")));
        registry = EnchantmentRegistry.of(List.of(definition(parser, "ally", "{type: test_ally_potion}"),
            definition(parser, "aura", "{type: test_aura_potion}"),
            definition(parser, "rally", "{type: friends_potion, potions: [speed, regeneration], duration: 5s}"),
            definition(parser, "lead", "{type: friends_potion, potions: speed, duration: 5s, holder: true}"),
            definition(parser, "leader", "melee_hit", "{type: damage_per_friend}"), shipped(parser, "leadership"),
            shipped(parser, "charge"), shipped(parser, "revenge")));
        pipeline = new Pipeline(() -> registry, types, () -> 0L, (actor, id) -> false, () -> new Budget(8, 8),
            (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        host.nearby.addAll(List.of(alex, sam, kim));
    }

    private static EnchantmentDefinition definition(DefinitionParser parser, String id, String effect)
        throws Exception {
        return definition(parser, id, "sneak", effect);
    }

    private static EnchantmentDefinition definition(DefinitionParser parser, String id, String trigger, String effect)
        throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("config-version: 1\nmax-level: 1\ngroups: [armor]\ntriggers:\n  - trigger: " + trigger
            + "\n    effects: [" + effect + "]\n");
        return parser.parse(id, id + ".yml", yaml).entry();
    }

    /** The shipped file of {@code id}, as the plugin jar holds it. */
    private static EnchantmentDefinition shipped(DefinitionParser parser, String id) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        try (InputStream stream = FriendsReachTest.class.getResourceAsStream("/enchantments/" + id + ".yml")) {
            assertThat(stream).as(id).isNotNull();
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
        return parser.parse(id, id + ".yml", yaml).entry();
    }

    /** A worn piece on {@code slot} holding {@code id} at {@code level}. */
    private Held piece(String id, int level, Slot slot) {
        return new Held(slot, StoredEnchant.of(ItemState.EMPTY.with(id, level), registry));
    }

    /** Fires {@code id} for {@code actor} and returns who got a potion effect. */
    private List<String> fire(Player actor, String id) {
        return fire(actor, id, Attempt.Outcome.FIRED);
    }

    /** Fires {@code id} for {@code actor} into an attempt that ends {@code ends}; returns who got a potion effect. */
    private List<String> fire(Player actor, String id, Attempt.Outcome ends) {
        host.calls.clear();
        pipeline.fire("sneak", actor, List.of(new Held(Slot.CHEST,
            StoredEnchant.of(ItemState.EMPTY.with(id, 1), registry))), activation -> { });
        Attempt attempt = pipeline.trace().of(actor.getUniqueId()).getLast();
        assertThat(attempt.outcome()).isEqualTo(ends);
        notes = attempt.notes();
        assertThat(errors).isEmpty();
        return host.calls.stream().filter(call -> call.startsWith("potion ")).toList();
    }

    @Test
    void teammatesReachEachOtherWithAllyEffectsAndNoHostileAura() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);

        assertThat(fire(alex, "ally")).containsExactly("potion Sam speed 0 20");
        assertThat(notes).isEmpty();
        assertThat(fire(sam, "ally")).containsExactly("potion Alex speed 0 20");
        assertThat(fire(alex, "aura")).containsExactly("potion Kim slowness 0 20");
        assertThat(notes).containsExactly("1 friend near the player was spared.");
        assertThat(fire(sam, "aura")).containsExactly("potion Kim slowness 0 20");
        assertThat(notes).containsExactly("1 friend near the player was spared.");
    }

    @Test
    void friendsPotionReachesTeamMatesWithFriendlyFireOffOnly() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);
        board.main.put("Kim", new TeamBoard.Team("blue", false));

        assertThat(fire(alex, "rally")).containsExactly("potion Sam speed 0 100", "potion Sam regeneration 0 100");
        assertThat(notes).isEmpty();

        TeamBoard.Team rank = new TeamBoard.Team("rank", true);
        board.main.put("Alex", rank);
        board.main.put("Sam", rank);
        board.main.put("Kim", rank);
        assertThat(fire(alex, "rally", Attempt.Outcome.UNCHANGED)).isEmpty();
        assertThat(notes).containsExactly("No friend was found: the team rank of the player has friendly fire on, and"
            + " relations.scoreboard-teams counts only teams with friendly fire off.");
    }

    @Test
    void theActorIsNeverItsOwnFriendWhenTheSearchReturnsIt() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);
        board.main.put("Kim", RED);
        assertThat(host.nearby).first().isEqualTo(alex);

        assertThat(fire(alex, "rally")).containsExactly("potion Sam speed 0 100", "potion Sam regeneration 0 100",
            "potion Kim speed 0 100", "potion Kim regeneration 0 100");
        assertThat(fire(alex, "lead")).containsExactly("potion Alex speed 0 100", "potion Sam speed 0 100",
            "potion Kim speed 0 100");
        assertThat(notes).isEmpty();
        assertThat(host.reads).filteredOn(read -> read.contains("Alex")).isNotEmpty()
            .allMatch(read -> read.startsWith("spectating ") || read.startsWith("hidden "));
    }

    /** Fires {@code id} on a melee hit of 10 by {@code actor} on a zombie and returns what the hit deals. */
    private double hit(Player actor, String id) {
        return hit(actor, List.of(piece(id, 1, Slot.CHEST)));
    }

    /** Fires the enchantments of {@code pieces} on a melee hit of 10 by {@code actor} on a zombie, as {@link #hit}. */
    private double hit(Player actor, List<Held> pieces) {
        DamageBox box = new DamageBox(10);
        pipeline.fire("melee_hit", actor, pieces, activation -> activation
            .set(Keys.VICTIM, Fakes.living("zombie")).set(Keys.DAMAGE, box));
        Attempt attempt = pipeline.trace().of(actor.getUniqueId()).getLast();
        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        notes = attempt.notes();
        assertThat(errors).isEmpty();
        return box.result();
    }

    @Test
    void damagePerFriendCountsTeamMatesOnly() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);
        board.main.put("Kim", new TeamBoard.Team("blue", false));
        host.nearby.add(Fakes.player("Lee"));
        board.main.put("Lee", RED);

        assertThat(hit(alex, "leader")).isEqualTo(11);
        assertThat(notes).isEmpty();

        board.main.remove("Alex");
        assertThat(hit(alex, "leader")).isEqualTo(10);
        assertThat(notes).containsExactly("No friend was found: the player is on no scoreboard team.");

        TeamBoard.Team rank = new TeamBoard.Team("rank", true);
        board.main.put("Alex", rank);
        board.main.put("Sam", rank);
        assertThat(hit(alex, "leader")).isEqualTo(10);
        settings = new RelationSettings(Teams.ALL);
        assertThat(hit(alex, "leader")).isEqualTo(10.5);
    }

    /** Adds {@code count} players on the red team near the actor. */
    private void teamMates(int count) {
        for (int index = 0; index < count; index++) {
            Player mate = Fakes.player("Mate " + host.nearby.size());
            host.nearby.add(mate);
            board.main.put(mate.getName(), RED);
        }
    }

    @Test
    void leadershipAddsAQuarterHeartPerTeamMateUpToEight() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);
        board.main.put("Kim", new TeamBoard.Team("blue", false));
        teamMates(2);

        assertThat(hit(alex, List.of(piece("leadership", 1, Slot.CHEST)))).isEqualTo(11.5);
        assertThat(notes).isEmpty();
        assertThat(hit(alex, List.of(piece("leadership", 5, Slot.LEGS)))).isEqualTo(11.5);
        teamMates(9);
        assertThat(hit(alex, List.of(piece("leadership", 5, Slot.LEGS)))).isEqualTo(14);
        board.main.remove("Alex");
        assertThat(hit(alex, List.of(piece("leadership", 5, Slot.LEGS)))).isEqualTo(10);
        assertThat(notes).containsExactly("No friend was found: the player is on no scoreboard team.");
    }

    @Test
    void leadershipOnFourPiecesAddsOnce() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);
        board.main.put("Kim", RED);

        assertThat(hit(alex, List.of(piece("leadership", 2, Slot.HEAD), piece("leadership", 5, Slot.CHEST),
            piece("leadership", 3, Slot.LEGS), piece("leadership", 1, Slot.FEET)))).isEqualTo(11);
        assertThat(notes).containsExactly("On 4 items; it counts once, at its highest level, 5.");
    }

    /**
     * Fires {@code trigger} for {@code actor} with {@code item} into a held death, seeded by {@code seed}, settles the
     * death cancelled or not, and returns who got a potion effect.
     */
    private List<String> held(String trigger, Player actor, Held item, boolean cancelled, Consumer<Activation> seed) {
        host.calls.clear();
        Pending pending = pipeline.pending("death");
        pipeline.fire(trigger, actor, List.of(item), pending, seed);
        pending.settle(cancelled);
        Attempt attempt = pipeline.trace().of(actor.getUniqueId()).getLast();
        outcome = attempt.outcome();
        notes = attempt.notes();
        assertThat(errors).isEmpty();
        return host.calls.stream().filter(call -> call.startsWith("potion ")).toList();
    }

    /**
     * Fires kill for {@code killer} holding the shipped Charge at {@code level} in the main hand, on {@code victim}, an
     * entity of {@code type}, as the listener seeds it, lets the death stand and returns who got a potion effect.
     */
    private List<String> charge(Player killer, int level, LivingEntity victim, String type) {
        return held(BuiltInTriggers.KILL, killer, piece("charge", level, Slot.MAIN_HAND), false,
            activation -> activation.set(Keys.VICTIM, victim).set(Keys.VICTIM_TYPE, type));
    }

    /**
     * Fires death for {@code holder} holding the shipped Revenge in the main hand, killed by {@code killer} unless it
     * is null, as the listener seeds it, settles the death cancelled or not and returns who got a potion effect.
     */
    private List<String> revenge(Player holder, @Nullable Player killer, boolean cancelled) {
        return held(BuiltInTriggers.DEATH, holder, piece("revenge", 1, Slot.MAIN_HAND), cancelled, activation -> {
            if (killer != null) {
                activation.set(Keys.ATTACKER, killer).set(Keys.ATTACKER_TYPE, "player");
            }
        });
    }

    @Test
    void chargeGivesTheFriendsNotTheVictim() {
        TeamBoard.Team rank = new TeamBoard.Team("rank", true);
        board.main.put("Alex", rank);
        board.main.put("Sam", rank);
        board.main.put("Kim", rank);
        settings = new RelationSettings(Teams.ALL);

        assertThat(charge(alex, 5, kim, "player"))
            .containsExactly("potion Alex speed 1 260", "potion Sam speed 1 260");
        assertThat(notes).containsExactly("The victim is a friend, but friends_potion never gives to the attacker or"
            + " the victim of the trigger.");
        assertThat(host.calls).contains("near Alex 8.0");
        assertThat(charge(alex, 1, kim, "player"))
            .containsExactly("potion Alex speed 1 100", "potion Sam speed 1 100");
        assertThat(charge(alex, 5, Fakes.living("zombie"), "zombie")).isEmpty();
        assertThat(outcome).isEqualTo(Attempt.Outcome.CONDITION);
    }

    @Test
    void revengeGivesItsFriendsThreePotionsOnDeath() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);
        board.main.put("Kim", new TeamBoard.Team("blue", false));

        assertThat(revenge(alex, null, false)).containsExactly("potion Sam speed 0 200",
            "potion Sam regeneration 0 200", "potion Sam haste 0 200");
        assertThat(notes).isEmpty();
        assertThat(host.calls).contains("near Alex 8.0");
        assertThat(revenge(alex, null, true)).isEmpty();
        assertThat(outcome).isEqualTo(Attempt.Outcome.CANCELLED);
    }

    @Test
    void revengeGivesTheKillerNothingEvenAsAFriend() {
        TeamBoard.Team rank = new TeamBoard.Team("rank", true);
        board.main.put("Alex", rank);
        board.main.put("Sam", rank);
        board.main.put("Kim", rank);
        settings = new RelationSettings(Teams.ALL);

        assertThat(revenge(alex, sam, false)).containsExactly("potion Kim speed 0 200",
            "potion Kim regeneration 0 200", "potion Kim haste 0 200");
        assertThat(notes).containsExactly("The attacker is a friend, but friends_potion never gives to the attacker or"
            + " the victim of the trigger.");
    }

    @Test
    void chargeAndRevengeReachTeamMatesOnly() {
        board.main.put("Alex", RED);
        board.main.put("Kim", new TeamBoard.Team("blue", false));
        Player lee = Fakes.player("Lee");

        assertThat(charge(alex, 3, lee, "player")).containsExactly("potion Alex speed 1 180");
        assertThat(notes).containsExactly("No friend was within 8 blocks.");
        assertThat(outcome).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(revenge(alex, null, false)).isEmpty();
        assertThat(notes).containsExactly("No friend was within 8 blocks.");
        assertThat(outcome).isEqualTo(Attempt.Outcome.UNCHANGED);

        board.main.remove("Alex");
        assertThat(charge(alex, 3, lee, "player")).containsExactly("potion Alex speed 1 180");
        assertThat(notes).containsExactly("No friend was found: the player is on no scoreboard team.");
        assertThat(revenge(alex, null, false)).isEmpty();
        assertThat(notes).containsExactly("No friend was found: the player is on no scoreboard team.");

        TeamBoard.Team rank = new TeamBoard.Team("rank", true);
        board.main.put("Alex", rank);
        board.main.put("Sam", rank);
        assertThat(revenge(alex, null, false)).isEmpty();
        assertThat(notes).containsExactly("No friend was found: the team rank of the player has friendly fire on, and"
            + " relations.scoreboard-teams counts only teams with friendly fire off.");
    }

    @Test
    void withNoTeamTheAllyEffectReachesNobodyAndSaysWhy() {
        assertThat(fire(alex, "ally")).isEmpty();
        assertThat(notes).containsExactly("No friend was found: the player is on no scoreboard team.");
        assertThat(fire(alex, "aura")).containsExactly("potion Sam slowness 0 20", "potion Kim slowness 0 20");
        assertThat(notes).isEmpty();
    }

    @Test
    void withTeamsSwitchedOffNoSourceIsOn() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);
        settings = new RelationSettings(Teams.OFF);

        assertThat(fire(alex, "ally")).isEmpty();
        assertThat(notes).containsExactly("No friend was found: no relation source is on.");
    }

    @Test
    void aTeamWithFriendlyFireOnCountsOnlyUnderAll() {
        TeamBoard.Team rank = new TeamBoard.Team("red", true);
        board.main.put("Alex", rank);
        board.main.put("Sam", rank);

        assertThat(fire(alex, "ally")).isEmpty();
        assertThat(notes).containsExactly("No friend was found: the team red of the player has friendly fire on, and"
            + " relations.scoreboard-teams counts only teams with friendly fire off.");
        settings = new RelationSettings(Teams.ALL);
        assertThat(fire(alex, "ally")).containsExactly("potion Sam speed 0 20");
    }

    @Test
    void aScoreboardAPluginSetWithoutATeamIsNamed() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);
        board.own.add("Alex");

        assertThat(fire(alex, "ally")).isEmpty();
        assertThat(notes).containsExactly("No friend was found: the player is on no team of their own scoreboard,"
            + " which a plugin set in place of the main scoreboard.");
    }

    @Test
    void aHiddenPlayerIsNotReachedEitherWayAndNamedInNoNote() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);
        for (String pair : List.of("Alex>Sam", "Sam>Alex")) {
            host.hiddenPairs.clear();
            host.hiddenPairs.add(pair);
            assertThat(fire(alex, "ally")).as(pair).isEmpty();
            assertThat(notes).containsExactly("No friend was within 5 blocks.");
            assertThat(fire(alex, "aura")).as(pair).containsExactly("potion Kim slowness 0 20");
        }
        host.hiddenPairs.clear();
        host.hiddenPairs.add("Alex>Sam");
        fire(alex, "aura");
        assertThat(notes).isEmpty();
    }

    @Test
    void aPlayerWhoHidesTheActorIsStillReachedByTheAuraUnlessTheActorIsVanished() {
        host.hiddenPairs.add("Sam>Alex");

        assertThat(fire(alex, "aura")).containsExactly("potion Sam slowness 0 20", "potion Kim slowness 0 20");
        host.vanishedOnes.add("Alex");
        assertThat(fire(alex, "aura")).containsExactly("potion Kim slowness 0 20");
        assertThat(notes).isEmpty();
    }

    @Test
    void aPlayerInSpectatorModeReachesNoOne() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);
        host.spectators.add("Alex");

        assertThat(fire(alex, "ally")).isEmpty();
        assertThat(notes).containsExactly("No friend was found: the player is in spectator mode.");
        assertThat(fire(alex, "aura")).isEmpty();
        assertThat(notes).containsExactly("The effect reached no one near the player: the player is in spectator"
            + " mode.");
    }

    @Test
    void aFriendAnotherThreadOwnsIsNotReached() {
        board.main.put("Alex", RED);
        board.main.put("Sam", RED);
        host.foreign.add("Sam");

        assertThat(fire(alex, "ally")).isEmpty();
        assertThat(notes).containsExactly("No friend was within 5 blocks.", "Part of the area within 5 blocks is in a"
            + " part of the world another thread runs, so it was not checked.");
    }

    /** Teams on the main scoreboard, and the players a plugin gave a scoreboard of their own that holds no team. */
    private static final class Board implements TeamBoard {

        final Map<String, Team> main = new HashMap<>();
        final Set<String> own = new HashSet<>();

        @Override
        public @Nullable Team team(LivingEntity viewer, LivingEntity entity) {
            return own.contains(viewer.getName()) ? null : main.get(entity.getName());
        }

        @Override
        public boolean main(LivingEntity viewer) {
            return !own.contains(viewer.getName());
        }
    }
}
