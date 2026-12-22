package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.GlowItemFrame;
import org.bukkit.entity.Horse;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieVillager;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Attempt;

/** The auras against player builds around the wearer, with every entity read as the server reads it. */
class AuraCatalogTest {

    private static final String POTION = "{type: aura_potion, potions: [slowness], duration: 3s";
    private static final String BUDGET = "The budget of targets or blocks ran out, so the effect stopped early.";

    private final AuraRig rig = new AuraRig();

    /** The names of the entities protection was asked about, in order. */
    private List<String> asked() {
        return rig.calls.stream().filter(call -> call.startsWith("aura ") || call.startsWith("burn "))
            .map(call -> call.split(" ")[1]).toList();
    }

    @Test
    @SuppressWarnings("deprecation")
    void inADisplayRoomNoStandMannequinOrFrameIsReached() throws Exception {
        rig.at(AuraRig.mob(ArmorStand.class, "stand"), 0.5);
        rig.at(AuraRig.mob(Mannequin.class, "mannequin"), 0.5);
        List<Entity> things = new ArrayList<>();
        for (Class<? extends Entity> type : List.of(ItemFrame.class, GlowItemFrame.class, Painting.class,
            ItemDisplay.class, BlockDisplay.class, TextDisplay.class)) {
            things.add(rig.at(mock(type), 0.5));
        }
        rig.player("Bob", 1.5);

        rig.load("{type: aura_fire, duration: 4s, foes: all}");
        assertThat(rig.check(1).notes()).isEmpty();
        assertThat(rig.calls).containsExactly("burn Bob 80");
        assertThat(rig.standings).containsExactly("stand", "mannequin", "Bob");

        rig.load("{type: aura_fire, duration: 4s}");
        rig.check(1);
        assertThat(rig.calls).containsExactly("burn Bob 80");
        assertThat(rig.standings).containsExactly("Bob");
        verifyNoInteractions(things.toArray());
    }

    @Test
    void inATradingHallNoVillagerIsReachedUnderPlayersOrHostile() throws Exception {
        rig.at(AuraRig.mob(Villager.class, "farmer"), 0.5);
        rig.at(AuraRig.mob(Villager.class, "librarian"), 0.5);
        rig.at(AuraRig.mob(Villager.class, "cleric"), 1);
        rig.at(AuraRig.mob(WanderingTrader.class, "trader"), 1);
        rig.at(AuraRig.mob(IronGolem.class, "golem"), 1);
        ZombieVillager patient = rig.at(AuraRig.mob(ZombieVillager.class, "patient"), 1.5);
        when(patient.isConverting()).thenReturn(true);
        rig.player("Bob", 2);

        rig.load(POTION + "}");
        assertThat(rig.check(1).notes()).isEmpty();
        assertThat(asked()).containsExactly("Bob");
        assertThat(rig.standings).containsExactly("Bob");

        rig.load(POTION + ", foes: hostile}");
        assertThat(rig.check(1).notes()).containsExactly("aura_potion left 1 mob near the wearer that is named,"
            + " leashed, in a boat or minecart, converting or kept from despawning.");
        assertThat(asked()).containsExactly("Bob");
        assertThat(rig.standings).containsExactly("farmer", "librarian", "cleric", "trader", "golem", "patient",
            "Bob");
    }

    @Test
    void inAPenNoAnimalIsReached() throws Exception {
        rig.at(AuraRig.mob(Cow.class, "cow"), 0.5);
        rig.at(AuraRig.mob(Sheep.class, "sheep"), 0.5);
        rig.at(AuraRig.mob(Pig.class, "pig"), 1);
        rig.at(AuraRig.mob(Chicken.class, "chicken"), 1);
        Horse horse = rig.at(AuraRig.mob(Horse.class, "horse"), 1);
        when(horse.isLeashed()).thenReturn(true);
        Wolf dog = rig.at(AuraRig.mob(Wolf.class, "dog"), 1);
        UUID owner = rig.wearer.getUniqueId();
        when(dog.getOwnerUniqueId()).thenReturn(owner);
        rig.player("Bob", 2);

        rig.load(POTION + "}");
        rig.check(1);
        assertThat(asked()).containsExactly("Bob");
        assertThat(rig.standings).containsExactly("Bob");

        rig.load(POTION + ", foes: hostile}");
        assertThat(rig.check(1).notes()).isEmpty();
        assertThat(asked()).containsExactly("Bob");
        assertThat(rig.standings).containsExactly("cow", "sheep", "pig", "chicken", "horse", "dog", "Bob");
    }

