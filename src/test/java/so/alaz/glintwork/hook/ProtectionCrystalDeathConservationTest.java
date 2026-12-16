package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import so.alaz.glintwork.config.ProtectionCrystalSettings;
import so.alaz.glintwork.item.ProtectionCrystalDeath;
import so.alaz.glintwork.item.ProtectionCrystalDeathListener;

/**
 * The death of a player who holds items a protection crystal protects, settled as Paper settles it: every item of
 * the inventory is a drop that mirrors its slot, so that a change of the drop in place changes the slot. The
 * handler of {@link ProtectionCrystalDeathListener} at {@code HIGH} moves the protected drops to the items to keep.
 * Its handler at {@code MONITOR} reads {@code Enchantment.VANISHING_CURSE} for each item of the inventory, which
 * needs a running server, so a death with items in the inventory is settled with
 * {@link ProtectionCrystalDeath#settle} over the room {@link ProtectionCrystalDeath#room} gives, the item on the
 * cursor as the one item that is no drop, as that handler settles it. A death with only the item on the cursor
 * reads no enchantment, and runs both handlers as the plugin registers them. The server then
 * empties each slot whose item is not kept, adds the kept items it found no slot for, and drops the drops and the
 * stack left on the cursor. Each death states which items stay with the player and which fall, and the items of
 * the inventory, the cursor and the ground together are those before the death, but for the protections a death
 * uses up: no item is made and none is lost.
 */
@ExtendWith(InlineMocks.class)
class ProtectionCrystalDeathConservationTest {

    private static final String SWORD = "sword+viper:3";
    private static final String HELMET = "helmet+viper:3";
    private static final String CURSOR = "sword+white";

    /** A death, with what stays with the player and what falls. */
    enum Death {
        /** The protections are used up: the protected items stay without them, the cursor item too. */
        LOSES_PROTECTION(true, false, false),
        /** The protections are kept: the protected items stay with them, the cursor item too. */
        KEEPS_PROTECTION(false, false, false),
        /**
         * Every storage slot holds a protected item, so the cursor item has no slot to stay in: it falls with its
         * protection, and the items of the slots stay without theirs.
         */
        FULL(true, true, false),
        /** Glintwork stands by: every item falls with its protection. */
        STANDBY(true, false, true),
        /** Only the cursor holds an item, and the protection is used up: it stays without it. */
        CURSOR_LOSES_PROTECTION(true, false, false, true),
        /** Only the cursor holds an item, and the protection is kept: it stays with it. */
        CURSOR_KEEPS_PROTECTION(false, false, false, true);

        private final boolean loses;
        private final boolean full;
        private final boolean standby;
        private final boolean cursorOnly;

        Death(boolean loses, boolean full, boolean standby) {
            this(loses, full, standby, false);
        }

        Death(boolean loses, boolean full, boolean standby, boolean cursorOnly) {
            this.loses = loses;
            this.full = full;
            this.standby = standby;
            this.cursorOnly = cursorOnly;
        }
    }

    @ParameterizedTest
    @EnumSource(Death.class)
    void aDeathNeitherMakesNorLosesAnItem(Death death) {
        Rig rig = new Rig();
        rig.protectionSettings = new ProtectionCrystalSettings(100, death.loses);
        rig.standby = death.standby;
        int swords = death.full ? Board.STORAGE : 1;
        if (!death.cursorOnly) {
            for (int slot = 0; slot < swords; slot++) {
                rig.board.steve.set(slot, protect(SWORD) + "*1");
            }
            if (!death.full) {
                rig.board.steve.set(5, "dirt*64");
                rig.board.steve.set(12, "sword+glow:1*1");
            }
            rig.board.steve.set(39, protect(HELMET) + "*1");
        }
        rig.board.steve.set(Slots.CURSOR, protect(CURSOR) + "*1");
        Ledger.Snapshot before = rig.board.snapshot();

        List<String> lost = die(rig, death.cursorOnly);

        Ledger.Outcome stays = Ledger.Outcome.none();
        Ledger.Outcome falls = Ledger.Outcome.none();
        if (death.cursorOnly) {
            stays.changes(protect(CURSOR) + "*1", CURSOR + (death.loses ? "" : "+crystal") + "*1");
        } else if (death.standby) {
            for (String item : before.places().values()) {
                stays.takes(item);
                falls.gives(item);
            }
        } else {
            String kept = death.loses ? "" : "+crystal";
            stays.changes(protect(SWORD) + "*" + swords, SWORD + kept + "*" + swords)
                .changes(protect(HELMET) + "*1", HELMET + kept + "*1");
            if (death.full) {
                stays.takes(protect(CURSOR) + "*1");
                falls.gives(protect(CURSOR) + "*1");
            } else {
                stays.changes(protect(CURSOR) + "*1", CURSOR + kept + "*1").takes("dirt*64").takes("sword+glow:1*1");
                falls.gives("dirt*64").gives("sword+glow:1*1");
            }
        }
        Ledger.Snapshot after = rig.board.snapshot();
        assertThat(lost).as("kept items the server found no room for").isEmpty();
        Ledger.assertConserved(before, after, Ledger.Outcome.both(stays, falls));
        Ledger.assertOwned(before, after, Map.of("steve", stays, "ground", falls));
        assertThat(rig.board.steve.get(Slots.CURSOR)).isNull();
        assertThat(rig.events.needsServer).isEmpty();
        assertThat(rig.errors).isEmpty();
    }

