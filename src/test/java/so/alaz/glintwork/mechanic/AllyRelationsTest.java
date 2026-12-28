package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.Relations.Relation;
import so.alaz.glintwork.hook.RelationProvider;
import so.alaz.glintwork.hook.RelationSource;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

class AllyRelationsTest {

    private final AllyRig rig = new AllyRig();
    private final AllyRelations relations = rig.allied;
    private final Player steve = rig.player("Steve");
    private final Player alex = rig.player("Alex");
    private final Mob golem = rig.ally(steve, AllyProfile.IRON_GOLEM, "golem");
    private final Mob zombie = rig.ally(alex, AllyProfile.ZOMBIE, "zombie of Alex");
    /** Each pair the relations under the allies were asked for, as the names of the two. */
    private final List<String> asked = new ArrayList<>();

    /** Has the relations under the allies give {@code answer} for Steve and Alex, either way, and neutral otherwise. */
    private void between(Relation answer) {
        rig.relations = (actor, other) -> {
            asked.add(actor.getName() + " " + other.getName());
            return actor == steve && other == alex || actor == alex && other == steve ? answer : Relation.NEUTRAL;
        };
    }

    @Test
    void anAllyIsAFriendOfItsOwnerAndOfTheOtherAlliesOfItsOwner() {
        Mob wolf = rig.ally(steve, AllyProfile.WOLF, "wolf");
        between(Relation.HOSTILE);
        rig.elsewhere.add(steve);

        assertThat(relations.between(steve, golem)).isEqualTo(Relation.FRIENDLY);
        assertThat(relations.between(golem, steve)).isEqualTo(Relation.FRIENDLY);
        assertThat(relations.between(golem, wolf)).isEqualTo(Relation.FRIENDLY);
        assertThat(asked).isEmpty();
    }

    @Test
    void anAllyOfAFriendIsAFriend() {
        between(Relation.FRIENDLY);

        assertThat(relations.between(steve, zombie)).isEqualTo(Relation.FRIENDLY);
        assertThat(relations.between(zombie, steve)).isEqualTo(Relation.FRIENDLY);
        assertThat(relations.between(golem, zombie)).isEqualTo(Relation.FRIENDLY);
        assertThat(asked).containsExactly("Steve Alex", "Alex Steve", "Steve Alex");
    }

    @Test
    void anAllyOfAPlayerWhoIsNoFriendStandsAsThatPlayer() {
        between(Relation.NEUTRAL);
        assertThat(relations.between(steve, zombie)).isEqualTo(Relation.NEUTRAL);

        between(Relation.HOSTILE);
        assertThat(relations.between(steve, zombie)).isEqualTo(Relation.HOSTILE);
        assertThat(relations.between(zombie, golem)).isEqualTo(Relation.HOSTILE);

        between(Relation.UNKNOWN);
        assertThat(relations.between(zombie, steve)).isEqualTo(Relation.UNKNOWN);
        assertThat(asked).containsExactly("Steve Alex", "Steve Alex", "Alex Steve", "Alex Steve");
    }

    @Test
    void anOwnerOnAnotherThreadIsUnknownAndNotAskedAbout() {
        between(Relation.FRIENDLY);
        rig.elsewhere.add(alex);

        assertThat(relations.between(steve, zombie)).isEqualTo(Relation.UNKNOWN);
        assertThat(relations.between(zombie, steve)).isEqualTo(Relation.UNKNOWN);
        assertThat(relations.between(golem, zombie)).isEqualTo(Relation.UNKNOWN);
        assertThat(relations.between(zombie, golem)).isEqualTo(Relation.UNKNOWN);
        assertThat(asked).isEmpty();

        assertThat(relations.between(alex, zombie)).isEqualTo(Relation.FRIENDLY);
    }

    @Test
    void anOwnerWhoLeftIsNeutralAndNotAskedAbout() {
        between(Relation.FRIENDLY);
        rig.online.remove(alex.getUniqueId());
        rig.elsewhere.add(steve);

        assertThat(relations.between(steve, zombie)).isEqualTo(Relation.NEUTRAL);
        assertThat(relations.between(zombie, steve)).isEqualTo(Relation.NEUTRAL);
        assertThat(relations.between(golem, zombie)).isEqualTo(Relation.NEUTRAL);
        assertThat(relations.between(zombie, golem)).isEqualTo(Relation.NEUTRAL);
        assertThat(asked).isEmpty();
    }

    @Test
    void aPairWithoutAnAllyAndAnEntityWithItselfGetTheAnswerOfTheRelations() {
        Zombie wild = AllyRig.mob(Zombie.class, "wild");
        rig.elsewhere.add(steve);
        rig.relations = (actor, other) -> {
            asked.add(actor.getName() + " " + other.getName());
            return actor == other ? Relation.NEUTRAL : Relation.HOSTILE;
        };

        assertThat(relations.between(steve, alex)).isEqualTo(Relation.HOSTILE);
        assertThat(relations.between(wild, steve)).isEqualTo(Relation.HOSTILE);
        assertThat(relations.between(golem, golem)).isEqualTo(Relation.NEUTRAL);
        assertThat(relations.between(steve, steve)).isEqualTo(Relation.NEUTRAL);
        assertThat(asked).containsExactly("Steve Alex", "wild Steve", "golem golem", "Steve Steve");
    }

