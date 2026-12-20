package so.alaz.glintwork.engine.bukkit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Host;
import so.alaz.taffy.platform.Scheduler;

/** Does what the built-in effects ask for on the running server. */
public final class BukkitHost implements Host {

    private final Scheduler scheduler;
    private final Supplier<ItemGroups> groups;

    /**
     * @param scheduler runs a change of velocity on the tick after the event
     * @param groups gives the item groups in effect
     */
    public BukkitHost(Scheduler scheduler, Supplier<ItemGroups> groups) {
        this.scheduler = scheduler;
        this.groups = groups;
    }

    private static @Nullable PotionEffectType potionType(String id) {
        return Registry.MOB_EFFECT.get(NamespacedKey.minecraft(id));
    }

    @Override
    public boolean owned(LivingEntity entity) {
        return Bukkit.isOwnedByCurrentRegion(entity);
    }

    @Override
    public void potion(LivingEntity target, String type, int amplifier, int ticks) {
        PotionEffectType potion = potionType(type);
        if (potion != null) {
            target.addPotionEffect(new PotionEffect(potion, ticks, amplifier));
        }
    }

    @Override
    public boolean beneficial(String type) {
        PotionEffectType potion = potionType(type);
        return potion != null && potion.getEffectCategory() == PotionEffectType.Category.BENEFICIAL;
    }

    @Override
    public void cleanse(LivingEntity target, Collection<String> types) {
        for (String type : types) {
            PotionEffectType potion = potionType(type);
            if (potion != null) {
                target.removePotionEffect(potion);
            }
        }
    }

    @Override
    public void heal(LivingEntity target, double amount) {
        if (!target.isDead() && amount > 0) {
            target.heal(amount);
        }
    }

    @Override
    public void feed(LivingEntity target, int food, double saturation) {
        if (target instanceof Player player) {
            player.setFoodLevel(Math.min(20, player.getFoodLevel() + food));
            player.setSaturation((float) Math.min(player.getFoodLevel(), player.getSaturation() + saturation));
        }
    }

    @Override
    public void damage(LivingEntity target, double amount, LivingEntity cause) {
        if (!target.isDead() && amount > 0) {
            target.damage(amount, cause);
        }
    }

    @Override
    public void ignite(LivingEntity target, int ticks) {
        target.setFireTicks(Math.max(target.getFireTicks(), ticks));
    }

    @Override
    public void extinguish(LivingEntity target) {
        target.setFireTicks(0);
    }

    /**
     * The velocity is set on the next tick of the target: the knockback of the hit that is being handled would
     * replace a velocity set now.
     */
    @Override
    public void knock(LivingEntity target, @Nullable LivingEntity from, double away, double up) {
        Vector push = new Vector();
        if (from != null && away != 0) {
            push = target.getLocation().toVector().subtract(from.getLocation().toVector()).setY(0);
            if (push.lengthSquared() < 1.0e-6) {
                push = from.getLocation().getDirection().setY(0);
            }
            if (push.lengthSquared() >= 1.0e-6) {
                push.normalize().multiply(away);
            }
        }
        Vector horizontal = push;
        scheduler.entity(target, () -> {
            Vector velocity = target.getVelocity();
            velocity.setX(horizontal.getX()).setZ(horizontal.getZ());
            if (up != 0) {
                velocity.setY(up);
            }
            target.setVelocity(velocity);
        });
    }

    @Override
    public void lightning(LivingEntity target) {
        target.getWorld().strikeLightningEffect(target.getLocation());
    }