    private static String protect(String gear) {
        return gear + "+crystal";
    }

    /** Settles the death as the handler of the listener at {@code MONITOR} does. */
    private static void settle(Rig rig, PlayerDeathEvent event) {
        Player player = event.getPlayer();
        List<@Nullable ItemStack> loose = new ArrayList<>();
        loose.add(player.getItemOnCursor());
        PlayerInventory inventory = player.getInventory();
        List<@Nullable ItemStack> equipment = new ArrayList<>(Arrays.asList(inventory.getArmorContents()));
        equipment.add(inventory.getItemInOffHand().isEmpty() ? null : inventory.getItemInOffHand());
        ProtectionCrystalDeath.Settled settled = ProtectionCrystalDeath.settle(event.getItemsToKeep(), loose,
            () -> ProtectionCrystalDeath.room(Arrays.asList(inventory.getStorageContents()), equipment,
                event.getItemsToKeep()), event.getKeepInventory(), rig.protectionSettings,
            rig.protectionCrystals::kept, rig.protectionCrystals::clear);
        settled.dropped().forEach(index -> event.getDrops().add(Objects.requireNonNull(loose.get(index))));
        if (!settled.kept().isEmpty() || !settled.dropped().isEmpty()) {
            player.setItemOnCursor(null);
        }
    }

    /**
     * Has Steve die and settles the death as Paper does, and gives the kept items the inventory had no room for,
     * which the server loses.
     *
     * @param posted whether the death goes to the listeners of the rig, or to the handler at {@code HIGH} and then
     *     {@link #settle}
     */
    private static List<String> die(Rig rig, boolean posted) {
        MemorySlots slots = rig.board.steve;
        List<ItemStack> drops = new ArrayList<>();
        Map<Integer, ItemStack> mirrors = new HashMap<>();
        for (int slot = 0; slot <= Board.OFF_HAND; slot++) {
            @Nullable String item = slots.get(slot);
            if (item != null) {
                ItemStack drop = Stacks.held(item);
                drops.add(drop);
                mirrors.put(slot, drop);
            }
        }
        Player player = rig.bukkit.player(Board.Area.STEVE);
        PlayerDeathEvent event = new PlayerDeathEvent(player, mock(DamageSource.class), drops, 0, (Component) null,
            false);
        if (posted) {
            rig.events.post(event);
        } else {
            new ProtectionCrystalDeathListener(rig.protectionCrystals, () -> rig.protectionSettings,
                () -> rig.standby).onDeath(event);
            if (!rig.standby) {
                settle(rig, event);
            }
        }
        mirrors.forEach((slot, drop) -> slots.set(slot, Stacks.text(drop)));
        List<ItemStack> keep = new ArrayList<>(event.getItemsToKeep());
        for (int slot = 0; slot <= Board.OFF_HAND; slot++) {
            @Nullable String item = slots.get(slot);
            if (item != null && !keep.remove(Stacks.held(item))) {
                slots.set(slot, null);
            }
        }
        List<String> lost = new ArrayList<>();
        for (ItemStack item : keep) {
            rig.bukkit.inventoryOf(Board.Area.STEVE).addItem(item).values()
                .forEach(left -> lost.add(Stacks.text(left)));
        }
        event.getDrops().forEach(item -> rig.board.ground.add(Stacks.text(item)));
        @Nullable String cursor = slots.get(Slots.CURSOR);
        if (cursor != null) {
            rig.board.ground.add(cursor);
            slots.set(Slots.CURSOR, null);
        }
        return lost;
    }
}
