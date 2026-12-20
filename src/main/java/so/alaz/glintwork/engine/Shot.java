package so.alaz.glintwork.engine;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The shot a projectile belongs to, as captured at its launch. The projectiles one shooter launches with one hand in
 * one tick, such as the three arrows of Multishot, are one shot, led by the first of them.
 *
 * @param id the id of the shot: the id of the projectile the shot began with
 * @param projectile the id of this projectile
 * @param extra whether this projectile is not the one the shot began with
 * @param made whether an enchantment launched this projectile, rather than the launcher
 * @param launcher the key of the launcher's item type, such as {@code minecraft:crossbow}, or {@code null} when the
 *     record does not name one
 */
public record Shot(UUID id, UUID projectile, boolean extra, boolean made, @Nullable String launcher) {

    /** Checks that both ids are set. */
    public Shot {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(projectile, "projectile");
    }
}