    /**
     * On Folia the nearby search may return entities of a neighbouring region; those are tested for ownership before
     * anything else of them is read, and are appended unread.
     */
    @Override
    public Collection<LivingEntity> near(LivingEntity center, double radius) {
        Location middle = center.getLocation();
        double widest = radius * radius;
        List<Found> owned = new ArrayList<>();
        List<LivingEntity> foreign = new ArrayList<>();
        for (LivingEntity entity : middle.getNearbyLivingEntities(radius)) {
            if (!Bukkit.isOwnedByCurrentRegion(entity)) {
                foreign.add(entity);
            } else if (!entity.isDead()) {
                double distance = entity.getLocation().distanceSquared(middle);
                if (distance <= widest) {
                    owned.add(new Found(entity, distance));
                }
            }
        }
        owned.sort(Comparator.comparingDouble(Found::distance));
        List<LivingEntity> near = new ArrayList<>(owned.size() + foreign.size());
        for (Found found : owned) {
            near.add(found.entity());
        }
        near.addAll(foreign);
        return near;
    }

    @Override
    public boolean spectating(LivingEntity entity) {
        return entity instanceof Player player && player.getGameMode() == GameMode.SPECTATOR;
    }

    @Override
    public boolean hidden(LivingEntity viewer, LivingEntity entity) {
        return viewer instanceof Player player && !player.canSee(entity);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean vanished(LivingEntity entity) {
        return entity instanceof Player
            && entity.getMetadata("vanished").stream().anyMatch(MetadataValue::asBoolean);
    }

    @Override
    public void message(LivingEntity target, String text, boolean actionBar, Map<String, String> placeholders) {
        TagResolver[] tags = placeholders.entrySet().stream()
            .map(entry -> Placeholder.unparsed(entry.getKey(), entry.getValue())).toArray(TagResolver[]::new);
        Component message = MiniMessage.miniMessage().deserialize(text, tags);
        if (actionBar) {
            target.sendActionBar(message);
        } else {
            target.sendMessage(message);
        }
    }

    @Override
    public void sound(LivingEntity target, String sound, double volume, double pitch) {
        target.getWorld().playSound(target.getLocation(), sound, (float) volume, (float) pitch);
    }

    @Override
    public void particle(LivingEntity target, String particle, int count) {
        for (Particle known : Particle.values()) {
            if (known.getDataType() == Void.class && known.getKey().getKey().equals(particle)) {
                target.getWorld().spawnParticle(known, target.getLocation().add(0, target.getHeight() / 2, 0), count,
                    0.3, 0.4, 0.3, 0.02);
                return;
            }
        }
    }

    @Override
    public double health(LivingEntity entity) {
        return entity.getHealth();
    }

    @Override
    public double healthPercent(LivingEntity entity) {
        AttributeInstance health = entity.getAttribute(Attribute.MAX_HEALTH);
        double most = health == null ? 0 : health.getValue();
        return most <= 0 ? 0 : 100 * entity.getHealth() / most;
    }

    @Override
    public boolean sneaking(LivingEntity entity) {
        return entity.isSneaking();
    }

    @Override
    public String type(LivingEntity entity) {
        return entity.getType().getKey().getKey();
    }

    @Override
    public String world(LivingEntity entity) {
        return entity.getWorld().getName();
    }

    @Override
    public boolean holds(LivingEntity entity, Slot slot, Collection<String> names) {
        EntityEquipment equipment = entity.getEquipment();
        if (equipment == null) {
            return false;
        }
        ItemStack item = equipment.getItem(EquipmentReader.bukkit(slot));
        return !item.isEmpty() && groups.get().matches(names, ServerMaterials.id(item.getType()));
    }

    @Override
    public boolean itemIn(String type, Collection<String> names) {
        NamespacedKey key = NamespacedKey.fromString(type);
        return key != null && groups.get().matches(names, key.getKey());
    }

    @Override
    public boolean blockIn(Block block, Collection<String> names) {
        return typeIn(ServerMaterials.id(block.getType()), names);
    }

    @Override
    public boolean typeIn(String type, Collection<String> names) {
        ItemGroups current = groups.get();
        return names.stream().anyMatch(group -> current.holdsBlock(group, type));
    }

    /** An entity found nearby and its squared distance from the center. */
    private record Found(LivingEntity entity, double distance) {
    }
}
