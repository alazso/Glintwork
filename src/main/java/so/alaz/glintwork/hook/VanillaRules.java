package so.alaz.glintwork.hook;

import org.jspecify.annotations.Nullable;

/** The vanilla rules that stop one entity from affecting another, in the order the server applies them. */
public final class VanillaRules {

    private VanillaRules() {
    }

    /**
     * What the rules read.
     *
     * @param targetGone whether the target is dead or no longer valid
     * @param invulnerable whether the target is invulnerable
     * @param gameMode the name of the game mode of the target, such as {@code CREATIVE}, or {@code null} when it is
     *     not a player
     * @param twoPlayers whether the actor and the target are both players
     * @param pvp the PvP game rule of the world of the target, or {@code null} when it was not read
     * @param world the name of the world of the target
     * @param actorTeam the team of the actor on the scoreboard of the actor, or {@code null} when it has none or it
     *     could not be read
     */
    public record Facts(boolean targetGone, boolean invulnerable, @Nullable String gameMode, boolean twoPlayers,
                        @Nullable Boolean pvp, String world, @Nullable Team actorTeam) {

        /** Facts under which no rule applies, between a player and a mob in {@code world}. */
        public static Facts clear(String world) {
            return new Facts(false, false, null, false, null, world, null);
        }
    }

    /**
     * A scoreboard team.
     *
     * @param name the name of the team
     * @param friendlyFire whether its members may hurt each other
     * @param hasTarget whether the target is on it
     */
    public record Team(String name, boolean friendlyFire, boolean hasTarget) {
    }

    /**
     * The reason the first rule that applies gives. The game mode is read before {@code invulnerable}, which on some
     * server versions is also true for a player in creative mode. The PvP and team rules apply only between two
     * players.
     *
     * @return a clause that fits after a colon, or {@code null} when no rule applies
     */
    public static @Nullable String denial(Facts facts) {
        if (facts.targetGone()) {
            return "the target is dead or gone";
        }
        if ("CREATIVE".equals(facts.gameMode())) {
            return "the target is in creative mode";
        }
        if ("SPECTATOR".equals(facts.gameMode())) {
            return "the target is in spectator mode";
        }
        if (facts.invulnerable()) {
            return "the target is invulnerable";
        }
        if (!facts.twoPlayers()) {
            return null;
        }
        if (Boolean.FALSE.equals(facts.pvp())) {
            return "PvP is off in the world " + facts.world();
        }
        Team team = facts.actorTeam();
        if (team != null && !team.friendlyFire() && team.hasTarget()) {
            return "both are on the team " + team.name() + ", which has friendly fire off";
        }
        return null;
    }
}
