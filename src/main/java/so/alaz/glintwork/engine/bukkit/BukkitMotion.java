package so.alaz.glintwork.engine.bukkit;

import org.bukkit.Input;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import so.alaz.glintwork.engine.MotionTracker;

/** Reads from a player what {@link MotionTracker} compares. Runs on the thread that owns the player. */
public final class BukkitMotion {

    private BukkitMotion() {
    }

    /**
     * Where {@code player} is and looks, what it rides, and whether it steers: a movement key or jump pressed, or
     * sprinting, gliding or swimming.
     */
    public static MotionTracker.Sample read(Player player) {
        Input input = player.getCurrentInput();
        boolean pressing = input.isForward() || input.isBackward() || input.isLeft() || input.isRight()
            || input.isJump() || player.isSprinting() || player.isGliding() || player.isSwimming();
        Entity vehicle = player.getVehicle();
        return new MotionTracker.Sample(player.getWorld().getUID(), player.getX(), player.getY(), player.getZ(),
            player.getYaw(), player.getPitch(), vehicle == null ? null : vehicle.getType().getKey().getKey(),
            pressing, System.nanoTime());
    }
}
