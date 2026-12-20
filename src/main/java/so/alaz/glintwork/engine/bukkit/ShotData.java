package so.alaz.glintwork.engine.bukkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.engine.ProjectileTurns;
import so.alaz.glintwork.engine.Shot;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

/**
 * What a projectile carries from its launch, kept in its own persistent data so that it survives a weapon swap, a
 * chunk unload and a restart. {@code glintwork:shot} holds the enchantments and levels of the launcher;
 * {@code glintwork:shot_info} holds the shot id, whether the projectile is an extra of its shot and whether an
 * enchantment made it, the launcher's item type, the hand, the turns the projectile took and whether it has landed on
 * a block. A projectile with {@code glintwork:shot} and no {@code glintwork:shot_info} reads as the lead of its own
 * shot with no launcher and no hand. Every method but {@link Turns#owned} runs on the thread that owns the projectile.
 */
final class ShotData {

    private static final NamespacedKey SHOT = key("shot");
    private static final NamespacedKey INFO = key("shot_info");
    private static final NamespacedKey ID = key("id");
    private static final NamespacedKey EXTRA = key("extra");
    private static final NamespacedKey MADE = key("made");
    private static final NamespacedKey LAUNCHER = key("launcher");
    private static final NamespacedKey HAND = key("hand");
    private static final NamespacedKey TURNS = key("turns");
    private static final NamespacedKey LANDED = key("landed");

    /**
     * The record of a projectile.
     *
     * @param enchants the enchantments the projectile carries, empty when it carries none
     * @param shot the shot the projectile belongs to
     * @param hand the hand that launched it, or {@code null} when the record does not name one
     * @param landed whether a landing of the projectile on a block has stood
     */
    record Captured(List<StoredEnchant> enchants, Shot shot, @Nullable EquipmentSlot hand, boolean landed) {

        /** Copies the list. */
        Captured {
            enchants = List.copyOf(enchants);
        }
    }

    /** The turns a projectile took, kept in its {@code glintwork:turns} list. */
    static final class Turns implements ProjectileTurns {

        private final Projectile projectile;

        private Turns(Projectile projectile) {
            this.projectile = projectile;
        }

        @Override
        public boolean take(String turn) {
            PersistentDataContainer info = info(projectile);
            List<String> taken = turns(info);
            if (taken.contains(turn)) {
                return false;
            }
            taken.add(turn);
            info.set(TURNS, PersistentDataType.LIST.strings(), taken);
            projectile.getPersistentDataContainer().set(INFO, PersistentDataType.TAG_CONTAINER, info);
            return true;
        }

        @Override
        public void giveBack(String turn) {
            PersistentDataContainer info = info(projectile);
            List<String> taken = turns(info);
            if (taken.remove(turn)) {
                info.set(TURNS, PersistentDataType.LIST.strings(), taken);
                projectile.getPersistentDataContainer().set(INFO, PersistentDataType.TAG_CONTAINER, info);
            }
        }

        @Override
        public boolean owned() {
            return Bukkit.isOwnedByCurrentRegion(projectile);
        }

        private static List<String> turns(PersistentDataContainer info) {
            List<String> taken = info.get(TURNS, PersistentDataType.LIST.strings());
            return taken == null ? new ArrayList<>() : new ArrayList<>(taken);
        }
    }

    private ShotData() {
    }

    private static NamespacedKey key(String name) {
        return new NamespacedKey(ItemData.NAMESPACE, name);
    }

    /**
     * Writes the record of a projectile at its launch, replacing any record it had. Writes nothing when
     * {@code enchants} is empty.
     */
    static void write(Projectile projectile, List<StoredEnchant> enchants, Shot shot, EquipmentSlot hand) {
        if (enchants.isEmpty()) {
            return;
        }
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        PersistentDataContainer levels = data.getAdapterContext().newPersistentDataContainer();
        enchants.forEach(stored -> levels.set(key(stored.id()), PersistentDataType.INTEGER, stored.level()));
        PersistentDataContainer info = data.getAdapterContext().newPersistentDataContainer();
        info.set(ID, PersistentDataType.STRING, shot.id().toString());
        info.set(EXTRA, PersistentDataType.BOOLEAN, shot.extra());
        info.set(MADE, PersistentDataType.BOOLEAN, shot.made());
        if (shot.launcher() != null) {
            info.set(LAUNCHER, PersistentDataType.STRING, shot.launcher());
        }
        info.set(HAND, PersistentDataType.STRING, hand.name().toLowerCase(Locale.ROOT));
        data.set(SHOT, PersistentDataType.TAG_CONTAINER, levels);
        data.set(INFO, PersistentDataType.TAG_CONTAINER, info);
    }

