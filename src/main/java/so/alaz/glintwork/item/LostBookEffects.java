package so.alaz.glintwork.item;

import java.util.Objects;
import java.util.function.Supplier;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import so.alaz.glintwork.config.LostBookSettings;
import so.alaz.glintwork.definition.Categories;

/** The sound and the firework of an opened lost book. The firework damages nothing. */
public final class LostBookEffects implements Listener {

    private static final NamespacedKey HARMLESS = new NamespacedKey(ItemData.NAMESPACE, "harmless_firework");

    private final Supplier<LostBookSettings> settings;
    private final Supplier<Categories> categories;

    /**
     * @param settings the lost book settings in effect, read at each call
     * @param categories the categories in effect
     */
    public LostBookEffects(Supplier<LostBookSettings> settings, Supplier<Categories> categories) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.categories = Objects.requireNonNull(categories, "categories");
    }

    /**
     * Plays the sound to {@code player} and sets off the firework above the player, each when its setting is on.
     * The firework has the color of {@code category}, or white for a category that is not in effect. Call it on
     * the thread of the player.
     */
    public void play(Player player, String category) {
        LostBookSettings current = settings.get();
        if (current.sound()) {
            player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1f);
        }
        if (current.firework()) {
            Color color = categories.get().find(category).map(found -> Color.fromRGB(found.color().value()))
                .orElse(Color.WHITE);
            player.getWorld().spawn(player.getLocation().add(0, 2, 0), Firework.class, firework -> {
                FireworkMeta meta = firework.getFireworkMeta();
                meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BURST).withColor(color).build());
                firework.setFireworkMeta(meta);
                firework.getPersistentDataContainer().set(HARMLESS, PersistentDataType.BOOLEAN, true);
            }).detonate();
        }
    }

    /** Cancels the damage of a firework of an opened lost book. */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Firework firework
            && firework.getPersistentDataContainer().has(HARMLESS)) {
            event.setCancelled(true);
        }
    }
}
