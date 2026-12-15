package so.alaz.glintwork.hook;

import java.util.UUID;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

/** The level and the bar of the players on the server. The lifetime experience counter of a player is left alone. */
public final class ServerXpBars implements XpBars {

    private final Server server;

    /** @param server the server whose players are read */
    public ServerXpBars(Server server) {
        this.server = server;
    }

    @Override
    public @Nullable Bar read(UUID player) {
        Player online = server.getPlayer(player);
        return online == null ? null : new Bar(online.getLevel(), online.getExp());
    }

    @Override
    public void write(UUID player, Bar bar) {
        Player online = server.getPlayer(player);
        if (online == null) {
            throw new IllegalStateException("the player " + player + " is offline");
        }
        online.setLevel(bar.level());
        online.setExp(bar.progress());
    }
}
