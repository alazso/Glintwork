package so.alaz.glintwork.config;

import java.util.Locale;
import java.util.Objects;

/**
 * The settings of relations.
 *
 * @param scoreboardTeams which scoreboard teams make their members friends
 */
public record RelationSettings(Teams scoreboardTeams) {

    /** The settings of the shipped {@code config.yml}. */
    public static final RelationSettings DEFAULTS = new RelationSettings(Teams.FRIENDLY_FIRE_OFF);

    /** Checks that the value is set. */
    public RelationSettings {
        Objects.requireNonNull(scoreboardTeams, "scoreboardTeams");
    }

    /** Which scoreboard teams count. */
    public enum Teams {
        /** Teams with friendly fire off. */
        FRIENDLY_FIRE_OFF,
        /** Every team. */
        ALL,
        /** No team is read. */
        OFF;

        /** The value of the key in {@code config.yml}. */
        public String id() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }

        /**
         * The value whose id is {@code id}.
         *
         * @throws IllegalArgumentException when no value has that id
         */
        public static Teams of(String id) {
            for (Teams teams : values()) {
                if (teams.id().equals(id)) {
                    return teams;
                }
            }
            throw new IllegalArgumentException(id + " is not a team rule");
        }
    }
}
