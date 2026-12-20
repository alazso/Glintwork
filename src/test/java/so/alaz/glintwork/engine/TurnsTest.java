package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;

class TurnsTest {

    private static final String HIT = BuiltInTriggers.PROJECTILE_HIT;
    private static final String LAUNCH = BuiltInTriggers.PROJECTILE_LAUNCH;
    private static final String FRIEND = BuiltInTriggers.PROJECTILE_FRIEND;
    private static final UUID LEAD = id("lead");
    private static final UUID SIDE = id("side");

    private final LivingEntity archer = Fakes.living("archer");

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    /** A binding of {@code trigger} with {@code per} set, or left out when {@code per} is null. */
    private static TriggerBinding binding(String trigger, String per) {
        Options options = per == null ? Options.NONE : new Options(Map.of("per", per));
        return new TriggerBinding(trigger, Scaled.constant(100), Duration.ZERO, false, false, options, List.of(),
            List.of(new TypeUse("mark", Options.NONE)));
    }

    /** An activation of {@code trigger} for the projectile {@code projectile} of the shot {@link #LEAD}. */
    private Activation shot(String trigger, UUID projectile, ProjectileTurns turns) {
        return new Activation(trigger, archer, "boom", 1, null)
            .set(Keys.SHOT, new Shot(LEAD, projectile, !projectile.equals(LEAD), false, "minecraft:crossbow"))
            .set(Keys.TURNS, turns);
    }

    @Test
    void perHitIsAlwaysFree() {
        FakeTurns turns = new FakeTurns();

        for (int hit = 0; hit < 3; hit++) {
            assertThat(Turns.claim(shot(HIT, SIDE, turns), binding(HIT, "hit"), "boom#0#projectile_hit"))
                .isSameAs(Turns.FREE);
            assertThat(Turns.claim(shot(HIT, LEAD, turns), binding(HIT, null), "boom#0#projectile_hit"))
                .isSameAs(Turns.FREE);
        }

        assertThat(turns.taken).isEmpty();
    }

    @Test
    void aShotlessActivationIsFree() {
        FakeTurns turns = new FakeTurns();
        Activation melee = new Activation(BuiltInTriggers.MELEE_HIT, archer, "boom", 1, null);
        Activation noTurns = new Activation(HIT, archer, "boom", 1, null)
            .set(Keys.SHOT, new Shot(LEAD, SIDE, true, false, null));
        Activation noShot = new Activation(HIT, archer, "boom", 1, null).set(Keys.TURNS, turns);

        assertThat(Turns.claim(melee, binding(BuiltInTriggers.MELEE_HIT, null), "boom#0#melee_hit"))
            .isSameAs(Turns.FREE);
        assertThat(Turns.claim(noTurns, binding(HIT, "shot"), "boom#0#projectile_hit")).isSameAs(Turns.FREE);
        assertThat(Turns.claim(noShot, binding(HIT, "shot"), "boom#0#projectile_hit")).isSameAs(Turns.FREE);
        assertThat(turns.taken).isEmpty();
    }

    @Test
    void theLaunchTriggerTakesNoTurnPerProjectile() {
        FakeTurns turns = new FakeTurns();

        assertThat(Turns.claim(shot(LAUNCH, SIDE, turns), binding(LAUNCH, null), "multiarrow#0#projectile_launch"))
            .isSameAs(Turns.FREE);
        assertThat(Turns.claim(shot(LAUNCH, LEAD, turns), binding(LAUNCH, "projectile"),
            "multiarrow#0#projectile_launch")).isSameAs(Turns.FREE);
        assertThat(turns.taken).isEmpty();
        assertThat(Turns.Per.of(binding(LAUNCH, null))).isEqualTo(Turns.Per.PROJECTILE);
        assertThat(Turns.Per.of(binding(HIT, null))).isEqualTo(Turns.Per.HIT);
        assertThat(Turns.Per.of(binding(BuiltInTriggers.MELEE_HIT, null))).isEqualTo(Turns.Per.HIT);
    }

