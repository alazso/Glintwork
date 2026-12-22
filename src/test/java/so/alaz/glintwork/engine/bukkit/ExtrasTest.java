package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.block.BlockState;
import org.bukkit.block.Dispenser;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Cow;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.EnderDragonPart;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LeashHitch;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Painting;
import org.bukkit.entity.PigZombie;
import org.bukkit.entity.Piglin;
import org.bukkit.entity.PiglinBrute;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieVillager;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.mechanic.Allies;
import so.alaz.glintwork.mechanic.AllyProfile;
import so.alaz.glintwork.mechanic.AllyRelations;
import so.alaz.glintwork.mechanic.AllyStats;

class ExtrasTest {

    private static final Allies.ChunkKey HOME = new Allies.ChunkKey(new UUID(0, 0), 0, 0);

    private final Player steve = living(Player.class, "Steve");
    private final Player alex = living(Player.class, "Alex");
    private final Player bob = living(Player.class, "Bob");
    private final Player carl = living(Player.class, "Carl");
    private final Player dave = living(Player.class, "Dave");
    private final Set<Entity> foreign = new HashSet<>();
    private final Allies allies = new Allies(() -> 0, new AllyStats());
    /** The players on the server, by id. */
    private final Map<UUID, Player> online = new HashMap<>();
    /** Alex is a friend of everyone, the relation to Carl failed, and Bob is a foe. */
    private final Relations relations = (actor, other) -> other == alex ? Relations.Relation.FRIENDLY
        : other == carl ? Relations.Relation.UNKNOWN : other == bob ? Relations.Relation.HOSTILE
        : Relations.Relation.NEUTRAL;
    /** The extra arrows as the plugin makes them: the relations have the allies of summons in them. */
    private final Extras extras = new Extras(new AllyRelations(relations, allies, online::get,
        entity -> !foreign.contains(entity)), entity -> !foreign.contains(entity), allies::owner);

