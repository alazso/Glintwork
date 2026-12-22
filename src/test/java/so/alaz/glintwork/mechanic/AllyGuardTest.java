package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Horse;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.mechanic.AllyGuard.Foe;
import so.alaz.glintwork.mechanic.AllyGuard.Refusal;
import so.alaz.glintwork.mechanic.AllyGuard.Verdict;

class AllyGuardTest {

    private static final Verdict ALLOWED = new Verdict(null, "");

    private final AllyRig rig = new AllyRig();
    private final AllyGuard guard = rig.guard;
    private final Player steve = rig.player("Steve");
    private final Player alex = rig.player("Alex");
    private final UUID owner = steve.getUniqueId();
    private final Mob golem = rig.ally(steve, AllyProfile.IRON_GOLEM, "golem");

    private static Verdict refused(Refusal refusal) {
        return new Verdict(refusal, "");
    }

    /** Records {@code entity} as a foe of Steve. */
    private <T extends LivingEntity> T foe(T entity) {
        rig.allies.foe(owner, entity.getUniqueId());
        assertThat(rig.allies.isFoe(owner, entity.getUniqueId())).isTrue();
        return entity;
    }

    /** A mob of {@code type} named {@code name} whose target is {@code target}. */
    private static <T extends Mob> T attacking(Class<T> type, String name, LivingEntity target) {
        T mob = AllyRig.mob(type, name);
        when(mob.getTarget()).thenReturn(target);
        return mob;
    }

    @Test
    void aGolemNeverTargetsAZombieOfItsOwnOwner() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");

        assertThat(guard.target(owner, zombie)).isEqualTo(refused(Refusal.ALLY));
        assertThat(guard.target(owner, golem)).isEqualTo(refused(Refusal.ALLY));
        assertThat(guard.first(steve, zombie)).isEqualTo(refused(Refusal.ALLY));
        assertThat(rig.standings).isEmpty();

        when(zombie.getTarget()).thenReturn(steve);
        assertThat(guard.target(owner, zombie)).isEqualTo(refused(Refusal.ALLY));
        assertThat(guard.struck(zombie, golem)).isEmpty();
        assertThat(guard.struck(golem, zombie)).isEmpty();
        assertThat(rig.allies.isFoe(owner, zombie.getUniqueId())).isFalse();
        assertThat(rig.allies.isFoe(owner, golem.getUniqueId())).isFalse();
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void anAllyOfAnotherOwnerIsATargetOnceItIsAFoe() {
        Mob theirs = rig.ally(alex, AllyProfile.ZOMBIE, "theirs");

        assertThat(guard.target(owner, theirs)).isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(guard.struck(theirs, golem)).containsExactly(new Foe(owner, theirs));
        assertThat(guard.target(owner, theirs)).isEqualTo(ALLOWED);
    }

