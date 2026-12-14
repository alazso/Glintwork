package so.alaz.glintwork.engine.bukkit;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import io.papermc.paper.event.entity.EntityEquipmentChangedEvent;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.taffy.platform.Scheduler;

/**
 * Refreshes what worn enchantments give when equipment changes, on join, respawn and world change, and after a
 * potion effect of Glintwork was taken away, as by milk or a totem. Fires the equip_change trigger. Takes away
 * what an entity that may not use enchantments brings into the world.
 */
public final class WornListener implements Listener {

    private final WornState worn;
    private final Pipeline pipeline;
    private final EquipmentReader equipment;
    private final Scheduler scheduler;
    private final BooleanSupplier mobs;
    private final BooleanSupplier standby;

    /**
     * @param worn applies what worn enchantments give
     * @param pipeline runs the equip_change trigger
     * @param equipment reads what an entity wears
     * @param scheduler runs a refresh on the thread of its entity
     * @param mobs whether entities other than players use enchantments
     * @param standby whether every enchantment is stopped
     */
    public WornListener(WornState worn, Pipeline pipeline, EquipmentReader equipment, Scheduler scheduler,
                        BooleanSupplier mobs, BooleanSupplier standby) {
        this.worn = worn;
        this.pipeline = pipeline;
        this.equipment = equipment;
        this.scheduler = scheduler;
        this.mobs = mobs;
        this.standby = standby;
    }

    /**
     * Refreshes the entity and fires equip_change for the items that left and entered a slot. An entity that may
     * not use enchantments is refreshed too, which takes away what it was given while it might.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEquip(EntityEquipmentChangedEvent event) {
        LivingEntity entity = event.getEntity();
        worn.refresh(entity);
        if ((!(entity instanceof Player) && !mobs.getAsBoolean()) || !pipeline.listens("equip_change")) {
            return;
        }
        event.getEquipmentChanges().forEach((bukkitSlot, change) -> {
            Slot slot = EquipmentReader.slot(bukkitSlot);
            if (slot != null) {
                changed(event, entity, change.oldItem(), slot, false);
                changed(event, entity, change.newItem(), slot, true);
            }
        });
    }

    private void changed(Event event, LivingEntity entity, ItemStack item, Slot slot, boolean entered) {
        Held held = equipment.held(item, slot);
        if (held != null) {
            pipeline.fire("equip_change", entity, List.of(held),
                activation -> activation.set(Keys.EVENT, event).set(Keys.ENTERED, entered));
        }
    }

    /**
     * Takes away what was saved with an entity other than a player that enters the world on standby or while
     * such entities do not use enchantments. The refresh runs on the next tick of the entity.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onAdd(EntityAddToWorldEvent event) {
        if (event.getEntity() instanceof LivingEntity entity && !(entity instanceof Player)
            && (standby.getAsBoolean() || !mobs.getAsBoolean()) && worn.marked(entity)) {
            scheduler.entity(entity, () -> worn.refresh(entity));
        }
    }

    /** Refreshes a player who joined, which also removes what a stopped server left behind. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        worn.refresh(event.getPlayer());
    }

    /** Refreshes a player who respawned. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerPostRespawnEvent event) {
        worn.refresh(event.getPlayer());
    }

    /** Refreshes a player who changed worlds. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        worn.refresh(event.getPlayer());
    }

    /**
     * Puts back an effect of Glintwork that something else removed while its item is still worn.
     *
     * <p>The entity is read through {@link EntityEvent}: the event's own getter returns a narrower type from
     * Paper 26.3 on, and a call to it does not link on 26.1.2.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        if (worn.busy() || !(((EntityEvent) event).getEntity() instanceof LivingEntity entity)
            || (event.getAction() != EntityPotionEffectEvent.Action.REMOVED
                && event.getAction() != EntityPotionEffectEvent.Action.CLEARED)
            || !worn.gave(entity, event.getModifiedType())) {
            return;
        }
        scheduler.entity(entity, () -> worn.refresh(entity));
    }

    /** Takes away what Glintwork gave a player who leaves, so that nothing of it is saved with the player. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        worn.clear(event.getPlayer());
    }
}
