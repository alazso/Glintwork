package so.alaz.glintwork.drop.bukkit;

import java.util.Objects;
import java.util.function.Predicate;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.drop.BreakXp;

/** The XP of a {@link BlockBreakEvent}, which the server drops after the block's drops. */
public final class BukkitBreakXp implements BreakXp {

    private final Predicate<ItemStack> silkTouch;

    /** @param silkTouch whether a tool has Silk Touch */
    public BukkitBreakXp(Predicate<ItemStack> silkTouch) {
        this.silkTouch = Objects.requireNonNull(silkTouch, "silkTouch");
    }

    @Override
    public @Nullable Refusal refusal(Event event, Player player) {
        if (!(event instanceof BlockBreakEvent broken)) {
            return Refusal.NOT_A_BREAK;
        }
        if (player.getGameMode() == GameMode.CREATIVE) {
            return Refusal.CREATIVE;
        }
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!broken.getBlock().isPreferredTool(tool)) {
            return Refusal.WRONG_TOOL;
        }
        return silkTouch.test(tool) ? Refusal.SILK_TOUCH : null;
    }

    @Override
    public int add(Event event, int amount) {
        BlockBreakEvent broken = (BlockBreakEvent) event;
        int base = broken.getExpToDrop();
        broken.setExpToDrop((int) Math.min(Integer.MAX_VALUE, (long) base + Math.max(0, amount)));
        return base;
    }
}
