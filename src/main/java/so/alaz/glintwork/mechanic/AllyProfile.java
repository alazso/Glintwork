package so.alaz.glintwork.mechanic;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Endermite;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Silverfish;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;

/** A kind of ally the effect {@code summon} calls. */
public enum AllyProfile {
    WOLF(Wolf.class, 0.6, 0.85, true, true),
    IRON_GOLEM(IronGolem.class, 1.4, 2.7, true, true),
    ZOMBIE(Zombie.class, 0.6, 1.95, true, false),
    SILVERFISH(Silverfish.class, 0.4, 0.3, true, false),
    ENDERMITE(Endermite.class, 0.4, 0.3, true, false),
    BEE(Bee.class, 0.55, 0.5, false, true);

    private final Class<? extends Mob> type;
    private final double width;
    private final double height;
    private final boolean ground;
    private final boolean peaceful;

    AllyProfile(Class<? extends Mob> type, double width, double height, boolean ground, boolean peaceful) {
        this.type = type;
        this.width = width;
        this.height = height;
        this.ground = ground;
        this.peaceful = peaceful;
    }

    /** The name definition files use, such as {@code iron_golem}. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The name diagnostics use, such as {@code iron golem}. */
    public String label() {
        return id().replace('_', ' ');
    }

    /** The class of the entity the server spawns. */
    public Class<? extends Mob> type() {
        return type;
    }

    /** The width of the box the server gives the kind, in blocks. */
    public double width() {
        return width;
    }

    /** The height of the box the server gives the kind, in blocks. */
    public double height() {
        return height;
    }

    /** Whether the kind appears only on a solid block. A kind that flies needs none. */
    public boolean ground() {
        return ground;
    }

    /** Whether the kind stays in a world on Peaceful difficulty, where the server removes the others at once. */
    public boolean peaceful() {
        return peaceful;
    }

    /** The kind definition files call {@code id}. */
    public static Optional<AllyProfile> find(String id) {
        return Arrays.stream(values()).filter(profile -> profile.id().equals(id)).findFirst();
    }

    /** The names of every kind. */
    public static List<String> ids() {
        return Arrays.stream(values()).map(AllyProfile::id).toList();
    }
}
