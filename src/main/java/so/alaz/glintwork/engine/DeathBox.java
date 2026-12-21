package so.alaz.glintwork.engine;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/**
 * What the effects of one kill ask of the death: a head added to its drops and more XP. The trigger fills the facts
 * of the death when it fires, and applies the requests after every enchantment of the kill ran. Not thread-safe: it
 * belongs to the thread of its event.
 */
public final class DeathBox {

    /** The id of the head that takes the name and skin of a player. */
    public static final String PLAYER_HEAD = "player_head";

    private final String victimType;
    private final @Nullable UUID player;
    private final int baseXp;
    private final Set<String> heads;
    private final Set<UUID> playerHeads;
    private @Nullable String head;
    private int xp;

    /**
     * @param victimType the entity type of the entity killed, such as {@code zombie}
     * @param player the id of the player killed, or {@code null} when the entity killed is no player
     * @param baseXp the XP the death drops before any enchantment, 0 or more
     * @param heads the ids of the heads the drops already hold, a player head only when it names no player
     * @param playerHeads the ids of the players whose heads the drops already hold
     */
    public DeathBox(String victimType, @Nullable UUID player, int baseXp, Set<String> heads, Set<UUID> playerHeads) {
        this.victimType = Objects.requireNonNull(victimType, "victimType");
        this.player = player;
        this.baseXp = Math.max(0, baseXp);
        this.xp = this.baseXp;
        this.heads = Set.copyOf(heads);
        this.playerHeads = Set.copyOf(playerHeads);
    }

    /** The entity type of the entity killed, such as {@code zombie}. */
    public String victimType() {
        return victimType;
    }

    /** The id of the player killed, or {@code null} when the entity killed is no player. */
    public @Nullable UUID player() {
        return player;
    }

    /** The XP the death drops before any enchantment. */
    public int baseXp() {
        return baseXp;
    }

    /**
     * Whether the drops already hold the head {@code id}: for a player head of a player killed, the head of that
     * player; for any other head, one of its kind.
     */
    public boolean holds(String id) {
        return PLAYER_HEAD.equals(id) && player != null ? playerHeads.contains(player) : heads.contains(id);
    }

    /**
     * Asks for the head {@code id} to be added to the drops. The first request of a death wins.
     *
     * @return whether this request is the one that is added
     */
    public boolean head(String id) {
        if (head != null) {
            return false;
        }
        head = Objects.requireNonNull(id, "id");
        return true;
    }

    /**
     * Asks for the XP of the death to be multiplied by {@code factor}, adding at most {@code most} points. Requests do
     * not compound: the one that gives the most XP wins.
     *
     * @return whether this request raised the XP the death drops
     */
    public boolean xp(double factor, int most) {
        long extra = Math.min(Math.max(0, most), Math.max(0, Math.round(baseXp * (factor - 1))));
        int asked = (int) Math.min(Integer.MAX_VALUE, baseXp + extra);
        if (asked <= xp) {
            return false;
        }
        xp = asked;
        return true;
    }

    /** The id of the head to add, or {@code null} when none was asked for. */
    public @Nullable String head() {
        return head;
    }

    /** The XP the death drops once every request is applied. */
    public int xp() {
        return xp;
    }

    /** Whether a request changes the death: a head to add or more XP. */
    public boolean changed() {
        return head != null || xp > baseXp;
    }
}
