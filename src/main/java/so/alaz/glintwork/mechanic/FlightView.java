package so.alaz.glintwork.mechanic;

import org.bukkit.entity.Player;

/** Tells a flying player why the flight Glintwork gave ends. Each method runs on the thread that owns the player. */
public interface FlightView {

    /** Shows nothing. */
    FlightView NONE = new FlightView() {
        @Override
        public void warned(Player player, long seconds) {
        }

        @Override
        public void ended(Player player) {
        }

        @Override
        public void left(Player player) {
        }
    };

    /** An enemy is near {@code player}, whose flight ends in {@code seconds} unless every enemy leaves. */
    void warned(Player player, long seconds);

    /** The flight of {@code player} ended because an enemy is near. */
    void ended(Player player);

    /** The flight of {@code player} ended because it may not fly where it is. */
    void left(Player player);
}
