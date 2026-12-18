package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.UUID;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.mechanic.MinedFaces;

class FaceListenerTest {

    private static final UUID PLAYER = UUID.randomUUID();
    private static final UUID WORLD = UUID.randomUUID();

    private final MinedFaces faces = new MinedFaces();
    private final FaceListener listener = new FaceListener(faces);
    private final Player player = mock(Player.class);
    private final World world = mock(World.class);
    private final ItemStack tool = mock(ItemStack.class);

    FaceListenerTest() {
        when(player.getUniqueId()).thenReturn(PLAYER);
        when(world.getUID()).thenReturn(WORLD);
    }

    private Block block(int x) {
        Block block = mock(Block.class);
        when(block.getWorld()).thenReturn(world);
        when(block.getX()).thenReturn(x);
        when(block.getY()).thenReturn(64);
        when(block.getZ()).thenReturn(0);
        return block;
    }

    /** Runs the handlers of the listener for {@code event} as the server runs them, cancelled events included. */
    private void fire(Event event) throws Exception {
        for (Method method : FaceListener.class.getMethods()) {
            EventHandler annotation = method.getAnnotation(EventHandler.class);
            if (annotation != null && method.getParameterTypes()[0].isInstance(event)
                && !(annotation.ignoreCancelled() && event instanceof Cancellable cancellable
                    && cancellable.isCancelled())) {
                method.invoke(listener, event);
            }
        }
    }

    private PlayerInteractEvent click(Block block, boolean cancelled) {
        PlayerInteractEvent click = new PlayerInteractEvent(player, Action.LEFT_CLICK_BLOCK, tool, block,
            BlockFace.NORTH, EquipmentSlot.HAND);
        click.setCancelled(cancelled);
        return click;
    }

    private BlockDamageEvent damage(Block block, boolean cancelled) {
        BlockDamageEvent damage = new BlockDamageEvent(player, block, BlockFace.UP, tool, false);
        damage.setCancelled(cancelled);
        return damage;
    }

    @Test
    void aStoppedDigDropsTheRecordOfThatBlockOnly() throws Exception {
        Block dug = block(1);
        Block other = block(2);

        fire(damage(dug, false));
        fire(new BlockDamageAbortEvent(player, other, tool));
        assertThat(faces.take(PLAYER, WORLD, 1, 64, 0)).contains(BlockFace.UP);

        fire(damage(dug, false));
        fire(new BlockDamageAbortEvent(player, dug, tool));
        assertThat(faces.take(PLAYER, WORLD, 1, 64, 0)).isEmpty();
    }

    @Test
    void aCancelledClickRecordsNothing() throws Exception {
        fire(click(block(1), true));
        assertThat(faces.take(PLAYER, WORLD, 1, 64, 0)).isEmpty();

        fire(click(block(1), false));
        assertThat(faces.take(PLAYER, WORLD, 1, 64, 0)).contains(BlockFace.NORTH);
    }

    @Test
    void aCancelledDamageIsRecorded() throws Exception {
        fire(damage(block(1), true));
        assertThat(faces.take(PLAYER, WORLD, 1, 64, 0)).contains(BlockFace.UP);
    }
}
