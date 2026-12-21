package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;
import org.bukkit.GameMode;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.glintwork.hook.XpBars;
import so.alaz.glintwork.hook.XpMath;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class XpStealTest {

    private static final String SCALED = "{type: xp_steal, points: {base: 5, per-level: 1}}";
    private static final String HOLDER = "The holder is not a player in survival or adventure mode, so no points"
        + " moved.";
    private static final String CHANGED = "The experience changed before the move, so no points moved.";

    private final List<String> calls = new ArrayList<>();
    private final FakePvp pvp = new FakePvp(calls);
    private final PvpStats stats = new PvpStats();
    private final EngineTypes types = EngineTypes.empty();
    private final DefinitionParser parser;
    private final LivingEntity self = Fakes.living("self");
    private final LivingEntity victim = Fakes.living("victim");
    private final Event event = mock(Event.class);

    XpStealTest() {
        RandomGenerator random = new RandomGenerator() {
            @Override
            public long nextLong() {
                return 0;
            }
        };
        BuiltInTriggers.register(types.triggers());
        Names names = new Names(List::of, () -> List.of("player"), List::of, List::of, List::of, Set::of, Set::of);
        PvpEffects.register(types, names, new PvpEffects.Context(pvp, () -> ItemGroups.EMPTY, random, stats));
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("sword"), Set.of(), Set.of("common")));
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    private static String file(String trigger, String extra, String effect) {
        return "config-version: 1\nmax-level: 5\ngroups: [sword]\ntriggers:\n  - trigger: " + trigger + "\n" + extra
            + "    effects: [" + effect + "]\n";
    }

    private Effect effect() {
        return types.effects().find(XpSteal.ID).orElseThrow();
    }

    /** The options of {@code effect} as a file under melee_hit gives them. */
    private Options options(String effect) throws Exception {
        TypeUse use = parser.parse("sample", "sample.yml", yaml(file(BuiltInTriggers.MELEE_HIT, "", effect)))
            .entry().triggers().getFirst().effects().getFirst();
        assertThat(use.type()).isEqualTo(XpSteal.ID);
        return use.options();
    }

    /** Runs {@code effect} for a sword hit of {@code holder} at {@code level} on the victim; gives the notes. */
    private List<String> hit(LivingEntity holder, int level, String effect) throws Exception {
        Activation activation = new Activation(BuiltInTriggers.MELEE_HIT, holder, "skillswipe", level,
            Slot.MAIN_HAND).set(Keys.VICTIM, victim).set(Keys.EVENT, event);
        effect().apply(activation, options(effect));
        return TestActivations.notes(activation);
    }

    private List<String> hit() throws Exception {
        return hit(self, 1, "{type: xp_steal}");
    }

    /** The value of the line on xp_steal. */
    private String line() {
        return stats.lines().stream().filter(line -> line.label().equals("XP steal")).findFirst().orElseThrow()
            .value();
    }

    private static String counts(long points, int steals, int empty, int alone) {
        return points + " points moved in " + steals + " steals, " + empty + " hits on victims without points, " + alone
            + " hits left alone";
    }

    /** The bar of a player who holds {@code points}. */
    private static XpBars.Bar bar(long points) {
        XpMath.Split split = XpMath.split(points);
        return new XpBars.Bar(split.level(), split.progress());
    }

    @Test
    void aHitMovesTheScaledPointsFromTheVictimToTheHolder() throws Exception {
        assertThat(hit(self, 1, SCALED)).isEmpty();
        assertThat(hit(self, 5, SCALED)).isEmpty();

        assertThat(calls).containsExactly("xp victim 160 > 155", "xp self 0 > 5", "xp victim 155 > 146",
            "xp self 5 > 14");
        assertThat(pvp.xp).containsEntry("victim", bar(146)).containsEntry("self", bar(14));
        assertThat(line()).isEqualTo(counts(14, 2, 0, 0));
    }

    @Test
    void theAmountIsRoundedToWholePointsAndIsFiveUnlessSet() throws Exception {
        hit();
        hit(self, 1, "{type: xp_steal, points: 2.5}");
        hit(self, 1, "{type: xp_steal, points: 2.4}");

        assertThat(calls).containsExactly("xp victim 160 > 155", "xp self 0 > 5", "xp victim 155 > 152",
            "xp self 5 > 8", "xp victim 152 > 150", "xp self 8 > 10");
    }

    @Test
    void aVictimWithFewerPointsGivesWhatItHas() throws Exception {
        pvp.xp.put("victim", bar(3));

        assertThat(hit(self, 5, SCALED)).isEmpty();

        assertThat(calls).containsExactly("xp victim 3 > 0", "xp self 0 > 3");
        assertThat(line()).isEqualTo(counts(3, 1, 0, 0));
    }

    @Test
    void aMobHolderStealsNothing() throws Exception {
        assertThat(hit(Fakes.living("zombie"), 1, "{type: xp_steal}")).containsExactly(HOLDER);

        assertThat(calls).isEmpty();
        assertThat(pvp.xp).containsEntry("victim", new XpBars.Bar(10, 0));
        assertThat(line()).isEqualTo(counts(0, 0, 0, 1));
    }

    @Test
    void aCreativeOrSpectatorHolderStealsNothing() throws Exception {
        for (GameMode mode : List.of(GameMode.CREATIVE, GameMode.SPECTATOR)) {
            pvp.people.put("self", new PvpServer.Person(true, false, mode, false, false));
            assertThat(hit()).containsExactly(HOLDER);
        }
        pvp.people.put("self", new PvpServer.Person(true, true, GameMode.SURVIVAL, false, false));
        assertThat(hit()).containsExactly(HOLDER);
        pvp.people.put("self", FakePvp.SURVIVOR);
        pvp.foreign.add("self");
        assertThat(hit()).containsExactly(HOLDER);

        assertThat(calls).isEmpty();
        assertThat(line()).isEqualTo(counts(0, 0, 0, 4));

        pvp.foreign.clear();
        pvp.people.put("self", new PvpServer.Person(true, false, GameMode.ADVENTURE, false, false));

        assertThat(hit()).isEmpty();
        assertThat(calls).containsExactly("xp victim 160 > 155", "xp self 0 > 5");
    }

    @Test
    void aFailedWriteOfTheHolderPutsTheVictimsPointsBack() throws Exception {
        pvp.meanwhile = () -> pvp.xp.put("self", new XpBars.Bar(2, 0));

        assertThat(hit()).containsExactly(CHANGED);

        assertThat(calls).containsExactly("xp victim 160 > 155", "xp victim 155 > 160");
        assertThat(pvp.xp).containsEntry("victim", new XpBars.Bar(10, 0)).containsEntry("self", new XpBars.Bar(2, 0));
        assertThat(line()).isEqualTo(counts(0, 0, 0, 0));
    }

    @Test
    void aHolderWriteThatThrowsPutsTheVictimsPointsBackAndThrowsOn() {
        IllegalStateException failure = new IllegalStateException("the bar is locked");
        int[] writes = {0};
        pvp.meanwhile = () -> {
            if (++writes[0] == 2) {
                throw failure;
            }
        };

        assertThat(catchThrowable(this::hit)).isSameAs(failure);

        assertThat(calls).containsExactly("xp victim 160 > 155", "xp victim 155 > 160");
        assertThat(pvp.xp).containsEntry("victim", new XpBars.Bar(10, 0)).containsEntry("self", new XpBars.Bar(0, 0));
    }

    @Test
    void eachRefusalWritesItsNote() throws Exception {
        pvp.xp.put("victim", new XpBars.Bar(0, 0));
        assertThat(hit()).containsExactly("The victim has no experience points.");
        pvp.xp.remove("victim");
        assertThat(hit()).containsExactly("The victim has no experience points.");

        pvp.xp.put("victim", new XpBars.Bar(10, 0));
        pvp.xp.put("self", bar(XpMath.MAX_POINTS));
        assertThat(hit()).containsExactly("The holder cannot hold more points.");

        pvp.xp.put("self", new XpBars.Bar(0, 0));
        pvp.xp.put("victim", new XpBars.Bar(XpMath.MAX_LEVEL + 1, 0));
        assertThat(hit()).containsExactly("A level above 21863 is not counted, so no points moved.");

        pvp.xp.put("victim", new XpBars.Bar(10, 0));
        pvp.meanwhile = () -> pvp.xp.put("victim", new XpBars.Bar(11, 0));
        assertThat(hit()).containsExactly(CHANGED);

        pvp.xp.remove("self");
        assertThat(hit()).containsExactly(HOLDER);

        assertThat(calls).isEmpty();
        assertThat(line()).isEqualTo(counts(0, 0, 2, 1));
    }

    @Test
    void aHitThatWouldKillOrAPlayerWithAContainerOpenStillGivesPoints() throws Exception {
        pvp.lethal = true;
        pvp.people.put("victim", new PvpServer.Person(true, false, GameMode.SURVIVAL, true, true));

        assertThat(hit()).isEmpty();

        assertThat(calls).containsExactly("xp victim 160 > 155", "xp self 0 > 5");
    }

    @Test
    void aVictimTheCommonRulesLeaveCountsAsLeftAlone() throws Exception {
        pvp.people.put("victim", new PvpServer.Person(true, false, GameMode.CREATIVE, false, false));

        assertThat(hit()).containsExactly("The victim is in creative mode, so xp_steal did nothing.");

        assertThat(calls).isEmpty();
        assertThat(line()).isEqualTo(counts(0, 0, 0, 1));
    }

    @Test
    void xpStealLoadsOnlyUnderTheHitTriggersAndNeverOnGenerated() throws Exception {
        assertThat(options("{type: xp_steal}").get(effect().options().options().getFirst()))
            .isEqualTo(Scaled.constant(5));
        assertThat(parser.parse("bow", "bow.yml", yaml(file(BuiltInTriggers.PROJECTILE_HIT, "",
            "{type: xp_steal}"))).entry().triggers()).hasSize(1);

        assertThat(errors(file("damage_taken", "", "{type: xp_steal}"))).containsExactly("triggers[0].effects[0]"
            + ".type is xp_steal, which acts only under the triggers melee_hit, projectile_hit; move it under one of"
            + " the triggers melee_hit, projectile_hit.");
        assertThat(errors(file(BuiltInTriggers.MELEE_HIT, "    on-generated: true\n", "{type: xp_steal}")))
            .containsExactly("triggers[0].on-generated is true, but xp_steal never runs on an event an enchantment"
                + " caused; remove on-generated.");
        assertThat(errors(file(BuiltInTriggers.MELEE_HIT, "", "{type: xp_steal, points: 0}"))).singleElement()
            .asString().startsWith("triggers[0].effects[0].points is 0");
    }

    private List<String> errors(String text) throws Exception {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("test", "test.yml", yaml(text)));
        assertThat(failure).as("the file loads").isNotNull();
        return failure.problems().stream().map(ConfigProblem::message).toList();
    }
}
