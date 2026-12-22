package so.alaz.glintwork.mechanic.bukkit;

import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.mechanic.FlightKeeper;
import so.alaz.glintwork.mechanic.FlightServer;

/** Reads and changes the flight of players on the server. The marker is a byte under {@code glintwork:flight}. */
public final class BukkitFlightServer implements FlightServer {

    private static final NamespacedKey MARKER = new NamespacedKey(ItemData.NAMESPACE, "flight");

    @Override
    public boolean playing(Player player) {
        GameMode mode = player.getGameMode();
        return mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE;
    }

    @Override
    public boolean mayFly(Player player) {
        return player.getAllowFlight();
    }

    @Override
    public boolean flying(Player player) {
        return player.isFlying();
    }

    @Override
    public void lift(Player player) {
        player.setAllowFlight(true);
    }

    @Override
    public void ground(Player player) {
        player.setFlying(false);
        player.setAllowFlight(false);
    }

    /** Reads the ground state the client reported, which the server checks fall damage with. */
    @Override
    @SuppressWarnings("deprecation")
    public boolean airborne(Player player) {
        return !player.isOnGround() && !player.isInWater() && !player.isInLava() && !player.isClimbing()
            && !player.isInsideVehicle();
    }

    @Override
    public float fallen(Player player) {
        return player.getFallDistance();
    }

    @Override
    public Location place(Player player) {
        return player.getLocation();
    }

    @Override
    public boolean pvp(Player player) {
        return !Boolean.FALSE.equals(player.getWorld().getGameRuleValue(GameRules.PVP));
    }

    @Override
    public int marker(Player player) {
        Byte saved = player.getPersistentDataContainer().get(MARKER, PersistentDataType.BYTE);
        if (saved == null) {
            return FlightKeeper.NONE;
        }
        return saved == FlightKeeper.GRANTED || saved == FlightKeeper.CUSHION ? saved : FlightKeeper.NONE;
    }

    @Override
    public void mark(Player player, int marker) {
        if (marker == FlightKeeper.NONE) {
            player.getPersistentDataContainer().remove(MARKER);
        } else {
            player.getPersistentDataContainer().set(MARKER, PersistentDataType.BYTE, (byte) marker);
        }
    }
}
