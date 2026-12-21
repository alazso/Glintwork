package so.alaz.glintwork.engine.bukkit;

import com.destroystokyo.paper.profile.PlayerProfile;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.drop.HeadTable;
import so.alaz.glintwork.engine.DeathBox;

/**
 * Reads the facts of a death into a {@link DeathBox} and applies what the effects of the kill asked for: a head
 * added to the drops and the XP the death drops. Runs on the thread of the death, which owns the entity that died.
 */
public final class BukkitDeaths {

    private static final Map<String, Material> MATERIALS = new HashMap<>();
    private static final Map<Material, String> HEADS = new HashMap<>();

    static {
        for (String head : HeadTable.HEADS) {
            Material material = Material.valueOf(head.toUpperCase(Locale.ROOT));
            MATERIALS.put(head, material);
            HEADS.put(material, head);
        }
    }

    private final Function<Material, ItemStack> items;

    /** Makes each head as a new stack of one item. */
    public BukkitDeaths() {
        this(ItemStack::new);
    }

    /** @param items makes one item of a material */
    BukkitDeaths(Function<Material, ItemStack> items) {
        this.items = Objects.requireNonNull(items, "items");
    }

    /** The facts of {@code event}: the entity type that died, the player killed, the XP and the heads it drops. */
    public DeathBox box(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        Set<String> heads = new HashSet<>();
        Set<UUID> players = new HashSet<>();
        for (ItemStack drop : event.getDrops()) {
            String head = drop == null ? null : HEADS.get(drop.getType());
            if (head == null) {
                continue;
            }
            UUID owner = head.equals(DeathBox.PLAYER_HEAD) ? owner(drop) : null;
            if (owner == null) {
                heads.add(head);
            } else {
                players.add(owner);
            }
        }
        return new DeathBox(BukkitHost.typeOf(dead), dead instanceof Player player ? player.getUniqueId() : null,
            event.getDroppedExp(), heads, players);
    }

    private static @Nullable UUID owner(ItemStack head) {
        if (!(head.getItemMeta() instanceof SkullMeta skull)) {
            return null;
        }
        PlayerProfile profile = skull.getPlayerProfile();
        return profile == null ? null : profile.getId();
    }

    /**
     * Adds the head {@code box} asks for to the drops of {@code event}, with the name and skin of the player killed
     * for a player head, and sets the XP the death drops.
     */
    public void apply(EntityDeathEvent event, DeathBox box) {
        String head = box.head();
        if (head != null) {
            ItemStack item = items.apply(MATERIALS.get(head));
            if (head.equals(DeathBox.PLAYER_HEAD) && event.getEntity() instanceof Player victim) {
                item.editMeta(SkullMeta.class, skull -> skull.setPlayerProfile(victim.getPlayerProfile()));
            }
            event.getDrops().add(item);
        }
        if (box.xp() > box.baseXp()) {
            event.setDroppedExp(box.xp());
        }
    }
}
