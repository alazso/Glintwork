package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Execution;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.TestActivations;

class PvpEffectTest {

    private final FakePvp pvp = new FakePvp();
    private final Sample mover = new Sample("move_items", pvp, true);
    private final Sample reader = new Sample("read_items", pvp, false);
    private final LivingEntity self = Fakes.living("self");
    private final LivingEntity victim = Fakes.living("victim");
    private final Event event = mock(Event.class);

    /** An activation of {@code self} under {@code trigger} for a hit on {@code struck}, with the event of the hit. */
    private Activation hit(String trigger, LivingEntity struck) {
        return new Activation(trigger, self, "sample", 2, Slot.MAIN_HAND).set(Keys.EVENT, event)
            .set(Keys.VICTIM, struck);
    }

    private Activation melee() {
        return hit(BuiltInTriggers.MELEE_HIT, victim);
    }

    /** Runs {@code effect} for {@code activation}; gives the notes. */
    private static List<String> run(Sample effect, Activation activation) {
        effect.apply(activation, Options.NONE);
        return TestActivations.notes(activation);
    }

    /** Runs both effects for a new melee hit on the victim. */
    private void hitWithBoth() {
        run(mover, melee());
        run(reader, melee());
    }

    @Test
    void itAnswersOnlyTheHitTriggersOnceTheHitStandsAndNeverOnGenerated() {
        assertThat(mover.triggers()).containsExactlyInAnyOrder(BuiltInTriggers.MELEE_HIT,
            BuiltInTriggers.PROJECTILE_HIT);
        assertThat(mover.stage()).isEqualTo(Effect.Stage.OUTCOME);
        assertThat(mover.onGenerated()).isFalse();
        assertThat(mover.movesItems()).isTrue();
        assertThat(reader.movesItems()).isFalse();
        assertThat(mover.id()).isEqualTo("move_items");
        assertThat(mover.description()).isEqualTo("Records the player a hit struck.");
        assertThat(mover.options()).isSameAs(OptionSchema.NONE);
    }

    @Test
    void aHitThatStandsReachesThePlayerItStruck() {
        assertThat(run(mover, melee())).isEmpty();
        assertThat(run(reader, hit(BuiltInTriggers.PROJECTILE_HIT, victim))).isEmpty();

        assertThat(mover.reached).containsExactly("victim at level 2");
        assertThat(reader.reached).containsExactly("victim at level 2");
        assertThat(mover.leftAlone + reader.leftAlone).isZero();
    }

    @Test
    void onlyTheEntityAHitStruckIsReached() {
        LivingEntity other = Fakes.living("other");
        pvp.people.put("other", FakePvp.SURVIVOR);

        run(mover, melee().set(Keys.ATTACKER, other));
        assertThat(mover.reached).containsExactly("victim at level 2");

        Activation taken = new Activation(BuiltInTriggers.DAMAGE_TAKEN, self, "sample", 2, Slot.CHEST)
            .set(Keys.EVENT, event).set(Keys.ATTACKER, victim);
        assertThat(run(reader, taken)).containsExactly("read_items acts only on the entity a hit that stands struck.");
        assertThat(reader.reached).isEmpty();
        assertThat(reader.leftAlone).isOne();
    }

    @Test
    void theHolderStruckByItsOwnArrowIsLeftAlone() {
        run(reader, hit(BuiltInTriggers.PROJECTILE_HIT, self));

        assertThat(reader.reached).isEmpty();
        assertThat(reader.leftAlone).isOne();
    }

    @Test
    void aVictimAnotherThreadRunsIsLeftAlone() {
        pvp.foreign.add("victim");

        hitWithBoth();

        assertThat(mover.reached).isEmpty();
        assertThat(reader.reached).isEmpty();
        assertThat(mover.leftAlone + reader.leftAlone).isEqualTo(2);
    }

    @Test
    void aHitAShieldBlockedChangesNothing() {
        pvp.blocked = true;

        hitWithBoth();

        assertThat(mover.reached).isEmpty();
        assertThat(reader.reached).isEmpty();
        assertThat(mover.leftAlone + reader.leftAlone).isEqualTo(2);
    }

