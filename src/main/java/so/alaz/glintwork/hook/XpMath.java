package so.alaz.glintwork.hook;

/** The experience math of the game in whole numbers: points for a level, and the level a number of points is. */
public final class XpMath {

    /** The highest level whose points this class counts. Its total is the last one below 2 to the power of 31. */
    public static final int MAX_LEVEL = 21863;
    /** The most points this class counts: level {@link #MAX_LEVEL} with one point missing to the next level. */
    public static final long MAX_POINTS = 2_147_604_551L;

    private XpMath() {
    }

    /**
     * The points that lead from {@code level} to the next one.
     *
     * @throws IllegalArgumentException when the level is under 0 or above {@link #MAX_LEVEL}
     */
    public static int need(int level) {
        check(level);
        if (level >= 30) {
            return 9 * level - 158;
        }
        return level >= 15 ? 5 * level - 38 : 2 * level + 7;
    }

    /**
     * The points that lead from nothing to {@code level} with an empty bar.
     *
     * @throws IllegalArgumentException when the level is under 0 or above {@link #MAX_LEVEL}
     */
    public static long total(int level) {
        check(level);
        long wide = level;
        if (level <= 16) {
            return wide * wide + 6 * wide;
        }
        return level <= 31 ? (5 * wide * wide - 81 * wide + 720) / 2 : (9 * wide * wide - 325 * wide + 4440) / 2;
    }

    /**
     * The points of a player at {@code level} whose bar is filled to {@code progress}, from 0 to 1. A full bar
     * counts every point of the level.
     *
     * @throws IllegalArgumentException when the level is under 0 or above {@link #MAX_LEVEL}
     */
    public static long points(int level, float progress) {
        return total(level) + Math.round(need(level) * progress);
    }

    /**
     * The level {@code points} reach and the points that go into the bar of that level.
     *
     * @throws IllegalArgumentException when the points are under 0 or above {@link #MAX_POINTS}
     */
    public static Split split(long points) {
        if (points < 0 || points > MAX_POINTS) {
            throw new IllegalArgumentException(points + " is not from 0 to " + MAX_POINTS);
        }
        int level;
        if (points <= 352) {
            level = (int) (root(points + 9) - 3);
        } else if (points <= 1507) {
            level = (int) ((81 + root(40 * points - 7839)) / 10);
        } else {
            level = (int) ((325 + root(72 * points - 54215)) / 18);
        }
        return new Split(level, (int) (points - total(level)));
    }

    /** The whole part of the square root of {@code value}. */
    private static long root(long value) {
        long root = (long) Math.sqrt(value);
        while (root * root > value) {
            root--;
        }
        while ((root + 1) * (root + 1) <= value) {
            root++;
        }
        return root;
    }

    private static void check(int level) {
        if (level < 0 || level > MAX_LEVEL) {
            throw new IllegalArgumentException(level + " is not a level from 0 to " + MAX_LEVEL);
        }
    }

    /**
     * A level and the points in its bar.
     *
     * @param level the level
     * @param into the points in the bar, fewer than the level needs
     */
    public record Split(int level, int into) {

        /** How far the bar is filled, from 0 to under 1. */
        public float progress() {
            return (float) into / need(level);
        }
    }
}
