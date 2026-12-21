package so.alaz.glintwork.mechanic.bukkit;

import java.util.function.Predicate;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryView;
import so.alaz.glintwork.mechanic.PvpServer;

/**
 * The view of the effects on the player a hit struck of a Paper or Folia server. Every method runs on the thread that
 * owns the entities it is given, except {@link #owned}.
 */
public final class BukkitPvpServer implements PvpServer {

    /** The metadata key plugins such as Citizens set on a player that stands for a non-player character. */
    static final String NPC = "NPC";

    private final Predicate<Entity> owned;
    private final Registries registries;

    /** @param owned whether the current thread owns an entity, as the server answers */
    public BukkitPvpServer(Predicate<Entity> owned) {
        this(owned, new ServerRegistries());
    }

    /**
     * @param owned whether the current thread owns an entity
     * @param registries what the server's registries decide
     */
    BukkitPvpServer(Predicate<Entity> owned, Registries registries) {
        this.owned = owned;
        this.registries = registries;
    }

    @Override
    public boolean owned(LivingEntity entity) {
        return owned.test(entity);
    }

    /**
     * {@inheritDoc} An armor stand, a mannequin and every mob are no player. The open screen of a player with no
     * container open is its own inventory, whose top part is the crafting grid.
     */
    @Override
    public Person person(LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return Person.NONE;
        }
        InventoryView view = player.getOpenInventory();
        boolean own = registries.own(view);
        boolean carrying = !player.getItemOnCursor().isEmpty() || own && !view.getTopInventory().isEmpty();
        return new Person(true, player.hasMetadata(NPC), player.getGameMode(), !own, carrying);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean shieldBlocked(Event event) {
        // A negative BLOCKING modifier is the damage a shield blocks.
        return event instanceof EntityDamageEvent hit
            && hit.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) < 0;
    }

    @Override
    public boolean lethal(Event event, LivingEntity victim) {
        return event instanceof EntityDamageEvent hit && hit.getFinalDamage() >= victim.getHealth();
    }

    /** What the server's registries decide, which a test without a server cannot load. */
    interface Registries {

        /**
         * Whether {@code view} is the screen of a player's own inventory: the crafting inventory, or the creative
         * inventory in creative mode.
         */
        boolean own(InventoryView view);
    }

    /** The registries of the running server. */
    private static final class ServerRegistries implements Registries {

        @Override
        public boolean own(InventoryView view) {
            InventoryType type = view.getType();
            return type == InventoryType.CRAFTING || type == InventoryType.CREATIVE;
        }
    }
}
