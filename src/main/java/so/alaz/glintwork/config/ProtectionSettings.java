package so.alaz.glintwork.config;

import java.util.Locale;
import java.util.Objects;

/**
 * The settings of protection.
 *
 * @param unhookedPvpCheck what decides an effect on another entity that no rule and no protection plugin denied
 */
public record ProtectionSettings(Fallback unhookedPvpCheck) {

    /** The settings of the shipped {@code config.yml}. */
    public static final ProtectionSettings DEFAULTS = new ProtectionSettings(Fallback.PROBE);

    /** Checks that the fallback is set. */
    public ProtectionSettings {
        Objects.requireNonNull(unhookedPvpCheck, "unhookedPvpCheck");
    }

    /** What decides an effect on another entity that has no server event. */
    public enum Fallback {
        /** One damage event of 0 from the actor to the target, which plugins may cancel. */
        PROBE,
        /** Every such effect stops. */
        DENY,
        /** Every such effect happens. */
        ALLOW;

        /** The value of the key in {@code config.yml}. */
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
