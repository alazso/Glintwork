package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

/** The enchantment files inside the plugin jar, read with the built-in types. */
class ShippedEnchantmentsTest {

    private final RecordingHost host = new RecordingHost();
    private final EngineTypes types = EngineTypes.empty();
    private final List<String> errors = new ArrayList<>();
    private final long[] clock = {0};
    private final LivingEntity self = Fakes.living("self");
    private final LivingEntity victim = Fakes.living("victim");
    private final LivingEntity attacker = Fakes.living("attacker");
    private final EnchantmentRegistry registry;
    private final Pipeline pipeline;

    ShippedEnchantmentsTest() throws Exception {
        Names names = new Names(() -> List.of("night_vision", "health_boost", "poison"), () -> List.of("zombie"),
            () -> List.of("entity.generic.explode"), () -> List.of("explosion"),
            () -> List.of("entity_attack", "entity_sweep_attack", "fall", "projectile"), () -> groups());
        BuiltInTriggers.register(types.triggers());
        BuiltInPassives.register(types.passives(), names.potions(), () -> List.of("max_health"));
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, host, names);
        BuiltInConditions.register(types, host, names);
        BuiltInState.register(types, new Marks(() -> clock[0]));
        DefinitionParser parser = new DefinitionParser(types,
            () -> new Vocabulary(groups(), Set.of("common", "rare", "legendary", "mythical")));
        List<EnchantmentDefinition> definitions = new ArrayList<>();
        for (String file : index()) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(text("/enchantments/" + file));
            definitions.add(parser.parse(file.replace(".yml", ""), file, yaml).entry());
        }
        registry = EnchantmentRegistry.of(definitions);
        RandomGenerator alwaysPasses = () -> 0L;
        pipeline = new Pipeline(() -> registry, types, alwaysPasses, (actor, id) -> false, () -> new Budget(8, 8),
            (source, error) -> errors.add(source + ": " + error));
    }

    private static Set<String> groups() {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text("/groups.yml"));
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
        return yaml.getConfigurationSection("groups").getKeys(false);
    }

    private static String text(String resource) throws Exception {
        try (InputStream stream = ShippedEnchantmentsTest.class.getResourceAsStream(resource)) {
            assertThat(stream).as(resource).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<String> index() throws Exception {
        return text("/enchantments/index.txt").lines().filter(line -> !line.isBlank()).toList();
    }

    private Held worn(String id, int level) {
        return new Held(Slot.CHEST, StoredEnchant.of(ItemState.EMPTY.with(id, level), registry));
    }

    private List<String> fire(String id, int level, String trigger, Consumer<Activation> seed) {
        host.calls.clear();
        pipeline.forget(self.getUniqueId());
        pipeline.fire(trigger, self, List.of(worn(id, level)), seed);
        assertThat(errors).isEmpty();
        return List.copyOf(host.calls);
    }

    private List<Attempt.Outcome> outcomes() {
        return pipeline.trace().of(self.getUniqueId()).stream().map(Attempt::outcome).toList();
    }

    @Test
    void theIndexNamesEveryFileOfTheFolder() throws Exception {
        Path folder = Path.of(ShippedEnchantmentsTest.class.getResource("/enchantments/index.txt").toURI()).getParent();
        try (Stream<Path> files = Files.list(folder)) {
            assertThat(index()).containsExactlyElementsOf(files.map(file -> file.getFileName().toString())
                .filter(name -> name.endsWith(".yml")).sorted().toList());
        }
    }

    @Test
    void everyEnchantmentHasANameInTheLanguageFile() throws Exception {
        YamlConfiguration lang = new YamlConfiguration();
        lang.loadFromString(text("/lang/en.yml"));

        assertThat(registry.ids()).isNotEmpty().allSatisfy(id ->
            assertThat(lang.getString("enchant." + id + ".name")).as(id).isNotBlank());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "glowing, 1, helmet, ,",
        "overload, 5, armor, ,",
        "lifesteal, 5, sword, 15, 35",
        "viper, 3, sword, 10, 20",
        "doubledamage, 3, sword, 5, 7",
        "savior, 5, armor, 15, 35",
        "cactus, 3, armor, 25, 75",
        "venom, 5, bow, 10, 30",
        "rocket, 3, boots, 15, 25",
        "obliterate, 3, sword, 15, 25",
    })
    void eachFileCarriesTheDefaultLevelGroupCategoriesAndChance(String id, int max, String group, Double atOne,
                                                                Double atMax) {
        EnchantmentDefinition definition = registry.find(id).orElseThrow();

        assertThat(definition.maxLevel()).isEqualTo(max);
        assertThat(definition.groups()).containsExactly(group);
        assertThat(definition.categories()).containsExactlyInAnyOrder("common", "rare", "legendary");
        if (atOne == null) {
            assertThat(definition.triggers()).isEmpty();
            assertThat(definition.passives()).hasSize(1);
        } else {
            assertThat(definition.triggers().getFirst().chance().at(1)).isEqualTo(atOne);
            assertThat(definition.triggers().getFirst().chance().at(max)).isEqualTo(atMax);
        }
    }

    @Test
    void glowingGivesNightVisionWhileWorn() {
        assertThat(WornPlan.of(List.of(worn("glowing", 1)), types.passives()).potions())
            .containsExactly(Map.entry("night_vision", 0));
    }

    @Test
    void overloadGivesTheHealthBoostOfTheHighestLevelWorn() {
        assertThat(WornPlan.of(List.of(worn("overload", 2), worn("overload", 5), worn("overload", 1)),
            types.passives()).potions()).containsExactly(Map.entry("health_boost", 4));
    }

    @Test
    void lifestealHealsTheAttackerByItsLevel() {
        assertThat(fire("lifesteal", 3, "melee_hit", activation -> activation.set(Keys.VICTIM, victim)))
            .containsExactly("heal self 3.0");
    }

    @Test
    void viperPoisonsTheVictimForFiveSeconds() {
        assertThat(fire("viper", 1, "melee_hit", activation -> activation.set(Keys.VICTIM, victim)))
            .containsExactly("potion victim poison 1 100");
        assertThat(fire("viper", 3, "melee_hit", activation -> activation.set(Keys.VICTIM, victim)))
            .containsExactly("potion victim poison 3 100");
    }

    @Test
    void doubleDamageDoublesTheHit() {
        DamageBox damage = new DamageBox(6);

        fire("doubledamage", 1, "melee_hit", activation -> activation.set(Keys.VICTIM, victim).set(Keys.DAMAGE, damage));

        assertThat(damage.result()).isEqualTo(12);
    }

    @Test
    void saviorHalvesAHitFromAnEntityAndNothingElse() {
        DamageBox hit = new DamageBox(10);
        fire("savior", 1, "damage_taken", activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, hit));
        DamageBox fall = new DamageBox(10);
        fire("savior", 1, "damage_taken", activation -> activation.set(Keys.CAUSE, "fall").set(Keys.DAMAGE, fall));

        assertThat(hit.result()).isEqualTo(5);
        assertThat(fall.result()).isEqualTo(10);
    }

    @Test
    void cactusDamagesTheAttackerByItsLevel() {
        assertThat(fire("cactus", 2, "damage_taken", activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, new DamageBox(4))))
            .containsExactly("damage attacker 2.0 by self");
        assertThat(fire("cactus", 2, "damage_taken", activation -> activation.set(Keys.CAUSE, "fall")
            .set(Keys.DAMAGE, new DamageBox(4)))).isEmpty();
    }

    @Test
    void venomPoisonsWhoTheArrowHitsForTwoSeconds() {
        assertThat(fire("venom", 3, "projectile_hit", activation -> activation.set(Keys.VICTIM, victim)))
            .containsExactly("potion victim poison 2 40");
        assertThat(fire("venom", 3, "melee_hit", activation -> activation.set(Keys.VICTIM, victim))).isEmpty();
    }

    @Test
    void rocketThrowsTheWearerBackAtLowHealthAndCancelsFallDamageForEightSeconds() {
        Consumer<Activation> hit = activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, new DamageBox(2));
        host.points.put("self", 9.0);
        assertThat(fire("rocket", 1, "damage_taken", hit)).isEmpty();

        host.points.put("self", 8.0);
        assertThat(fire("rocket", 1, "damage_taken", hit))
            .containsExactly("knock self from attacker 1.0 1.0", "particle self explosion 1");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.CONDITION);

        DamageBox soon = new DamageBox(6);
        clock[0] += 7_900_000_000L;
        fire("rocket", 1, "damage_taken", activation -> activation.set(Keys.CAUSE, "fall").set(Keys.DAMAGE, soon));
        DamageBox late = new DamageBox(6);
        clock[0] += 200_000_000L;
        fire("rocket", 1, "damage_taken", activation -> activation.set(Keys.CAUSE, "fall").set(Keys.DAMAGE, late));

        assertThat(soon.cancelled()).isTrue();
        assertThat(late.cancelled()).isFalse();
    }

    @Test
    void obliterateThrowsTheVictimAwayAndUp() {
        assertThat(fire("obliterate", 1, "melee_hit", activation -> activation.set(Keys.VICTIM, victim)))
            .containsExactly("knock victim from self 2.0 1.25");
    }

    @Test
    void everyShippedEnchantmentHasATestHere() throws Exception {
        Map<String, Boolean> tested = new LinkedHashMap<>();
        Set<String> names = new java.util.HashSet<>();
        Arrays.stream(ShippedEnchantmentsTest.class.getDeclaredMethods())
            .forEach(method -> names.add(method.getName().toLowerCase(java.util.Locale.ROOT)));
        registry.ids().forEach(id -> tested.put(id, names.stream().anyMatch(name -> name.startsWith(id))));

        assertThat(tested).doesNotContainValue(false);
    }
}
