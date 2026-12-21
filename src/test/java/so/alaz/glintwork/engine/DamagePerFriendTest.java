package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.ArrayList;
import java.util.HashSet;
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

class DamagePerFriendTest {

    private static final String PER_FRIEND = "{type: damage_per_friend}";

    private final RecordingHost host = new RecordingHost();
    private final EngineTypes types = EngineTypes.empty();
    private final List<String> errors = new ArrayList<>();
    private final Set<String> friendly = new HashSet<>();
    private @Nullable String friendless;
    private final Relations relations = new Relations() {
        @Override
        public Relation between(LivingEntity actor, LivingEntity other) {
            return friendly.contains(other.getName()) ? Relation.FRIENDLY : Relation.NEUTRAL;
        }

        @Override
        public @Nullable String friendless(LivingEntity actor) {
            return friendless;
        }
    };
    private final DefinitionParser parser;
    private final Player alex = Fakes.player("Alex");
    private final LivingEntity zombie = Fakes.living("zombie");
    private int level = 1;
    private int targets = 8;
    private Attempt last;

    DamagePerFriendTest() {
        Names names = new Names(List::<String>of, List::<String>of, List::<String>of, List::<String>of,
            List::<String>of, List::<String>of, List::<String>of);
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, host, names, new RecordingProtection(host), relations, new ProjectileStats());
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("armor"), Set.of(), Set.of("common")));
    }

    private static String file(String trigger, String effects) {
        return "config-version: 1\nmax-level: 10\ngroups: [armor]\ntriggers:\n  - trigger: " + trigger + "\n"
            + "    effects: [" + effects + "]\n";
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    /** Puts Alex, a stranger and {@code count} friends of Alex near Alex, and returns the friends. */
    private List<Player> friends(int count) {
        host.nearby.clear();
        host.nearby.add(alex);
        host.nearby.add(Fakes.player("Stranger"));
        List<Player> made = new ArrayList<>();
        for (int index = 1; index <= count; index++) {
            Player friend = Fakes.player("Friend" + index);
            friendly.add(friend.getName());
            made.add(friend);
        }
        host.nearby.addAll(made);
        return made;
    }

    /** Fires {@code effects} on {@code trigger} for Alex at {@link #level} with {@code seed}. */
    private void fire(String trigger, String effects, Consumer<Activation> seed) throws Exception {
        EnchantmentDefinition definition = parser.parse("sample", "sample.yml", yaml(file(trigger, effects))).entry();
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition));
        Pipeline pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> false,
            () -> new Budget(targets, 4), (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        host.calls.clear();
        pipeline.fire(trigger, alex, List.of(new Held(Slot.CHEST,
            StoredEnchant.of(ItemState.EMPTY.with("sample", level), registry))), seed);
        assertThat(errors).isEmpty();
        last = pipeline.trace().of(alex.getUniqueId()).getLast();
        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.FIRED);
    }

    /** Fires {@code effects} on a melee hit of 10 by Alex on {@code victim}, and returns what the hit deals. */
    private double hit(LivingEntity victim, String effects) throws Exception {
        DamageBox box = new DamageBox(10);
        fire("melee_hit", effects, activation -> activation.set(Keys.VICTIM, victim).set(Keys.DAMAGE, box));
        return box.result();
    }

    private double hit(String effects) throws Exception {
        return hit(zombie, effects);
    }

    @Test
    void eachFriendAddsTheAmount() throws Exception {
        friends(3);
        assertThat(hit(PER_FRIEND)).isEqualTo(11.5);
        assertThat(host.calls).containsExactly("near Alex 8.0");
        assertThat(last.notes()).isEmpty();

        level = 3;
        assertThat(hit("{type: damage_per_friend, amount: {base: 0.5, per-level: 0.5},"
            + " radius: {base: 4, per-level: 1}}")).isEqualTo(14.5);
        assertThat(host.calls).containsExactly("near Alex 6.0");
    }

    @Test
    void whatItAddsIsNotMultiplied() throws Exception {
        friends(3);
        assertThat(hit("{type: damage_multiply, factor: 2}, " + PER_FRIEND)).isEqualTo(21.5);
        assertThat(hit(PER_FRIEND + ", {type: damage_multiply, factor: 2}")).isEqualTo(21.5);
    }

    @Test
    void mostCapsTheFriendsCounted() throws Exception {
        friends(12);
        assertThat(hit(PER_FRIEND)).isEqualTo(14);
        assertThat(hit("{type: damage_per_friend, most: 2}")).isEqualTo(11);

        friends(16);
        assertThat(hit("{type: damage_per_friend, amount: 1024, most: 16}"))
            .isEqualTo(10 + BuiltInEffects.MOST_HEALTH);
    }

    @Test
    void noFriendAddsNothingWithTheNote() throws Exception {
        friends(0);
        assertThat(hit(PER_FRIEND)).isEqualTo(10);
        assertThat(last.notes()).containsExactly("No friend was within 8 blocks.");

        friends(3);
        friendless = "the player is on no scoreboard team";
        assertThat(hit(PER_FRIEND)).isEqualTo(10);
        assertThat(host.calls).isEmpty();
        assertThat(last.notes()).containsExactly("No friend was found: the player is on no scoreboard team.");
    }

    @Test
    void theAttackerAndTheVictimOfTheTriggerAreNeverCounted() throws Exception {
        List<Player> made = friends(3);
        assertThat(hit(made.getFirst(), PER_FRIEND)).isEqualTo(11);
        assertThat(last.notes()).containsExactly("The victim is a friend, but damage_per_friend never counts the"
            + " attacker or the victim of the trigger.");

        DamageBox box = new DamageBox(10);
        fire("damage_taken", PER_FRIEND, activation -> activation.set(Keys.ATTACKER, made.get(1))
            .set(Keys.DAMAGE, box));
        assertThat(box.result()).isEqualTo(11);
        assertThat(last.notes()).containsExactly("The attacker is a friend, but damage_per_friend never counts the"
            + " attacker or the victim of the trigger.");
    }

    @Test
    void aTriggerWithoutDamageIsNoted() throws Exception {
        friends(3);
        fire("sneak", PER_FRIEND, activation -> {
        });
        assertThat(host.calls).isEmpty();
        assertThat(last.notes()).containsExactly("The trigger sneak has no damage to change.");
    }

    @Test
    void itTakesNothingFromTheBudget() throws Exception {
        friends(3);
        targets = 0;
        assertThat(hit(PER_FRIEND)).isEqualTo(11.5);
        assertThat(last.notes()).isEmpty();
    }

    @Test
    void itRunsAtTheEventStage() throws Exception {
        Effect effect = types.effects().find(BuiltInEffects.DAMAGE_PER_FRIEND).orElseThrow();
        assertThat(effect.stage()).isEqualTo(Effect.Stage.EVENT);
        assertThat(effect.triggers()).isEmpty();
        assertThat(effect.onGenerated()).isTrue();
        assertThat(effect.options().names()).containsExactly("amount", "radius", "most");
        assertThat(effect.description()).contains("never counting the attacker or the victim of the trigger");

        friends(3);
        EnchantmentDefinition definition = parser.parse("sample", "sample.yml", yaml(file("melee_hit", PER_FRIEND)))
            .entry();
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition));
        Pipeline pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> false,
            () -> new Budget(8, 4), (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        Pending pending = pipeline.pending("hit");
        DamageBox box = new DamageBox(10);
        pipeline.fire("melee_hit", alex, List.of(new Held(Slot.CHEST,
            StoredEnchant.of(ItemState.EMPTY.with("sample", 1), registry))), pending, activation -> activation
            .set(Keys.VICTIM, zombie).set(Keys.DAMAGE, box));
        assertThat(box.result()).isEqualTo(11.5);
        pending.settle(true);
        assertThat(errors).isEmpty();
        assertThat(pipeline.trace().of(alex.getUniqueId()).getLast().outcome()).isEqualTo(Attempt.Outcome.CANCELLED);
    }

    @Test
    void optionsOutOfBoundsAreRefusedWhenTheFileLoads() throws Exception {
        Map<String, String> wrong = Map.of("{type: damage_per_friend, amount: -1}", "amount",
            "{type: damage_per_friend, amount: 1025}", "amount", "{type: damage_per_friend, most: 0}", "most",
            "{type: damage_per_friend, most: 17}", "most", "{type: damage_per_friend, radius: 17}", "radius",
            "{type: damage_per_friend, radius: 0}", "radius");
        for (Map.Entry<String, String> use : wrong.entrySet()) {
            YamlConfiguration file = yaml(file("melee_hit", use.getKey()));
            assertThat(catchThrowableOfType(ConfigLoadException.class,
                () -> parser.parse("sample", "sample.yml", file)).problems()).as(use.getKey())
                .extracting(ConfigProblem::path).containsExactly("triggers[0].effects[0]." + use.getValue());
        }
    }
}
