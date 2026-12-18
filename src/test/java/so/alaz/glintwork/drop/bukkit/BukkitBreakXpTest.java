package so.alaz.glintwork.drop.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.drop.BreakXp;

class BukkitBreakXpTest {

    private final ItemStack tool = mock(ItemStack.class);
    private final ItemStack silky = mock(ItemStack.class);
    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final Block block = mock(Block.class);
    private final BlockBreakEvent event = mock(BlockBreakEvent.class);
    private final BukkitBreakXp xp = new BukkitBreakXp(stack -> stack == silky);

    BukkitBreakXpTest() {
        when(player.getInventory()).thenReturn(inventory);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(inventory.getItemInMainHand()).thenReturn(tool);
        when(event.getBlock()).thenReturn(block);
        when(block.isPreferredTool(tool)).thenReturn(true);
        when(block.isPreferredTool(silky)).thenReturn(true);
    }

    @Test
    void aSurvivalBreakWithTheRightToolMayGetXp() {
        assertThat(xp.refusal(event, player)).isNull();
    }

    @Test
    void creativeTheWrongToolAndSilkTouchAreRefusedInThatOrder() {
        when(inventory.getItemInMainHand()).thenReturn(silky);
        assertThat(xp.refusal(event, player)).isEqualTo(BreakXp.Refusal.SILK_TOUCH);
        when(block.isPreferredTool(silky)).thenReturn(false);
        assertThat(xp.refusal(event, player)).isEqualTo(BreakXp.Refusal.WRONG_TOOL);
        when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        assertThat(xp.refusal(event, player)).isEqualTo(BreakXp.Refusal.CREATIVE);
        assertThat(xp.refusal(mock(BlockDamageEvent.class), player)).isEqualTo(BreakXp.Refusal.NOT_A_BREAK);
    }

    @Test
    void addingRaisesTheXpTheBreakDropsAndGivesWhatItDroppedBefore() {
        when(event.getExpToDrop()).thenReturn(4);
        assertThat(xp.add(event, 3)).isEqualTo(4);
        verify(event).setExpToDrop(7);

        when(event.getExpToDrop()).thenReturn(Integer.MAX_VALUE - 1);
        xp.add(event, 5);
        verify(event).setExpToDrop(Integer.MAX_VALUE);
    }
}
