package so.alaz.glintwork.mechanic;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * What the mining and farming effects read from the server. Every method runs on the thread that owns the player.
 */
public interface MiningServer {

    /** A view of the world of {@code origin} that judges each block with the tool {@code player} holds now. */
    BlockView view(Player player, Block origin);

    /** The tool in the main hand of {@code player}, with the level of {@code enchantment} on it. */
    Hand hand(Player player, String enchantment);

    /** The id of the type of {@code block}. */
    String type(Block block);
}
