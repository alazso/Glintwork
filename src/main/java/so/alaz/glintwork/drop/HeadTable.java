package so.alaz.glintwork.drop;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.DeathBox;

/**
 * The heads a kill may drop, by the id of the entity type killed, as {@code heads.yml} gives them. Immutable, so
 * any thread may read it.
 *
 * @param heads the head of each entity type, in the order of the file
 */
public record HeadTable(Map<String, Head> heads) {

    /** The ids of the heads a death may drop, each the id of its item. */
    public static final List<String> HEADS = List.of(DeathBox.PLAYER_HEAD, "zombie_head", "skeleton_skull",
        "wither_skeleton_skull", "creeper_head", "piglin_head", "dragon_head");
    /** The entity types that never drop a head: armor stands and mannequins. */
    public static final Set<String> STATUES = Set.of("armor_stand", "mannequin");
    /** The highest odds, which an entry that gives none takes: the head drops each time the chance hits. */
    public static final double ALWAYS = 100;

    /**
     * The head of one entity type.
     *
     * @param head the id of the head, one of {@link #HEADS}
     * @param odds the share of the enchantment's chance the head drops with, from 0 to 100
     */
    public record Head(String head, double odds) {

        /** Checks the head and the odds. */
        public Head {
            if (!HEADS.contains(Objects.requireNonNull(head, "head"))) {
                throw new IllegalArgumentException("unknown head " + head);
            }
            if (!(odds >= 0 && odds <= ALWAYS)) {
                throw new IllegalArgumentException("odds " + odds + " outside 0 to 100");
            }
        }
    }

    /** Copies the map and keeps its order. */
    public HeadTable {
        heads = Collections.unmodifiableMap(new LinkedHashMap<>(heads));
    }

    /** The head of the entity type {@code type}, such as {@code zombie}, or {@code null} when it drops none. */
    public @Nullable Head find(String type) {
        return heads.get(type);
    }
}
