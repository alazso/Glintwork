package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInTargets;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DamageBox;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Execution;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Host.Standing;
import so.alaz.glintwork.engine.Host.Standing.Kind;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.Pending;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class RageTest {

    private static final String RAGE = "{type: rage}";

    private final EngineTypes types = EngineTypes.empty();
    private final Host host = mock(Host.class);
    /** How each entity stands to the holder, by name; one not listed is a hostile mob. */
    private final Map<String, Standing> standings = new HashMap<>();
    /** The names of the entities another thread runs. */
    private final Set<String> foreign = new HashSet<>();
    private final AtomicLong clock = new AtomicLong(1_000);
    private final RageStore rages = new RageStore(clock::get);
    private final FakeRageView view = new FakeRageView();
    private final List<String> errors = new ArrayList<>();
    private final DefinitionParser parser;
    private final Event event = mock(Event.class);
    private final Player steve = Fakes.player("Steve");
    private final LivingEntity zombie = Fakes.living("zombie");
    private LivingEntity holder = steve;
    /** What the harm test answers for the event of a hit. */
    private boolean harms = true;
    private boolean denied;
    private EnchantmentRegistry registry;
    private Pipeline pipeline;
    private Attempt last;

    RageTest() throws Exception {
        when(host.owned(any())).thenAnswer(call -> !foreign.contains(call.<LivingEntity>getArgument(0).getName()));
        when(host.standing(any(), any())).thenAnswer(call -> standings.getOrDefault(
            call.<LivingEntity>getArgument(1).getName(), new Standing(Kind.HOSTILE, false)));
        standings.put("Alex", new Standing(Kind.PLAYER, false));
        Names names = new Names(List::<String>of, List::<String>of, List::<String>of, List::<String>of,
            List::<String>of, List::<String>of, List::<String>of);
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, host, names, mock(Protection.class), Relations.NONE, new ProjectileStats());
        RageEffects.register(types, new RageEffects.Context(host, rages, view, hit -> harms));
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("sword"), Set.of(), Set.of("common")));
        load(RAGE);
    }

    private static String file(String trigger, String extra, String effects) {
        return "config-version: 1\nmax-level: 3\ngroups: [sword]\ntriggers:\n  - trigger: " + trigger + "\n" + extra
            + "    effects: [" + effects + "]\n";
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    /** Makes the pipeline for an enchantment {@code rage} whose melee_hit trigger runs {@code effects}. */
    private void load(String effects) throws Exception {
        EnchantmentDefinition definition = parser.parse("rage", "rage.yml",
            yaml(file(BuiltInTriggers.MELEE_HIT, "", effects))).entry();
        registry = EnchantmentRegistry.of(List.of(definition));
        pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> denied, () -> new Budget(8, 8),
            (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
    }

    /** The sword of the holder with the enchantment at {@code level}. */
    private Held sword(int level) {
        return new Held(Slot.MAIN_HAND, StoredEnchant.of(ItemState.EMPTY.with("rage", level), registry));
    }

    /**
     * A melee hit of the holder with the enchantment at {@code level} on {@code victim}, whose damage is 10, as the
     * listener fires it and ends it at its MONITOR handler. Gives the damage the hit lands with.
     */
    private double hit(int level, LivingEntity victim, boolean cancelled) {
        DamageBox damage = new DamageBox(10);
        Pending pending = pipeline.pending("hit");
        pipeline.fire(BuiltInTriggers.MELEE_HIT, holder, List.of(sword(level)), pending, activation -> activation
            .set(Keys.EVENT, event).set(Keys.VICTIM, victim).set(Keys.DAMAGE, damage));
        double landed = damage.result();
        damage.settle(landed);
        pending.settle(cancelled);
        assertThat(errors).isEmpty();
        last = pipeline.trace().of(holder.getUniqueId()).getLast();
        return landed;
    }

    /** A melee hit that stands, at {@code level}, on the zombie. */
    private double hit(int level) {
        return hit(level, zombie, false);
    }

    private void pass(Duration time) {
        clock.addAndGet(time.toNanos());
    }

    /** The value of the line labelled {@code label}. */
    private String line(String label) {
        return rages.lines(() -> 0).stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow()
            .value();
    }

    private Effect rage() {
        return types.effects().find(Rage.ID).orElseThrow();
    }

    @Test
    void theFirstHitIsPlainAndBuildsOneHit() {
        assertThat(hit(3)).isEqualTo(10);

        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(view.calls).containsExactly("shown Steve action_bar x1.2 1/5");
        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(line("Hits that built rage")).isEqualTo("1");
        assertThat(line("Hits rage made stronger")).isEqualTo("0");
    }

    @ParameterizedTest
    @CsvSource({"1, 0.1", "2, 0.15", "3, 0.2"})
    void eachLaterHitIsStrongerByTheStepOfItsLevel(int level, double step) {
        List<Double> hits = new ArrayList<>();
        for (int each = 0; each < 7; each++) {
            hits.add(hit(level));
        }

        for (int each = 0; each < 7; each++) {
            assertThat(hits.get(each)).as("hit %d", each + 1).isCloseTo(10 * (1 + step * Math.min(each, 5)),
                within(1e-9));
        }
        assertThat(rages.hits(steve.getUniqueId())).isEqualTo(5);
        assertThat(line("Hits rage made stronger")).isEqualTo("6");
        assertThat(view.calls.getLast()).isEqualTo("shown Steve action_bar x" + Rage.times(1 + 5 * step) + " 5/5");
    }

    @Test
    void aHitThatStandsBuildsOnlyAtTheOutcome() {
        DamageBox damage = new DamageBox(10);
        Pending pending = pipeline.pending("hit");
        pipeline.fire(BuiltInTriggers.MELEE_HIT, steve, List.of(sword(1)), pending, activation -> activation
            .set(Keys.EVENT, event).set(Keys.VICTIM, zombie).set(Keys.DAMAGE, damage));

        assertThat(rages.hits(steve.getUniqueId())).isZero();
        assertThat(view.calls).isEmpty();

        damage.settle(damage.result());
        pending.settle(false);
        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(view.calls).hasSize(1);
    }

    @Test
    void aHitCancelledAfterTheTriggerBuildsNothing() {
        hit(1);

        assertThat(hit(1, zombie, true)).isCloseTo(11, within(1e-9));

        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(view.calls).hasSize(1);
        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.CANCELLED);
        assertThat(line("Hits that built rage")).isEqualTo("1");
    }

    @Test
    void aHitThatDealsNothingNeitherBuildsNorRefreshes() {
        hit(1);
        pass(Duration.ofSeconds(4));
        harms = false;

        hit(1);

        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(view.calls).hasSize(1);
        assertThat(line("Hits that dealt no damage")).isEqualTo("1");
        assertThat(last.notes()).contains("The hit took neither health nor absorption, as when a shield or full"
            + " resistance stops it, so rage did not rise.");
        pass(Duration.ofSeconds(1));
        assertThat(rages.hits(steve.getUniqueId())).isZero();
    }

    @Test
    void aHitAShieldOrFullResistanceStopsIsNotMadeStronger() {
        hit(1);
        hit(1);
        harms = false;

        assertThat(hit(1)).isEqualTo(10);

        assertThat(last.notes()).containsExactly("The hit took neither health nor absorption, as when a shield or full"
            + " resistance stops it, so rage did not rise.");
        assertThat(rages.hits(steve.getUniqueId())).isEqualTo(2);
        assertThat(line("Hits rage made stronger")).isEqualTo("1");
    }

    @Test
    void aTriggerThatHoldsNothingDoesNotMultiplyAHitThatTakesNothing() {
        hit(1);
        harms = false;
        DamageBox box = new DamageBox(10);

        pipeline.fire(BuiltInTriggers.MELEE_HIT, steve, List.of(sword(1)), activation -> activation
            .set(Keys.EVENT, event).set(Keys.VICTIM, zombie).set(Keys.DAMAGE, box));

        assertThat(box.result()).isEqualTo(10);
        assertThat(box.changed()).isFalse();
        assertThat(pipeline.trace().of(steve.getUniqueId()).getLast().notes()).containsExactly("The hit took neither"
            + " health nor absorption, as when a shield or full resistance stops it, so rage did not rise.");
        assertThat(rages.hits(steve.getUniqueId())).isOne();
    }

    @Test
    void rageMultipliesTheHitButNotWhatOtherEnchantmentsAdd() throws Exception {
        for (String effects : List.of(RAGE + ", {type: damage_add, amount: 2}", "{type: damage_add, amount: 2}, "
            + RAGE)) {
            load(effects);
            rages.clear();
            for (int each = 0; each < 5; each++) {
                hit(3);
            }
            assertThat(hit(3)).as(effects).isCloseTo(22, within(1e-9));
        }

        load(RAGE + ", {type: damage_multiply, factor: 2}");
        rages.clear();
        for (int each = 0; each < 5; each++) {
            hit(3);
        }
        assertThat(hit(3)).isCloseTo(40, within(1e-9));
    }

    @Test
    void aHitOnAStatueOrTheHoldersOwnPetIsNeverCountedAndAVillagerOnlyWithFoesAll() throws Exception {
        LivingEntity stand = Fakes.living("stand");
        LivingEntity wolf = Fakes.living("wolf");
        LivingEntity villager = Fakes.living("villager");
        standings.put("stand", new Standing(Kind.STATUE, false));
        standings.put("wolf", new Standing(Kind.OWN, false));
        standings.put("villager", new Standing(Kind.OTHER, false));
        hit(1);
        hit(1);

        for (LivingEntity spared : List.of(stand, wolf, villager)) {
            assertThat(hit(1, spared, false)).as(spared.getName()).isEqualTo(10);
        }
        assertThat(rages.hits(steve.getUniqueId())).isEqualTo(2);
        assertThat(line("Hits rage left alone")).isEqualTo("3");
        assertThat(last.notes()).containsExactly("Rage counts only hits on foes, and the entity struck is not one with"
            + " foes: hostile, so the hit neither used nor built rage.");

        load("{type: rage, foes: all}");
        assertThat(hit(1, villager, false)).isCloseTo(12, within(1e-9));
        assertThat(hit(1, stand, false)).isEqualTo(10);
        assertThat(hit(1, wolf, false)).isEqualTo(10);
        assertThat(rages.hits(steve.getUniqueId())).isEqualTo(3);
    }

    @Test
    void aMobHolderCountsPlayersAndMobsAttackingItButNotOtherHostileMobs() throws Exception {
        holder = Fakes.living("skeleton");
        Player alex = Fakes.player("Alex");
        LivingEntity spider = Fakes.living("spider");
        standings.put("spider", new Standing(Kind.ATTACKING, false));

        assertThat(hit(1, alex, false)).isEqualTo(10);
        assertThat(hit(1, spider, false)).isCloseTo(11, within(1e-9));
        assertThat(hit(1, zombie, false)).isEqualTo(10);
        assertThat(rages.hits(holder.getUniqueId())).isEqualTo(2);
        assertThat(view.calls).containsExactly("shown skeleton action_bar x1.1 1/5",
            "shown skeleton action_bar x1.2 2/5");

        load("{type: rage, foes: all}");
        assertThat(hit(1, zombie, false)).isCloseTo(12, within(1e-9));
        assertThat(rages.hits(holder.getUniqueId())).isEqualTo(3);
    }

    @Test
    void aVictimAnotherThreadRunsNeitherUsesNorBuildsRage() {
        hit(1);
        foreign.add("zombie");

        assertThat(hit(1)).isEqualTo(10);

        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(last.notes()).containsExactly("The victim is in a part of the world another thread runs, so rage"
            + " left the hit alone.");
    }

    @Test
    void aHitOnTheHolderItselfNeitherUsesNorBuildsRage() {
        hit(1);

        assertThat(hit(1, steve, false)).isEqualTo(10);

        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(last.notes()).containsExactly("The hit struck the holder, so the hit neither used nor built rage.");
        assertThat(line("Hits rage left alone")).isEqualTo("1");
    }

    @Test
    void aHitAnEnchantmentCausedNeitherUsesNorBuildsRage() {
        hit(1);
        double[] landed = new double[1];

        Execution.run(new Execution.Frame("paralyze", 0, new Budget(8, 8)), () -> landed[0] = hit(1));

        assertThat(landed[0]).isEqualTo(10);
        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.GENERATED);
        assertThat(rages.hits(steve.getUniqueId())).isOne();
    }

    @Test
    void aHitItsOwnEnchantmentCancelledBuildsNothing() throws Exception {
        load(RAGE + ", {type: damage_cancel}");

        hit(1, zombie, true);

        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(last.notes()).containsExactly("rage acts only on the entity a hit that stands struck.");
        assertThat(rages.hits(steve.getUniqueId())).isZero();
        assertThat(view.calls).isEmpty();
    }

    @Test
    void aTriggerThatHoldsNothingMultipliesTheHitAndBuildsAtOnce() {
        List<Double> landed = new ArrayList<>();
        for (double damage : new double[] {10, 10, 0}) {
            DamageBox box = new DamageBox(damage);
            pipeline.fire(BuiltInTriggers.MELEE_HIT, steve, List.of(sword(1)), activation -> activation
                .set(Keys.VICTIM, zombie).set(Keys.DAMAGE, box));
            landed.add(box.result());
        }

        assertThat(landed.get(0)).isEqualTo(10);
        assertThat(landed.get(1)).isCloseTo(11, within(1e-9));
        assertThat(landed.get(2)).isZero();
        assertThat(errors).isEmpty();
        assertThat(rages.hits(steve.getUniqueId())).isEqualTo(2);
        assertThat(line("Hits rage made stronger")).isEqualTo("1");
        assertThat(line("Hits that dealt no damage")).isEqualTo("1");
    }

    @Test
    void theParserRefusesRageUnderAnotherTriggerOrWithOnGenerated() {
        ConfigLoadException underDamage = catchThrowableOfType(ConfigLoadException.class, () -> parser.parse("rage",
            "rage.yml", yaml(file(BuiltInTriggers.DAMAGE_TAKEN, "", RAGE))));
        assertThat(underDamage.problems()).extracting(ConfigProblem::message).singleElement().asString()
            .contains("which acts only under the trigger melee_hit");

        ConfigLoadException generated = catchThrowableOfType(ConfigLoadException.class, () -> parser.parse("rage",
            "rage.yml", yaml(file(BuiltInTriggers.MELEE_HIT, "    on-generated: true\n", RAGE))));
        assertThat(generated.problems()).extracting(ConfigProblem::path).containsExactly("triggers[0].on-generated");
        assertThat(rage().onGenerated()).isFalse();
        assertThat(rage().stage()).isEqualTo(Effect.Stage.OUTCOME);
        assertThat(rage().triggers()).containsExactly(BuiltInTriggers.MELEE_HIT);
    }

    @Test
    void theParserRefusesAChatDisplay() {
        ConfigLoadException chat = catchThrowableOfType(ConfigLoadException.class, () -> parser.parse("rage",
            "rage.yml", yaml(file(BuiltInTriggers.MELEE_HIT, "", "{type: rage, display: chat}"))));

        assertThat(chat.problems()).extracting(ConfigProblem::path).containsExactly("triggers[0].effects[0].display");
        assertThat(chat.problems()).extracting(ConfigProblem::message).singleElement().asString()
            .contains("which is not a display");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "{type: rage, step: 1.5} | triggers[0].effects[0].step",
        "{type: rage, step: -0.1} | triggers[0].effects[0].step",
        "{type: rage, hits: 0} | triggers[0].effects[0].hits",
        "{type: rage, hits: 11} | triggers[0].effects[0].hits",
        "{type: rage, idle: 0s} | triggers[0].effects[0].idle",
        "{type: rage, idle: 2m} | triggers[0].effects[0].idle",
        "{type: rage, foes: none} | triggers[0].effects[0].foes",
        "{type: rage, reset: never} | triggers[0].effects[0].reset",
    })
    void anOptionOutsideItsRangeIsRefused(String effect, String path) {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class, () -> parser.parse("rage",
            "rage.yml", yaml(file(BuiltInTriggers.MELEE_HIT, "", effect))));

        assertThat(failure.problems()).extracting(ConfigProblem::path).containsExactly(path);
    }

    @Test
    void theDefaultsAreTheShippedNumbers() {
        assertThat(rage().options().options()).extracting(Option::name)
            .containsExactly("step", "hits", "idle", "foes", "reset", "display");
        assertThat(rage().options().options()).extracting(option -> (Object) option.fallback()).containsExactly(
            new Scaled(0.1, 0.05, 0, 1), Scaled.constant(5), Duration.ofSeconds(5), "hostile", "attacked",
            "action_bar");
        assertThat(rage().description()).contains("never in chat");
    }

    @Test
    void theResetOfTheFileDecidesWhichDamageEndsTheRage() throws Exception {
        hit(1);
        assertThat(rages.hurt(steve.getUniqueId(), false)).isNull();
        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(rages.hurt(steve.getUniqueId(), true)).isNotNull();

        load("{type: rage, reset: any}");
        hit(1);
        assertThat(rages.hurt(steve.getUniqueId(), false)).isNotNull();
        assertThat(rages.hits(steve.getUniqueId())).isZero();
        assertThat(hit(1)).isEqualTo(10);
    }

    @Test
    void aSecondSwordOfAnotherLevelSharesTheHitsAndUsesItsOwnStep() {
        hit(1);
        hit(1);

        assertThat(hit(3)).isCloseTo(14, within(1e-9));
        assertThat(hit(1)).isCloseTo(13, within(1e-9));
        assertThat(rages.hits(steve.getUniqueId())).isEqualTo(4);
    }

    @Test
    void aSwordWithFewerHitsCountsOnlyItsOwnMost() throws Exception {
        load("{type: rage, hits: 8}");
        for (int each = 0; each < 7; each++) {
            hit(1);
        }

        load("{type: rage, hits: 2}");
        assertThat(hit(1)).isCloseTo(12, within(1e-9));
        assertThat(rages.hits(steve.getUniqueId())).isEqualTo(7);
        assertThat(view.calls.getLast()).isEqualTo("shown Steve action_bar x1.2 2/2");
    }

    @Test
    void aRageThatRanOutMakesTheNextHitPlain() {
        hit(1);
        hit(1);
        hit(1);
        pass(Duration.ofSeconds(5));

        assertThat(hit(1)).isEqualTo(10);
        assertThat(rages.hits(steve.getUniqueId())).isOne();
        assertThat(line("Rage ended after idle time")).isEqualTo("1");
    }

    @Test
    void anIdleTimeOfTheFileIsKept() throws Exception {
        load("{type: rage, idle: 1s}");
        hit(1);
        pass(Duration.ofSeconds(1));

        assertThat(hit(1)).isEqualTo(10);
    }

    @Test
    void aDeniedHolderNeitherUsesNorBuildsRage() {
        hit(1);
        hit(1);
        denied = true;

        assertThat(hit(1)).isEqualTo(10);

        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.DENIED);
        assertThat(rages.hits(steve.getUniqueId())).isEqualTo(2);
    }

    @Test
    void onlyAHitThatStoodAndHurtCountsAsMadeStronger() {
        hit(1);
        hit(1, zombie, true);
        assertThat(line("Hits rage made stronger")).isEqualTo("0");
        harms = false;
        hit(1);
        assertThat(line("Hits rage made stronger")).isEqualTo("0");

        harms = true;
        hit(1);
        assertThat(line("Hits rage made stronger")).isEqualTo("1");
    }

    @ParameterizedTest
    @ValueSource(strings = {Rage.BOSS_BAR, Rage.NONE})
    void theDisplayOfTheFileIsPassedToTheView(String display) throws Exception {
        load("{type: rage, display: " + display + "}");

        hit(2);

        assertThat(view.calls).containsExactly("shown Steve " + display + " x1.15 1/5");
    }

    @Test
    void explainShowsWhatRageDid() {
        hit(1);
        assertThat(last.notes()).containsExactly("Rage is at 1 of 5 hits; the next hit deals 1.1 times the damage.");
        hit(3);
        assertThat(last.notes()).containsExactly("Rage made the hit 1.2 times as strong (1 hit).",
            "Rage is at 2 of 5 hits; the next hit deals 1.4 times the damage.");
        hit(3);
        assertThat(last.notes()).containsExactly("Rage made the hit 1.4 times as strong (2 hits).",
            "Rage is at 3 of 5 hits; the next hit deals 1.6 times the damage.");
    }

    @Test
    void aHolderWhoLeftHasNoRage() {
        pipeline.onForget(rages::forget);
        pipeline.onForget(view::forget);
        hit(1);
        hit(1);

        pipeline.forget(steve.getUniqueId());

        assertThat(line("Holders with rage")).isEqualTo("0");
        assertThat(line("Rage ended by death, world change or leaving")).isEqualTo("1");
        assertThat(view.calls).contains("forget " + steve.getUniqueId());
        assertThat(hit(1)).isEqualTo(10);
    }

    @Test
    void theTagsOfTheLineAreTheNumbersShown() {
        assertThat(new RageView.Shown(Rage.ACTION_BAR, 1.75, 5, 5).tags())
            .containsExactlyInAnyOrderEntriesOf(Map.of("multiplier", "1.75", "hits", "5", "most", "5"));
        assertThat(Rage.times(2.0)).isEqualTo("2");
        assertThat(Rage.times(1 + 0.1 * 3)).isEqualTo("1.3");
    }
}