    @Test
    void aMobThatIsNoAllyStandsToAnAllyAsToItsOwner() {
        Zombie wild = AllyRig.mob(Zombie.class, "wild");
        rig.relations = (actor, other) -> {
            asked.add(actor.getName() + " " + other.getName());
            return Relation.HOSTILE;
        };

        assertThat(relations.between(wild, golem)).isEqualTo(Relation.HOSTILE);
        assertThat(relations.between(golem, wild)).isEqualTo(Relation.HOSTILE);
        assertThat(asked).containsExactly("wild Steve", "Steve wild");
    }

    @Test
    void thePluginGivesEveryConsumerTheRelationsWithTheAlliesInThem() throws IOException {
        Path file = Path.of("src/main/java/so/alaz/glintwork/GlintworkPlugin.java");
        assertThat(file).isRegularFile();
        String plugin = Files.readString(file);

        assertThat(plugin)
            .contains("relations = new AllyRelations(relationProvider, allies, getServer()::getPlayer, host::owned);")
            .contains("new BukkitHost(scheduler, () -> groups.get(), allies::owner)")
            .contains("new Extras(relations, getServer()::isOwnedByCurrentRegion, allies::owner)");
        String others = plugin.replace("private RelationProvider relationProvider;", "")
            .replace("relationProvider = new RelationProvider(", "")
            .replace("new AllyRelations(relationProvider, ", "")
            .replace("HookStatus.summary(\"Relations\", relationProvider.statuses())", "")
            .replace(".section(\"Relations\", relationProvider::lines)", "")
            .replace("Threads.of(getServer()), relationProvider, getLogger()::info,", "");
        assertThat(others).as("the relations without the allies go to the log, the diagnostics and the service only,"
            + " which adds and removes the relation sources of other plugins").doesNotContain("relationProvider");
    }

    @Test
    void aFriendlyAnswerOfAnAddedSourceMakesThePairFriendly() {
        RelationProvider provider = new RelationProvider(List.of(source("Scoreboard teams",
            (actor, other) -> Relation.NEUTRAL)), (key, error) -> { }, Clock.systemUTC());
        AllyRelations allied = new AllyRelations(provider, rig.allies, rig.online::get, rig.host::owned);

        assertThat(allied.between(steve, alex)).isEqualTo(Relation.NEUTRAL);
        assertThat(allied.between(golem, zombie)).isEqualTo(Relation.NEUTRAL);

        RelationSource parties = source("Parties", (actor, other) -> {
            asked.add(actor.getName() + " " + other.getName());
            return actor == steve && other == alex || actor == alex && other == steve ? Relation.FRIENDLY
                : Relation.NEUTRAL;
        });
        assertThat(provider.add(parties, (key, error) -> { })).isTrue();

        assertThat(allied.between(steve, alex)).isEqualTo(Relation.FRIENDLY);
        assertThat(allied.between(zombie, steve)).isEqualTo(Relation.FRIENDLY);
        assertThat(allied.between(golem, zombie)).isEqualTo(Relation.FRIENDLY);
        assertThat(asked).containsExactly("Steve Alex", "Alex Steve", "Steve Alex");

        provider.remove(parties);

        assertThat(allied.between(steve, alex)).isEqualTo(Relation.NEUTRAL);
    }

    /** A relation source named {@code name} that is on and answers as {@code answer} does. */
    private static RelationSource source(String name, BiFunction<LivingEntity, LivingEntity, Relation> answer) {
        return new RelationSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public HookStatus status() {
                return new HookStatus(name, HookState.ON, null, null);
            }

            @Override
            public Relation between(LivingEntity actor, LivingEntity other) {
                return answer.apply(actor, other);
            }
        };
    }

    @Test
    void friendlessPassesThrough() {
        Relations scripted = new Relations() {
            @Override
            public Relation between(LivingEntity actor, LivingEntity other) {
                return Relation.NEUTRAL;
            }

            @Override
            public @Nullable String friendless(LivingEntity actor) {
                return actor == alex ? null : actor.getName() + " is on no scoreboard team";
            }
        };
        AllyRelations wrapped = new AllyRelations(scripted, rig.allies, rig.online::get, rig.host::owned);

        assertThat(wrapped.friendless(steve)).isEqualTo("Steve is on no scoreboard team");
        assertThat(wrapped.friendless(golem)).isEqualTo("golem is on no scoreboard team");
        assertThat(wrapped.friendless(alex)).isNull();
    }
}
