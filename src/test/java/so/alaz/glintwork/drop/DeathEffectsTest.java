package so.alaz.glintwork.drop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DeathBox;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigReader;

class DeathEffectsTest {

    private static final UUID STEVE = UUID.nameUUIDFromBytes(new byte[] {1});
    private static final String FAR = "The kill was handled on the killer's thread after the death, so its drops and"
        + " XP could not change.";

    private final EngineTypes types = EngineTypes.empty();
    private final Player alex = Fakes.player("Alex");
    private HeadTable heads = new HeadTable(Map.of("zombie", new HeadTable.Head("zombie_head", 100),
        "player", new HeadTable.Head(DeathBox.PLAYER_HEAD, 100),
        "wither_skeleton", new HeadTable.Head("wither_skeleton_skull", 25)));
    private double roll;
    private int draws;

    DeathEffectsTest() {
        BuiltInTriggers.register(types.triggers());
        DeathEffects.register(types, new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new UnsupportedOperationException();
            }

            @Override
            public double nextDouble() {
                draws++;
                return roll;
            }
        }, () -> heads);
    }

    private Effect effect(String id) {
        return types.effects().find(id).orElseThrow();
    }

    private Options options(String id, String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        ConfigReader reader = new ConfigReader(yaml, "test.yml", line -> { });
        Options options = effect(id).options().read(reader, "");
        assertThat(reader.problems()).isEmpty();
        return options;
    }

    /** Runs {@code id} with {@code options} at {@code level} on a kill whose death is {@code box}, and its notes. */
    private List<String> kill(String id, String options, int level, @Nullable DeathBox box) throws Exception {
        Activation activation = TestActivations.open(new Activation(BuiltInTriggers.KILL, alex, "test", level,
            Slot.MAIN_HAND), new Budget(8, 8));
        if (box != null) {
            activation.set(Keys.DEATH, box);
        }
        effect(id).apply(activation, options(id, options));
        return TestActivations.notes(activation);
    }

    private static DeathBox death(String type, int xp) {
        return new DeathBox(type, null, xp, Set.of(), Set.of());
    }

    @Test
    void dropHeadAddsTheListedHead() throws Exception {
        DeathBox box = death("zombie", 5);

        assertThat(kill(DeathEffects.HEAD, "", 1, box)).containsExactly("Added a zombie_head to the drops.");

        assertThat(box.head()).isEqualTo("zombie_head");
        assertThat(box.xp()).isEqualTo(5);
        assertThat(draws).as("odds of 100 roll nothing").isZero();
    }

    @Test
    void dropHeadNotesAnEntityHeadsYmlLeavesOut() throws Exception {
        DeathBox box = death("cow", 1);

        assertThat(kill(DeathEffects.HEAD, "", 1, box)).containsExactly("heads.yml lists no head for cow.");
        assertThat(box.changed()).isFalse();

        heads = new HeadTable(Map.of());
        assertThat(kill(DeathEffects.HEAD, "", 1, death("zombie", 1)))
            .containsExactly("heads.yml lists no head for zombie.");
    }

    @Test
    void dropHeadMissesWhenTheOddsRollFails() throws Exception {
        DeathBox missed = death("wither_skeleton", 5);
        roll = 0.25;

        assertThat(kill(DeathEffects.HEAD, "", 1, missed))
            .containsExactly("Missed the 25% odds heads.yml gives wither_skeleton.");
        assertThat(missed.head()).isNull();

        DeathBox hit = death("wither_skeleton", 5);
        roll = 0.2499;
        assertThat(kill(DeathEffects.HEAD, "", 1, hit)).containsExactly("Added a wither_skeleton_skull to the drops.");
        assertThat(hit.head()).isEqualTo("wither_skeleton_skull");
        assertThat(draws).isEqualTo(2);

        heads = new HeadTable(Map.of("stray", new HeadTable.Head("skeleton_skull", 12.5)));
        roll = 0.5;
        assertThat(kill(DeathEffects.HEAD, "", 1, death("stray", 5)))
            .containsExactly("Missed the 12.5% odds heads.yml gives stray.");
    }

    @Test
    void dropHeadNotesAFarKill() throws Exception {
        assertThat(kill(DeathEffects.HEAD, "", 1, null)).containsExactly(FAR);
        assertThat(kill(DeathEffects.XP, "factor: 2", 1, null)).containsExactly(FAR);
        assertThat(draws).isZero();
    }

    @Test
    void dropHeadAddsNoSecondHeadWhenTheDropsHoldOne() throws Exception {
        DeathBox charged = new DeathBox("zombie", null, 5, Set.of("zombie_head"), Set.of());
        assertThat(kill(DeathEffects.HEAD, "", 1, charged))
            .containsExactly("The drops already hold this head, so drop_head adds none.");
        assertThat(charged.changed()).isFalse();

        DeathBox twice = death("zombie", 5);
        kill(DeathEffects.HEAD, "", 1, twice);
        assertThat(kill(DeathEffects.HEAD, "", 1, twice))
            .containsExactly("Another enchantment already added a head to this death.");
        assertThat(twice.head()).isEqualTo("zombie_head");

        DeathBox carried = new DeathBox("player", STEVE, 5, Set.of(DeathBox.PLAYER_HEAD), Set.of());
        assertThat(kill(DeathEffects.HEAD, "", 1, carried)).containsExactly("Added a player_head to the drops.");
        DeathBox own = new DeathBox("player", STEVE, 5, Set.of(), Set.of(STEVE));
        assertThat(kill(DeathEffects.HEAD, "", 1, own))
            .containsExactly("The drops already hold this head, so drop_head adds none.");
    }

    @Test
    void killXpMultipliesTheXpByTheScaledFactor() throws Exception {
        DeathBox low = death("zombie", 10);
        assertThat(kill(DeathEffects.XP, "factor: {base: 2, per-level: 1}", 1, low))
            .containsExactly("The death drops 20 XP instead of 10.");

        DeathBox high = death("zombie", 10);
        assertThat(kill(DeathEffects.XP, "factor: {base: 2, per-level: 1}", 5, high))
            .containsExactly("The death drops 60 XP instead of 10.");
        assertThat(kill(DeathEffects.XP, "factor: 3", 1, high))
            .containsExactly("Another enchantment already raised the XP of the death to 60.");
        assertThat(kill(DeathEffects.XP, "factor: 1", 1, death("zombie", 10)))
            .containsExactly("A factor of 1 adds nothing to the 10 XP of the death.");

        DeathBox boss = death("ender_dragon", 500);
        kill(DeathEffects.XP, "factor: 6", 1, boss);
        assertThat(boss.xp()).isEqualTo(1500);
        DeathBox capped = death("ender_dragon", 500);
        kill(DeathEffects.XP, "{factor: 6, most: 200}", 1, capped);
        assertThat(capped.xp()).isEqualTo(700);
    }

    @Test
    void killXpSkipsPlayersUnlessAsked() throws Exception {
        DeathBox left = new DeathBox("player", STEVE, 7, Set.of(), Set.of());
        assertThat(kill(DeathEffects.XP, "factor: 2", 1, left))
            .containsExactly("The victim is a player and players is off, so its XP stays as it is.");
        assertThat(left.changed()).isFalse();

        DeathBox asked = new DeathBox("player", STEVE, 7, Set.of(), Set.of());
        assertThat(kill(DeathEffects.XP, "{factor: 2, players: true}", 1, asked))
            .containsExactly("The death drops 14 XP instead of 7.");
    }

    @Test
    void killXpNotesADeathWithNoXp() throws Exception {
        DeathBox box = death("zombie", 0);

        assertThat(kill(DeathEffects.XP, "factor: 5", 1, box))
            .containsExactly("The death drops no XP, so there is nothing to multiply.");
        assertThat(box.changed()).isFalse();
    }

    @Test
    void killXpRefusesMostBelowOne() throws Exception {
        DefinitionParser parser = new DefinitionParser(types,
            () -> new Vocabulary(Set.of("sword"), Set.of(), Set.of("common")));
        Map<String, String> wrong = Map.of("{type: kill_xp, factor: 2, most: 0}", "most",
            "{type: kill_xp, factor: 2, most: 100001}", "most", "{type: kill_xp, factor: 0.5}", "factor",
            "{type: kill_xp, factor: 101}", "factor", "{type: kill_xp}", "factor");
        for (Map.Entry<String, String> use : wrong.entrySet()) {
            YamlConfiguration file = file(BuiltInTriggers.KILL, use.getKey());
            assertThat(catchThrowableOfType(ConfigLoadException.class,
                () -> parser.parse("sample", "sample.yml", file)).problems()).as(use.getKey())
                .extracting(ConfigProblem::path).containsExactly("triggers[0].effects[0]." + use.getValue());
        }
    }

    @Test
    void bothAnswerOnlyKillAtTheEventStageAndOnGenerated() {
        for (String id : List.of(DeathEffects.HEAD, DeathEffects.XP)) {
            assertThat(effect(id).triggers()).as(id).containsExactly(BuiltInTriggers.KILL);
            assertThat(effect(id).stage()).as(id).isEqualTo(Effect.Stage.EVENT);
            assertThat(effect(id).onGenerated()).as(id).isTrue();
            assertThat(effect(id).description()).as(id).isNotBlank();
        }
        assertThat(effect(DeathEffects.HEAD).options().names()).isEmpty();
        assertThat(effect(DeathEffects.XP).options().names()).containsExactly("factor", "players", "most");
    }

    @Test
    void dropHeadUnderMeleeHitIsRefusedByTheParser() throws Exception {
        DefinitionParser parser = new DefinitionParser(types,
            () -> new Vocabulary(Set.of("sword"), Set.of(), Set.of("common")));

        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("sample", "sample.yml", file(BuiltInTriggers.MELEE_HIT, "{type: drop_head}")));

        assertThat(failure.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.path()).isEqualTo("triggers[0].effects[0].type");
            assertThat(problem.message()).contains("acts only under the trigger kill");
        });
        assertThat(parser.parse("sample", "sample.yml", file(BuiltInTriggers.KILL,
            "{type: drop_head}, {type: kill_xp, factor: 2}")).entry().triggers()).hasSize(1);
    }

    private static YamlConfiguration file(String trigger, String effects) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("config-version: 1\nmax-level: 5\ngroups: [sword]\ntriggers:\n  - trigger: " + trigger
            + "\n    on-generated: true\n    effects: [" + effects + "]\n");
        return yaml;
    }
}
