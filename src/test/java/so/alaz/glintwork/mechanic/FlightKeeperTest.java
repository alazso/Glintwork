package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.taffy.platform.DiagnosticReport;
import so.alaz.taffy.platform.WorldMatcher;

class FlightKeeperTest {

    private static final Protection.FlightArea AREA = new Protection.FlightArea(WorldMatcher.of(List.of("world")),
        List.of());
    private static final Protection.FlightArea OTHER = new Protection.FlightArea(null, List.of("spawn"));
    private static final String DENIED = "flight is not allowed in the world world or the regions here";
    private static final Duration WARNING = Duration.ofSeconds(3);

    /** What the server, the view and protection were asked to do, in order. */
    private final List<String> calls = new ArrayList<>();
    private final Player steve = AuraRig.mob(Player.class, "Steve");
    private final Player alex = AuraRig.mob(Player.class, "Alex");
    private final Set<Player> resting = new HashSet<>();
    private final Set<Player> mayFly = new HashSet<>();
    private final Set<Player> flying = new HashSet<>();
    private final Set<Player> airborne = new HashSet<>();
    private final Map<Player, Float> fallen = new HashMap<>();
    private final Map<Player, Integer> markers = new HashMap<>();
    private boolean pvp = true;
    private Location place = new Location(null, 0, 64, 0);
    private final List<LivingEntity> around = new ArrayList<>();
    private final Set<LivingEntity> foreign = new HashSet<>();
    private final Set<LivingEntity> spectators = new HashSet<>();
    private final Set<LivingEntity> vanished = new HashSet<>();
    private final Set<LivingEntity> characters = new HashSet<>();
    private final Set<LivingEntity> bypassing = new HashSet<>();
    private final Set<LivingEntity> walled = new HashSet<>();
    private final Set<LivingEntity> friends = new HashSet<>();
    private final Map<LivingEntity, Location> middles = new HashMap<>();
    /** Where protection allows flight, by place, for each area. */
    private Predicate<Location> allowed = spot -> true;
    private final List<Protection.FlightArea> areas = new ArrayList<>();
    private long now = 1_000;
    private final FlightStats stats = new FlightStats();
    private final FlightKeeper keeper;

