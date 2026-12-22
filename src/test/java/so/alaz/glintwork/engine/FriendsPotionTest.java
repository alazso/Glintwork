package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class FriendsPotionTest {

    private static final String SPEED = "{type: friends_potion, potions: speed, duration: 5s}";
    private static final String SKIPPED = " is a friend, but friends_potion never gives to the attacker or the victim"
        + " of the trigger.";

    private final RecordingHost host = new RecordingHost();
    private final RecordingProtection protection = new RecordingProtection(host);
    private final EngineTypes types = EngineTypes.empty();
    private final List<String> errors = new ArrayList<>();
    private final Map<String, Relations.Relation> relationOf = new HashMap<>();
    private @Nullable String friendless;
    private final Relations relations = new Relations() {
        @Override
        public Relation between(LivingEntity actor, LivingEntity other) {
            return relationOf.getOrDefault(other.getName(), Relation.NEUTRAL);
        }

        @Override
        public @Nullable String friendless(LivingEntity actor) {
            return friendless;
        }
    };
    private final DefinitionParser parser;
    private final Player alex = Fakes.player("Alex");
    private final Player sam = Fakes.player("Sam");
    private final Player kim = Fakes.player("Kim");
    private final Player lee = Fakes.player("Lee");
    private int level = 1;
    private int targets = 8;
    private Attempt last;

    FriendsPotionTest() {
        Names names = new Names(() -> List.of("speed", "regeneration", "haste", "poison", "glowing", "instant_health"),
            List::<String>of, List::<String>of, List::<String>of, List::<String>of, List::<String>of,
            List::<String>of);
        host.beneficial.addAll(Set.of("speed", "regeneration", "haste", "instant_health"));
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, host, names, protection, relations, new ProjectileStats());
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("armor"), Set.of(), Set.of("common")));
        relationOf.put("Sam", Relations.Relation.FRIENDLY);
        relationOf.put("Kim", Relations.Relation.FRIENDLY);
        host.nearby.addAll(List.of(alex, sam, Fakes.living("zombie"), kim, lee));
    }

    private static String file(String trigger, String effect) {
        return "config-version: 1\nmax-level: 10\ngroups: [armor]\ntriggers:\n  - trigger: " + trigger + "\n"
            + "    effects: [" + effect + "]\n";
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    /** Fires {@code effect} on {@code trigger} for Alex at {@link #level} with {@code seed}; returns the host calls. */
    private List<String> fire(String trigger, String effect, Consumer<Activation> seed) throws Exception {
        return fire(Attempt.Outcome.FIRED, trigger, effect, seed);
    }

    /** Fires {@code effect} as the other {@code fire} does, into an attempt that ends {@code outcome}. */
    private List<String> fire(Attempt.Outcome outcome, String trigger, String effect, Consumer<Activation> seed)
        throws Exception {
        EnchantmentDefinition definition = parser.parse("sample", "sample.yml", yaml(file(trigger, effect))).entry();
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition));
        Pipeline pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> false,
            () -> new Budget(targets, 4), (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        host.calls.clear();
        pipeline.fire(trigger, alex, List.of(new Held(Slot.CHEST,
            StoredEnchant.of(ItemState.EMPTY.with("sample", level), registry))), seed);
        assertThat(errors).isEmpty();
        last = pipeline.trace().of(alex.getUniqueId()).getLast();
        assertThat(last.outcome()).isEqualTo(outcome);
        return List.copyOf(host.calls);
    }

    /** Fires {@code effect} on a trigger with no attacker and no victim. */
    private List<String> around(String effect) throws Exception {
        return fire("sneak", effect, activation -> {
        });
    }

    /** Fires {@code effect} as {@link #around} does, into an attempt that gave no one anything. */
    private List<String> unchanged(String effect) throws Exception {
        return fire(Attempt.Outcome.UNCHANGED, "sneak", effect, activation -> {
        });
    }

    private List<ConfigProblem> problems(String effect) throws Exception {
        YamlConfiguration file = yaml(file("sneak", effect));
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("sample", "sample.yml", file));
        assertThat(failure).as(effect).isNotNull();
        return failure.problems();
    }

    @Test
    void eachFriendWithinTheRadiusGetsEveryListedPotion() throws Exception {
        level = 2;
        assertThat(around("{type: friends_potion, potions: [speed, regeneration], duration: 5s}")).containsExactly(
            "near Alex 8.0", "potion Sam speed 1 100", "potion Sam regeneration 1 100", "potion Kim speed 1 100",
            "potion Kim regeneration 1 100");
        assertThat(protection.asked).isEmpty();
        assertThat(last.notes()).isEmpty();

        level = 3;
        assertThat(around("{type: friends_potion, potions: haste, level: 1, duration: 5s, duration-per-level: 2s}"))
            .containsExactly("near Alex 8.0", "potion Sam haste 0 180", "potion Kim haste 0 180");
    }

    @Test
    void theHolderGetsThemOnlyWithHolderTrue() throws Exception {
        relationOf.put("Alex", Relations.Relation.FRIENDLY);
        assertThat(around(SPEED)).containsExactly("near Alex 8.0", "potion Sam speed 0 100", "potion Kim speed 0 100");
        assertThat(around("{type: friends_potion, potions: speed, duration: 5s, holder: false}"))
            .containsExactly("near Alex 8.0", "potion Sam speed 0 100", "potion Kim speed 0 100");

        targets = 1;
        assertThat(around("{type: friends_potion, potions: speed, duration: 5s, holder: true}")).containsExactly(
            "potion Alex speed 0 100", "near Alex 8.0", "potion Sam speed 0 100");
    }

    @Test
    void theTriggersAttackerAndVictimGetNothingEvenAsFriends() throws Exception {
        targets = 1;
        assertThat(fire("death", SPEED, activation -> activation.set(Keys.ATTACKER, sam)))
            .containsExactly("near Alex 8.0", "potion Kim speed 0 100");
        assertThat(last.notes()).containsExactly("The attacker" + SKIPPED);

        targets = 8;
        assertThat(fire("melee_hit", SPEED, activation -> activation.set(Keys.VICTIM, kim)
            .set(Keys.DAMAGE, new DamageBox(6)))).containsExactly("near Alex 8.0", "potion Sam speed 0 100");
        assertThat(last.notes()).containsExactly("The victim" + SKIPPED);

        assertThat(fire(Attempt.Outcome.UNCHANGED, "damage_taken", SPEED, activation -> activation.set(Keys.ATTACKER,
            sam).set(Keys.VICTIM, kim).set(Keys.DAMAGE, new DamageBox(6)))).containsExactly("near Alex 8.0");
        assertThat(last.notes()).containsExactly("The attacker" + SKIPPED, "The victim" + SKIPPED);

        assertThat(fire("death", SPEED, activation -> activation.set(Keys.ATTACKER, lee)))
            .containsExactly("near Alex 8.0", "potion Sam speed 0 100", "potion Kim speed 0 100");
        assertThat(last.notes()).isEmpty();
    }

    @Test
    void eachFriendTakesOneTargetAndTheBudgetStopsTheRest() throws Exception {
        targets = 1;
        assertThat(around("{type: friends_potion, potions: [speed, regeneration], duration: 5s}")).containsExactly(
            "near Alex 8.0", "potion Sam speed 0 100", "potion Sam regeneration 0 100");
        assertThat(last.notes()).containsExactly("The budget of targets or blocks ran out, so the effect stopped"
            + " early.");

        targets = 0;
        assertThat(unchanged(SPEED)).containsExactly("near Alex 8.0");
        assertThat(last.notes()).containsExactly("The budget of targets or blocks ran out, so the effect stopped"
            + " early.");
    }

    @Test
    void harmfulNeutralPotionsAndInstantHealthAreRefusedWhenTheFileLoads() throws Exception {
        assertThat(problems("{type: friends_potion, potions: [speed, poison, glowing, instant_health],"
            + " duration: 5s}")).extracting(ConfigProblem::message).containsExactly(
            "triggers[0].effects[0].potions[1] is \"poison\", which is not a helpful potion effect; use one of:"
                + " haste, regeneration, speed.",
            "triggers[0].effects[0].potions[2] is \"glowing\", which is not a helpful potion effect; use one of:"
                + " haste, regeneration, speed.",
            "triggers[0].effects[0].potions[3] is \"instant_health\", which is not a helpful potion effect; use one"
                + " of: haste, regeneration, speed.");
        assertThat(problems("{type: friends_potion, potions: poison, duration: 5s}")).extracting(ConfigProblem::path)
            .containsExactly("triggers[0].effects[0].potions");

        Map<String, String> wrong = Map.of("{type: friends_potion, duration: 5s}", "potions",
            "{type: friends_potion, potions: []}", "potions", "{type: friends_potion, potions: speed}", "duration",
            "{type: friends_potion, potions: speed, duration: 2h}", "duration",
            "{type: friends_potion, potions: speed, duration: 5s, radius: 17}", "radius",
            "{type: friends_potion, potions: speed, duration: 5s, holder: yes please}", "holder",
            "{type: friends_potion, potions: speed, duration: 5s, renew: 2h}", "renew",
            "{type: friends_potion, potions: speed, duration: 5s, renew: soon}", "renew");
        for (Map.Entry<String, String> use : wrong.entrySet()) {
            assertThat(problems(use.getKey())).as(use.getKey()).extracting(ConfigProblem::path)
                .contains("triggers[0].effects[0]." + use.getValue());
        }
    }

    @Test
    void itRunsOnceTheEventStandsUnderAnyTriggerAndOnGenerated() throws Exception {
        Effect effect = types.effects().find(BuiltInEffects.FRIENDS_POTION).orElseThrow();
        assertThat(effect.triggers()).isEmpty();
        assertThat(effect.onGenerated()).isTrue();
        assertThat(effect.stage()).isEqualTo(Effect.Stage.OUTCOME);
        assertThat(effect.description()).contains("never gives them to the attacker or the victim of the trigger");
        assertThat(effect.options().names()).containsExactly("potions", "level", "duration", "duration-per-level",
            "radius", "holder", "renew");

        for (boolean cancelled : List.of(false, true)) {
            EnchantmentDefinition definition = parser.parse("sample", "sample.yml", yaml(file("melee_hit", SPEED)))
                .entry();
            EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition));
            Pipeline pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> false,
                () -> new Budget(8, 4), (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
            Pending pending = pipeline.pending("hit");
            host.calls.clear();
            pipeline.fire("melee_hit", alex, List.of(new Held(Slot.MAIN_HAND,
                StoredEnchant.of(ItemState.EMPTY.with("sample", 1), registry))), pending, activation -> activation
                .set(Keys.VICTIM, lee).set(Keys.DAMAGE, new DamageBox(6)));
            assertThat(host.calls).isEmpty();
            pending.settle(cancelled);
            assertThat(host.calls).as("cancelled %s", cancelled).isEqualTo(cancelled ? List.of()
                : List.of("near Alex 8.0", "potion Sam speed 0 100", "potion Kim speed 0 100"));
        }
        assertThat(errors).isEmpty();
    }

    @Test
    void noFriendIsNotedWithTheReason() throws Exception {
        friendless = "the player is on no scoreboard team";
        assertThat(unchanged(SPEED)).isEmpty();
        assertThat(last.notes()).containsExactly("No friend was found: the player is on no scoreboard team.");

        friendless = null;
        relationOf.clear();
        assertThat(unchanged(SPEED)).containsExactly("near Alex 8.0");
        assertThat(last.notes()).containsExactly("No friend was within 8 blocks.");

        relationOf.put("Sam", Relations.Relation.UNKNOWN);
        assertThat(unchanged(SPEED)).containsExactly("near Alex 8.0");
        assertThat(last.notes()).containsExactly("The relation check failed for 1 player within 8 blocks, so it did"
            + " not count as a friend.");

        host.spectators.add("Alex");
        assertThat(unchanged(SPEED)).isEmpty();
        assertThat(last.notes()).containsExactly("No friend was found: the player is in spectator mode.");
    }

    @Test
    void aFriendWithEnoughLeftIsSkippedAndTakesNoTarget() throws Exception {
        targets = 1;
        host.active.put("Sam speed", new RecordingHost.Active(0, 100));

        assertThat(around(SPEED)).containsExactly("near Alex 8.0", "potion Kim speed 0 100");
        assertThat(last.notes()).containsExactly("1 friend within 8 blocks still had enough of what friends_potion"
            + " gives.");
    }

    @Test
    void renewGivesOnlyAtOrUnderTheRenewTime() throws Exception {
        String haste = "{type: friends_potion, potions: haste, level: 1, duration: 16s, renew: 11s}";
        host.active.put("Sam haste", new RecordingHost.Active(0, 240));
        host.active.put("Kim haste", new RecordingHost.Active(0, 220));

        assertThat(around(haste)).containsExactly("near Alex 8.0", "potion Kim haste 0 320");
        host.active.put("Sam haste", new RecordingHost.Active(0, 221));
        assertThat(around(haste)).containsExactly("near Alex 8.0", "potion Kim haste 0 320");
        host.active.put("Sam haste", new RecordingHost.Active(0, 220));
        assertThat(around(haste)).containsExactly("near Alex 8.0", "potion Sam haste 0 320", "potion Kim haste 0 320");
        assertThat(last.notes()).isEmpty();
    }

    @Test
    void withoutRenewOnlyAFriendWithTheFullDurationIsSkipped() throws Exception {
        host.active.put("Sam speed", new RecordingHost.Active(0, 100));
        host.active.put("Kim speed", new RecordingHost.Active(0, 99));

        assertThat(around(SPEED)).containsExactly("near Alex 8.0", "potion Kim speed 0 100");
        assertThat(around("{type: friends_potion, potions: speed, duration: 5s, renew: 30s}"))
            .containsExactly("near Alex 8.0", "potion Kim speed 0 100");
        host.active.put("Kim speed", new RecordingHost.Active(0, 100));
        assertThat(unchanged(SPEED)).containsExactly("near Alex 8.0");
        assertThat(last.notes()).containsExactly("2 friends within 8 blocks still had enough of what friends_potion"
            + " gives.");
    }

    @Test
    void anInfiniteWornEffectIsNeverSentAgain() throws Exception {
        host.active.put("Sam haste", new RecordingHost.Active(0, Integer.MAX_VALUE));
        host.active.put("Kim haste", new RecordingHost.Active(0, Integer.MAX_VALUE));

        assertThat(unchanged("{type: friends_potion, potions: haste, level: 1, duration: 1h}"))
            .containsExactly("near Alex 8.0");
        assertThat(unchanged("{type: friends_potion, potions: haste, level: 1, duration: 16s, renew: 1h}"))
            .containsExactly("near Alex 8.0");
    }

    @Test
    void aStrongerEffectIsKept() throws Exception {
        host.active.put("Sam haste", new RecordingHost.Active(1, 360));
        host.active.put("Kim haste", new RecordingHost.Active(0, 360));

        assertThat(unchanged("{type: friends_potion, potions: haste, level: 1, duration: 16s, renew: 11s}"))
            .containsExactly("near Alex 8.0");
        assertThat(around("{type: friends_potion, potions: haste, level: 2, duration: 16s, renew: 11s}"))
            .containsExactly("near Alex 8.0", "potion Kim haste 1 320");
        assertThat(last.notes()).containsExactly("1 friend within 8 blocks still had enough of what friends_potion"
            + " gives.");
    }

    @Test
    void onlyThePotionsThatAreDueAreGiven() throws Exception {
        host.active.put("Sam speed", new RecordingHost.Active(0, 300));
        host.active.put("Kim regeneration", new RecordingHost.Active(0, 150));

        assertThat(around("{type: friends_potion, potions: [speed, regeneration], level: 1, duration: 10s}"))
            .containsExactly("near Alex 8.0", "potion Sam regeneration 0 200", "potion Kim speed 0 200",
                "potion Kim regeneration 0 200");
    }

    @Test
    void noFriendGivenAnythingIsUnchangedAndSpendsNoCooldown() throws Exception {
        host.active.put("Sam speed", new RecordingHost.Active(0, 100));
        host.active.put("Kim speed", new RecordingHost.Active(0, 100));
        EnchantmentDefinition definition = parser.parse("sample", "sample.yml", yaml("config-version: 1\n"
            + "max-level: 10\ngroups: [armor]\ntriggers:\n  - trigger: sneak\n    cooldown: 1m\n    effects: ["
            + SPEED + "]\n")).entry();
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition));
        Pipeline pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> false,
            () -> new Budget(targets, 4), (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        List<Held> worn = List.of(new Held(Slot.CHEST, StoredEnchant.of(ItemState.EMPTY.with("sample", 1), registry)));

        pipeline.fire("sneak", alex, worn, activation -> {
        });
        host.active.remove("Kim speed");
        pipeline.fire("sneak", alex, worn, activation -> {
        });
        pipeline.fire("sneak", alex, worn, activation -> {
        });

        assertThat(errors).isEmpty();
        assertThat(pipeline.trace().of(alex.getUniqueId())).extracting(Attempt::outcome).containsExactly(
            Attempt.Outcome.UNCHANGED, Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
        assertThat(pipeline.trace().of(alex.getUniqueId()).getFirst().notes()).containsExactly("2 friends within 8"
            + " blocks still had enough of what friends_potion gives.", "The cooldown was given back.");
        assertThat(host.calls).containsExactly("near Alex 8.0", "near Alex 8.0", "potion Kim speed 0 100");
    }

    @Test
    void aRefusedPotionGivesItsTargetBack() throws Exception {
        targets = 1;
        host.refused.add("Sam");

        assertThat(around(SPEED)).containsExactly("near Alex 8.0", "potion Sam speed 0 100", "potion Kim speed 0 100");
        assertThat(last.notes()).containsExactly("The server or a plugin refused what friends_potion gives to 1 friend"
            + " within 8 blocks.");

        host.refused.add("Kim");
        assertThat(unchanged(SPEED)).containsExactly("near Alex 8.0", "potion Sam speed 0 100",
            "potion Kim speed 0 100");
        assertThat(last.notes()).containsExactly("The server or a plugin refused what friends_potion gives to 2"
            + " friends within 8 blocks.");
    }

    @Test
    void theHolderFollowsTheSameRuleAndTakesNoTarget() throws Exception {
        String lead = "{type: friends_potion, potions: speed, duration: 5s, holder: true}";
        targets = 1;
        host.active.put("Alex speed", new RecordingHost.Active(0, 100));
        host.active.put("Sam speed", new RecordingHost.Active(0, 100));

        assertThat(around(lead)).containsExactly("near Alex 8.0", "potion Kim speed 0 100");
        assertThat(last.notes()).containsExactly("The holder still had enough of what friends_potion gives.",
            "1 friend within 8 blocks still had enough of what friends_potion gives.");

        relationOf.clear();
        assertThat(unchanged(lead)).containsExactly("near Alex 8.0");
        assertThat(last.notes()).containsExactly("No friend was within 8 blocks.", "The holder still had enough of"
            + " what friends_potion gives.");

        host.active.clear();
        host.refused.add("Alex");
        assertThat(unchanged(lead)).containsExactly("potion Alex speed 0 100", "near Alex 8.0");
        assertThat(last.notes()).containsExactly("No friend was within 8 blocks.", "The server or a plugin refused"
            + " what friends_potion gives to the holder.");
    }

    @Test
    void theRadiusGrowsWithTheLevel() throws Exception {
        level = 3;
        assertThat(around("{type: friends_potion, potions: speed, level: 1, duration: 5s,"
            + " radius: {base: 4, per-level: 1}}")).containsExactly("near Alex 6.0", "potion Sam speed 0 100",
            "potion Kim speed 0 100");
    }

    @Test
    void aShippedStyleFriendsPotionParsesThroughShippedTypes() throws Exception {
        DefinitionParser shipped = new DefinitionParser(ShippedTypes.of(Set.of()),
            () -> new Vocabulary(Set.of("sword"), Set.of(), Set.of("common")));
        for (String trigger : List.of(
            "trigger: death\n    on-generated: true\n    effects:\n      - {type: friends_potion,"
                + " potions: [speed, regeneration, haste], level: 1, duration: 10s, radius: 8}\n",
            "trigger: kill\n    on-generated: true\n    effects:\n      - {type: friends_potion, potions: [speed],"
                + " level: 2, duration: 5s, duration-per-level: 2s, radius: 8, holder: true}\n",
            "trigger: kill\n    effects:\n      - {type: friends_potion, potions: [absorption], duration: 10s}\n")) {
            YamlConfiguration file = yaml("config-version: 1\nmax-level: 5\ngroups: [sword]\ntriggers:\n  - "
                + trigger);
            assertThat(shipped.parse("sample", "sample.yml", file).entry().id()).as(trigger).isEqualTo("sample");
        }

        YamlConfiguration harmful = yaml("config-version: 1\nmax-level: 5\ngroups: [sword]\ntriggers:\n"
            + "  - trigger: death\n    effects: [{type: friends_potion, potions: [speed, slowness], duration: 5s}]\n");
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> shipped.parse("sample", "sample.yml",
            harmful)).problems()).extracting(ConfigProblem::path)
            .containsExactly("triggers[0].effects[0].potions[1]");
    }
}
