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
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class DisarmTest {

    private static final String FULL = "The victim has no free slot outside the hand, so the armor stayed on.";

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

    DisarmTest() throws Exception {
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
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("sword"), Set.of(), Set.of("common")));
    }

    private static String text(String resource) throws Exception {
        try (InputStream stream = DisarmTest.class.getResourceAsStream(resource)) {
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
        return "config-version: 1\nmax-level: 3\ngroups: [sword]\ntriggers:\n  - trigger: " + trigger + "\n" + extra
            + "    effects: [" + effect + "]\n";
    }

    private Effect effect() {
        return types.effects().find(Disarm.ID).orElseThrow();
    }

    /** The options of {@code effect} as a file under melee_hit gives them. */
    private Options options(String effect) throws Exception {
        TypeUse use = parser.parse("sample", "sample.yml", yaml(file(BuiltInTriggers.MELEE_HIT, "", effect)))
            .entry().triggers().getFirst().effects().getFirst();
        assertThat(use.type()).isEqualTo(Disarm.ID);
        return use.options();
    }

    /** Runs {@code effect} for a sword hit of {@code holder} on the victim, with its event; gives the notes. */
    private List<String> hit(LivingEntity holder, String effect) throws Exception {
        Activation activation = new Activation(BuiltInTriggers.MELEE_HIT, holder, "disarmer", 1, Slot.MAIN_HAND)
            .set(Keys.VICTIM, victim).set(Keys.EVENT, event);
        effect().apply(activation, options(effect));
        return TestActivations.notes(activation);
    }

    private List<String> hit() throws Exception {
        return hit(self, "{type: disarm}");
    }

    /** The value of the line on disarm. */
    private String line() {
        return stats.lines().stream().filter(line -> line.label().equals("Disarm")).findFirst().orElseThrow().value();
    }

    private static String counts(int moved, int leftOn, int nothing, int alone) {
        return moved + " pieces moved, " + leftOn + " left on for want of a free slot, " + nothing
            + " hits with nothing to take, " + alone + " hits left alone";
    }

    /** The types of the pieces the victim wears, head to feet. */
    private List<String> worn() {
        return pvp.pieces(victim).stream().map(PvpServer.Piece::type).toList();
    }

    @Test
    void aHitMovesOnePieceIntoTheFirstFreeSlotOfTheMainInventory() throws Exception {
        picks.add(3);

        assertThat(hit()).isEmpty();

        assertThat(calls).containsExactly("disarm victim feet > 9");
        assertThat(worn()).containsExactly("iron_helmet", "iron_chestplate", "iron_leggings");
        assertThat(pvp.stored("victim")[9]).isEqualTo("iron_boots");
        assertThat(line()).isEqualTo(counts(1, 0, 0, 0));
    }

    @Test
    void aHotbarSlotIsUsedOnlyWhenTheMainInventoryIsFull() throws Exception {
        pvp.fill("victim", 3, 20);
        hit();
        pvp.fill("victim", 3);
        hit();

        assertThat(calls).containsExactly("disarm victim head > 20", "disarm victim chest > 3");
    }

    @Test
    void aFullInventoryRemovesNothing() throws Exception {
        pvp.fill("victim");
        List<String> before = pvp.items("victim");

        assertThat(hit()).containsExactly(FULL);

        assertThat(calls).isEmpty();
        assertThat(worn()).containsExactly("iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots");
        assertThat(pvp.items("victim")).isEqualTo(before);
        assertThat(line()).isEqualTo(counts(0, 1, 0, 0));
    }

    @Test
    void onlyTheSelectedSlotFreeCountsAsFull() throws Exception {
        pvp.stored("victim")[0] = null;
        pvp.selected.put("victim", 5);
        pvp.fill("victim", 5);

        assertThat(hit()).containsExactly(FULL);
        assertThat(calls).isEmpty();

        pvp.stored("victim")[2] = null;

        assertThat(hit()).isEmpty();
        assertThat(calls).containsExactly("disarm victim head > 2");
        assertThat(line()).isEqualTo(counts(1, 1, 0, 0));
    }

    @Test
    void thePieceIsPickedAtRandomAmongThoseThatMayMove() throws Exception {
        pvp.wear("victim", new PvpServer.Piece(Slot.HEAD, "iron_helmet", true, false, true));
        picks.addAll(List.of(0, 1, 0));

        hit();
        hit();
        hit();

        assertThat(bounds).containsExactly(3, 2, 1);
        assertThat(calls).containsExactly("disarm victim chest > 9", "disarm victim feet > 10",
            "disarm victim legs > 11");
        assertThat(worn()).containsExactly("iron_helmet");
    }

    @Test
    void aPieceWithCurseOfBindingStays() throws Exception {
        for (PvpServer.Piece piece : pvp.pieces(victim)) {
            pvp.wear("victim", new PvpServer.Piece(piece.slot(), piece.type(), true, false, piece.wears()));
        }

        assertThat(hit()).containsExactly("The victim wears no piece disarm may take: 4 with Curse of Binding.");

        assertThat(calls).isEmpty();
        assertThat(bounds).isEmpty();
        assertThat(line()).isEqualTo(counts(0, 0, 1, 0));
    }

    @Test
    void theGliderOfAGlidingPlayerStaysEvenWhenThePiecesNameIt() throws Exception {
        pvp.armor.get("victim").clear();
        pvp.wear("victim", new PvpServer.Piece(Slot.CHEST, "elytra", false, true, true));

        assertThat(hit(self, "{type: disarm, pieces: [armor, elytra]}"))
            .containsExactly("The victim wears no piece disarm may take: 1 they glide with.");

        pvp.wear("victim", new PvpServer.Piece(Slot.CHEST, "elytra", false, false, true));

        assertThat(hit(self, "{type: disarm, pieces: [armor, elytra]}")).isEmpty();
        assertThat(calls).containsExactly("disarm victim chest > 9");
    }

    @Test
    void aCarvedPumpkinAHeadAndAnElytraAreNotArmor() throws Exception {
        pvp.wear("victim", new PvpServer.Piece(Slot.HEAD, "carved_pumpkin", false, false, false));
        pvp.wear("victim", new PvpServer.Piece(Slot.CHEST, "elytra", false, false, true));
        pvp.wear("victim", new PvpServer.Piece(Slot.LEGS, "iron_leggings", true, false, true));
        pvp.armor.get("victim").remove(Slot.FEET);

        assertThat(hit()).containsExactly("The victim wears no piece disarm may take: 2 not in the item group armor,"
            + " 1 with Curse of Binding.");

        pvp.wear("victim", new PvpServer.Piece(Slot.HEAD, "zombie_head", false, false, false));
        pvp.wear("victim", new PvpServer.Piece(Slot.CHEST, "elytra", false, true, true));

        assertThat(hit(self, "{type: disarm, pieces: [helmet, chestplate]}")).containsExactly("The victim wears no"
            + " piece disarm may take: 3 not in the item groups helmet, chestplate.");
        assertThat(calls).isEmpty();
        assertThat(line()).isEqualTo(counts(0, 0, 2, 0));
    }

    @Test
    void aPlayerWearingNothingHasNothingToTake() throws Exception {
        pvp.armor.get("victim").clear();

        assertThat(hit()).containsExactly("The victim wears no piece disarm may take.");

        assertThat(line()).isEqualTo(counts(0, 0, 1, 0));
    }

    @Test
    void aGroupAReloadRemovedMovesNothingAndSaysSo() throws Exception {
        Options options = options("{type: disarm, pieces: [armor, elytra]}");
        groups = ItemGroups.read(yaml("config-version: 1\ngroups:\n  armor:\n    materials: [iron_boots]\n"),
            "groups.yml", new TestMaterials());
        Activation activation = new Activation(BuiltInTriggers.MELEE_HIT, self, "disarmer", 1, Slot.MAIN_HAND)
            .set(Keys.VICTIM, victim);

        effect().apply(activation, options);

        assertThat(TestActivations.notes(activation))
            .containsExactly("The item group elytra no longer exists, so nothing changed.");
        assertThat(calls).isEmpty();
        assertThat(line()).isEqualTo(counts(0, 0, 0, 0));
    }

    @Test
    void aPieceThatChangedBeforeTheMoveStays() throws Exception {
        pvp.meanwhile = () -> pvp.wear("victim", new PvpServer.Piece(Slot.HEAD, "diamond_helmet", false, false, true));

        assertThat(hit()).containsExactly("The piece or the free slot changed before the move, so nothing moved.");

        pvp.meanwhile = () -> pvp.stored("victim")[9] = "dirt";
        picks.add(1);

        assertThat(hit()).containsExactly("The piece or the free slot changed before the move, so nothing moved.");
        assertThat(calls).isEmpty();
        assertThat(worn()).containsExactly("diamond_helmet", "iron_chestplate", "iron_leggings", "iron_boots");
        assertThat(line()).isEqualTo(counts(0, 0, 0, 0));
    }

    @Test
    void nothingIsLostOrCopied() throws Exception {
        pvp.stored("victim")[9] = "bread";
        pvp.fill("victim", 12, 30);
        List<String> before = pvp.items("victim");
        pvp.wear("victim", new PvpServer.Piece(Slot.CHEST, "iron_chestplate", true, false, true));

        for (int round = 0; round < 4; round++) {
            picks.add(round % 2);
            hit();
            assertThat(pvp.items("victim")).isEqualTo(before);
        }

        assertThat(calls).containsExactly("disarm victim head > 12", "disarm victim feet > 30");
        assertThat(worn()).containsExactly("iron_chestplate", "iron_leggings");
        assertThat(line()).isEqualTo(counts(2, 2, 0, 0));
    }

    @Test
    void aMobHolderDisarmsAPlayer() throws Exception {
        LivingEntity zombie = Fakes.living("zombie");

        assertThat(hit(zombie, "{type: disarm}")).isEmpty();

        assertThat(calls).containsExactly("disarm victim head > 9");
    }

    @Test
    void aPlayerTheCommonRulesLeaveCountsAsLeftAlone() throws Exception {
        pvp.people.put("victim", new PvpServer.Person(true, false, GameMode.CREATIVE, false, false));

        assertThat(hit()).containsExactly("The victim is in creative mode, so disarm did nothing.");

        pvp.people.put("victim", FakePvp.SURVIVOR);
        pvp.lethal = true;

        assertThat(hit()).containsExactly("The hit takes the victim's last health, so disarm moved nothing.");
        assertThat(calls).isEmpty();
        assertThat(line()).isEqualTo(counts(0, 0, 0, 2));
    }

    @Test
    void disarmLoadsOnlyUnderTheHitTriggersAndNeverOnGenerated() throws Exception {
        assertThat(options("{type: disarm}").get(effect().options().options().getFirst())).isEqualTo(List.of("armor"));
        assertThat(parser.parse("bow", "bow.yml", yaml(file(BuiltInTriggers.PROJECTILE_HIT, "", "{type: disarm}")))
            .entry().triggers()).hasSize(1);

        assertThat(errors(file("damage_taken", "", "{type: disarm}"))).containsExactly("triggers[0].effects[0].type"
            + " is disarm, which acts only under the triggers melee_hit, projectile_hit; move it under one of the"
            + " triggers melee_hit, projectile_hit.");
        assertThat(errors(file(BuiltInTriggers.MELEE_HIT, "    on-generated: true\n", "{type: disarm}")))
            .containsExactly("triggers[0].on-generated is true, but disarm never runs on an event an enchantment"
                + " caused; remove on-generated.");
        assertThat(errors(file(BuiltInTriggers.MELEE_HIT, "", "{type: disarm, pieces: [armour]}")))
            .singleElement().asString().startsWith("triggers[0].effects[0].pieces[0] is \"armour\", which is not an"
                + " item group");
    }

    private List<String> errors(String text) throws Exception {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("test", "test.yml", yaml(text)));
        assertThat(failure).as("the file loads").isNotNull();
        return failure.problems().stream().map(ConfigProblem::message).toList();
    }
}