    @Test
    void theOwnerIsNeverATarget() {
        assertThat(guard.target(owner, steve)).isEqualTo(refused(Refusal.OWNER));
        assertThat(guard.first(steve, steve)).isEqualTo(refused(Refusal.OWNER));
        assertThat(rig.standings).isEmpty();
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void aFriendIsNeverATarget() {
        assertThat(guard.struck(alex, steve)).containsExactly(new Foe(owner, alex));
        assertThat(guard.target(owner, alex)).isEqualTo(ALLOWED);
        rig.asked.clear();

        rig.relations = (actor, other) -> Relations.Relation.FRIENDLY;
        assertThat(guard.target(owner, alex)).isEqualTo(refused(Refusal.FRIEND));
        assertThat(guard.first(steve, alex)).isEqualTo(refused(Refusal.FRIEND));
        rig.relations = (actor, other) -> Relations.Relation.UNKNOWN;
        assertThat(guard.target(owner, alex)).isEqualTo(refused(Refusal.RELATION));
        assertThat(guard.first(steve, alex)).isEqualTo(refused(Refusal.RELATION));
        assertThat(rig.asked).isEmpty();

        rig.relations = (actor, other) -> Relations.Relation.HOSTILE;
        assertThat(guard.target(owner, alex)).isEqualTo(ALLOWED);
    }

    @Test
    void anAllyOfAFriendIsNeverATarget() {
        Mob theirs = foe(rig.ally(alex, AllyProfile.ZOMBIE, "theirs"));
        Zombie wild = foe(AllyRig.mob(Zombie.class, "wild"));
        rig.relations = (actor, other) -> other == alex ? Relations.Relation.FRIENDLY : Relations.Relation.NEUTRAL;

        assertThat(guard.target(owner, theirs)).isEqualTo(refused(Refusal.ALLY));
        assertThat(guard.first(steve, theirs)).isEqualTo(refused(Refusal.ALLY));
        assertThat(guard.target(owner, wild)).isEqualTo(ALLOWED);
    }

    @Test
    void theOwnersPetIsNeverATarget() {
        Wolf pet = foe(AllyRig.mob(Wolf.class, "pet"));
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        Horse mount = foe(AllyRig.mob(Horse.class, "mount"));
        when(mount.getPassengers()).thenReturn(List.of(steve));

        assertThat(guard.target(owner, pet)).isEqualTo(refused(Refusal.OWN));
        assertThat(guard.target(owner, mount)).isEqualTo(refused(Refusal.OWN));
        assertThat(guard.first(steve, pet)).isEqualTo(refused(Refusal.OWN));
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void anArmorStandOrNpcIsNeverATarget() {
        ArmorStand stand = foe(AllyRig.mob(ArmorStand.class, "stand"));
        Mannequin mannequin = foe(AllyRig.mob(Mannequin.class, "mannequin"));
        Player npc = foe(AllyRig.mob(Player.class, "npc"));
        rig.characters.add(npc);

        assertThat(guard.target(owner, stand)).isEqualTo(refused(Refusal.STATUE));
        assertThat(guard.target(owner, mannequin)).isEqualTo(refused(Refusal.STATUE));
        assertThat(guard.first(steve, stand)).isEqualTo(refused(Refusal.STATUE));
        assertThat(guard.target(owner, npc)).isEqualTo(refused(Refusal.CHARACTER));
        assertThat(guard.first(steve, npc)).isEqualTo(refused(Refusal.CHARACTER));
        assertThat(rig.standings).doesNotContain("npc");
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void aVillagerThatDidNothingIsNotATarget() {
        assertThat(guard.target(owner, AllyRig.mob(Villager.class, "villager")))
            .isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(guard.target(owner, AllyRig.mob(Zombie.class, "wild"))).isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(guard.target(owner, AllyRig.mob(IronGolem.class, "village golem")))
            .isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(guard.target(owner, AllyRig.mob(Bee.class, "farm bee"))).isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(guard.target(owner, alex)).isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void aMobAttackingTheOwnerIsAFoe() {
        Zombie wild = attacking(Zombie.class, "wild", steve);

        assertThat(guard.target(owner, wild)).isEqualTo(ALLOWED);
        assertThat(rig.allies.isFoe(owner, wild.getUniqueId())).isFalse();

        when(wild.getTarget()).thenReturn(alex);
        assertThat(guard.target(owner, wild)).isEqualTo(refused(Refusal.NOT_A_FOE));
    }

    @Test
    void aPlayerTheOwnerHitIsAFoe() {
        Zombie wild = AllyRig.mob(Zombie.class, "wild");

        assertThat(guard.struck(steve, alex)).containsExactly(new Foe(owner, alex));
        assertThat(guard.struck(steve, wild)).containsExactly(new Foe(owner, wild));
        assertThat(guard.target(owner, alex)).isEqualTo(ALLOWED);
        assertThat(guard.target(owner, wild)).isEqualTo(ALLOWED);

        rig.pass(Duration.ofSeconds(30));
        assertThat(guard.target(owner, alex)).isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(guard.target(owner, wild)).isEqualTo(refused(Refusal.NOT_A_FOE));
    }

    @Test
    void anAnimalTheOwnerHitIsNotAFoe() {
        Cow cow = AllyRig.mob(Cow.class, "cow");
        Villager villager = AllyRig.mob(Villager.class, "villager");
        Wolf pet = AllyRig.mob(Wolf.class, "pet of Alex");
        when(pet.getOwnerUniqueId()).thenReturn(AllyRig.id("Alex"));

        assertThat(guard.struck(steve, cow)).isEmpty();
        assertThat(guard.struck(steve, villager)).isEmpty();
        assertThat(guard.struck(steve, pet)).isEmpty();
        assertThat(guard.target(owner, cow)).isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(guard.target(owner, villager)).isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(guard.target(owner, pet)).isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void aVillageGolemThatHitAnAllyIsNotAFoe() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        IronGolem village = attacking(IronGolem.class, "village golem", zombie);

        assertThat(guard.struck(village, zombie)).isEmpty();
        assertThat(guard.target(owner, village)).isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void aHostileMobOrAPlayerThatHitAnAllyIsAFoe() {
        Zombie wild = AllyRig.mob(Zombie.class, "wild");
        Enderman enderman = AllyRig.mob(Enderman.class, "enderman");

        assertThat(guard.struck(wild, golem)).containsExactly(new Foe(owner, wild));
        assertThat(guard.struck(enderman, golem)).containsExactly(new Foe(owner, enderman));
        assertThat(guard.struck(alex, golem)).containsExactly(new Foe(owner, alex));
        assertThat(guard.target(owner, wild)).isEqualTo(ALLOWED);
        assertThat(guard.target(owner, enderman)).isEqualTo(ALLOWED);
        assertThat(guard.target(owner, alex)).isEqualTo(ALLOWED);
    }

    @Test
    void aMobAttackingTheOwnerStaysAFoeOnceItIsHitOrHitsAnAlly() {
        IronGolem village = attacking(IronGolem.class, "village golem", steve);
        Wolf pet = attacking(Wolf.class, "pet of Alex", steve);
        when(pet.getOwnerUniqueId()).thenReturn(AllyRig.id("Alex"));

        assertThat(guard.struck(village, golem)).containsExactly(new Foe(owner, village));
        assertThat(guard.struck(steve, pet)).containsExactly(new Foe(owner, pet));

        when(village.getTarget()).thenReturn(null);
        when(pet.getTarget()).thenReturn(null);
        assertThat(guard.target(owner, village)).isEqualTo(ALLOWED);
        assertThat(guard.target(owner, pet)).isEqualTo(ALLOWED);
        rig.pass(Duration.ofSeconds(30));
        assertThat(guard.target(owner, village)).isEqualTo(refused(Refusal.NOT_A_FOE));
        assertThat(guard.target(owner, pet)).isEqualTo(refused(Refusal.NOT_A_FOE));
    }

    @Test
    void whoeverHitsTheOwnerIsAFoe() {
        IronGolem village = AllyRig.mob(IronGolem.class, "village golem");

        assertThat(guard.struck(village, steve)).containsExactly(new Foe(owner, village));
        assertThat(rig.standings).isEmpty();
        assertThat(guard.target(owner, village)).isEqualTo(ALLOWED);
        assertThat(rig.asked).containsExactly("Steve village golem");
    }

    @Test
    void twoOwnersWhoFightAreFoesOfEachOther() {
        rig.ally(alex, AllyProfile.WOLF, "wolf");

        assertThat(guard.struck(steve, alex)).containsExactly(new Foe(alex.getUniqueId(), steve),
            new Foe(owner, alex));
        assertThat(rig.allies.isFoe(owner, alex.getUniqueId())).isTrue();
        assertThat(rig.allies.isFoe(alex.getUniqueId(), owner)).isTrue();
    }

    @Test
    void theOwnerIsNeverAFoeOfItsOwnAlliesNorTheyOfIt() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");

        assertThat(guard.struck(steve, zombie)).isEmpty();
        assertThat(guard.struck(steve, golem)).isEmpty();
        assertThat(guard.struck(zombie, steve)).isEmpty();
        assertThat(guard.struck(steve, steve)).isEmpty();
        assertThat(rig.allies.isFoe(owner, owner)).isFalse();
        assertThat(rig.allies.isFoe(owner, zombie.getUniqueId())).isFalse();
    }

    @Test
    void aHitMakesNoFoeForAPlayerWithoutAllies() {
        Zombie wild = AllyRig.mob(Zombie.class, "wild");

        assertThat(guard.struck(wild, alex)).isEmpty();
        assertThat(guard.struck(alex, wild)).isEmpty();
        assertThat(rig.standings).isEmpty();
    }

    @Test
    void anAttackerAnotherThreadOwnsOrAnOwnerWhoLeftMakesNoFoeForAnAlly() {
        Zombie far = AllyRig.mob(Zombie.class, "far");
        rig.elsewhere.add(far);
        assertThat(guard.struck(far, golem)).isEmpty();
        assertThat(rig.standings).isEmpty();

        Zombie wild = AllyRig.mob(Zombie.class, "wild");
        rig.online.remove(owner);
        assertThat(guard.struck(wild, golem)).isEmpty();
        assertThat(rig.allies.isFoe(owner, wild.getUniqueId())).isFalse();
    }

    @Test
    void aPlayerFoeNeedsProtection() {
        foe(alex);
        rig.denied.put("Alex", "WorldGuard denies it here");

        assertThat(guard.target(owner, alex))
            .isEqualTo(new Verdict(Refusal.PROTECTION, "WorldGuard denies it here"));
        assertThat(guard.first(steve, alex)).isEqualTo(new Verdict(Refusal.PROTECTION, "WorldGuard denies it here"));
        assertThat(rig.asked).containsExactly("Steve Alex", "Steve Alex");

        rig.denied.clear();
        assertThat(guard.target(owner, alex)).isEqualTo(ALLOWED);
    }

    @Test
    void anotherPlayersPetNeedsProtection() {
        Wolf pet = attacking(Wolf.class, "pet of Alex", steve);
        when(pet.getOwnerUniqueId()).thenReturn(AllyRig.id("Alex"));
        rig.denied.put("pet of Alex", "a protection plugin cancelled the probe");

        assertThat(guard.target(owner, pet))
            .isEqualTo(new Verdict(Refusal.PROTECTION, "a protection plugin cancelled the probe"));
        assertThat(rig.asked).containsExactly("Steve pet of Alex");

        rig.denied.clear();
        assertThat(guard.target(owner, pet)).isEqualTo(ALLOWED);
    }

    @Test
    void aHostileFoeAsksNoProtection() {
        Zombie wild = foe(AllyRig.mob(Zombie.class, "wild"));
        rig.denied.put("wild", "never asked");

        assertThat(guard.target(owner, wild)).isEqualTo(ALLOWED);
        assertThat(guard.first(steve, wild)).isEqualTo(ALLOWED);
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void anOwnerOnAnotherThreadRefusesEveryTarget() {
        Zombie wild = foe(AllyRig.mob(Zombie.class, "wild"));
        rig.elsewhere.add(steve);

        assertThat(guard.target(owner, wild)).isEqualTo(refused(Refusal.ELSEWHERE));
        assertThat(guard.target(owner, foe(alex))).isEqualTo(refused(Refusal.ELSEWHERE));
        assertThat(guard.first(steve, wild)).isEqualTo(refused(Refusal.ELSEWHERE));
        assertThat(guard.target(owner, steve)).isEqualTo(refused(Refusal.OWNER));
        assertThat(guard.target(owner, golem)).isEqualTo(refused(Refusal.ALLY));
        assertThat(rig.standings).isEmpty();
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void aTargetOnAnotherThreadIsRefusedUnread() {
        Zombie far = foe(AllyRig.mob(Zombie.class, "far"));
        rig.elsewhere.add(far);
        rig.characters.add(far);

        assertThat(guard.target(owner, far)).isEqualTo(refused(Refusal.ELSEWHERE));
        assertThat(rig.standings).isEmpty();
    }

    @Test
    void anOwnerWhoLeftRefusesEveryTarget() {
        Zombie wild = foe(AllyRig.mob(Zombie.class, "wild"));
        rig.online.remove(owner);

        assertThat(guard.target(owner, wild)).isEqualTo(refused(Refusal.OWNER_GONE));
        assertThat(guard.target(owner, golem)).isEqualTo(refused(Refusal.OWNER_GONE));
    }

    @Test
    void aForgetIsAllowed() {
        assertThat(guard.target(owner, null)).isEqualTo(ALLOWED);
        assertThat(guard.target(owner, null).allowed()).isTrue();

        rig.online.remove(owner);
        assertThat(guard.target(owner, null)).isEqualTo(ALLOWED);
        assertThat(refused(Refusal.OWNER_GONE).allowed()).isFalse();
    }

    /** Makes Alex a friend of Steve, as Alex sees it, and of no one else. */
    private void befriend() {
        rig.relations = (actor, other) -> actor == alex && other == steve ? Relations.Relation.FRIENDLY
            : Relations.Relation.NEUTRAL;
    }

    @Test
    void theOwnerAndFriendsSpareAllies() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        befriend();

        assertThat(guard.spares(steve, golem)).isTrue();
        assertThat(guard.spares(steve, zombie)).isTrue();
        assertThat(guard.spares(alex, golem)).isTrue();
        assertThat(guard.spares(alex, zombie)).isTrue();

        rig.elsewhere.add(steve);
        assertThat(guard.spares(steve, golem)).isTrue();
        assertThat(rig.standings).isEmpty();
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void aStrangerDoesNotSpareAllies() {
        Mob theirs = rig.ally(alex, AllyProfile.ZOMBIE, "theirs");
        Zombie wild = AllyRig.mob(Zombie.class, "wild");

        assertThat(guard.spares(alex, golem)).isFalse();
        assertThat(guard.spares(steve, theirs)).isFalse();
        assertThat(guard.spares(wild, golem)).isFalse();
        assertThat(guard.spares(theirs, golem)).isFalse();
        assertThat(guard.spares(steve, wild)).isFalse();
        assertThat(guard.spares(steve, alex)).isFalse();

        rig.relations = (actor, other) -> Relations.Relation.HOSTILE;
        assertThat(guard.spares(alex, golem)).isFalse();
        rig.relations = (actor, other) -> Relations.Relation.FRIENDLY;
        assertThat(guard.spares(wild, golem)).isFalse();
        assertThat(guard.spares(steve, wild)).isFalse();
    }

    @Test
    void anUnknownRelationSparesNothing() {
        rig.relations = (actor, other) -> Relations.Relation.UNKNOWN;
        assertThat(guard.spares(alex, golem)).isFalse();

        befriend();
        rig.elsewhere.add(steve);
        assertThat(guard.spares(alex, golem)).isFalse();

        rig.elsewhere.clear();
        rig.elsewhere.add(alex);
        assertThat(guard.spares(alex, golem)).isFalse();

        rig.elsewhere.clear();
        assertThat(guard.spares(alex, golem)).isTrue();
        rig.online.remove(owner);
        assertThat(guard.spares(alex, golem)).isFalse();
    }

    @Test
    void theRelationsAreAskedOnlyAboutPlayersTheThreadOwns() {
        List<String> read = new ArrayList<>();
        AllyGuard plain = new AllyGuard(rig.host, rig.allies, (actor, other) -> {
            read.add(actor.getName() + " " + other.getName());
            return Relations.Relation.FRIENDLY;
        }, rig.protection, rig.online::get);
        Wolf theirs = AllyRig.mob(Wolf.class, "pet of Alex");
        when(theirs.getOwnerUniqueId()).thenReturn(AllyRig.id("Alex"));

        rig.elsewhere.add(alex);
        assertThat(plain.spares(alex, golem)).isFalse();
        assertThat(plain.spares(theirs, golem)).isFalse();
        assertThat(read).isEmpty();

        rig.elsewhere.clear();
        assertThat(plain.spares(alex, golem)).isTrue();
        assertThat(plain.spares(theirs, golem)).isTrue();
        assertThat(plain.spares(AllyRig.mob(Zombie.class, "wild"), golem)).isFalse();
        assertThat(read).containsExactly("Alex golem", "Alex golem");
    }

    @Test
    void theTamedAnimalsOfTheOwnerAndOfFriendsSpareAllies() {
        Wolf pet = AllyRig.mob(Wolf.class, "pet");
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        Wolf theirs = AllyRig.mob(Wolf.class, "pet of Alex");
        when(theirs.getOwnerUniqueId()).thenReturn(AllyRig.id("Alex"));
        Wolf wild = AllyRig.mob(Wolf.class, "wild wolf");
        Mob zombie = rig.ally(alex, AllyProfile.ZOMBIE, "zombie of Alex");

        assertThat(guard.spares(pet, golem)).isTrue();
        assertThat(guard.spares(pet, zombie)).isFalse();
        assertThat(guard.spares(theirs, golem)).isFalse();
        assertThat(guard.spares(theirs, zombie)).isTrue();
        assertThat(guard.spares(wild, golem)).isFalse();
        assertThat(guard.spares(pet, AllyRig.mob(Zombie.class, "wild"))).isFalse();

        befriend();
        assertThat(guard.spares(theirs, golem)).isTrue();
        assertThat(guard.spares(pet, zombie)).isFalse();
        assertThat(guard.spares(wild, golem)).isFalse();
    }

    @Test
    void aTamedAnimalWhoseOwnerCannotBeReadSparesOnlyTheAlliesOfThatOwner() {
        Wolf theirs = AllyRig.mob(Wolf.class, "pet of Alex");
        when(theirs.getOwnerUniqueId()).thenReturn(AllyRig.id("Alex"));
        Mob zombie = rig.ally(alex, AllyProfile.ZOMBIE, "zombie of Alex");
        befriend();

        rig.elsewhere.add(alex);
        assertThat(guard.spares(theirs, golem)).isFalse();
        assertThat(guard.spares(theirs, zombie)).isTrue();
        rig.elsewhere.clear();
        rig.online.remove(alex.getUniqueId());
        assertThat(guard.spares(theirs, golem)).isFalse();
        assertThat(guard.spares(theirs, zombie)).isTrue();

        Wolf far = AllyRig.mob(Wolf.class, "far pet");
        when(far.getOwnerUniqueId()).thenReturn(owner);
        rig.elsewhere.add(far);
        assertThat(guard.spares(far, golem)).isFalse();
        verify(far, never()).getOwnerUniqueId();
    }

    @Test
    void theTargetOfASummonNeedNotBeAFoeYet() {
        Zombie wild = AllyRig.mob(Zombie.class, "wild");
        Villager villager = AllyRig.mob(Villager.class, "villager");

        assertThat(guard.first(steve, wild)).isEqualTo(ALLOWED);
        assertThat(guard.first(steve, alex)).isEqualTo(ALLOWED);
        assertThat(guard.first(steve, villager)).isEqualTo(ALLOWED);
        assertThat(rig.asked).containsExactly("Steve Alex", "Steve villager");
        assertThat(rig.allies.isFoe(owner, wild.getUniqueId())).isFalse();
    }
}