    @Test
    void perProjectileTakesOneTurnPerProjectileAndBinding() {
        FakeTurns turns = new FakeTurns();
        TriggerBinding each = binding(HIT, "projectile");

        Turns.Claim first = Turns.claim(shot(HIT, SIDE, turns), each, "venom#0#projectile_hit");
        Turns.Claim second = Turns.claim(shot(HIT, SIDE, turns), each, "venom#0#projectile_hit");
        Turns.Claim other = Turns.claim(shot(HIT, SIDE, turns), each, "venom#1#projectile_hit");

        assertThat(first).isEqualTo(new Turns.Taken(turns, "projectile:venom#0#projectile_hit",
            Turns.Per.PROJECTILE));
        assertThat(second).isEqualTo(new Turns.Refused(
            "once per projectile: an earlier hit of this projectile had the turn"));
        assertThat(other).isInstanceOf(Turns.Taken.class);
        assertThat(turns.taken).containsExactly("projectile:venom#0#projectile_hit",
            "projectile:venom#1#projectile_hit");
        assertThat(((Turns.Taken) first).note()).isEqualTo("The turn of the projectile was given back.");
    }

    @Test
    void perShotRefusesEveryExtraAtOnce() {
        FakeTurns side = new FakeTurns();

        assertThat(Turns.claim(shot(HIT, SIDE, side), binding(HIT, "shot"), "boom#0#projectile_hit"))
            .isEqualTo(new Turns.Refused("once per shot: only the projectile the shot began with may start it"));
        assertThat(Turns.claim(shot(LAUNCH, SIDE, side), binding(LAUNCH, "shot"), "multiarrow#0#projectile_launch"))
            .isEqualTo(new Turns.Refused("once per shot: only the projectile the shot began with may start it"));
        assertThat(side.taken).isEmpty();
    }

    @Test
    void perShotTakesOneTurnOnTheLead() {
        FakeTurns lead = new FakeTurns();
        TriggerBinding once = binding(HIT, "shot");

        Turns.Claim first = Turns.claim(shot(HIT, LEAD, lead), once, "boom#0#projectile_hit");
        Turns.Claim landing = Turns.claim(shot(HIT, LEAD, lead), once, "boom#0#projectile_hit");

        assertThat(first).isEqualTo(new Turns.Taken(lead, "shot:boom#0#projectile_hit", Turns.Per.SHOT));
        assertThat(((Turns.Taken) first).note()).isEqualTo("The turn of the shot was given back.");
        assertThat(landing).isEqualTo(new Turns.Refused("once per shot: the projectile the shot began with had the"
            + " turn"));
        assertThat(Turns.claim(shot(LAUNCH, LEAD, lead), binding(LAUNCH, "shot"), "boom#0#projectile_launch"))
            .isEqualTo(new Turns.Taken(lead, "shot:boom#0#projectile_launch", Turns.Per.SHOT));
    }

    @Test
    void aFriendReachedReadsPerFromItsOwnOptionWithHitByDefault() {
        FakeTurns turns = new FakeTurns();

        assertThat(Turns.Per.of(binding(FRIEND, null))).isEqualTo(Turns.Per.HIT);
        assertThat(Turns.Per.of(binding(FRIEND, "projectile"))).isEqualTo(Turns.Per.PROJECTILE);
        assertThat(Turns.claim(shot(FRIEND, SIDE, turns), binding(FRIEND, null), "doctor#0#projectile_friend"))
            .isSameAs(Turns.FREE);
        assertThat(Turns.claim(shot(FRIEND, SIDE, turns), binding(FRIEND, "projectile"),
            "doctor#0#projectile_friend")).isEqualTo(new Turns.Taken(turns, "projectile:doctor#0#projectile_friend",
                Turns.Per.PROJECTILE));
        assertThat(Turns.claim(shot(FRIEND, SIDE, turns), binding(FRIEND, "shot"), "doctor#0#projectile_friend"))
            .isEqualTo(new Turns.Refused("once per shot: only the projectile the shot began with may start it"));
    }

    @Test
    void aTurnGivenBackIsFreeAgain() {
        FakeTurns lead = new FakeTurns();
        TriggerBinding once = binding(HIT, "shot");
        Turns.Taken taken = (Turns.Taken) Turns.claim(shot(HIT, LEAD, lead), once, "boom#0#projectile_hit");

        taken.store().giveBack(taken.turn());

        assertThat(lead.taken).isEmpty();
        assertThat(Turns.claim(shot(HIT, LEAD, lead), once, "boom#0#projectile_hit")).isInstanceOf(Turns.Taken.class);
    }
}