    @Test
    @SuppressWarnings("deprecation")
    void inAMobFarmOnlyFreeHostileMobsAreReachedUnderHostile() throws Exception {
        rig.at(AuraRig.mob(Zombie.class, "free"), 0.5);
        Zombie named = rig.at(AuraRig.mob(Zombie.class, "named"), 0.5);
        when(named.customName()).thenReturn(Component.text("Bert"));
        Skeleton persistent = rig.at(AuraRig.mob(Skeleton.class, "persistent"), 1);
        when(persistent.getRemoveWhenFarAway()).thenReturn(false);
        Zombie carted = rig.at(AuraRig.mob(Zombie.class, "carted"), 1);
        when(carted.getVehicle()).thenReturn(mock(Minecart.class));
        Creeper attacking = rig.at(AuraRig.mob(Creeper.class, "attacking"), 1);
        when(attacking.customName()).thenReturn(Component.text("Boom"));
        when(attacking.getTarget()).thenReturn(rig.wearer);
        rig.walled.add(rig.at(AuraRig.mob(Zombie.class, "caged"), 1.5));
        rig.at(AuraRig.mob(Skeleton.class, "loose"), 2);

        rig.load(POTION + "}");
        assertThat(rig.check(1).outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(rig.standings).isEmpty();

        rig.load(POTION + ", foes: hostile}");
        assertThat(rig.check(1).notes()).containsExactly("aura_potion left 3 mobs near the wearer that are named,"
            + " leashed, in a boat or minecart, converting or kept from despawning.",
            "1 entity near the wearer was behind a block, so aura_potion did not reach it.");
        assertThat(asked()).containsExactly("free", "attacking", "loose");
    }

    @Test
    void aPlayerRidingAMinecartIsReachedAndAZombieInItIsNot() throws Exception {
        Player rider = rig.player("rider", 1);
        when(rider.getVehicle()).thenReturn(mock(Minecart.class));
        Player sailor = rig.player("sailor", 1.5);
        when(sailor.getVehicle()).thenReturn(mock(Boat.class));
        Zombie zombie = rig.at(AuraRig.mob(Zombie.class, "zombie"), 1);
        when(zombie.getVehicle()).thenReturn(mock(Minecart.class));

        rig.load(POTION + ", foes: hostile}");

        assertThat(rig.check(1).notes()).containsExactly("aura_potion left 1 mob near the wearer that is named,"
            + " leashed, in a boat or minecart, converting or kept from despawning.");
        assertThat(asked()).containsExactly("rider", "sailor");
    }

    @Test
    void inASpawnCrowdTheBudgetStopsAtSixteen() throws Exception {
        for (int i = 0; i < 20; i++) {
            rig.player("player" + i, 0.5 + i * 0.1);
        }
        rig.load(POTION + "}");

        Attempt attempt = rig.check(1);

        assertThat(asked()).hasSize(16).startsWith("player0").endsWith("player15");
        assertThat(rig.standings).doesNotContain("player17", "player18", "player19");
        assertThat(attempt.notes()).containsExactly(BUDGET);
    }

    @Test
    void inASpawnCrowdCoveredPlayersLeaveTheBudgetToOthers() throws Exception {
        for (int i = 0; i < 20; i++) {
            Player player = rig.player("player" + i, 0.5 + i * 0.1);
            if (i < 8) {
                rig.effects.put("player" + i + " slowness", new AuraRig.Has(0, 60));
            } else if (i < 10) {
                rig.bypassing.add(player);
            }
        }
        rig.load(POTION + "}");

        Attempt attempt = rig.check(1);

        assertThat(asked()).hasSize(10).startsWith("player10").endsWith("player19");
        assertThat(attempt.notes()).containsExactly("2 players near the wearer were spared: non-player characters"
            + " or players with glintwork.bypass.aura.", "8 players near the wearer already had as much of what"
            + " aura_potion gives, or cannot take it.");
    }
}
