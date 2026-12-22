package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Hoglin;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Piglin;
import org.bukkit.entity.PiglinBrute;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Spider;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.util.BoundingBox;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.engine.Host.Standing;
import so.alaz.glintwork.engine.Host.Standing.Kind;
import so.alaz.glintwork.engine.Relations.Relation;
import so.alaz.taffy.config.ConfigReader;

class NearbyTest {

    private final RecordingHost host = new RecordingHost();
    private final ScriptedRelations relations = new ScriptedRelations();
    private final Player alex = Fakes.player("Alex");
    private final Player sam = Fakes.player("Sam");
    private final Player kim = Fakes.player("Kim");
    private final Player lee = Fakes.player("Lee");
    private final LivingEntity wolf = Fakes.living("wolf");
    private final LivingEntity zombie = Fakes.living("zombie");
    private Activation activation = activation(alex, 8);

    private Activation activation(LivingEntity actor, int targets) {
        Activation made = new Activation("melee_hit", actor, "sample", 1, null);
        made.budget(new Budget(targets, 0));
        return made;
    }

    private List<String> notes() {
        return activation.notes();
    }

    private List<LivingEntity> friends(double radius) {
        return Nearby.friends(host, relations, activation, radius);
    }

    private List<LivingEntity> foes(LivingEntity center) {
        return Nearby.foes(host, relations, activation, center, 5, "the victim", "sample");
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, 16.5})
    void aRadiusOutsideTheReachIsRefused(double radius) {
        assertThatIllegalArgumentException().isThrownBy(() -> friends(radius));
        assertThatIllegalArgumentException().isThrownBy(() -> Nearby.foes(host, relations, activation, kim, radius,
            "the victim", "sample"));
    }

    @Test
    void theWidestRadiusIsAccepted() {
        assertThat(friends(16)).isEmpty();
        assertThat(Nearby.foes(host, relations, activation, kim, 16, "the victim", "sample")).isEmpty();
        assertThat(host.calls).containsExactly("near Alex 16.0", "near Kim 16.0");
    }

    @Test
    void anActorInSpectatorModeFindsNoFriendAndReachesNoFoe() {
        host.spectators.add("Alex");
        host.nearby.addAll(List.of(sam, kim));
        relations.answers.put("Sam", Relation.FRIENDLY);

        assertThat(friends(5)).isEmpty();
        assertThat(foes(kim)).isEmpty();
        assertThat(notes()).containsExactly("No friend was found: the player is in spectator mode.",
            "The effect reached no one near the victim: the player is in spectator mode.");
        assertThat(host.calls).isEmpty();
        assertThat(relations.asked).isEmpty();
    }

    @Test
    void anActorWhoCanHaveNoFriendIsToldWhyWithoutASearch() {
        relations.friendless = "the player is on no scoreboard team";

        assertThat(friends(5)).isEmpty();
        assertThat(notes()).containsExactly("No friend was found: the player is on no scoreboard team.");
        assertThat(host.calls).isEmpty();
    }

    @Test
    void onlyPlayersWhoAreFriendsAreFoundInTheOrderOfTheSearch() {
        host.nearby.addAll(List.of(alex, kim, wolf, sam, lee));
        relations.answers.put("Kim", Relation.FRIENDLY);
        relations.answers.put("wolf", Relation.FRIENDLY);
        relations.answers.put("Sam", Relation.FRIENDLY);
        relations.answers.put("Lee", Relation.HOSTILE);

        assertThat(friends(5)).containsExactly(kim, sam);
        assertThat(relations.asked).containsExactly("Kim", "Sam", "Lee");
        assertThat(notes()).isEmpty();
    }

    @Test
    void anEntityAnotherThreadOwnsIsNotReadAndGivesANoteWithoutANumber() {
        host.nearby.addAll(List.of(sam, kim, wolf));
        host.foreign.addAll(List.of("Kim", "wolf"));
        relations.answers.put("Sam", Relation.FRIENDLY);

        assertThat(friends(5)).containsExactly(sam);
        assertThat(relations.asked).containsExactly("Sam");
        assertThat(host.reads).noneMatch(read -> read.contains("Kim") || read.contains("wolf"));
        assertThat(notes()).containsExactly("Part of the area within 5 blocks is in a part of the world another"
            + " thread runs, so it was not checked.");
    }

    @Test
    void playersKeptApartAreNotAskedAboutAndAppearInNoNote() {
        host.nearby.addAll(List.of(sam, kim, lee));
        host.spectators.add("Sam");
        host.hiddenPairs.add("Alex>Kim");
        host.hiddenPairs.add("Lee>Alex");
        relations.answers.put("Sam", Relation.FRIENDLY);
        relations.answers.put("Kim", Relation.FRIENDLY);
        relations.answers.put("Lee", Relation.FRIENDLY);

        assertThat(friends(5)).isEmpty();
        assertThat(relations.asked).isEmpty();
        assertThat(notes()).containsExactly("No friend was within 5 blocks.");

        host.spectators.clear();
        host.hiddenPairs.clear();
        host.hiddenPairs.add("Sam>Lee");
        activation = activation(alex, 8);
        assertThat(friends(5)).containsExactly(sam, kim, lee);
    }

    @Test
    void aPlayerWhoCanSeeAHiddenActorIsReached() {
        host.nearby.add(sam);
        host.hiddenPairs.add("Kim>Alex");
        relations.answers.put("Sam", Relation.FRIENDLY);

        assertThat(friends(5)).containsExactly(sam);
    }

    @Test
    void theVanishMarkKeepsAPlayerFromAMobActorOnly() {
        host.nearby.addAll(List.of(sam, kim));
        host.vanishedOnes.add("Sam");
        relations.answers.put("Sam", Relation.FRIENDLY);
        relations.answers.put("Kim", Relation.FRIENDLY);

        assertThat(friends(5)).containsExactly(sam, kim);
        activation = activation(zombie, 8);
        assertThat(friends(5)).containsExactly(kim);
        assertThat(foes(wolf)).isEmpty();
        assertThat(notes()).containsExactly("1 friend near the victim was spared.");
    }

    @Test
    void aFailedRelationIsLeftOutAndCountedInTheNote() {
        host.nearby.addAll(List.of(sam, kim));
        relations.answers.put("Sam", Relation.UNKNOWN);

        assertThat(friends(5)).isEmpty();
        assertThat(notes()).containsExactly("The relation check failed for 1 player within 5 blocks, so it did not"
            + " count as a friend.");

        activation = activation(alex, 8);
        relations.answers.put("Kim", Relation.UNKNOWN);
        relations.answers.put("Lee", Relation.FRIENDLY);
        host.nearby.add(lee);
        assertThat(friends(4.5)).containsExactly(lee);
        assertThat(notes()).containsExactly("The relation check failed for 2 players within 4.5 blocks, so they"
            + " did not count as friends.");
    }

    @Test
    void friendsTakeNothingFromTheBudget() {
        activation = activation(alex, 1);
        host.nearby.addAll(List.of(sam, kim, lee));
        relations.answers.put("Sam", Relation.FRIENDLY);
        relations.answers.put("Kim", Relation.FRIENDLY);
        relations.answers.put("Lee", Relation.FRIENDLY);

        assertThat(friends(5)).containsExactly(sam, kim, lee);
        assertThat(activation.budget().takeTarget()).isTrue();
    }

    @Test
    void noFriendAmongThoseFoundSaysSoWithTheRadius() {
        host.nearby.addAll(List.of(sam, wolf));

        assertThat(friends(5)).isEmpty();
        activation = activation(alex, 8);
        assertThat(friends(4.5)).isEmpty();
        assertThat(notes()).containsExactly("No friend was within 4.5 blocks.");
        assertThat(Nearby.blocks(5)).isEqualTo("5");
        assertThat(Nearby.blocks(2.25)).isEqualTo("2.3");
    }

    @Test
    void foesLeaveOutTheActorAndTheCenterAndKeepTheOrder() {
        host.nearby.addAll(List.of(kim, alex, wolf, sam));

        assertThat(foes(kim)).containsExactly(wolf, sam);
        assertThat(notes()).isEmpty();
    }

    @Test
    void foesSpareFriendsAndFailedRelationsWithoutTakingTheBudget() {
        activation = activation(alex, 1);
        host.nearby.addAll(List.of(kim, sam, wolf, zombie, lee));
        relations.answers.put("Sam", Relation.FRIENDLY);
        relations.answers.put("wolf", Relation.FRIENDLY);
        relations.answers.put("zombie", Relation.UNKNOWN);

        assertThat(foes(kim)).containsExactly(lee);
        assertThat(notes()).containsExactly("2 friends near the victim were spared.",
            "The relation check failed for 1 entity near the victim, so it was spared.");
        assertThat(activation.budget().exhausted()).isFalse();

        activation = activation(alex, 8);
        relations.answers.put("Lee", Relation.UNKNOWN);
        relations.answers.remove("wolf");
        assertThat(foes(kim)).containsExactly(wolf);
        assertThat(notes()).containsExactly("1 friend near the victim was spared.",
            "The relation check failed for 2 entities near the victim, so they were spared.");
    }

    @Test
    void anActorWhoCanHaveNoFriendIsNotAskedAboutEachFoe() {
        relations.friendless = "no relation source is on";
        relations.answers.put("Sam", Relation.FRIENDLY);
        host.nearby.addAll(List.of(sam, wolf));

        assertThat(foes(kim)).containsExactly(sam, wolf);
        assertThat(relations.asked).isEmpty();
    }

    @Test
    void foesNoteTheUnownedAndSayNothingOfThoseKeptApart() {
        host.nearby.addAll(List.of(sam, kim, lee, wolf));
        host.foreign.add("wolf");
        host.spectators.add("Sam");
        host.hiddenPairs.add("Alex>Kim");
        host.hiddenPairs.add("Lee>Alex");
        host.vanishedOnes.add("Alex");

        assertThat(foes(zombie)).isEmpty();
        assertThat(notes()).containsExactly("Part of the area near the victim is in a part of the world another"
            + " thread runs, so the effect did not reach it.");
        assertThat(host.reads).noneMatch(read -> read.contains("wolf"));
    }

    @Test
    void aFoeWhoCannotSeeTheActorIsReachedUnlessTheActorIsVanished() {
        host.nearby.addAll(List.of(sam, kim));
        host.hiddenPairs.add("Sam>Alex");

        assertThat(foes(zombie)).containsExactly(sam, kim);
        activation = activation(alex, 8);
        host.vanishedOnes.add("Alex");
        assertThat(foes(zombie)).containsExactly(kim);
        assertThat(notes()).isEmpty();
    }

    @Test
    void theBudgetStopsTheFoesButUnownedEntitiesAfterItAreStillNoted() {
        activation = activation(alex, 2);
        host.nearby.addAll(List.of(sam, kim, lee, wolf));
        host.foreign.add("wolf");

        assertThat(foes(zombie)).containsExactly(sam, kim);
        assertThat(activation.budget().exhausted()).isTrue();
        assertThat(relations.asked).containsExactly("Sam", "Kim", "Lee");
        assertThat(notes()).containsExactly("Part of the area near the victim is in a part of the world another"
            + " thread runs, so the effect did not reach it.");
    }

    private List<LivingEntity> around(LivingEntity skip, Predicate<Standing> kind) {
        return reach(skip, kind).foes();
    }

    private Nearby.Reach reach(LivingEntity skip, Predicate<Standing> kind) {
        return Nearby.foes(host, relations, activation, host.spot("landing"), 5, "the landing spot", "sample", skip,
            kind);
    }

    @Test
    void thePlaceFormSearchesAroundThePlaceAndLeavesOutTheActorAndTheSkipped() {
        host.nearby.addAll(List.of(kim, alex, wolf, sam));

        assertThat(around(kim, standing -> true)).containsExactly(wolf, sam);
        assertThat(around(null, standing -> true)).containsExactly(kim, wolf, sam);
        assertThat(host.calls).containsExactly("near landing 5.0", "near landing 5.0");
        assertThat(host.rays).containsExactly("landing > wolf", "landing > Sam", "landing > Kim", "landing > wolf",
            "landing > Sam");
        assertThat(notes()).isEmpty();
    }

    @Test
    void bothFormsSkipStatuesAndTheOwnWithoutANote() {
        host.nearby.addAll(List.of(wolf, zombie, sam));
        host.standings.put("wolf", new Standing(Kind.OWN, true));
        host.standings.put("zombie", new Standing(Kind.STATUE, false));

        assertThat(around(null, standing -> true)).containsExactly(sam);
        assertThat(foes(kim)).containsExactly(sam);
        assertThat(relations.asked).containsExactly("Sam", "Sam");
        assertThat(notes()).isEmpty();
    }

    @Test
    void bothFormsLeaveKeptMobsUnlessTheyAttackAndNameTheEffect() {
        LivingEntity guard = Fakes.living("guard");
        host.nearby.addAll(List.of(wolf, zombie, guard, sam));
        host.standings.put("wolf", new Standing(Kind.OTHER, true));
        host.standings.put("zombie", new Standing(Kind.HOSTILE, true));
        host.standings.put("guard", new Standing(Kind.ATTACKING, true));

        assertThat(around(null, standing -> true)).containsExactly(guard, sam);
        assertThat(notes()).containsExactly("sample left 2 mobs near the landing spot that are named, leashed, in a"
            + " boat or minecart, converting or kept from despawning.");

        activation = activation(alex, 8);
        host.standings.remove("wolf");
        assertThat(Nearby.foes(host, relations, activation, kim, 5, "the victim", "lightning"))
            .containsExactly(wolf, guard, sam);
        assertThat(notes()).containsExactly("lightning left 1 mob near the victim that is named, leashed, in a boat or"
            + " minecart, converting or kept from despawning.");
    }

    @Test
    void bothFormsLeaveEntitiesBehindABlockWithANoteAndWithoutTheBudget() {
        activation = activation(alex, 1);
        host.nearby.addAll(List.of(wolf, zombie, sam));
        host.behind.addAll(List.of("wolf", "zombie"));

        assertThat(around(null, standing -> true)).containsExactly(sam);
        assertThat(notes()).containsExactly("2 entities near the landing spot were behind a block, so sample did not"
            + " reach them.");

        activation = activation(alex, 1);
        host.behind.remove("zombie");
        assertThat(Nearby.foes(host, relations, activation, kim, 5, "the victim", "lightning"))
            .containsExactly(zombie);
        assertThat(notes()).containsExactly("1 entity near the victim was behind a block, so lightning did not reach"
            + " it.");
        assertThat(host.rays).endsWith("Kim > wolf", "Kim > zombie", "Kim > Sam");
    }

    @Test
    void theKindIsFilteredBeforeTheKeptNoteTheRelationAndTheBudget() {
        activation = activation(alex, 1);
        host.nearby.addAll(List.of(wolf, zombie, sam));
        host.standings.put("wolf", new Standing(Kind.OTHER, true));

        assertThat(around(null, standing -> standing.kind() != Kind.OTHER)).containsExactly(sam);
        assertThat(relations.asked).containsExactly("Sam");
        assertThat(host.rays).containsExactly("landing > Sam");
        assertThat(notes()).isEmpty();
    }

    @Test
    void thePlaceFormCountsTheKeptTheSparedAndThoseBehindABlock() {
        LivingEntity guard = Fakes.living("guard");
        LivingEntity statue = Fakes.living("statue");
        host.nearby.addAll(List.of(wolf, zombie, guard, sam, kim, lee, statue));
        host.standings.put("wolf", new Standing(Kind.OTHER, true));
        host.standings.put("zombie", new Standing(Kind.HOSTILE, true));
        host.standings.put("guard", new Standing(Kind.ATTACKING, true));
        host.standings.put("statue", new Standing(Kind.STATUE, false));
        relations.answers.put("Sam", Relation.FRIENDLY);
        relations.answers.put("Kim", Relation.UNKNOWN);
        host.behind.add("Lee");

        assertThat(reach(null, standing -> true)).isEqualTo(new Nearby.Reach(List.of(guard), 2, 2, 1, false));
        assertThat(reach(null, standing -> standing.kind() != Kind.OTHER))
            .isEqualTo(new Nearby.Reach(List.of(guard), 1, 2, 1, false));
    }

    private Nearby.Reach reach(Predicate<LivingEntity> due) {
        return Nearby.foes(host, relations, activation, host.spot("landing"), 5, "the landing spot", "sample", null,
            standing -> true, due);
    }

    @Test
    void aPlayersOnlySearchNeverReadsTheStandingOfAMob() {
        activation = activation(alex, 16);
        for (int index = 0; index < 30; index++) {
            host.nearby.add(Fakes.living("zombie " + index));
        }
        host.nearby.add(sam);

        assertThat(reach(found -> found instanceof Player).foes()).containsExactly(sam);
        assertThat(host.standingsRead).containsExactly("Sam");
        assertThat(host.rays).containsExactly("landing > Sam");
        assertThat(relations.asked).containsExactly("Sam");
        assertThat(host.reads).noneMatch(read -> read.contains("zombie"));
        assertThat(notes()).isEmpty();
    }

    @Test
    void aTargetThatIsNotDueTakesNoBudgetAndNoSightRay() {
        activation = activation(alex, 1);
        host.nearby.addAll(List.of(sam, kim));

        assertThat(reach(found -> !found.equals(sam)).foes()).containsExactly(kim);
        assertThat(host.standingsRead).containsExactly("Kim");
        assertThat(host.rays).containsExactly("landing > Kim");
        assertThat(relations.asked).containsExactly("Kim");
        assertThat(activation.budget().exhausted()).isFalse();
        assertThat(notes()).isEmpty();
    }

    @Test
    void coveredPlayersDoNotStarveOthers() {
        activation = activation(alex, 16);
        List<LivingEntity> crowd = new ArrayList<>();
        for (int index = 0; index < 20; index++) {
            crowd.add(Fakes.player("Player " + index));
        }
        host.nearby.addAll(crowd);
        List<LivingEntity> covered = crowd.subList(0, 16);

        assertThat(reach(found -> !covered.contains(found)).foes()).containsExactlyElementsOf(crowd.subList(16, 20));
        assertThat(activation.budget().exhausted()).isFalse();
        assertThat(host.rays).hasSize(4);
    }

    @Test
    void aPlayersOnlySearchStillSparesFriendsAndPlayersBehindBlocks() {
        host.nearby.addAll(List.of(sam, zombie, kim, lee));
        relations.answers.put("Sam", Relation.FRIENDLY);
        host.behind.add("Kim");

        assertThat(reach(found -> found instanceof Player))
            .isEqualTo(new Nearby.Reach(List.of(lee), 0, 1, 1, false));
        assertThat(notes()).containsExactly("1 friend near the landing spot was spared.", "1 entity near the landing"
            + " spot was behind a block, so sample did not reach it.");
    }

    @Test
    void theDueTestSeesOnlyOwnedEntitiesBesideTheActorAndTheSkippedUntilTheBudgetRunsOut() {
        activation = activation(alex, 1);
        host.nearby.addAll(List.of(alex, wolf, kim, sam, lee, zombie));
        host.foreign.add("wolf");
        List<String> asked = new ArrayList<>();

        Nearby.Reach reach = Nearby.foes(host, relations, activation, host.spot("landing"), 5, "the landing spot",
            "sample", kim, standing -> true, found -> asked.add(found.getName()));
        assertThat(reach.foes()).containsExactly(sam);
        assertThat(asked).containsExactly("Sam", "Lee");
        assertThat(activation.budget().exhausted()).isTrue();
    }

    @Test
    void foreignIsReported() {
        host.nearby.addAll(List.of(sam, wolf));

        assertThat(reach(found -> true).foreign()).isFalse();
        host.foreign.add("wolf");
        activation = activation(alex, 8);
        assertThat(reach(found -> true)).isEqualTo(new Nearby.Reach(List.of(sam), 0, 0, 0, true));
        activation = activation(alex, 8);
        assertThat(reach(found -> false)).isEqualTo(new Nearby.Reach(List.of(), 0, 0, 0, true));
    }

    @Test
    void thePlaceFormOfASpectatorReachesNoOne() {
        host.spectators.add("Alex");
        host.nearby.add(sam);

        assertThat(reach(null, standing -> true)).isSameAs(Nearby.Reach.NONE);
        assertThat(notes()).containsExactly("The effect reached no one near the landing spot: the player is in"
            + " spectator mode.");
        assertThat(host.calls).isEmpty();
    }

    /** A mock of {@code type} with a name and an id; a hostile one despawns when far away. */
    @SuppressWarnings("deprecation")
    private static <T extends LivingEntity> T mob(Class<T> type, String name) {
        T entity = mock(type);
        when(entity.getName()).thenReturn(name);
        when(entity.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
        if (entity instanceof Enemy) {
            when(entity.getRemoveWhenFarAway()).thenReturn(true);
        }
        return entity;
    }

    @Test
    void aStandingReadsStatuesPlayersAttackersHostileMobsAndOthers() {
        Player holder = mob(Player.class, "Alex");
        Zombie attacker = mob(Zombie.class, "attacker");
        when(attacker.getTarget()).thenReturn(holder);
        Zombie other = mob(Zombie.class, "other");
        Player sam = mob(Player.class, "Sam");
        when(other.getTarget()).thenReturn(sam);

        assertThat(Nearby.standing(holder, mob(ArmorStand.class, "stand"))).isEqualTo(new Standing(Kind.STATUE, false));
        assertThat(Nearby.standing(holder, mob(Mannequin.class, "doll"))).isEqualTo(new Standing(Kind.STATUE, false));
        assertThat(Nearby.standing(holder, sam)).isEqualTo(new Standing(Kind.PLAYER, false));
        assertThat(Nearby.standing(holder, attacker)).isEqualTo(new Standing(Kind.ATTACKING, false));
        assertThat(Nearby.standing(holder, other)).isEqualTo(new Standing(Kind.HOSTILE, false));
        assertThat(Nearby.standing(holder, mob(Creeper.class, "creeper"))).isEqualTo(new Standing(Kind.HOSTILE, false));
        assertThat(Nearby.standing(holder, mob(Villager.class, "villager"))).isEqualTo(new Standing(Kind.OTHER, false));
        assertThat(Nearby.standing(holder, mob(Cow.class, "cow"))).isEqualTo(new Standing(Kind.OTHER, false));
    }

    @Test
    void aStandingIsOwnForTheHoldersPetsMountsAndFellowRiders() {
        Player holder = mob(Player.class, "Alex");
        Wolf pet = mob(Wolf.class, "pet");
        UUID id = holder.getUniqueId();
        when(pet.getOwnerUniqueId()).thenReturn(id);
        Wolf stray = mob(Wolf.class, "stray");
        when(stray.getOwnerUniqueId()).thenReturn(UUID.randomUUID());
        Horse horse = mob(Horse.class, "horse");
        when(horse.getPassengers()).thenReturn(List.of(holder));
        HappyGhast ghast = mob(HappyGhast.class, "ghast");
        Boat boat = mock(Boat.class);
        when(ghast.getPassengers()).thenReturn(List.of(boat));
        when(boat.getPassengers()).thenReturn(List.of(holder));
        Villager fellow = mob(Villager.class, "fellow");
        when(fellow.getVehicle()).thenReturn(boat);
        Villager elsewhere = mob(Villager.class, "elsewhere");
        when(elsewhere.getVehicle()).thenReturn(mock(Minecart.class));

        assertThat(Nearby.standing(holder, pet)).isEqualTo(new Standing(Kind.OWN, false));
        assertThat(Nearby.standing(holder, stray)).isEqualTo(new Standing(Kind.OTHER, false));
        assertThat(Nearby.standing(holder, horse)).isEqualTo(new Standing(Kind.OWN, false));
        assertThat(Nearby.standing(holder, ghast)).isEqualTo(new Standing(Kind.OWN, false));
        assertThat(Nearby.standing(holder, fellow)).isEqualTo(new Standing(Kind.OWN, true));
        assertThat(Nearby.standing(holder, elsewhere)).isEqualTo(new Standing(Kind.OTHER, true));

        Skeleton jockey = mob(Skeleton.class, "jockey");
        Spider spider = mob(Spider.class, "spider");
        when(spider.getPassengers()).thenReturn(List.of(jockey));
        assertThat(Nearby.standing(jockey, spider)).isEqualTo(new Standing(Kind.OWN, false));
        assertThat(Nearby.standing(holder, spider)).isEqualTo(new Standing(Kind.HOSTILE, false));
    }

    @Test
    void theRidersOfAMountAreSearchedToADepth() {
        Player holder = mob(Player.class, "Alex");
        HappyGhast top = mob(HappyGhast.class, "top");
        Entity below = top;
        for (int depth = 0; depth < 12; depth++) {
            Zombie rider = mob(Zombie.class, "rider" + depth);
            when(below.getPassengers()).thenReturn(List.of(rider));
            below = rider;
        }
        when(below.getPassengers()).thenReturn(List.of(holder));
        assertThat(Nearby.standing(holder, top).kind()).isEqualTo(Kind.OTHER);
    }

    @Test
    void aMobIsKeptWhenNamedLeashedRiddenConvertingOrPersistent() {
        Player holder = mob(Player.class, "Alex");
        Zombie named = mob(Zombie.class, "named");
        when(named.customName()).thenReturn(Component.text("Bob"));
        Cow leashed = mob(Cow.class, "leashed");
        when(leashed.isLeashed()).thenReturn(true);
        Zombie boated = mob(Zombie.class, "boated");
        when(boated.getVehicle()).thenReturn(mock(Boat.class));
        Villager carted = mob(Villager.class, "carted");
        when(carted.getVehicle()).thenReturn(mock(Minecart.class));
        ZombieVillager converting = mob(ZombieVillager.class, "converting");
        when(converting.isConverting()).thenReturn(true);
        Skeleton persistent = mob(Skeleton.class, "persistent");
        persist(persistent);
        Cow cow = mob(Cow.class, "cow");
        persist(cow);
        Player player = mob(Player.class, "Sam");
        when(player.customName()).thenReturn(Component.text("Sam"));
        when(player.isLeashed()).thenReturn(true);

        for (LivingEntity kept : List.of(named, leashed, boated, carted, converting, persistent)) {
            assertThat(Nearby.standing(holder, kept).kept()).as(kept.getName()).isTrue();
        }
        assertThat(Nearby.standing(holder, cow).kept()).isFalse();
        assertThat(Nearby.standing(holder, mob(Zombie.class, "wild")).kept()).isFalse();
        assertThat(Nearby.standing(holder, player)).isEqualTo(new Standing(Kind.PLAYER, false));
        verify(player, never()).isLeashed();
    }

    @Test
    void everyMobThatConvertsIsKeptWhileItConverts() {
        Player holder = mob(Player.class, "Alex");
        Husk husk = mob(Husk.class, "husk");
        when(husk.isConverting()).thenReturn(true);
        Skeleton freezing = mob(Skeleton.class, "freezing");
        when(freezing.isConverting()).thenReturn(true);
        Piglin piglin = mob(Piglin.class, "piglin");
        when(piglin.isConverting()).thenReturn(true);
        PiglinBrute brute = mob(PiglinBrute.class, "brute");
        when(brute.isConverting()).thenReturn(true);
        Hoglin hoglin = mob(Hoglin.class, "hoglin");
        when(hoglin.isConverting()).thenReturn(true);

        for (LivingEntity kept : List.of(husk, freezing, piglin, brute, hoglin)) {
            assertThat(Nearby.standing(holder, kept)).as(kept.getName()).isEqualTo(new Standing(Kind.HOSTILE, true));
        }
        for (LivingEntity wild : List.of(mob(Husk.class, "wild husk"), mob(Skeleton.class, "wild skeleton"),
            mob(Piglin.class, "wild piglin"), mob(PiglinBrute.class, "wild brute"), mob(Hoglin.class, "wild hoglin"))) {
            assertThat(Nearby.standing(holder, wild)).as(wild.getName()).isEqualTo(new Standing(Kind.HOSTILE, false));
        }
        when(freezing.getTarget()).thenReturn(holder);
        assertThat(Nearby.standing(holder, freezing)).isEqualTo(new Standing(Kind.ATTACKING, true));
    }

    @SuppressWarnings("deprecation")
    private static void persist(LivingEntity entity) {
        when(entity.getRemoveWhenFarAway()).thenReturn(false);
    }

    @Test
    void withinMeasuresToTheNearestPointOfEachBoxAndLeavesOutWhatIsNotLiving() {
        Location place = new Location(null, 0, 64, 0);
        Zombie far = boxed(mob(Zombie.class, "far"), 2.5);
        Zombie close = boxed(mob(Zombie.class, "close"), 0.5);
        Zombie beyond = boxed(mob(Zombie.class, "beyond"), 3.5);
        Zombie dead = boxed(mob(Zombie.class, "dead"), 1);
        when(dead.isDead()).thenReturn(true);
        Zombie inside = mob(Zombie.class, "inside");
        when(inside.getBoundingBox()).thenReturn(new BoundingBox(-0.5, 63, -0.5, 0.5, 65, 0.5));
        Zombie foreign = mob(Zombie.class, "foreign");
        List<Entity> found = List.of(mock(Item.class), far, mock(Boat.class), foreign, close, beyond, dead, inside);

        assertThat(Nearby.within(place, 3, found, entity -> entity != foreign))
            .containsExactly(inside, close, far, foreign);
        verify(foreign, never()).getBoundingBox();
        verify(foreign, never()).isDead();
        assertThat(Nearby.squared(place, new BoundingBox(3, 66, -4, 4, 67, -3))).isEqualTo(9 + 4 + 9);
    }

    /** {@code entity} with a box of one block whose nearest side lies {@code distance} blocks east of the origin. */
    private static <T extends LivingEntity> T boxed(T entity, double distance) {
        when(entity.getBoundingBox()).thenReturn(new BoundingBox(distance, 64, 0, distance + 1, 65, 1));
        return entity;
    }

    @Test
    void theRadiusOptionReadsOneToTheWidest() throws Exception {
        Option<Scaled> radius = Nearby.radius(new Scaled(5, 1, 5, 9));
        assertThat(radius.fallback()).isEqualTo(new Scaled(5, 1, 5, 9));
        assertThat(read(radius, "radius: 1")).isEmpty();
        assertThat(read(radius, "radius: 16")).isEmpty();
        assertThat(read(radius, "radius: 0")).containsExactly(
            "radius is 0, which is not a number from 1 to 16, or base, per-level and max beneath it; set it to a"
                + " number from 1 to 16, or base, per-level and max beneath it.");
        assertThat(read(radius, "radius: 17")).hasSize(1);
        assertThatIllegalArgumentException().isThrownBy(() -> Nearby.radius(Scaled.constant(0)));
        assertThatIllegalArgumentException().isThrownBy(() -> Nearby.radius(new Scaled(5, 1, 5, 17)));
        assertThat(radius.description()).isEqualTo("How far it reaches, in blocks.");
        assertThat(Nearby.radius(Scaled.constant(3), "How far the damage reaches.").description())
            .isEqualTo("How far the damage reaches.");
        assertThatIllegalArgumentException().isThrownBy(() -> Nearby.radius(Scaled.constant(17), "Too far."));
    }

    /** The errors of reading {@code text} with {@code option}. */
    private static List<String> read(Option<Scaled> option, String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        ConfigReader reader = new ConfigReader(yaml, line -> { });
        OptionSchema.of(option).read(reader, "");
        return reader.errors();
    }

    /** Relations that answer by the name of the other entity, NEUTRAL by default, and write down each question. */
    private static final class ScriptedRelations implements Relations {

        final Map<String, Relation> answers = new HashMap<>();
        final List<String> asked = new ArrayList<>();
        @Nullable String friendless;

        @Override
        public Relation between(LivingEntity actor, LivingEntity other) {
            asked.add(other.getName());
            return answers.getOrDefault(other.getName(), Relation.NEUTRAL);
        }

        @Override
        public @Nullable String friendless(LivingEntity actor) {
            return friendless;
        }
    }
}
