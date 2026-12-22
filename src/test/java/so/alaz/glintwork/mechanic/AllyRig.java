package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Nearby;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;

/**
 * A registry of allies and the guard over it, in a world a test sets: who is on the server, which entities another
 * thread owns, which stand for a non-player character, how the relations answer and what protection answers for the
 * attack of an ally. The standing of an entity is read from what it is, as a server reads it, and the guard asks the
 * relations through {@link AllyRelations}, as the plugin has it do.
 */
public final class AllyRig {

    /** The chunk every ally of the rig is called from. */
    public static final Allies.ChunkKey HOME = new Allies.ChunkKey(id("world"), 0, 0);

    public final AtomicLong clock = new AtomicLong(1_000);
    public final AllyStats stats = new AllyStats();
    public final Allies allies = new Allies(clock::get, stats);
    /** The world every entity {@link #at} places stands in. */
    public final World world = mock(World.class);
    /** The players on the server, by id. */
    public final Map<UUID, Player> online = new HashMap<>();
    /** The entities another thread owns. */
    public final Set<LivingEntity> elsewhere = new HashSet<>();
    /** The entities that stand for a non-player character. */
    public final Set<LivingEntity> characters = new HashSet<>();
    /** The names of the entities whose standing was read, in order. */
    public final List<String> standings = new ArrayList<>();
    /** What protection was asked, in order, each as the name of the owner and the name of the target. */
    public final List<String> asked = new ArrayList<>();
    /** The reason protection gives against the attack of an ally on each entity it denies, by the name of that one. */
    public final Map<String, String> denied = new HashMap<>();
    /** How the relations answer when neither entity is an ally: neutral for every pair until a test sets another. */
    public Relations relations = Relations.NONE;
    public final Host host;
    /** Answers for the attack of an ally as {@link #denied} has it, and records the question in {@link #asked}. */
    public final Protection protection;
    /** {@link #relations} with the allies in them. */
    public final AllyRelations allied;
    public final AllyGuard guard;

    public AllyRig() {
        host = (Host) Proxy.newProxyInstance(AllyRig.class.getClassLoader(), new Class<?>[] {Host.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "owned" -> !elsewhere.contains(arguments[0]);
                case "character" -> characters.contains(arguments[0]);
                case "standing" -> {
                    LivingEntity found = (LivingEntity) arguments[1];
                    standings.add(found.getName());
                    yield Nearby.standing((LivingEntity) arguments[0], found);
                }
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        protection = (Protection) Proxy.newProxyInstance(AllyRig.class.getClassLoader(),
            new Class<?>[] {Protection.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "allyAttack" -> {
                    String target = ((Entity) arguments[1]).getName();
                    asked.add(((Entity) arguments[0]).getName() + " " + target);
                    String reason = denied.get(target);
                    yield reason == null ? Protection.Decision.allow(Protection.Action.DAMAGE_ENTITY)
                        : Protection.Decision.deny(Protection.Action.DAMAGE_ENTITY, reason);
                }
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        allied = new AllyRelations((actor, other) -> relations.between(actor, other), allies, online::get,
            host::owned);
        guard = new AllyGuard(host, allies, allied, protection, online::get);
    }

    /** The id of the entity named {@code name}. */
    public static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    /** A living entity of {@code type} named {@code name}; a hostile one despawns when far away, as most do. */
    @SuppressWarnings("deprecation")
    public static <T extends LivingEntity> T mob(Class<T> type, String name) {
        T entity = mock(type);
        when(entity.getName()).thenReturn(name);
        when(entity.getUniqueId()).thenReturn(id(name));
        when(entity.toString()).thenReturn(name);
        when(entity.isValid()).thenReturn(true);
        if (entity instanceof Enemy) {
            when(entity.getRemoveWhenFarAway()).thenReturn(true);
        }
        return entity;
    }

    /** A player named {@code name} who is on the server. */
    public Player player(String name) {
        Player player = mob(Player.class, name);
        when(player.isOnline()).thenReturn(true);
        online.put(player.getUniqueId(), player);
        return player;
    }

    /** A new ally of {@code owner} named {@code name}, in a slot reserved for it, called from {@link #HOME}. */
    public Mob ally(Player owner, AllyProfile profile, String name) {
        Mob ally = mob(profile.type(), name);
        assertThat(allies.reserve(owner.getUniqueId(), HOME, 1, 16, 24).granted()).isOne();
        allies.enlist(ally.getUniqueId(), owner.getUniqueId(), HOME, "tamer", profile, ally);
        return ally;
    }

    /** {@code entity}, standing {@code east} blocks east and {@code south} blocks south of the origin of the world. */
    public <T extends Entity> T at(T entity, double east, double south) {
        when(entity.getWorld()).thenReturn(world);
        when(entity.getLocation()).thenAnswer(read -> new Location(world, east, 64, south));
        return entity;
    }

    /** Lets {@code time} pass. */
    public void pass(Duration time) {
        clock.addAndGet(time.toNanos());
    }

    /** The value of the line of the stats labelled {@code label}. */
    public String line(String label) {
        return stats.lines().stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow().value();
    }
}
