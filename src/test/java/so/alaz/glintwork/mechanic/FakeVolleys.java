package so.alaz.glintwork.mechanic;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.SpectralArrow;
import org.bukkit.util.Vector;
import so.alaz.glintwork.engine.bukkit.CopiedData;
import so.alaz.glintwork.engine.bukkit.Extras;

/**
 * The server of {@code multi_arrow} for tests without a server. Each launch makes a mock extra arrow of the kind of
 * the arrow, with its own id, the shooter, a place at 0.5 64 0.5, an empty persistent data container and the record
 * {@link Extras#follow} writes, and records it. A launch a plugin cancels is recorded too.
 */
public final class FakeVolleys implements VolleyServer {

    /**
     * One launch the effect asked for.
     *
     * @param shooter who shot it
     * @param arrow the arrow it was shot beside
     * @param velocity its velocity
     * @param fireTicks how long it burns
     * @param extra the extra arrow made
     * @param cancelled whether a plugin cancelled its launch
     */
    public record Launch(LivingEntity shooter, AbstractArrow arrow, Vector velocity, int fireTicks,
                         AbstractArrow extra, boolean cancelled) {
    }

    /** The launches, in order. */
    public final List<Launch> launches = new ArrayList<>();
    /** The shooters that are gone. */
    public final Set<LivingEntity> gone = new HashSet<>();
    /** The direction every shooter faces. */
    public Vector facing = new Vector(0, 0, 1);
    /** What the weapon of every arrow carries. */
    public Weapon weapon = Weapon.PLAIN;
    /** How many of the next launches a plugin cancels. */
    public int cancelling;

    @Override
    public boolean gone(LivingEntity shooter) {
        return gone.contains(shooter);
    }

    @Override
    public Vector facing(LivingEntity shooter) {
        return facing.clone();
    }

    @Override
    public Weapon weapon(AbstractArrow arrow) {
        return weapon;
    }

    @Override
    public boolean launch(LivingEntity shooter, AbstractArrow arrow, Vector velocity, int fireTicks) {
        AbstractArrow extra = arrow instanceof SpectralArrow ? mock(SpectralArrow.class) : mock(Arrow.class);
        when(extra.getUniqueId()).thenReturn(UUID.randomUUID());
        when(extra.getShooter()).thenReturn(shooter);
        when(extra.getPersistentDataContainer()).thenReturn(new CopiedData());
        when(extra.getLocation()).thenAnswer(call -> new Location(null, 0.5, 64, 0.5));
        Extras.follow(arrow, extra);
        boolean cancelled = cancelling > 0;
        if (cancelled) {
            cancelling--;
        }
        launches.add(new Launch(shooter, arrow, velocity.clone(), fireTicks, extra, cancelled));
        return !cancelled;
    }

    /** The extra arrows whose launch stood, in order. */
    public List<AbstractArrow> extras() {
        return launches.stream().filter(launch -> !launch.cancelled()).map(Launch::extra).toList();
    }
}