    @Test
    void aHitWithNoEventToReadIsNeitherBlockedNorLethal() {
        pvp.blocked = true;
        pvp.lethal = true;

        run(mover, new Activation(BuiltInTriggers.MELEE_HIT, self, "sample", 1, Slot.MAIN_HAND)
            .set(Keys.VICTIM, victim));

        assertThat(mover.reached).containsExactly("victim at level 1");
    }

    @ParameterizedTest
    @CsvSource({"CREATIVE, false", "SPECTATOR, false", "SURVIVAL, true", "ADVENTURE, true"})
    void aPlayerInCreativeOrSpectatorModeIsLeftAlone(GameMode mode, boolean reached) {
        pvp.people.put("victim", person(mode, false, false, false));

        hitWithBoth();

        assertThat(mover.reached).hasSize(reached ? 1 : 0);
        assertThat(reader.reached).hasSize(reached ? 1 : 0);
        assertThat(mover.leftAlone + reader.leftAlone).isEqualTo(reached ? 0 : 2);
    }

    @Test
    void aNonPlayerCharacterIsLeftAlone() {
        pvp.people.put("victim", person(GameMode.SURVIVAL, true, false, false));

        hitWithBoth();

        assertThat(mover.reached).isEmpty();
        assertThat(reader.reached).isEmpty();
        assertThat(mover.leftAlone + reader.leftAlone).isEqualTo(2);
    }

    @Test
    void anEntityThatIsNotAPlayerIsLeftAlone() {
        LivingEntity zombie = Fakes.living("zombie");

        run(mover, hit(BuiltInTriggers.MELEE_HIT, zombie));
        run(reader, hit(BuiltInTriggers.PROJECTILE_HIT, zombie));

        assertThat(mover.reached).isEmpty();
        assertThat(reader.reached).isEmpty();
        assertThat(mover.leftAlone + reader.leftAlone).isEqualTo(2);
    }

    @Test
    void anOpenContainerACursorItemOrACraftingGridStopsOnlyTheEffectsThatMoveItems() {
        pvp.people.put("victim", person(GameMode.SURVIVAL, false, true, false));
        hitWithBoth();
        pvp.people.put("victim", person(GameMode.ADVENTURE, false, false, true));
        hitWithBoth();

        assertThat(mover.reached).isEmpty();
        assertThat(mover.leftAlone).isEqualTo(2);
        assertThat(reader.reached).containsExactly("victim at level 2", "victim at level 2");
        assertThat(reader.leftAlone).isZero();
    }

    @Test
    void aHitThatWouldKillStopsOnlyTheEffectsThatMoveItems() {
        pvp.lethal = true;

        hitWithBoth();

        assertThat(mover.reached).isEmpty();
        assertThat(mover.leftAlone).isOne();
        assertThat(reader.reached).containsExactly("victim at level 2");
        assertThat(reader.leftAlone).isZero();
    }

    @Test
    void aHitAnEnchantmentCausedRunsNothing() {
        Execution.run(new Execution.Frame("boom", 1, new Budget(8, 8)), this::hitWithBoth);

        assertThat(mover.reached).isEmpty();
        assertThat(reader.reached).isEmpty();
        assertThat(mover.leftAlone + reader.leftAlone).isEqualTo(2);

        Execution.run(new Execution.Frame("sample", 0, new Budget(8, 8)), this::hitWithBoth);

        assertThat(mover.reached).containsExactly("victim at level 2");
        assertThat(reader.reached).containsExactly("victim at level 2");
    }

    @Test
    void anOwnCancelOfTheHitLeavesTheVictimAlone() {
        run(mover, TestActivations.cancelStood(melee()));
        run(reader, TestActivations.cancelStood(hit(BuiltInTriggers.PROJECTILE_HIT, victim)));

        assertThat(mover.reached).isEmpty();
        assertThat(reader.reached).isEmpty();
        assertThat(mover.leftAlone + reader.leftAlone).isEqualTo(2);

        Activation claimed = melee();
        claimed.claimCancel();
        run(mover, claimed);
        assertThat(mover.reached).containsExactly("victim at level 2");
    }

