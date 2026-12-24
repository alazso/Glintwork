package so.alaz.glintwork.hook;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitClaim;
import so.alaz.glintwork.enchanter.KitCooldowns;
import so.alaz.glintwork.enchanter.KitItem;
import so.alaz.glintwork.enchanter.MemoryKitCooldowns;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.enchanter.ShopNotice;

/** Kits, their stacks as texts and a cooldown store that writes down its saves, for the tests that claim kits. */
final class KitRig {

    static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");
    static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    static final Duration HOUR = Duration.ofHours(1);
    static final int HEAD = 39;
    static final int CHEST = 38;
    static final int LEGS = 37;
    static final int FEET = 36;

    private KitRig() {
    }

    /** {@code amount} of {@code material}, which stacks to 1 when it is armor or a sword and to 64 otherwise. */
    static KitItem item(String material, int amount) {
        boolean single = KitItem.Armor.of(material).isPresent() || material.endsWith("_sword");
        return new KitItem(material, null, single ? 1 : 64, amount, null, List.of(), List.of(), List.of(), null, null,
            List.of(), null, false, 0, false);
    }

    /** A switched-on kit. */
    static Kit kit(String id, Duration cooldown, boolean autoEquip, List<String> commands, KitItem... items) {
        return new Kit(id, true, 0, cooldown, autoEquip, new Kit.Icon("chest", false, null, List.of()),
            List.of(items), List.of(), commands, List.of());
    }

    /** The four pieces of iron armor. */
    static KitItem[] armor() {
        return new KitItem[] {item("iron_helmet", 1), item("iron_chestplate", 1), item("iron_leggings", 1),
            item("iron_boots", 1)};
    }

    /** The stacks of {@code item} as the texts {@link MemorySlots} holds, such as {@code bread*64}. */
    static Optional<List<String>> stacks(KitItem item, List<KitClaim.Level> levels) {
        List<String> stacks = new ArrayList<>();
        for (int left = item.amount(); left > 0; left -= item.stackSize()) {
            stacks.add(item.material() + "*" + Math.min(left, item.stackSize()));
        }
        return Optional.of(stacks);
    }

    /**
     * Claims over {@code rig} as the plugin wires them: the coordinator, the guard and the notices of the rig, and
     * stacks an inventory of the board holds.
     *
     * @param after takes each claim and each give that went through
     */
    static KitClaim<ItemStack> claim(Rig rig, Map<String, Kit> kits, Store store, Consumer<KitClaim.Claimed> after) {
        return new KitClaim<>(() -> kits, store, CLOCK, () -> EnchantmentRegistry.EMPTY,
            (item, levels) -> stacks(item, levels).map(texts -> texts.stream().map(Stacks::held).toList()),
            ShopFixtures.highest(), () -> rig.standby, () -> true, rig.coordinator::run, rig.guard,
            rig.tell(ShopNotice::key, ShopNotice::bought), after, (source, error) -> rig.errors.add(source));
    }

    /** The player of {@code area} as a claim reads one: the inventory and the permissions of the stand-in. */
    static KitClaim.Receiver<ItemStack> receiver(Rig rig, Board.Area area) {
        Player player = rig.bukkit.player(area);
        return new KitClaim.Receiver<>(player.getUniqueId(), player.getName(), new BukkitSlots(player),
            player::hasPermission, () -> false);
    }

    /** A store in memory that writes down each save and each pair marked as failed, and can refuse to save. */
    static final class Store implements KitCooldowns {

        final MemoryKitCooldowns memory = new MemoryKitCooldowns(CLOCK);
        final List<Key> saves = Collections.synchronizedList(new ArrayList<>());
        final List<Key> failed = Collections.synchronizedList(new ArrayList<>());
        volatile @Nullable Throwable saveFailure;

        @Override
        public boolean ready() {
            return memory.ready();
        }

        @Override
        public OptionalLong endsAt(UUID player, String kit) {
            return memory.endsAt(player, kit);
        }

        @Override
        public synchronized OptionalLong begin(UUID player, String kit, long endsAt) {
            return memory.begin(player, kit, endsAt);
        }

        @Override
        public void revert(UUID player, String kit, OptionalLong earlier) {
            memory.revert(player, kit, earlier);
        }

        @Override
        public synchronized void save(UUID player, String kit) {
            Throwable failure = saveFailure;
            if (failure instanceof RuntimeException thrown) {
                throw thrown;
            }
            if (failure instanceof Error thrown) {
                throw thrown;
            }
            saves.add(new Key(player, kit));
            memory.save(player, kit);
        }

        @Override
        public synchronized void failed(UUID player, String kit) {
            failed.add(new Key(player, kit));
            memory.failed(player, kit);
        }

        @Override
        public boolean reset(UUID player, String kit) {
            return memory.reset(player, kit);
        }

        @Override
        public CompletableFuture<Map<Key, Long>> imported() {
            return memory.imported();
        }

        @Override
        public CompletableFuture<Void> merge(Map<Key, Long> write, Map<Key, Long> record) {
            return memory.merge(write, record);
        }
    }
}
