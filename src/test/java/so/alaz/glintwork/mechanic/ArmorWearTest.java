package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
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
import so.alaz.glintwork.definition.TestMaterials;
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
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class ArmorWearTest {

    private static final String SCALED = "{type: armor_wear, amount: {base: 5, per-level: 5}}";

    private final List<String> calls = new ArrayList<>();
    private final FakePvp pvp = new FakePvp(calls);
    private final PvpStats stats = new PvpStats();
    /** The picks the random gives, in order; 0 once they run out. */
    private final Deque<Integer> picks = new ArrayDeque<>();
    /** The bound of each pick the effect asked for. */
    private final List<Integer> bounds = new ArrayList<>();
    private final EngineTypes types = EngineTypes.empty();
    private final DefinitionParser parser;
    private final LivingEntity self = Fakes.living("self");
    private final LivingEntity victim = Fakes.living("victim");
    private final Event event = mock(Event.class);
    private ItemGroups groups;

    ArmorWearTest() throws Exception {
        groups = ItemGroups.read(yaml(text("/groups.yml")), "groups.yml", new TestMaterials());
        RandomGenerator random = new RandomGenerator() {
            @Override
            public long nextLong() {
                return 0;
            }

            @Override
            public int nextInt(int bound) {
                bounds.add(bound);
                return picks.isEmpty() ? 0 : picks.poll();
            }
        };
        BuiltInTriggers.register(types.triggers());
        Names names = new Names(List::of, () -> List.of("player"), List::of, List::of, List::of, () -> groups.ids(),
            Set::of);
        PvpEffects.register(types, names, new PvpEffects.Context(pvp, () -> groups, random, stats));
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("axe"), Set.of(), Set.of("common")));
    }

    private static String text(String resource) throws Exception {
        try (InputStream stream = ArmorWearTest.class.getResourceAsStream(resource)) {
            assertThat(stream).as(resource).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    private static String file(String trigger, String extra, String effect) {
        return "config-version: 1\nmax-level: 5\ngroups: [axe]\ntriggers:\n  - trigger: " + trigger + "\n" + extra
            + "    effects: [" + effect + "]\n";
    }

    private Effect effect() {
        return types.effects().find(ArmorWear.ID).orElseThrow();
    }

    /** The options of {@code effect} as a file under melee_hit gives them. */
    private Options options(String effect) throws Exception {
        TypeUse use = parser.parse("sample", "sample.yml", yaml(file(BuiltInTriggers.MELEE_HIT, "", effect)))
            .entry().triggers().getFirst().effects().getFirst();
        assertThat(use.type()).isEqualTo(ArmorWear.ID);
        return use.options();
    }

    /** Runs {@code effect} for an axe hit of {@code holder} at {@code level} on the victim; gives the notes. */
    private List<String> hit(LivingEntity holder, int level, String effect) throws Exception {
        Activation activation = new Activation(BuiltInTriggers.MELEE_HIT, holder, "demonforged", level,
            Slot.MAIN_HAND).set(Keys.VICTIM, victim).set(Keys.EVENT, event);
        effect().apply(activation, options(effect));
        return TestActivations.notes(activation);
    }

    private List<String> hit() throws Exception {
        return hit(self, 1, "{type: armor_wear}");
    }

    /** The value of the line on armor_wear. */
    private String line() {
        return stats.lines().stream().filter(line -> line.label().equals("Armor wear")).findFirst().orElseThrow()
            .value();
    }

    private static String counts(int worn, int broke, int spared, int nothing, int alone) {
        return worn + " pieces worn, " + broke + " broke, " + spared + " spared by Unbreaking or a plugin, " + nothing
            + " hits with nothing to wear, " + alone + " hits left alone";
    }

    /** The types of the pieces the victim wears, head to feet. */
    private List<String> worn() {
        return pvp.pieces(victim).stream().map(PvpServer.Piece::type).toList();
    }

    @Test
    void aHitWearsOneRandomPieceByTheScaledAmount() throws Exception {
        picks.addAll(List.of(0, 1, 2, 3, 0));

        for (int level = 1; level <= 5; level++) {
            assertThat(hit(self, level, SCALED)).isEmpty();
        }

        assertThat(calls).containsExactly("wear victim head 5", "wear victim chest 10", "wear victim legs 15",
            "wear victim feet 20", "wear victim head 25");
        assertThat(bounds).containsExactly(4, 4, 4, 4, 4);
        assertThat(worn()).containsExactly("iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots");
        assertThat(line()).isEqualTo(counts(5, 0, 0, 0, 0));
    }

    @Test
    void theAmountIsRoundedToWholePointsAndIsFiveUnlessSet() throws Exception {
        hit();
        hit(self, 1, "{type: armor_wear, amount: 2.5}");
        hit(self, 1, "{type: armor_wear, amount: 2.4}");

        assertThat(calls).containsExactly("wear victim head 5", "wear victim head 3", "wear victim head 2");
    }

    @Test
    void anUnbreakablePieceIsNeverPicked() throws Exception {
        pvp.wear("victim", new PvpServer.Piece(Slot.HEAD, "iron_helmet", false, false, false));
        pvp.wear("victim", new PvpServer.Piece(Slot.CHEST, "iron_chestplate", false, false, false));
        picks.add(1);

        assertThat(hit()).isEmpty();

        assertThat(bounds).containsExactly(2);
        assertThat(calls).containsExactly("wear victim feet 5");

        pvp.wear("victim", new PvpServer.Piece(Slot.LEGS, "iron_leggings", false, false, false));
        pvp.wear("victim", new PvpServer.Piece(Slot.FEET, "iron_boots", false, false, false));

        assertThat(hit()).containsExactly("The victim wears no piece armor_wear may wear: 4 unbreakable or without"
            + " durability.");
        assertThat(calls).hasSize(1);
        assertThat(bounds).hasSize(1);
        assertThat(line()).isEqualTo(counts(1, 0, 0, 1, 0));
    }

    @Test
    void onlyPiecesOfTheNamedGroupsAreWorn() throws Exception {
        pvp.wear("victim", new PvpServer.Piece(Slot.HEAD, "carved_pumpkin", false, false, false));
        pvp.wear("victim", new PvpServer.Piece(Slot.CHEST, "elytra", false, false, true));
        picks.add(1);

        assertThat(hit()).isEmpty();

        assertThat(bounds).containsExactly(2);
        assertThat(calls).containsExactly("wear victim feet 5");

        assertThat(hit(self, 1, "{type: armor_wear, pieces: [helmet, chestplate]}")).containsExactly("The victim"
            + " wears no piece armor_wear may wear: 4 not in the item groups helmet, chestplate.");

        assertThat(hit(self, 1, "{type: armor_wear, pieces: [elytra]}")).isEmpty();
        assertThat(calls).containsExactly("wear victim feet 5", "wear victim chest 5");
        assertThat(line()).isEqualTo(counts(2, 0, 0, 1, 0));
    }

    @Test
    void withNothingToWearNothingIsAsked() throws Exception {
        pvp.armor.get("victim").clear();

        assertThat(hit()).containsExactly("The victim wears no piece armor_wear may wear.");

        pvp.wear("victim", new PvpServer.Piece(Slot.CHEST, "elytra", false, true, true));

        assertThat(hit(self, 1, "{type: armor_wear, pieces: [armor, elytra]}")).containsExactly("The victim wears no"
            + " piece armor_wear may wear: 1 they glide with.");
        assertThat(calls).isEmpty();
        assertThat(bounds).isEmpty();
        assertThat(line()).isEqualTo(counts(0, 0, 0, 2, 0));
    }

    @Test
    void aBreakAndASparedPieceAreCounted() throws Exception {
        pvp.wearing = PvpServer.Wear.BROKE;

        assertThat(hit()).isEmpty();

        assertThat(worn()).containsExactly("iron_chestplate", "iron_leggings", "iron_boots");

        pvp.wearing = PvpServer.Wear.SPARED;

        assertThat(hit()).containsExactly("Unbreaking or a plugin kept the piece from wearing down.");
        assertThat(calls).containsExactly("wear victim head 5", "wear victim chest 5");
        assertThat(worn()).containsExactly("iron_chestplate", "iron_leggings", "iron_boots");
        assertThat(line()).isEqualTo(counts(0, 1, 1, 0, 0));
    }

    @Test
    void aHitThatWouldKillOrAPlayerWithAContainerOpenStillWears() throws Exception {
        pvp.lethal = true;
        pvp.people.put("victim", new PvpServer.Person(true, false, GameMode.SURVIVAL, true, true));

        assertThat(hit()).isEmpty();

        assertThat(calls).containsExactly("wear victim head 5");
        assertThat(line()).isEqualTo(counts(1, 0, 0, 0, 0));
    }

    @Test
    void aPlayerTheCommonRulesLeaveCountsAsLeftAlone() throws Exception {
        pvp.people.put("victim", new PvpServer.Person(true, false, GameMode.SPECTATOR, false, false));

        assertThat(hit()).containsExactly("The victim is in spectator mode, so armor_wear did nothing.");

        pvp.people.put("victim", FakePvp.SURVIVOR);
        pvp.blocked = true;

        assertThat(hit()).containsExactly("The victim's shield blocked the hit, so armor_wear did nothing.");
        assertThat(calls).isEmpty();
        assertThat(line()).isEqualTo(counts(0, 0, 0, 0, 2));
    }

    @Test
    void aPieceThatChangedBeforeItWasWornStays() throws Exception {
        pvp.meanwhile = () -> pvp.wear("victim", new PvpServer.Piece(Slot.HEAD, "diamond_helmet", false, false,
            true));

        assertThat(hit()).containsExactly("The piece changed before it was worn, so it was not.");

        assertThat(calls).isEmpty();
        assertThat(line()).isEqualTo(counts(0, 0, 0, 0, 0));
    }

    @Test
    void aGroupAReloadRemovedWearsNothingAndSaysSo() throws Exception {
        Options options = options("{type: armor_wear, pieces: [armor, elytra]}");
        groups = ItemGroups.read(yaml("config-version: 1\ngroups:\n  armor:\n    materials: [iron_boots]\n"),
            "groups.yml", new TestMaterials());
        Activation activation = new Activation(BuiltInTriggers.MELEE_HIT, self, "demonforged", 1, Slot.MAIN_HAND)
            .set(Keys.VICTIM, victim);

        effect().apply(activation, options);

        assertThat(TestActivations.notes(activation))
            .containsExactly("The item group elytra no longer exists, so nothing changed.");
        assertThat(calls).isEmpty();
        assertThat(line()).isEqualTo(counts(0, 0, 0, 0, 0));
    }

    @Test
    void aMobHolderWearsAPlayersArmor() throws Exception {
        assertThat(hit(Fakes.living("zombie"), 1, "{type: armor_wear}")).isEmpty();

        assertThat(calls).containsExactly("wear victim head 5");
    }

    @Test
    void armorWearLoadsOnlyUnderTheHitTriggersAndNeverOnGenerated() throws Exception {
        Options defaults = options("{type: armor_wear}");
        assertThat(defaults.get(effect().options().options().getFirst())).isEqualTo(Scaled.constant(5));
        assertThat(defaults.get(effect().options().options().get(1))).isEqualTo(List.of("armor"));
        assertThat(parser.parse("bow", "bow.yml", yaml(file(BuiltInTriggers.PROJECTILE_HIT, "",
            "{type: armor_wear}"))).entry().triggers()).hasSize(1);

        assertThat(errors(file("damage_taken", "", "{type: armor_wear}"))).containsExactly("triggers[0].effects[0]"
            + ".type is armor_wear, which acts only under the triggers melee_hit, projectile_hit; move it under one of"
            + " the triggers melee_hit, projectile_hit.");
        assertThat(errors(file(BuiltInTriggers.MELEE_HIT, "    on-generated: true\n", "{type: armor_wear}")))
            .containsExactly("triggers[0].on-generated is true, but armor_wear never runs on an event an enchantment"
                + " caused; remove on-generated.");
        assertThat(errors(file(BuiltInTriggers.MELEE_HIT, "", "{type: armor_wear, amount: 0}"))).singleElement()
            .asString().startsWith("triggers[0].effects[0].amount is 0");
        assertThat(errors(file(BuiltInTriggers.MELEE_HIT, "", "{type: armor_wear, amount: 1001}"))).singleElement()
            .asString().startsWith("triggers[0].effects[0].amount is 1001");
    }

    private List<String> errors(String text) throws Exception {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("test", "test.yml", yaml(text)));
        assertThat(failure).as("the file loads").isNotNull();
        return failure.problems().stream().map(ConfigProblem::message).toList();
    }
}