    @Test
    void eachRefusalWritesItsReasonForExplain() {
        refused(Kind.CAUSED, server -> { }, "move_items does not run on a hit an enchantment caused.");
        refused(Kind.CANCELLED, server -> { }, "move_items acts only on the entity a hit that stands struck.");
        refused(Kind.ON_HOLDER, server -> { }, "The hit struck the holder, so move_items did nothing.");
        refused(Kind.PLAIN, server -> server.foreign.add("victim"),
            "The victim is in a part of the world another thread runs, so move_items did nothing.");
        refused(Kind.PLAIN, server -> server.blocked = true,
            "The victim's shield blocked the hit, so move_items did nothing.");
        refused(Kind.PLAIN, server -> server.people.remove("victim"),
            "The victim is not a player, so move_items did nothing.");
        refused(Kind.PLAIN, server -> server.people.put("victim", person(GameMode.SURVIVAL, true, false, false)),
            "The victim is a non-player character, so move_items did nothing.");
        refused(Kind.PLAIN, server -> server.people.put("victim", person(GameMode.CREATIVE, false, false, false)),
            "The victim is in creative mode, so move_items did nothing.");
        refused(Kind.PLAIN, server -> server.people.put("victim", person(GameMode.SPECTATOR, false, false, false)),
            "The victim is in spectator mode, so move_items did nothing.");
        refused(Kind.PLAIN, server -> server.people.put("victim", person(GameMode.SURVIVAL, false, true, true)),
            "The victim has a container open, so move_items did nothing.");
        refused(Kind.PLAIN, server -> server.people.put("victim", person(GameMode.SURVIVAL, false, false, true)),
            "The victim holds an item on the cursor or in the crafting grid, so move_items did nothing.");
        refused(Kind.PLAIN, server -> server.lethal = true,
            "The hit takes the victim's last health, so move_items moved nothing.");
    }

    /** A player in {@code mode}. */
    private static PvpServer.Person person(GameMode mode, boolean character, boolean viewing, boolean carrying) {
        return new PvpServer.Person(true, character, mode, viewing, carrying);
    }

    /** The kinds of melee hit {@link #refused} runs. */
    private enum Kind {
        /** A hit on the victim. */
        PLAIN,
        /** A hit on the victim that an enchantment caused. */
        CAUSED,
        /** A hit on the victim that the activation's own cancel stopped. */
        CANCELLED,
        /** A hit on the holder. */
        ON_HOLDER
    }

    /**
     * Runs an effect that moves items for a hit of {@code kind}, over a new server set up by {@code setup}. Checks
     * that the effect wrote {@code note} alone, counted one hit as left alone and reached no one.
     */
    private void refused(Kind kind, Consumer<FakePvp> setup, String note) {
        FakePvp server = new FakePvp();
        setup.accept(server);
        Sample effect = new Sample("move_items", server, true);
        Activation activation = hit(BuiltInTriggers.MELEE_HIT, kind == Kind.ON_HOLDER ? self : victim);
        if (kind == Kind.CANCELLED) {
            TestActivations.cancelStood(activation);
        }
        if (kind == Kind.CAUSED) {
            Execution.run(new Execution.Frame("boom", 1, new Budget(8, 8)), () -> run(effect, activation));
        } else {
            run(effect, activation);
        }

        assertThat(TestActivations.notes(activation)).as(note).containsExactly(note);
        assertThat(effect.leftAlone).as(note).isOne();
        assertThat(effect.reached).as(note).isEmpty();
    }

    /** An effect on the player a hit struck that records each player it reaches and counts the hits it leaves. */
    private static final class Sample extends PvpEffect {

        final List<String> reached = new ArrayList<>();
        int leftAlone;

        Sample(String id, PvpServer server, boolean movesItems) {
            super(id, "Records the player a hit struck.", OptionSchema.NONE, server, movesItems);
        }

        @Override
        protected void leftAlone() {
            leftAlone++;
        }

        @Override
        protected void run(Hit hit) {
            assertThat(hit.options()).isSameAs(Options.NONE);
            reached.add(hit.victim().getName() + " at level " + hit.activation().level());
        }
    }
}