    FlightKeeperTest() {
        FlightServer server = new FlightServer() {
            @Override
            public boolean playing(Player player) {
                return !resting.contains(player);
            }

            @Override
            public boolean mayFly(Player player) {
                return mayFly.contains(player);
            }

            @Override
            public boolean flying(Player player) {
                return flying.contains(player);
            }

            @Override
            public void lift(Player player) {
                calls.add("lift " + player.getName());
                mayFly.add(player);
            }

            @Override
            public void ground(Player player) {
                calls.add("ground " + player.getName());
                flying.remove(player);
                mayFly.remove(player);
            }

            @Override
            public boolean airborne(Player player) {
                return airborne.contains(player);
            }

            @Override
            public float fallen(Player player) {
                return fallen.getOrDefault(player, 0f);
            }

            @Override
            public Location place(Player player) {
                return place;
            }

            @Override
            public boolean pvp(Player player) {
                return pvp;
            }

            @Override
            public int marker(Player player) {
                return markers.getOrDefault(player, FlightKeeper.NONE);
            }

            @Override
            public void mark(Player player, int marker) {
                if (marker == FlightKeeper.NONE) {
                    markers.remove(player);
                } else {
                    markers.put(player, marker);
                }
            }
        };
        Host host = (Host) Proxy.newProxyInstance(FlightKeeperTest.class.getClassLoader(), new Class<?>[] {Host.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "near" -> {
                    calls.add("near " + ((LivingEntity) arguments[0]).getName() + " "
                        + ((Double) arguments[1]).intValue());
                    yield List.copyOf(around);
                }
                case "owned" -> !foreign.contains(arguments[0]);
                case "spectating" -> spectators.contains(arguments[0]);
                case "vanished" -> vanished.contains(arguments[0]);
                case "character" -> characters.contains(arguments[0]);
                case "permitted" -> Flight.BYPASS.equals(arguments[1]) && bypassing.contains(arguments[0]);
                case "middle" -> middles.computeIfAbsent((LivingEntity) arguments[0],
                    entity -> new Location(null, middles.size(), 65, 0));
                case "clear" -> middles.entrySet().stream().noneMatch(entry -> entry.getValue() == arguments[0]
                    && walled.contains(entry.getKey()));
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        Relations relations = (actor, other) -> friends.contains(other) ? Relations.Relation.FRIENDLY
            : Relations.Relation.NEUTRAL;
        Protection protection = (Protection) Proxy.newProxyInstance(FlightKeeperTest.class.getClassLoader(),
            new Class<?>[] {Protection.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "allowsFlight" -> {
                    Location spot = (Location) arguments[1];
                    areas.add((Protection.FlightArea) arguments[2]);
                    calls.add("allows " + spot.getBlockX());
                    yield allowed.test(spot) ? Protection.Decision.allow(Protection.Action.ALLOW_FLIGHT)
                        : Protection.Decision.deny(Protection.Action.ALLOW_FLIGHT, DENIED);
                }
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        FlightView view = new FlightView() {
            @Override
            public void warned(Player player, long seconds) {
                calls.add("warned " + player.getName() + " " + seconds);
            }

            @Override
            public void ended(Player player) {
                calls.add("ended " + player.getName());
            }

            @Override
            public void left(Player player) {
                calls.add("left " + player.getName());
            }
        };
        keeper = new FlightKeeper(new FlightKeeper.Context(server, host, relations, protection, view, stats,
            id -> id.equals("wings") || id.equals("jets"), () -> now));
    }

    /** What one check reported. */
    private record Run(boolean unchanged, List<String> notes) {
    }

    private Run check(String key, Protection.FlightArea area, int radius, Duration warning) {
        Activation activation = new Activation(BuiltInTriggers.INTERVAL, steve, key, 1, null);
        boolean unchanged = TestActivations.unchanged(activation,
            () -> keeper.check(activation, steve, area, radius, warning));
        return new Run(unchanged, TestActivations.notes(activation));
    }

    private Run check() {
        return check("wings", AREA, 25, WARNING);
    }

    private static SortedSet<String> running(String... ids) {
        return new TreeSet<>(List.of(ids));
    }

    /** Grants Steve flight and clears the calls. */
    private void granted() {
        assertThat(check().unchanged()).isFalse();
        calls.clear();
    }

    private Player enemy(Player player) {
        around.add(player);
        return player;
    }

    private Map<String, String> lines() {
        return stats.lines(keeper::live).stream()
            .collect(Collectors.toMap(DiagnosticReport.Line::label, DiagnosticReport.Line::value));
    }

    private boolean move(int from, int to) {
        return keeper.moved(steve, new Location(null, from, 64, 0), new Location(null, to, 64, 0));
    }

    @Test
    void aGrantedFlightEndsWhenTheItemComesOffAndNothingElse() {
        Run run = check();

        assertThat(run.unchanged()).isFalse();
        assertThat(calls).containsExactly("allows 0", "near Steve 25", "lift Steve");
        assertThat(markers).containsEntry(steve, FlightKeeper.GRANTED);
        assertThat(keeper.live()).isEqualTo(1);
        assertThat(check().notes()).containsExactly("The player may fly.");
        calls.clear();

        keeper.worn(steve, running("wings"));
        assertThat(calls).isEmpty();
        keeper.worn(steve, running("speed"));

        assertThat(calls).containsExactly("ground Steve");
        assertThat(markers).isEmpty();
        assertThat(mayFly).isEmpty();
        assertThat(keeper.live()).isZero();
        assertThat(lines()).containsEntry("Flight", "0 players now, 1 granted, 0 enemy warnings, 0 moves stopped at"
            + " the border, 0 landings cushioned");
        assertThat(lines().get("Flight ended")).startsWith("0 enemy near, 0 outside the area, 1 item off, 0 quit");
    }

    @Test
    void aCreativePlayerAndAnotherPluginsFlightAreNeverTouched() {
        resting.add(steve);
        mayFly.add(steve);

        Run run = check();
        keeper.worn(steve, running());

        assertThat(run.unchanged()).isTrue();
        assertThat(run.notes()).containsExactly("Only players in survival or adventure fly by flight; creative and"
            + " spectator players fly on their own.");
        assertThat(calls).isEmpty();

        resting.clear();
        run = check();
        keeper.worn(steve, running("wings"));
        keeper.worn(steve, running());

        assertThat(run.notes()).containsExactly("The player may fly already: its game mode or another plugin lets it.");
        assertThat(calls).isEmpty();
        assertThat(mayFly).containsExactly(steve);
        assertThat(markers).isEmpty();
    }

    @Test
    void takingTheItemOffInTheAirCancelsTheFallDamageOfThatLandingOnce() {
        granted();
        flying.add(steve);
        airborne.add(steve);

        keeper.worn(steve, running());

        assertThat(calls).containsExactly("ground Steve");
        assertThat(markers).containsEntry(steve, FlightKeeper.CUSHION);
        fallen.put(steve, 12f);
        airborne.remove(steve);
        assertThat(move(0, 0)).isFalse();
        assertThat(markers).as("the landing move comes before the fall damage").containsEntry(steve,
            FlightKeeper.CUSHION);
        assertThat(keeper.fell(steve)).isTrue();
        assertThat(keeper.fell(steve)).isFalse();
        assertThat(markers).isEmpty();
        assertThat(lines().get("Flight")).endsWith("1 landings cushioned");
    }

    @Test
    void aCushionEndsOnceThePlayerLandsWithNoFallLeft() {
        granted();
        airborne.add(steve);
        keeper.worn(steve, running());
        assertThat(markers).containsEntry(steve, FlightKeeper.CUSHION);

        airborne.remove(steve);
        move(0, 0);

        assertThat(markers).isEmpty();
        assertThat(keeper.fell(steve)).isFalse();
    }

    @Test
    void aCushionEndsAtTheMoveAfterALandingEvenWhenThatMoveIsAJump() {
        granted();
        flying.add(steve);
        airborne.add(steve);
        keeper.worn(steve, running());
        fallen.put(steve, 1.5f);
        airborne.remove(steve);

        move(0, 0);
        assertThat(markers).as("the fall of the landing is checked after this move").containsEntry(steve,
            FlightKeeper.CUSHION);
        airborne.add(steve);
        fallen.put(steve, 0.4f);
        move(0, 1);

        assertThat(markers).isEmpty();
        assertThat(keeper.fell(steve)).as("a later fall takes its damage").isFalse();
    }

    @Test
    void aCushionStaysWhileThePlayerIsInTheAir() {
        granted();
        airborne.add(steve);
        keeper.worn(steve, running());
        fallen.put(steve, 3f);

        move(0, 0);
        move(0, 0);

        assertThat(markers).containsEntry(steve, FlightKeeper.CUSHION);
        assertThat(keeper.fell(steve)).isTrue();
    }

    @Test
    void aCushionRunsOutThirtySecondsAfterTheFirstMove() {
        granted();
        airborne.add(steve);
        keeper.worn(steve, running());
        now += Duration.ofMinutes(5).toNanos();
        move(0, 0);
        now += Duration.ofSeconds(30).toNanos();
        assertThat(keeper.fell(steve)).isTrue();

        mayFly.clear();
        granted();
        keeper.worn(steve, running());
        move(0, 0);
        now += Duration.ofSeconds(30).toNanos() + 1;
        assertThat(keeper.fell(steve)).isFalse();

        granted();
        keeper.worn(steve, running());
        move(0, 0);
        now += Duration.ofSeconds(31).toNanos();
        move(0, 0);
        assertThat(markers).isEmpty();
        assertThat(keeper.fell(steve)).isFalse();
    }

    @Test
    void anEnemyWarnsAFlyingPlayerAndTheFlightEndsWhenTheWarningRunsOut() {
        granted();
        flying.add(steve);
        airborne.add(steve);
        enemy(alex);

        Run warned = check();

        assertThat(warned.unchanged()).isFalse();
        assertThat(warned.notes()).containsExactly("An enemy, Alex, is near; the flight ends in 3 seconds.");
        assertThat(calls).containsExactly("allows 0", "near Steve 25", "warned Steve 3");
        calls.clear();
        now += Duration.ofSeconds(1).toNanos();
        walled.add(alex);

        Run waiting = check();

        assertThat(waiting.unchanged()).isTrue();
        assertThat(waiting.notes()).containsExactly("An enemy came near; the flight ends in 2 seconds.");
        now += Duration.ofSeconds(2).toNanos();

        Run ended = check();

        assertThat(ended.unchanged()).isFalse();
        assertThat(ended.notes()).containsExactly("An enemy came near, so the flight ended.");
        assertThat(calls).containsExactly("allows 0", "allows 0", "ground Steve", "ended Steve");
        assertThat(markers).containsEntry(steve, FlightKeeper.CUSHION);
        assertThat(lines().get("Flight")).isEqualTo("0 players now, 1 granted, 1 enemy warnings, 0 moves stopped at"
            + " the border, 0 landings cushioned");
        assertThat(lines().get("Flight ended")).startsWith("1 enemy near");

        Run regranted = check();
        assertThat(regranted.unchanged()).isFalse();
        assertThat(mayFly).containsExactly(steve);
    }

    @Test
    void anEnemyEndsTheFlightAtOnceWhenThePlayerIsNotFlyingOrTheWarningIsZero() {
        granted();
        enemy(alex);

        Run run = check();

        assertThat(run.notes()).containsExactly("An enemy, Alex, is near, so the flight ended.");
        assertThat(calls).containsExactly("allows 0", "near Steve 25", "ground Steve");
        assertThat(markers).isEmpty();
        calls.clear();

        Run refused = check();

        assertThat(refused.unchanged()).isTrue();
        assertThat(refused.notes()).containsExactly("No flight: an enemy, Alex, is near.");
        around.clear();
        granted();
        flying.add(steve);
        enemy(alex);

        check("wings", AREA, 25, Duration.ZERO);

        assertThat(calls).containsExactly("allows 0", "near Steve 25", "ground Steve", "ended Steve");
        assertThat(markers).containsEntry(steve, FlightKeeper.CUSHION);
    }

    @Test
    void theEnemyRuleCountsOnlyPlayersInPlayWhoAreNotFriendsAndCanSeeThePlayer() {
        Player friend = enemy(AuraRig.mob(Player.class, "Friend"));
        friends.add(friend);
        Player ghost = enemy(AuraRig.mob(Player.class, "Ghost"));
        vanished.add(ghost);
        Player npc = enemy(AuraRig.mob(Player.class, "Npc"));
        characters.add(npc);
        Player watcher = enemy(AuraRig.mob(Player.class, "Watcher"));
        spectators.add(watcher);
        Player builder = enemy(AuraRig.mob(Player.class, "Builder"));
        resting.add(builder);
        Player far = enemy(AuraRig.mob(Player.class, "Far"));
        foreign.add(far);
        Player hidden = enemy(AuraRig.mob(Player.class, "Hidden"));
        walled.add(hidden);
        around.add(AuraRig.mob(LivingEntity.class, "Zombie"));
        around.add(steve);

        assertThat(check().unchanged()).isFalse();
        assertThat(mayFly).containsExactly(steve);
    }

    @Test
    void theEnemyRuleIsOffWithoutPvpAtZeroRadiusForTheBypassAndForAVanishedPlayer() {
        enemy(alex);
        pvp = false;
        assertThat(check().unchanged()).isFalse();
        keeper.worn(steve, running());
        pvp = true;
        assertThat(check("wings", AREA, 0, WARNING).unchanged()).isFalse();
        keeper.worn(steve, running());
        bypassing.add(steve);
        assertThat(check().unchanged()).isFalse();
        keeper.worn(steve, running());
        bypassing.clear();
        vanished.add(steve);
        assertThat(check().unchanged()).isFalse();

        assertThat(calls).filteredOn(call -> call.startsWith("near")).isEmpty();
        assertThat(lines().get("Flight")).startsWith("1 players now, 4 granted");
    }

    @Test
    void outsideTheAreaNoFlightIsGivenAndAGrantEndsWithACushionOnlyWhenFlying() {
        allowed = spot -> false;

        Run refused = check();

        assertThat(refused.unchanged()).isTrue();
        assertThat(refused.notes()).containsExactly("No flight: " + DENIED + ".");
        allowed = spot -> true;
        granted();
        allowed = spot -> false;
        airborne.add(steve);

        Run walkedOff = check();

        assertThat(walkedOff.unchanged()).isFalse();
        assertThat(walkedOff.notes()).containsExactly("The flight ended: " + DENIED + ".");
        assertThat(calls).containsExactly("allows 0", "ground Steve");
        assertThat(markers).as("a player who walked off is not cushioned").isEmpty();
        allowed = spot -> true;
        granted();
        flying.add(steve);
        allowed = spot -> false;

        check();

        assertThat(calls).containsExactly("allows 0", "ground Steve", "left Steve");
        assertThat(markers).containsEntry(steve, FlightKeeper.CUSHION);
        assertThat(lines().get("Flight ended")).startsWith("0 enemy near, 2 outside the area");
    }

    @Test
    void aFlyingPlayerCannotFlyOutOfTheAreaAndOutsideItTheGrantEnds() {
        allowed = spot -> spot.getBlockX() < 10;
        granted();
        flying.add(steve);

        assertThat(move(5, 5)).isFalse();
        assertThat(calls).as("a move inside one block asks nothing").isEmpty();
        assertThat(move(8, 9)).isFalse();
        assertThat(move(9, 10)).isTrue();
        assertThat(calls).containsExactly("allows 9", "allows 10", "allows 9");
        assertThat(lines().get("Flight")).contains("1 moves stopped at the border");
        calls.clear();

        assertThat(move(11, 12)).isFalse();

        assertThat(calls).containsExactly("allows 12", "allows 11", "ground Steve", "left Steve");
        assertThat(markers).containsEntry(steve, FlightKeeper.CUSHION);
        calls.clear();
        flying.clear();
        assertThat(move(12, 13)).isFalse();
        assertThat(calls).isEmpty();
    }

    @Test
    void aPlayerWhoDoesNotFlyIsNotStoppedAtTheBorderAndLosesTheGrantThereWithNoCushion() {
        allowed = spot -> spot.getBlockX() < 10;
        granted();
        airborne.add(steve);

        assertThat(move(8, 9)).isFalse();
        assertThat(move(9, 10)).isFalse();

        assertThat(calls).containsExactly("allows 9", "allows 10", "ground Steve");
        assertThat(markers).isEmpty();
        assertThat(lines().get("Flight ended")).contains("1 outside the area");
        flying.add(steve);
        calls.clear();
        assertThat(move(10, 11)).as("flight turned on again after the crossing gives nothing").isFalse();
        assertThat(calls).isEmpty();
        assertThat(keeper.fell(steve)).isFalse();
    }

    @Test
    void aPluginThatTakesTheFlightAwayKeepsItAwayUntilTheItemComesOff() {
        granted();
        mayFly.clear();

        Run taken = check();

        assertThat(taken.unchanged()).isTrue();
        assertThat(taken.notes()).containsExactly("A plugin took the flight away, so flight gives none until the item"
            + " that gives it comes off.");
        assertThat(check().unchanged()).isTrue();
        assertThat(calls).isEmpty();
        assertThat(markers).isEmpty();
        assertThat(lines().get("Flight ended")).contains("1 taken by a plugin");

        keeper.worn(steve, running("wings"));
        assertThat(check().unchanged()).isTrue();
        keeper.worn(steve, running());

        assertThat(check().unchanged()).isFalse();
        assertThat(calls).containsExactly("allows 0", "near Steve 25", "lift Steve");
    }

    @Test
    void aRespawnOrAChangeOfWorldThatResetsTheFlightIsNotARefusal() {
        granted();
        flying.add(steve);
        airborne.add(steve);
        keeper.worn(steve, running());
        mayFly.clear();
        granted();
        mayFly.clear();

        keeper.reset(steve, true);

        assertThat(markers).as("a respawn ends the cushion").isEmpty();
        assertThat(keeper.live()).isZero();
        assertThat(check().unchanged()).isFalse();
        calls.clear();

        keeper.reset(steve, false);
        assertThat(keeper.live()).as("a grant the server kept stands").isOne();
        mayFly.clear();
        keeper.reset(steve, false);

        assertThat(keeper.live()).isZero();
        assertThat(check().unchanged()).isFalse();
        assertThat(lines().get("Flight ended")).endsWith("2 reset by the server");
        keeper.reset(steve, true);
        assertThat(markers).containsEntry(steve, FlightKeeper.GRANTED);
        keeper.reset(alex, true);
    }

    @Test
    void aChangeOfGameModeEndsTheGrantOrLeavesTheFlightToTheNewMode() {
        granted();
        flying.add(steve);

        keeper.changing(steve, true);

        assertThat(calls).containsExactly("ground Steve");
        assertThat(markers).containsEntry(steve, FlightKeeper.CUSHION);
        flying.clear();
        assertThat(keeper.fell(steve)).isTrue();
        granted();

        keeper.changing(steve, false);

        assertThat(calls).isEmpty();
        assertThat(markers).isEmpty();
        assertThat(keeper.live()).isZero();
        keeper.changing(steve, false);
        keeper.changing(alex, true);
        assertThat(calls).isEmpty();
    }

    @Test
    void aGameModeChangeForgetsARefusal() {
        granted();
        mayFly.clear();
        check();

        keeper.changing(steve, true);

        assertThat(check().unchanged()).isFalse();
    }

    @Test
    void aJoinNeverTakesUpASavedGrantButCushionsTheLanding() {
        markers.put(steve, FlightKeeper.GRANTED);
        mayFly.add(steve);

        keeper.joined(steve);
        keeper.worn(steve, running("wings"));

        assertThat(keeper.live()).isZero();
        assertThat(markers).containsEntry(steve, FlightKeeper.CUSHION);
        assertThat(keeper.fell(steve)).isTrue();
        markers.put(alex, FlightKeeper.CUSHION);
        keeper.joined(alex);
        airborne.remove(alex);
        keeper.moved(alex, new Location(null, 0, 64, 0), new Location(null, 0, 64, 0));
        assertThat(markers).doesNotContainKey(alex);
        keeper.joined(AuraRig.mob(Player.class, "Fresh"));
        assertThat(markers).isEmpty();
    }

    @Test
    void outsideAJoinASavedGrantOfAPlayerThatMayStillFlyIsTakenUp() {
        markers.put(steve, FlightKeeper.GRANTED);
        mayFly.add(steve);

        keeper.worn(steve, running("wings"));

        assertThat(keeper.live()).isOne();
        assertThat(check().notes()).containsExactly("The player may fly.");
        keeper.worn(steve, running());
        assertThat(calls).endsWith("ground Steve");
        markers.put(alex, FlightKeeper.GRANTED);
        keeper.worn(alex, running("wings"));
        assertThat(markers).containsEntry(alex, FlightKeeper.CUSHION);
        Player rejoined = AuraRig.mob(Player.class, "Rejoined");
        markers.put(rejoined, FlightKeeper.CUSHION);
        keeper.worn(rejoined, running());
        assertThat(keeper.fell(rejoined)).isTrue();
    }

    @Test
    void quittingEndsTheGrantAndSavesACushionWhenInTheAir() {
        granted();
        flying.add(steve);

        keeper.left(steve);

        assertThat(calls).containsExactly("ground Steve");
        assertThat(markers).containsEntry(steve, FlightKeeper.CUSHION);
        assertThat(keeper.live()).isZero();
        assertThat(lines().get("Flight ended")).contains("1 quit");
        keeper.joined(steve);
        granted();

        keeper.left(steve);
        keeper.left(steve);

        assertThat(markers).isEmpty();
        assertThat(keeper.fell(steve)).isFalse();
        assertThat(keeper.moved(steve, place, place)).isFalse();
    }

    @Test
    void theNextFlightItemKeepsTheGrantWhenTheFirstComesOff() {
        granted();

        Run other = check("jets", AREA, 25, WARNING);

        assertThat(other.unchanged()).isTrue();
        assertThat(other.notes()).containsExactly("The flight comes from wings.");
        keeper.worn(steve, running("jets", "wings"));
        keeper.worn(steve, running("jets"));
        assertThat(calls).isEmpty();
        allowed = spot -> false;

        check("jets", OTHER, 25, WARNING);

        assertThat(areas).last().isEqualTo(OTHER);
        assertThat(calls).containsExactly("allows 0", "ground Steve");
    }

    @Test
    void eachCheckGivesTheGrantTheAreaOfTheOptionsNow() {
        allowed = spot -> spot.getBlockX() < 10;
        granted();
        flying.add(steve);
        check("wings", OTHER, 25, WARNING);
        areas.clear();

        move(9, 10);

        assertThat(areas).containsOnly(OTHER);
    }
}
