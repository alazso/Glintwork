package so.alaz.glintwork.mechanic.bukkit;

import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.mechanic.Rage;
import so.alaz.glintwork.mechanic.RageView;

/**
 * Shows the rage of a player above the hotbar with the line {@value #BAR} of the language file, once for each hit
 * that built it. It shows nothing to a mob, nothing under {@code display: none} and nothing when the line is empty,
 * and it keeps nothing of a holder. It has no way to write in chat.
 */
public final class BukkitRageView implements RageView {

    /** The key of the line that shows the rage of a player above the hotbar. */
    public static final String BAR = "combat.rage.bar";

    /** Gives the lines of the language file. */
    @FunctionalInterface
    public interface Lines {

        /**
         * The line {@code key} in the language of {@code player}, with {@code tags} put in, or {@code null} when the
         * language file leaves it empty.
         */
        @Nullable Component line(Player player, String key, Map<String, String> tags);
    }

    private final Lines lines;

    /** @param lines gives the lines of the language file */
    public BukkitRageView(Lines lines) {
        this.lines = lines;
    }

    @Override
    public void shown(LivingEntity holder, Shown shown) {
        if (!(holder instanceof Player player) || !Rage.ACTION_BAR.equals(shown.display())) {
            return;
        }
        Component line = lines.line(player, BAR, shown.tags());
        if (line != null) {
            player.sendActionBar(line);
        }
    }

    @Override
    public void forget(UUID holder) {
    }
}
