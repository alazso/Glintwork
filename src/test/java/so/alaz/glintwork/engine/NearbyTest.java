package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
        return Nearby.foes(host, relations, activation, center, 5, "the victim");
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, 16.5})
    void aRadiusOutsideTheReachIsRefused(double radius) {
        assertThatIllegalArgumentException().isThrownBy(() -> friends(radius));
        assertThatIllegalArgumentException().isThrownBy(() -> Nearby.foes(host, relations, activation, kim, radius,
            "the victim"));
    }

    @Test
    void theWidestRadiusIsAccepted() {
        assertThat(friends(16)).isEmpty();
        assertThat(Nearby.foes(host, relations, activation, kim, 16, "the victim")).isEmpty();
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