    /**
     * Writes on {@code extra} the record of an extra arrow an enchantment made beside {@code arrow}: the levels, the
     * shot id, the launcher and the hand of {@code arrow}, with {@code extra} and {@code made} set, no turns and not
     * landed. The shot id of an {@code arrow} whose record names none is its own id. Writes nothing when
     * {@code arrow} carries no enchantments.
     */
    static void follow(Projectile arrow, Projectile extra) {
        PersistentDataContainer from = arrow.getPersistentDataContainer();
        PersistentDataContainer levels = from.get(SHOT, PersistentDataType.TAG_CONTAINER);
        if (levels == null) {
            return;
        }
        PersistentDataContainer own = from.get(INFO, PersistentDataType.TAG_CONTAINER);
        PersistentDataContainer data = extra.getPersistentDataContainer();
        PersistentDataContainer info = data.getAdapterContext().newPersistentDataContainer();
        UUID lead = arrow.getUniqueId();
        info.set(ID, PersistentDataType.STRING,
            (own == null ? lead : id(own.get(ID, PersistentDataType.STRING), lead)).toString());
        info.set(EXTRA, PersistentDataType.BOOLEAN, true);
        info.set(MADE, PersistentDataType.BOOLEAN, true);
        if (own != null) {
            for (NamespacedKey key : new NamespacedKey[] {LAUNCHER, HAND}) {
                String value = own.get(key, PersistentDataType.STRING);
                if (value != null) {
                    info.set(key, PersistentDataType.STRING, value);
                }
            }
        }
        data.set(SHOT, PersistentDataType.TAG_CONTAINER, levels);
        data.set(INFO, PersistentDataType.TAG_CONTAINER, info);
    }

    /** Whether {@code projectile} carries the enchantments of a launcher. */
    static boolean has(Projectile projectile) {
        return projectile.getPersistentDataContainer().has(SHOT, PersistentDataType.TAG_CONTAINER);
    }

    /** Whether {@code projectile} is an extra arrow an enchantment made, as its record says. */
    static boolean made(Projectile projectile) {
        PersistentDataContainer info = projectile.getPersistentDataContainer().get(INFO,
            PersistentDataType.TAG_CONTAINER);
        return info != null && info.getOrDefault(MADE, PersistentDataType.BOOLEAN, false);
    }

    /** The record of {@code projectile}, with no enchantments when it carries none. */
    static Captured read(Projectile projectile, EnchantmentRegistry registry) {
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        PersistentDataContainer levels = data.get(SHOT, PersistentDataType.TAG_CONTAINER);
        Map<String, Integer> read = new TreeMap<>();
        if (levels != null) {
            for (NamespacedKey key : levels.getKeys()) {
                Integer level = levels.get(key, PersistentDataType.INTEGER);
                if (level != null && level >= 1) {
                    read.put(key.getKey(), level);
                }
            }
        }
        List<StoredEnchant> enchants = StoredEnchant.of(new ItemState(read, 0, false, false), registry);
        UUID own = projectile.getUniqueId();
        PersistentDataContainer info = data.get(INFO, PersistentDataType.TAG_CONTAINER);
        if (info == null) {
            return new Captured(enchants, new Shot(own, own, false, false, null), null, false);
        }
        Shot shot = new Shot(id(info.get(ID, PersistentDataType.STRING), own), own,
            info.getOrDefault(EXTRA, PersistentDataType.BOOLEAN, false),
            info.getOrDefault(MADE, PersistentDataType.BOOLEAN, false), info.get(LAUNCHER, PersistentDataType.STRING));
        return new Captured(enchants, shot, hand(info.get(HAND, PersistentDataType.STRING)),
            info.getOrDefault(LANDED, PersistentDataType.BOOLEAN, false));
    }

    /**
     * Marks {@code projectile} as landed on a block, keeping the rest of its record.
     *
     * @return {@code true} when it had not landed before, {@code false} when it had and nothing was written
     */
    static boolean markLanded(Projectile projectile) {
        PersistentDataContainer info = info(projectile);
        if (info.getOrDefault(LANDED, PersistentDataType.BOOLEAN, false)) {
            return false;
        }
        info.set(LANDED, PersistentDataType.BOOLEAN, true);
        projectile.getPersistentDataContainer().set(INFO, PersistentDataType.TAG_CONTAINER, info);
        return true;
    }

    /** The turns {@code projectile} took. */
    static Turns turns(Projectile projectile) {
        return new Turns(projectile);
    }

    /** The {@code glintwork:shot_info} of {@code projectile}, or a new empty one when it has none. */
    private static PersistentDataContainer info(Projectile projectile) {
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        PersistentDataContainer info = data.get(INFO, PersistentDataType.TAG_CONTAINER);
        return info == null ? data.getAdapterContext().newPersistentDataContainer() : info;
    }

    private static UUID id(@Nullable String text, UUID fallback) {
        if (text == null) {
            return fallback;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException malformed) {
            return fallback;
        }
    }

    private static @Nullable EquipmentSlot hand(@Nullable String text) {
        if ("hand".equals(text)) {
            return EquipmentSlot.HAND;
        }
        return "off_hand".equals(text) ? EquipmentSlot.OFF_HAND : null;
    }
}
