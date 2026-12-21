package so.alaz.glintwork.mechanic;

import so.alaz.glintwork.hook.XpBars;
import so.alaz.glintwork.hook.XpMath;

/**
 * Plans a move of experience points from one bar to another, counted as {@link XpMath} counts them, so the points of
 * the two bars together are the same before and after the move.
 */
final class XpMove {

    private XpMove() {
    }

    /**
     * The bars after up to {@code points} move from {@code from} to {@code to}. A bar with fewer points gives all it
     * has, and a bar near {@link XpMath#MAX_POINTS} takes only what fits.
     *
     * @param points the most points to move
     * @throws IllegalArgumentException when {@code points} is below 1
     */
    static Result plan(XpBars.Bar from, XpBars.Bar to, long points) {
        if (points < 1) {
            throw new IllegalArgumentException("a move needs a point, not " + points);
        }
        if (!counted(from) || !counted(to)) {
            return new Refused(Reason.TOO_HIGH);
        }
        long held = XpMath.points(from.level(), from.progress());
        long has = XpMath.points(to.level(), to.progress());
        if (held <= 0) {
            return new Refused(Reason.NO_POINTS);
        }
        if (has >= XpMath.MAX_POINTS) {
            return new Refused(Reason.FULL);
        }
        long moved = Math.min(points, Math.min(held, XpMath.MAX_POINTS - has));
        return new Moved(moved, bar(held - moved), bar(has + moved));
    }

    /** Whether {@link XpMath} counts the points of {@code bar}. */
    private static boolean counted(XpBars.Bar bar) {
        return bar.level() >= 0 && bar.level() <= XpMath.MAX_LEVEL;
    }

    private static XpBars.Bar bar(long points) {
        XpMath.Split split = XpMath.split(points);
        return new XpBars.Bar(split.level(), split.progress());
    }

    /** What a planned move gives. */
    sealed interface Result permits Moved, Refused {
    }

    /**
     * A move the bars allow.
     *
     * @param points the points that move, at least 1
     * @param from the bar that gives them, after the move
     * @param to the bar that takes them, after the move
     */
    record Moved(long points, XpBars.Bar from, XpBars.Bar to) implements Result {
    }

    /** A move the bars refuse, and why. */
    record Refused(Reason reason) implements Result {
    }

    /** Why the bars refuse a move. */
    enum Reason {
        /** A level is below 0 or above {@link XpMath#MAX_LEVEL}, so its points are not counted. */
        TOO_HIGH,
        /** The bar that gives holds no points. */
        NO_POINTS,
        /** The bar that takes holds the most points that are counted. */
        FULL
    }
}
