package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;
import org.bukkit.GameMode;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Slot;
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

class HotbarShuffleTest {

    /** Nine different items, one for each hotbar slot. */
    private static final List<String> NINE = List.of("stone_sword", "bow", "bread", "torch", "oak_planks",
        "water_bucket", "ender_pearl", "totem_of_undying", "golden_apple");

    private final List<String> calls = new ArrayList<>();
    private final FakePvp pvp = new FakePvp(calls);
    private final PvpStats stats = new PvpStats();
    /** Picks as the scripted random of the trigger tests does: the last of each range. */
    private final RandomGenerator last = new RandomGenerator() {
        @Override
        public long nextLong() {
            return 0;
        }

        @Override
        public int nextInt(int bound) {
            return bound - 1;
        }
    };
    private final EngineTypes types = EngineTypes.empty();
    private final DefinitionParser parser;
    private final LivingEntity self = Fakes.living("self");
    private final LivingEntity victim = Fakes.living("victim");
    private final Event event = mock(Event.class);

    HotbarShuffleTest() {
        BuiltInTriggers.register(types.triggers());
        Names names = new Names(List::of, () -> List.of("player"), List::of, List::of, List::of, Set::of, Set::of);
        PvpEffects.register(types, names, new PvpEffects.Context(pvp, () -> ItemGroups.EMPTY, last, stats));
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("sword"), Set.of(), Set.of("common")));
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    private static String file(String trigger, String extra) {
        return "config-version: 1\nmax-level: 1\ngroups: [sword]\ntriggers:\n  - trigger: " + trigger + "\n" + extra
            + "    effects: [{type: hotbar_shuffle}]\n";
    }

    private Effect effect() {
        return types.effects().find(HotbarShuffle.ID).orElseThrow();
    }

    /** Runs the effect for a sword hit of {@code holder} on the victim, with its event; gives the notes. */
    private List<String> hit(LivingEntity holder) {
        Activation activation = new Activation(BuiltInTriggers.MELEE_HIT, holder, "disorder", 1, Slot.MAIN_HAND)
            .set(Keys.VICTIM, victim).set(Keys.EVENT, event);
        effect().apply(activation, Options.NONE);
        return TestActivations.notes(activation);
    }

    private List<String> hit() {
        return hit(self);
    }

    /** The value of the line on hotbar_shuffle. */
    private String line() {
        return stats.lines().stream().filter(line -> line.label().equals("Hotbar shuffle")).findFirst().orElseThrow()
            .value();
    }

    private static String counts(int shuffled, int empty, int alone) {
        return shuffled + " hotbars shuffled, " + empty + " empty, " + alone + " hits left alone";
    }

    /** The hotbar of the victim, slot 0 first. */
    private List<String> hotbar() {
        return Arrays.asList(pvp.stored("victim")).subList(0, PvpServer.HOTBAR);
    }

    /** Fills the hotbar of the victim with the nine different items. */
    private void nine() {
        for (int slot = 0; slot < PvpServer.HOTBAR; slot++) {
            pvp.stored("victim")[slot] = NINE.get(slot);
        }
    }

    @Test
    void everySlotTakesTheItemOfAnotherSlot() {
        for (long seed = 0; seed < 1000; seed++) {
            int[] from = Cycle.of(PvpServer.HOTBAR, new SplittableRandom(seed));

            assertThat(from).as("seed %d", seed).containsExactlyInAnyOrder(0, 1, 2, 3, 4, 5, 6, 7, 8);
            int[] order = from;
            assertThat(IntStream.range(0, PvpServer.HOTBAR)).as("seed %d", seed).allMatch(slot -> order[slot] != slot);
            int slot = 0;
            int steps = 0;
            do {
                slot = from[slot];
                steps++;
            } while (slot != 0);
            assertThat(steps).as("one cycle of every slot, seed %d", seed).isEqualTo(PvpServer.HOTBAR);
        }
        assertThat(Cycle.of(1, last)).containsExactly(0);
        assertThat(catchThrowableOfType(IllegalArgumentException.class, () -> Cycle.of(0, last))).isNotNull();
    }

    @Test
    void theHotbarHoldsTheSameItemsAfterTheShuffle() {
        nine();
        pvp.stored("victim")[20] = "dirt";
        List<String> before = pvp.items("victim");

        assertThat(hit()).isEmpty();

        assertThat(calls).containsExactly("shuffle victim 8 0 1 2 3 4 5 6 7");
        assertThat(hotbar()).containsExactly("golden_apple", "stone_sword", "bow", "bread", "torch", "oak_planks",
            "water_bucket", "ender_pearl", "totem_of_undying");
        assertThat(pvp.items("victim")).isEqualTo(before);
        assertThat(pvp.stored("victim")[20]).isEqualTo("dirt");
        assertThat(line()).isEqualTo(counts(1, 0, 0));
    }

    @Test
    void theOffHandAndTheSelectedIndexStay() {
        nine();
        pvp.selected.put("victim", 4);
        pvp.offHand.put("victim", "shield");

        assertThat(hit()).isEmpty();

        assertThat(pvp.storage(victim).selected()).isEqualTo(4);
        assertThat(hotbar().get(4)).isEqualTo("torch");
        assertThat(pvp.offHand).containsEntry("victim", "shield");
        assertThat(pvp.items("victim")).contains("shield", "oak_planks");
    }

    @Test
    void emptySlotsTakePartInTheShuffle() {
        assertThat(hit()).isEmpty();

        assertThat(hotbar()).containsExactly(null, "stone_sword", null, null, null, null, null, null, null);
        assertThat(pvp.items("victim")).contains("stone_sword");
    }

    @Test
    void anEmptyHotbarIsLeftAsItIs() {
        pvp.stored("victim")[0] = null;
        pvp.stored("victim")[9] = "stone_sword";

        assertThat(hit()).containsExactly("The victim's hotbar is empty, so nothing was shuffled.");

        assertThat(calls).isEmpty();
        assertThat(pvp.stored("victim")[9]).isEqualTo("stone_sword");
        assertThat(line()).isEqualTo(counts(0, 1, 0));
    }

    @Test
    void aContainerOpenOrACursorItemShufflesNothing() {
        nine();
        pvp.people.put("victim", new PvpServer.Person(true, false, GameMode.SURVIVAL, true, false));

        assertThat(hit()).containsExactly("The victim has a container open, so hotbar_shuffle did nothing.");

        pvp.people.put("victim", new PvpServer.Person(true, false, GameMode.ADVENTURE, false, true));

        assertThat(hit()).containsExactly("The victim holds an item on the cursor or in the crafting grid, so"
            + " hotbar_shuffle did nothing.");
        assertThat(calls).isEmpty();
        assertThat(hotbar()).containsExactlyElementsOf(NINE);
        assertThat(line()).isEqualTo(counts(0, 0, 2));
    }

    @Test
    void aTotemInTheHandStaysOnAHitThatWouldKill() {
        nine();
        pvp.selected.put("victim", 7);
        pvp.lethal = true;

        assertThat(hit()).containsExactly("The hit takes the victim's last health, so hotbar_shuffle moved nothing.");

        assertThat(calls).isEmpty();
        assertThat(hotbar().get(7)).isEqualTo("totem_of_undying");
        assertThat(line()).isEqualTo(counts(0, 0, 1));
    }

    @Test
    void aHotbarThatChangedBeforeTheShuffleStays() {
        nine();
        pvp.meanwhile = () -> pvp.stored("victim")[3] = "cobblestone";

        assertThat(hit()).containsExactly("The hotbar changed before the shuffle, so nothing moved.");

        assertThat(calls).isEmpty();
        assertThat(hotbar().get(0)).isEqualTo("stone_sword");
        assertThat(line()).isEqualTo(counts(0, 0, 0));
    }

    @Test
    void aMobHolderShufflesAPlayer() {
        assertThat(hit(Fakes.living("zombie"))).isEmpty();

        assertThat(calls).containsExactly("shuffle victim 8 0 1 2 3 4 5 6 7");
    }

    @Test
    void hotbarShuffleLoadsOnlyUnderTheHitTriggersAndNeverOnGenerated() throws Exception {
        assertThat(effect().options().options()).isEmpty();
        assertThat(parser.parse("bow", "bow.yml", yaml(file(BuiltInTriggers.PROJECTILE_HIT, ""))).entry().triggers())
            .hasSize(1);

        assertThat(errors(file("damage_taken", ""))).containsExactly("triggers[0].effects[0].type is hotbar_shuffle,"
            + " which acts only under the triggers melee_hit, projectile_hit; move it under one of the triggers"
            + " melee_hit, projectile_hit.");
        assertThat(errors(file(BuiltInTriggers.MELEE_HIT, "    on-generated: true\n"))).containsExactly("triggers[0]"
            + ".on-generated is true, but hotbar_shuffle never runs on an event an enchantment caused; remove"
            + " on-generated.");
    }

    private List<String> errors(String text) throws Exception {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("test", "test.yml", yaml(text)));
        assertThat(failure).as("the file loads").isNotNull();
        return failure.problems().stream().map(ConfigProblem::message).toList();
    }
}
