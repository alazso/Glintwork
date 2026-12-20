package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Trident;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Shot;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.glintwork.engine.bukkit.CopiedData;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class MultiArrowTest {

    private final EngineTypes types = EngineTypes.empty();
    private final FakeVolleys volleys = new FakeVolleys();
    private final ProjectileStats stats = new ProjectileStats();
    private final DefinitionParser parser;
    private final Player steve = Fakes.player("Steve");
    private final Vector flight = new Vector(0, 0, 3);
    private final Arrow arrow = mock(Arrow.class);

    MultiArrowTest() {
        BuiltInTriggers.register(types.triggers());
        FakeWebs webs = new FakeWebs();
        ProjectileEffects.register(types, new ProjectileEffects.Context(volleys, webs.placer(), webs,
            webs.ledger(stats), stats));
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("bow"), Set.of(), Set.of("common")));
        when(arrow.getUniqueId()).thenReturn(UUID.randomUUID());
        when(arrow.getPersistentDataContainer()).thenReturn(new CopiedData());
        when(arrow.getVelocity()).thenAnswer(call -> flight.clone());
        when(arrow.getFireTicks()).thenReturn(-1);
    }

    private static String file(String trigger, String extra, String effect) {
        return "config-version: 1\nmax-level: 5\ngroups: [bow]\ntriggers:\n  - trigger: " + trigger + "\n" + extra
            + "    effects: [" + effect + "]\n";
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    private Effect effect() {
        return types.effects().find(MultiArrow.ID).orElseThrow();
    }

    /** The options of {@code effect} as a file under projectile_launch gives them. */
    private Options options(String effect) throws Exception {
        TriggerBinding binding = parser.parse("sample", "sample.yml",
            yaml(file(BuiltInTriggers.PROJECTILE_LAUNCH, "", effect))).entry().triggers().getFirst();
        TypeUse use = binding.effects().getFirst();
        assertThat(use.type()).isEqualTo(MultiArrow.ID);
        return use.options();
    }

    /** Runs {@code effect} at {@code level} for {@code projectile} Steve shot, with {@code budget}; gives the notes. */
    private List<String> shoot(String effect, int level, Object projectile, Budget budget) throws Exception {
        Activation activation = new Activation(BuiltInTriggers.PROJECTILE_LAUNCH, steve, "multiarrow", level,
            Slot.MAIN_HAND).set(Keys.SHOT, new Shot(UUID.randomUUID(), UUID.randomUUID(), false, false,
            "minecraft:bow"));
        if (projectile instanceof org.bukkit.entity.Projectile shot) {
            activation.set(Keys.PROJECTILE, shot);
        }
        TestActivations.open(activation, budget);
        effect().apply(activation, options(effect));
        return TestActivations.notes(activation);
    }

    private List<String> shoot(String effect, int level) throws Exception {
        return shoot(effect, level, arrow, new Budget(8, 8));
    }

    /** The angles in degrees between the flight of the arrow and each extra arrow, with the side of each. */
    private List<Double> angles() {
        return volleys.launches.stream().map(launch -> Math.signum(launch.velocity().getX())
            * Math.toDegrees(launch.velocity().angle(flight))).map(angle -> Math.round(angle * 1000) / 1000.0)
            .toList();
    }

    /** The value of the line on extra arrows. */
    private String line() {
        assertThat(stats.lines().getFirst().label()).isEqualTo("Extra arrows");
        return stats.lines().getFirst().value();
    }

    @ParameterizedTest
    @CsvSource({"1, 1", "2, 2", "3, 3", "4, 4", "5, 5"})
    void eachLevelBringsOneExtraArrowMore(int level, int extras) throws Exception {
        assertThat(shoot("{type: multi_arrow, arrows: {base: 1, per-level: 1}, spread: 10}", level)).isEmpty();

        assertThat(volleys.launches).hasSize(extras).allSatisfy(launch -> {
            assertThat(launch.shooter()).isSameAs(steve);
            assertThat(launch.arrow()).isSameAs(arrow);
            assertThat(launch.velocity().length()).isCloseTo(3, within(1e-9));
            assertThat(launch.fireTicks()).isEqualTo(-1);
        });
        assertThat(volleys.launches).extracting(FakeVolleys.Launch::extra).doesNotHaveDuplicates();
    }

    @Test
    void theDefaultsAreOneMoreExtraArrowPerLevelTenDegreesApart() throws Exception {
        shoot("{type: multi_arrow}", 3);

        assertThat(angles()).containsExactly(10.0, -10.0, 20.0);
    }

    @Test
    void theExtraArrowsAreFannedOutAtTheSpread() throws Exception {
        shoot("{type: multi_arrow, arrows: 4, spread: 5}", 1);

        assertThat(angles()).containsExactly(5.0, -5.0, 10.0, -10.0);
    }

    @Test
    void onAWeaponWithMultishotTheFanStartsBeyondItsSideArrows() throws Exception {
        volleys.weapon = new VolleyServer.Weapon(true, false);

        shoot("{type: multi_arrow, arrows: 3, spread: 10}", 1);

        assertThat(angles()).containsExactly(20.0, -20.0, 30.0);
    }

    @Test
    void theExtraArrowsTakeNothingFromTheBudget() throws Exception {
        Budget empty = new Budget(0, 0);

        shoot("{type: multi_arrow, arrows: 16}", 1, arrow, empty);

        assertThat(volleys.launches).hasSize(16);
        assertThat(empty.exhausted()).isFalse();
        assertThat(empty.takeTarget()).isFalse();
    }

    @Test
    void flameSetsTheExtraArrowsOnFireForAHundredSeconds() throws Exception {
        volleys.weapon = new VolleyServer.Weapon(false, true);
        shoot("{type: multi_arrow, arrows: 1}", 1);
        when(arrow.getFireTicks()).thenReturn(2400);
        shoot("{type: multi_arrow, arrows: 1}", 1);
        volleys.weapon = VolleyServer.Weapon.PLAIN;
        when(arrow.getFireTicks()).thenReturn(100);
        shoot("{type: multi_arrow, arrows: 1}", 1);

        assertThat(volleys.launches).extracting(FakeVolleys.Launch::fireTicks)
            .containsExactly(MultiArrow.FLAME_TICKS, 2400, 100);
    }

    @Test
    void aTridentGetsANoteAndNoExtraArrow() throws Exception {
        Trident trident = mock(Trident.class);

        assertThat(shoot("{type: multi_arrow}", 3, trident, new Budget(8, 8)))
            .containsExactly("Extra arrows follow only arrows, and the projectile is a trident.");

        assertThat(volleys.launches).isEmpty();
        assertThat(line()).isEqualTo("0 of 0 launched, 0 cancelled by a plugin, 1 refused on a"
            + " trident, 0 passed through an entity, 0 block hits cancelled, 0 removed after landing");
    }

    @Test
    void aProjectileThatIsNoArrowOrNoProjectileShootsNothing() throws Exception {
        assertThat(shoot("{type: multi_arrow}", 3, mock(Snowball.class), new Budget(8, 8))).isEmpty();
        assertThat(shoot("{type: multi_arrow}", 3, null, new Budget(8, 8))).isEmpty();

        assertThat(volleys.launches).isEmpty();
        assertThat(line()).startsWith("0 of 0 launched, 0 cancelled by a plugin, 0 refused");
    }

    @Test
    void aGoneShooterGetsANoteAndNoExtraArrow() throws Exception {
        volleys.gone.add(steve);

        assertThat(shoot("{type: multi_arrow}", 3))
            .containsExactly("The shooter is gone, so no extra arrow was shot.");

        assertThat(volleys.launches).isEmpty();
    }

    @Test
    void extraArrowsAPluginCancelledAreNotedAndCounted() throws Exception {
        volleys.cancelling = 1;
        assertThat(shoot("{type: multi_arrow, arrows: 3}", 1))
            .containsExactly("A plugin cancelled the launch of 1 of the 3 extra arrows.");
        volleys.cancelling = 1;
        assertThat(shoot("{type: multi_arrow, arrows: 1}", 1))
            .containsExactly("A plugin cancelled the launch of the extra arrow.");

        assertThat(volleys.launches).hasSize(4);
        assertThat(volleys.extras()).hasSize(2);
        assertThat(line()).isEqualTo("2 of 4 launched, 2 cancelled by a plugin, 0 refused on a"
            + " trident, 0 passed through an entity, 0 block hits cancelled, 0 removed after landing");
    }

    @Test
    void theEffectActsOnlyUnderProjectileLaunchAndNeverOnAGeneratedLaunch() throws Exception {
        Effect effect = effect();
        assertThat(effect.triggers()).containsExactly(BuiltInTriggers.PROJECTILE_LAUNCH);
        assertThat(effect.onGenerated()).isFalse();
        assertThat(effect.stage()).isEqualTo(Effect.Stage.OUTCOME);
        assertThat(effect.description()).startsWith("Shoots extra arrows beside the arrow");
        assertThat(effect.options().options()).extracting(Option::name).containsExactly("arrows", "spread");

        ConfigLoadException underHit = catchThrowableOfType(ConfigLoadException.class, () -> parser.parse("sample",
            "sample.yml", yaml(file(BuiltInTriggers.PROJECTILE_HIT, "", "{type: multi_arrow}"))));
        assertThat(underHit.problems()).extracting(ConfigProblem::message).singleElement().asString()
            .contains("which acts only under the trigger projectile_launch");
        ConfigLoadException generated = catchThrowableOfType(ConfigLoadException.class, () -> parser.parse("sample",
            "sample.yml", yaml(file(BuiltInTriggers.PROJECTILE_LAUNCH, "    on-generated: true\n",
                "{type: multi_arrow}"))));
        assertThat(generated.problems()).extracting(ConfigProblem::path).containsExactly("triggers[0].on-generated");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "{type: multi_arrow, arrows: 0} | triggers[0].effects[0].arrows",
        "{type: multi_arrow, arrows: 17} | triggers[0].effects[0].arrows",
        "{type: multi_arrow, spread: 46} | triggers[0].effects[0].spread",
        "{type: multi_arrow, spread: -1} | triggers[0].effects[0].spread",
    })
    void anOptionOutsideItsRangeIsRefused(String effect, String path) {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class, () -> parser.parse("sample",
            "sample.yml", yaml(file(BuiltInTriggers.PROJECTILE_LAUNCH, "", effect))));
        assertThat(failure.problems()).extracting(ConfigProblem::path).containsExactly(path);
    }
}
