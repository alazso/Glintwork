package so.alaz.glintwork.mechanic;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import so.alaz.glintwork.engine.Activation;

/** Asks the plugins on the server whether a block effect may break the extra blocks of its plan. */
@FunctionalInterface
public interface MassBreakGate {

    /** Lets every plan break. */
    MassBreakGate OPEN = (player, mined, activation, effect, plan) -> true;

    /** Whether {@code effect} may break the blocks of {@code plan} around {@code mined}. Runs on the block's thread. */
    boolean allows(Player player, Block mined, Activation activation, String effect, Plan plan);
}
