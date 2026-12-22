package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.Effect;
import so.alaz.taffy.config.ConfigProblem;

class AuraTest {

    private static final String POTION = "{type: aura_potion, potions: [slowness, weakness], duration: 5s}";
    private static final String FIRE = "{type: aura_fire, duration: 4s}";
    private static final String NO_ONE = "No player within 3 blocks of the wearer was reached.";
    private static final String GIVEN_BACK = "The cooldown was given back.";

    private final AuraRig rig = new AuraRig();

    @Test
    void theAurasActUnderAnyTriggerAndNameTheBypass() {
        Effect potion = rig.types.effects().find(AuraPotion.ID).orElseThrow();
        Effect fire = rig.types.effects().find(AuraFire.ID).orElseThrow();

        for (Effect aura : List.of(potion, fire)) {
            assertThat(aura.triggers()).isEmpty();
            assertThat(aura.stage()).isEqualTo(Effect.Stage.OUTCOME);
            assertThat(aura.onGenerated()).isFalse();
            assertThat(aura.description()).contains("players with glintwork.bypass.aura")
                .endsWith("When it reaches no one, the cooldown is given back.");
        }
        assertThat(potion.options().names()).containsExactly("potions", "level", "duration", "duration-per-level",
            "radius", "foes");
        assertThat(fire.options().names()).containsExactly("duration", "duration-per-level", "radius", "foes");
    }

    @Test
    void anAuraSparesATeammate() throws Exception {
        rig.load(POTION);
        rig.friends.add(rig.player("Alex", 1));
        rig.player("Bob", 2);

        Attempt attempt = rig.check(2);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(rig.calls).containsExactly("aura Bob", "potion Bob slowness 1 100", "potion Bob weakness 1 100");
        assertThat(attempt.notes()).containsExactly("1 friend near the wearer was spared.");
        assertThat(rig.line("Aura targets")).isEqualTo("1 reached, 0 already affected, 0 stopped by protection,"
            + " 0 refused, 0 spared by permission or NPC");
    }

