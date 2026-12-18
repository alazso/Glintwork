package so.alaz.glintwork.mechanic.bukkit;

import java.util.function.BiFunction;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.mechanic.MinedFaces;

/** Takes the face a player was digging a block from, or gives {@code null} when the player did not dig it. */
public final class MinedFaceLookup implements BiFunction<Player, Block, @Nullable BlockFace> {

    private final MinedFaces faces;

    /** A lookup into {@code faces}. */
    public MinedFaceLookup(MinedFaces faces) {
        this.faces = faces;
    }

    @Override
    public @Nullable BlockFace apply(Player player, Block block) {
        return faces.take(player.getUniqueId(), block.getWorld().getUID(), block.getX(), block.getY(), block.getZ())
            .orElse(null);
    }
}
