package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import org.bukkit.GameMode;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitClaim;
import so.alaz.glintwork.enchanter.KitGate;

/**
 * Claims of kits over {@link BukkitSlots}, the inventory as the plugin reads it, for a player in each game mode.
 * The player holds every permission but the cooldown bypass, as an operator does.
 */
@ExtendWith(InlineMocks.class)
class KitInventoryTest {

    private static final long END = KitRig.NOW.plus(KitRig.HOUR).toEpochMilli();

    private final Rig rig = new Rig();
    private final KitRig.Store store = new KitRig.Store();
    private final List<KitClaim.Claimed> claimed = new ArrayList<>();
    private final Map<String, Kit> kits = Map.of(
        "scout", KitRig.kit("scout", KitRig.HOUR, true, List.of(), KitRig.armor()),
        "snack", KitRig.kit("snack", KitRig.HOUR, false, List.of(), KitRig.item("bread", 70)));
    private final KitClaim<ItemStack> claim = KitRig.claim(rig, kits, store, claimed::add);

    private String claim(GameMode mode, String kit) {
        rig.bukkit.denied.add(KitGate.BYPASS);
        rig.bukkit.mode(Board.Area.STEVE, mode);
        assertThat(claim.claim(KitRig.receiver(rig, Board.Area.STEVE), kit)).isTrue();
        rig.threads.drain();
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
        return rig.last().orElseThrow().key();
    }

    private void fill() {
        for (int slot = 0; slot < Board.STORAGE; slot++) {
            rig.board.steve.set(slot, "dirt*64");
        }
    }

    @ParameterizedTest
    @EnumSource(GameMode.class)
    void aFullInventoryRefusesTheClaimInEveryGameMode(GameMode mode) {
        fill();
        rig.board.steve.set(4, "bread*60");
        rig.board.steve.set(Board.OFF_HAND, "bread*1");
        rig.board.steve.set(Slots.CURSOR, "bread*1");
        Ledger.Snapshot before = rig.board.snapshot();

        assertThat(claim(mode, "snack")).isEqualTo("kits.refused.capacity");

        Ledger.assertConserved(before, rig.board.snapshot(), Ledger.Outcome.none());
        assertThat(rig.board.steve.get(4)).isEqualTo("bread*60");
        assertThat(store.memory.size()).isZero();
        assertThat(store.saves).isEmpty();
        assertThat(claimed).isEmpty();
        assertThat(rig.errors).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(GameMode.class)
    void wornArmorStaysAndEmptyArmorSlotsAreFilledInEveryGameMode(GameMode mode) {
        fill();
        rig.board.steve.set(0, null);
        rig.board.steve.set(KitRig.CHEST, "elytra*1");
        rig.board.steve.set(Board.OFF_HAND, "shield*1");
        Ledger.Snapshot before = rig.board.snapshot();

        assertThat(claim(mode, "scout")).isEqualTo("kits.claimed");

        Ledger.assertConserved(before, rig.board.snapshot(), Ledger.Outcome.none().gives("iron_helmet*1")
            .gives("iron_chestplate*1").gives("iron_leggings*1").gives("iron_boots*1"));
        assertThat(rig.board.steve.slots).startsWith("iron_chestplate*1", "dirt*64").endsWith("iron_boots*1",
            "iron_leggings*1", "elytra*1", "iron_helmet*1", "shield*1");
        assertThat(store.endsAt(Board.STEVE, "scout")).isEqualTo(OptionalLong.of(END));
        assertThat(claimed).hasSize(1);
    }

    @ParameterizedTest
    @EnumSource(GameMode.class)
    void aGrantThatFailsTakesTheArmorOffAgainInEveryGameMode(GameMode mode) {
        rig.board.steve.set(KitRig.CHEST, "elytra*1");
        rig.bukkit.addFailure = new IllegalStateException("the slot is gone");
        Ledger.Snapshot before = rig.board.snapshot();

        assertThat(claim(mode, "scout")).isEqualTo("kits.reverted");

        Ledger.assertConserved(before, rig.board.snapshot(), Ledger.Outcome.none());
        assertThat(rig.board.steve.get(KitRig.HEAD)).isNull();
        assertThat(store.memory.size()).isZero();
        assertThat(store.saves).isEmpty();
        assertThat(claimed).isEmpty();
        assertThat(rig.reviews.open()).isEmpty();
    }
}