    @Test
    void anAuraSparesAPlayerProtectionDenies() throws Exception {
        rig.targets = 1;
        rig.load(POTION + ", " + FIRE);
        rig.player("Bob", 1);
        rig.denied.put("aura Bob", "a region forbids it");

        Attempt attempt = rig.check(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(rig.calls).containsExactly("aura Bob", "burn Bob 80");
        assertThat(attempt.notes()).containsExactly("Protection stopped aura_potion on 1 of 1 player near the"
            + " wearer; the first: a region forbids it.");
        assertThat(rig.line("Aura targets")).isEqualTo("1 reached, 0 already affected, 1 stopped by protection,"
            + " 0 refused, 0 spared by permission or NPC");
    }

    @Test
    void anAuraBehindGlassReachesNobody() throws Exception {
        rig.load(POTION);
        rig.walled.add(rig.player("Carl", 1));

        Attempt attempt = rig.check(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(rig.calls).isEmpty();
        assertThat(attempt.notes()).containsExactly("1 entity near the wearer was behind a block, so aura_potion did"
            + " not reach it.", NO_ONE, GIVEN_BACK);
    }

    @Test
    void byDefaultAnAuraNeverReadsAMob() throws Exception {
        rig.load(POTION);
        Zombie zombie = rig.at(AuraRig.mob(Zombie.class, "zombie"), 0.5);
        when(zombie.getTarget()).thenReturn(rig.wearer);
        rig.characters.add(rig.at(AuraRig.mob(Villager.class, "guard"), 0.5));
        rig.at(AuraRig.mob(Cow.class, "cow"), 1);
        rig.player("Bob", 1.5);

        Attempt attempt = rig.check(1);

        assertThat(rig.calls).containsExactly("aura Bob", "potion Bob slowness 0 100", "potion Bob weakness 0 100");
        assertThat(rig.standings).containsExactly("Bob");
        assertThat(attempt.notes()).isEmpty();
    }

    @Test
    void aTargetWhoAlreadyHasTheEffectAsksNoProtectionAndTakesNoTarget() throws Exception {
        rig.targets = 2;
        rig.load(POTION);
        rig.player("full", 0.5);
        rig.effects.put("full slowness", new AuraRig.Has(1, 100));
        rig.effects.put("full weakness", new AuraRig.Has(2, Integer.MAX_VALUE));
        rig.player("weaker", 1);
        rig.effects.put("weaker slowness", new AuraRig.Has(0, 400));
        rig.effects.put("weaker weakness", new AuraRig.Has(1, 400));
        rig.player("shorter", 1.5);
        rig.effects.put("shorter slowness", new AuraRig.Has(1, 99));
        rig.effects.put("shorter weakness", new AuraRig.Has(1, 99));

        Attempt attempt = rig.check(2);

        assertThat(rig.calls).containsExactly("aura weaker", "potion weaker slowness 1 100", "aura shorter",
            "potion shorter slowness 1 100", "potion shorter weakness 1 100");
        assertThat(rig.standings).containsExactly("weaker", "shorter");
        assertThat(attempt.notes()).containsExactly("1 player near the wearer already had as much of what"
            + " aura_potion gives, or cannot take it.");
        assertThat(rig.line("Aura targets")).startsWith("2 reached, 1 already affected,");
    }

    @Test
    void aBypassPlayerIsSpared() throws Exception {
        rig.targets = 1;
        rig.load(POTION);
        rig.bypassing.add(rig.player("staff", 0.5));
        rig.bypassing.add(rig.player("moderator", 1));
        rig.player("Bob", 1.5);

        Attempt attempt = rig.check(1);

        assertThat(rig.calls).containsExactly("aura Bob", "potion Bob slowness 0 100", "potion Bob weakness 0 100");
        assertThat(rig.standings).containsExactly("Bob");
        assertThat(attempt.notes()).containsExactly("2 players near the wearer were spared: non-player characters"
            + " or players with glintwork.bypass.aura.");
        assertThat(rig.line("Aura targets")).endsWith("2 spared by permission or NPC");
    }

    @Test
    void anNpcIsSpared() throws Exception {
        rig.load(POTION);
        rig.characters.add(rig.player("Shopkeeper", 1));

        Attempt attempt = rig.check(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(rig.standings).isEmpty();
        assertThat(attempt.notes()).containsExactly("1 player near the wearer was spared: a non-player character or"
            + " a player with glintwork.bypass.aura.", NO_ONE, GIVEN_BACK);
    }

    @Test
    void nobodyReachedIsUnchanged() throws Exception {
        rig.load(POTION);

        Attempt empty = rig.check(1);
        assertThat(empty.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(empty.notes()).containsExactly(NO_ONE, GIVEN_BACK);

        rig.player("Bob", 1);
        rig.player("Carl", 1.5);
        rig.denied.put("aura Bob", "a region forbids it");
        rig.denied.put("aura Carl", "a claim forbids it");

        Attempt stopped = rig.check(1);
        assertThat(stopped.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(stopped.notes()).containsExactly("Protection stopped aura_potion on 2 of 2 players near the"
            + " wearer; the first: a region forbids it.", GIVEN_BACK);
        assertThat(rig.line("Aura runs")).isEqualTo("2 runs, 2 reached nobody");

        rig.denied.clear();

        assertThat(rig.check(1).outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(rig.check(1).outcome()).isEqualTo(Attempt.Outcome.COOLDOWN);
    }

    @Test
    void aRefusedPotionGivesTheTargetBack() throws Exception {
        rig.targets = 1;
        rig.load(POTION + ", " + FIRE);
        rig.refusing.add(rig.player("Bob", 1));

        Attempt attempt = rig.check(1);

        assertThat(rig.calls).containsExactly("aura Bob", "potion Bob slowness 0 100", "potion Bob weakness 0 100",
            "burn Bob 80");
        assertThat(attempt.notes()).containsExactly("The server or a plugin refused what aura_potion gives to 1 of"
            + " 1 player near the wearer.");
        assertThat(rig.line("Aura targets")).isEqualTo("1 reached, 0 already affected, 0 stopped by protection,"
            + " 1 refused, 0 spared by permission or NPC");
    }

    @Test
    void fireSkipsAFireResistantPlayer() throws Exception {
        rig.load(FIRE);
        rig.resisting.add(rig.player("resistant", 0.5));
        rig.fire.put(rig.player("burning", 1), 80);
        rig.fire.put(rig.player("smouldering", 1.5), 79);

        Attempt attempt = rig.check(1);

        assertThat(rig.calls).containsExactly("burn smouldering 80");
        assertThat(rig.standings).containsExactly("smouldering");
        assertThat(attempt.notes()).containsExactly("2 players near the wearer had Fire Resistance, enough Fire"
            + " Protection to burn for no time, stood in water, rain or powder snow, or already burned as long.");
    }

    @Test
    void fireSkipsAPlayerInWaterRainOrPowderSnow() throws Exception {
        rig.load(FIRE);
        rig.wet.add(rig.player("soaked", 0.5));
        rig.player("dry", 1);

        Attempt attempt = rig.check(1);

        assertThat(rig.calls).containsExactly("burn dry 80");
        assertThat(rig.standings).containsExactly("dry");
        assertThat(attempt.notes()).containsExactly("1 player near the wearer had Fire Resistance, enough Fire"
            + " Protection to burn for no time, stood in water, rain or powder snow, or already burned as long.");
    }

    @Test
    void fireIsShortenedByBurningTime() throws Exception {
        rig.load("{type: aura_fire, duration: 4s, duration-per-level: 1s}");
        rig.burning.put(rig.player("protected", 0.5), 0.5);
        Player guarded = rig.player("guarded", 1);
        rig.burning.put(guarded, 0.33);
        rig.fire.put(guarded, 33);
        Player netherite = rig.player("netherite", 1.5);
        rig.burning.put(netherite, 0.0);
        rig.fire.put(netherite, -20);
        rig.player("bare", 2);

        Attempt attempt = rig.check(2);

        assertThat(rig.calls).containsExactly("burn protected 50", "burn bare 100");
        assertThat(attempt.notes()).containsExactly("2 players near the wearer had Fire Resistance, enough Fire"
            + " Protection to burn for no time, stood in water, rain or powder snow, or already burned as long.");
    }

    @Test
    void aFireThatProtectionOrAnEventStopsChangesNothing() throws Exception {
        rig.load(FIRE);
        rig.player("Bob", 1);
        rig.denied.put("burn Bob", "a plugin cancelled the fire");

        Attempt attempt = rig.check(1);

        assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(rig.calls).containsExactly("burn Bob 80 denied");
        assertThat(attempt.notes()).containsExactly("Protection stopped aura_fire on 1 of 1 player near the wearer;"
            + " the first: a plugin cancelled the fire.", GIVEN_BACK);
    }

    @Test
    void theUndeadAreSkippedForPoisonUnderFoesHostile() throws Exception {
        rig.load("{type: aura_potion, potions: [poison, slowness], duration: 5s, foes: hostile}");
        rig.at(AuraRig.mob(Skeleton.class, "skeleton"), 0.5);
        rig.ignoring.add("skeleton poison");
        rig.at(AuraRig.mob(Zombie.class, "zombie"), 1);
        rig.ignoring.add("zombie poison");
        rig.effects.put("zombie slowness", new AuraRig.Has(0, 200));
        rig.player("Bob", 1.5);
        rig.at(AuraRig.mob(Cow.class, "cow"), 2);

        Attempt attempt = rig.check(1);

        assertThat(rig.calls).containsExactly("aura skeleton", "potion skeleton slowness 0 100", "aura Bob",
            "potion Bob poison 0 100", "potion Bob slowness 0 100");
        assertThat(rig.standings).containsExactly("skeleton", "Bob", "cow");
        assertThat(attempt.notes()).containsExactly("1 entity near the wearer already had as much of what"
            + " aura_potion gives, or cannot take it.");
    }

    @Test
    void theLevelTheDurationStepAndTheRadiusFollowTheOptions() throws Exception {
        rig.load("{type: aura_potion, potions: [slowness], level: 1, duration: 5s, duration-per-level: 2s, radius:"
            + " {base: 2, per-level: 0.5}}");
        rig.player("Bob", 2.5);
        rig.player("far", 3.5);

        assertThat(rig.check(1).notes()).containsExactly("No player within 2 blocks of the wearer was reached.",
            GIVEN_BACK);
        assertThat(rig.calls).isEmpty();
        assertThat(rig.check(3).outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(rig.calls).containsExactly("aura Bob", "potion Bob slowness 0 180");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "{type: aura_potion, potions: [speed], duration: 5s} | triggers[0].effects[0].potions[0]",
        "{type: aura_potion, potions: [instant_damage], duration: 5s} | triggers[0].effects[0].potions[0]",
        "{type: aura_potion, potions: [instant_health], duration: 5s} | triggers[0].effects[0].potions[0]",
        "{type: aura_potion, potions: [bad_omen], duration: 5s} | triggers[0].effects[0].potions[0]",
        "{type: aura_potion, potions: [raid_omen], duration: 5s} | triggers[0].effects[0].potions[0]",
        "{type: aura_potion, potions: [trial_omen], duration: 5s} | triggers[0].effects[0].potions[0]",
        "{type: aura_potion, duration: 5s} | triggers[0].effects[0].potions",
        "{type: aura_potion, potions: [slowness]} | triggers[0].effects[0].duration",
        "{type: aura_potion, potions: [slowness], duration: 5s, foes: friends} | triggers[0].effects[0].foes",
        "{type: aura_fire} | triggers[0].effects[0].duration",
        "{type: aura_fire, duration: 6m} | triggers[0].effects[0].duration",
        "{type: aura_fire, duration: 4s, radius: 0} | triggers[0].effects[0].radius",
    })
    void aHelpfulInstantOrOmenPotionAndAMissingOrWrongValueAreLoadErrors(String effect, String path)
        throws Exception {
        assertThat(rig.problems(effect)).extracting(ConfigProblem::path).containsExactly(path);
    }
}