    /** A living entity of {@code type} named {@code name}; a hostile one despawns when far away, as most do. */
    @SuppressWarnings("deprecation")
    private static <T extends LivingEntity> T living(Class<T> type, String name) {
        T entity = mock(type);
        when(entity.getName()).thenReturn(name);
        when(entity.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
        when(entity.toString()).thenReturn(name);
        if (entity instanceof Enemy) {
            when(entity.getRemoveWhenFarAway()).thenReturn(true);
        }
        return entity;
    }

    /** An ally of {@code profile} named {@code name} that a summon called for {@code owner}, who is on the server. */
    private Mob ally(Player owner, AllyProfile profile, String name) {
        Mob ally = living(profile.type(), name);
        online.put(owner.getUniqueId(), owner);
        assertThat(allies.reserve(owner.getUniqueId(), HOME, 1, 16, 24).granted()).isOne();
        allies.enlist(ally.getUniqueId(), owner.getUniqueId(), HOME, "necromancer", profile, ally);
        return ally;
    }

    /** An extra arrow {@code shooter} shot. */
    private static Arrow extra(Object shooter) {
        Arrow extra = mock(Arrow.class);
        if (shooter instanceof LivingEntity living) {
            when(extra.getShooter()).thenReturn(living);
        } else if (shooter instanceof org.bukkit.projectiles.ProjectileSource source) {
            when(extra.getShooter()).thenReturn(source);
        }
        return extra;
    }

    @Test
    void anExtraArrowOfAPlayerStrikesPlayersWhoAreNoFriendsHostileMobsAndMobsAttackingThem() {
        Zombie zombie = living(Zombie.class, "zombie");
        Wolf wild = living(Wolf.class, "wild");
        when(wild.getTarget()).thenReturn(steve);
        Zombie kept = living(Zombie.class, "kept");
        when(kept.customName()).thenReturn(Component.text("Kept"));
        when(kept.getTarget()).thenReturn(steve);
        Arrow extra = extra(steve);

        assertThat(extras.strikes(extra, dave)).isTrue();
        assertThat(extras.strikes(extra, bob)).isTrue();
        assertThat(extras.strikes(extra, zombie)).isTrue();
        assertThat(extras.strikes(extra, wild)).isTrue();
        assertThat(extras.strikes(extra, kept)).isTrue();
    }

    @Test
    void anExtraArrowOfAPlayerPassesThroughEveryOtherStanding() {
        Arrow extra = extra(steve);
        Wolf pet = living(Wolf.class, "pet");
        UUID owner = steve.getUniqueId();
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        Horse mount = living(Horse.class, "mount");
        when(mount.getPassengers()).thenReturn(List.of(steve));
        Zombie named = living(Zombie.class, "named");
        when(named.customName()).thenReturn(Component.text("Bob"));
        ZombieVillager patient = living(ZombieVillager.class, "patient");
        when(patient.isConverting()).thenReturn(true);
        Zombie leashed = living(Zombie.class, "leashed");
        when(leashed.isLeashed()).thenReturn(true);
        Skeleton riding = living(Skeleton.class, "riding");
        Minecart minecart = mock(Minecart.class);
        when(riding.getVehicle()).thenReturn(minecart);
        Villager inABoat = living(Villager.class, "in a boat");
        Boat boat = mock(Boat.class);
        when(inABoat.getVehicle()).thenReturn(boat);

        for (LivingEntity spared : List.of(living(ArmorStand.class, "stand"), living(Mannequin.class, "mannequin"),
            living(Villager.class, "farmer"), living(Cow.class, "cow"), living(IronGolem.class, "golem"),
            living(Wolf.class, "someone's"), pet, mount, named, patient, leashed, riding, inABoat, alex, carl, steve)) {
            assertThat(extras.strikes(extra, spared)).as(spared.getName()).isFalse();
        }
    }

    @Test
    void anExtraArrowOfAPlayerPassesThroughAZombifiedPiglinThatIsNotAngryAndAPiglinThatDoesNotAttackThem() {
        PigZombie calm = living(PigZombie.class, "calm");
        PigZombie angry = living(PigZombie.class, "angry");
        when(angry.isAngry()).thenReturn(true);
        Piglin piglin = living(Piglin.class, "piglin");
        Piglin attacking = living(Piglin.class, "attacking");
        when(attacking.getTarget()).thenReturn(steve);
        PiglinBrute brute = living(PiglinBrute.class, "brute");
        Arrow extra = extra(steve);

        assertThat(extras.strikes(extra, calm)).isFalse();
        assertThat(extras.strikes(extra, piglin)).isFalse();
        assertThat(extras.strikes(extra, angry)).isTrue();
        assertThat(extras.strikes(extra, attacking)).isTrue();
        assertThat(extras.strikes(extra, brute)).isTrue();
    }

    @Test
    void anExtraArrowPassesThroughEveryEntityThatIsNotLiving() {
        Arrow extra = extra(steve);

        for (Class<? extends Entity> type : List.of(ItemFrame.class, Painting.class, LeashHitch.class,
            EnderCrystal.class, Boat.class, Minecart.class, Arrow.class)) {
            assertThat(extras.strikes(extra, mock(type))).as(type.getSimpleName()).isFalse();
        }
        assertThat(extras.strikes(extra, null)).isFalse();
    }

    @Test
    void anExtraArrowStrikesTheEnderDragonThroughThePartItHits() {
        EnderDragon dragon = living(EnderDragon.class, "dragon");
        EnderDragonPart body = mock(EnderDragonPart.class);
        when(body.getParent()).thenReturn(dragon);
        EnderDragon named = living(EnderDragon.class, "named");
        when(named.customName()).thenReturn(Component.text("Named"));
        EnderDragonPart head = mock(EnderDragonPart.class);
        when(head.getParent()).thenReturn(named);

        assertThat(extras.strikes(extra(steve), body)).isTrue();
        assertThat(extras.strikes(extra(steve), head)).isFalse();
        assertThat(extras.strikes(extra(living(Skeleton.class, "skeleton")), body)).isFalse();
    }

    @Test
    void anExtraArrowOfAMobStrikesOnlyPlayersAndMobsAttackingIt() {
        Skeleton skeleton = living(Skeleton.class, "skeleton");
        Zombie attacking = living(Zombie.class, "attacking");
        when(attacking.getTarget()).thenReturn(skeleton);
        Arrow extra = extra(skeleton);

        assertThat(extras.strikes(extra, steve)).isTrue();
        assertThat(extras.strikes(extra, attacking)).isTrue();
        assertThat(extras.strikes(extra, living(Zombie.class, "zombie"))).isFalse();
        assertThat(extras.strikes(extra, living(Villager.class, "farmer"))).isFalse();
        assertThat(extras.strikes(extra, alex)).isFalse();
    }

    @Test
    void aPlayerIsPassedThroughWhenAnotherThreadOwnsTheShooter() {
        foreign.add(steve);
        Arrow extra = extra(steve);

        assertThat(extras.strikes(extra, bob)).isFalse();
        assertThat(extras.strikes(extra, living(Zombie.class, "zombie"))).isTrue();
    }

    @Test
    void anExtraArrowPassesThroughAnOwnAlly() {
        Mob zombie = ally(steve, AllyProfile.ZOMBIE, "zombie");
        Mob silverfish = ally(steve, AllyProfile.SILVERFISH, "silverfish");
        when(silverfish.getTarget()).thenReturn(steve);
        Arrow extra = extra(steve);

        assertThat(extras.strikes(extra, zombie)).isFalse();
        assertThat(extras.strikes(extra, silverfish)).isFalse();

        Extras plain = new Extras(relations, entity -> true, allies::owner);
        assertThat(plain.strikes(extra, zombie)).isFalse();
        assertThat(plain.strikes(extra, silverfish)).isFalse();
        assertThat(plain.strikes(extra, living(Zombie.class, "wild"))).isTrue();
    }

    @Test
    void anExtraArrowPassesThroughAFriendsAlly() {
        Mob zombie = ally(alex, AllyProfile.ZOMBIE, "zombie of a teammate");
        Mob endermite = ally(alex, AllyProfile.ENDERMITE, "endermite of a teammate");
        when(endermite.getTarget()).thenReturn(steve);
        Mob failed = ally(carl, AllyProfile.ZOMBIE, "zombie of Carl");
        Arrow extra = extra(steve);

        assertThat(extras.strikes(extra, zombie)).isFalse();
        assertThat(extras.strikes(extra, endermite)).isFalse();
        assertThat(extras.strikes(extra, failed)).isFalse();
        assertThat(extras.strikes(extra, living(Zombie.class, "wild"))).isTrue();
    }

    @Test
    void anExtraArrowStrikesAStrangersHostileAlly() {
        Mob zombie = ally(dave, AllyProfile.ZOMBIE, "zombie of Dave");
        Mob silverfish = ally(bob, AllyProfile.SILVERFISH, "silverfish of Bob");
        Mob golem = ally(dave, AllyProfile.IRON_GOLEM, "golem of Dave");
        Mob angry = ally(dave, AllyProfile.WOLF, "wolf of Dave");
        when(angry.getTarget()).thenReturn(steve);
        Player eve = living(Player.class, "Eve");
        Mob left = ally(eve, AllyProfile.ZOMBIE, "zombie of Eve");
        online.remove(eve.getUniqueId());
        Arrow extra = extra(steve);

        assertThat(extras.strikes(extra, zombie)).isTrue();
        assertThat(extras.strikes(extra, silverfish)).isTrue();
        assertThat(extras.strikes(extra, angry)).isTrue();
        assertThat(extras.strikes(extra, left)).isTrue();
        assertThat(extras.strikes(extra, golem)).isFalse();
    }

    @Test
    void aFarShooterPassesThroughAnotherPlayersAlly() {
        Mob zombie = ally(dave, AllyProfile.ZOMBIE, "zombie of Dave");
        Mob angry = ally(dave, AllyProfile.WOLF, "wolf of Dave");
        when(angry.getTarget()).thenReturn(steve);
        Mob own = ally(steve, AllyProfile.ZOMBIE, "zombie of Steve");
        Wolf wild = living(Wolf.class, "wild");
        when(wild.getTarget()).thenReturn(steve);
        foreign.add(steve);
        Arrow extra = extra(steve);

        assertThat(extras.strikes(extra, zombie)).isFalse();
        assertThat(extras.strikes(extra, angry)).isFalse();
        assertThat(extras.strikes(extra, own)).isFalse();
        assertThat(extras.strikes(extra, living(Zombie.class, "zombie"))).isTrue();
        assertThat(extras.strikes(extra, wild)).isTrue();

        List<String> read = new ArrayList<>();
        Extras plain = new Extras((actor, other) -> {
            read.add(actor.getName() + " " + other.getName());
            return Relations.Relation.NEUTRAL;
        }, entity -> !foreign.contains(entity), allies::owner);
        assertThat(plain.strikes(extra, zombie)).isFalse();
        assertThat(plain.strikes(extra, angry)).isFalse();
        assertThat(read).isEmpty();
    }

    @Test
    void anExtraArrowOfAMobStrikesAnAllyAsAnyOtherMob() {
        Skeleton skeleton = living(Skeleton.class, "skeleton");
        Mob attacking = ally(alex, AllyProfile.ZOMBIE, "zombie of Alex");
        when(attacking.getTarget()).thenReturn(skeleton);
        Mob idle = ally(dave, AllyProfile.ZOMBIE, "zombie of Dave");
        Arrow extra = extra(skeleton);

        assertThat(extras.strikes(extra, attacking)).isTrue();
        assertThat(extras.strikes(extra, idle)).isFalse();
    }

    @Test
    void anExtraArrowWithoutALivingShooterStrikesNothing() {
        BlockState dispenser = mock(Dispenser.class);

        assertThat(extras.strikes(extra(dispenser), steve)).isFalse();
        assertThat(extras.strikes(extra(null), living(Zombie.class, "zombie"))).isFalse();
    }
}
