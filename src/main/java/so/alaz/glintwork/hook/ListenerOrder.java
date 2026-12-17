package so.alaz.glintwork.hook;

import java.util.List;

/** Which of two plugins handles an event first at one priority, for diagnostics. */
public final class ListenerOrder {

    private ListenerOrder() {
    }

    /**
     * The order of the first handler of {@code self} and of {@code other} at one priority.
     *
     * @param plugins the name of the plugin of each handler, in the order the handlers run
     * @return {@code <other> before <self>}, {@code <self> before <other>}, or {@code <name> has none} for the first
     *     of the two without a handler
     */
    public static String line(List<String> plugins, String self, String other) {
        int mine = plugins.indexOf(self);
        int theirs = plugins.indexOf(other);
        if (theirs < 0) {
            return other + " has none";
        }
        if (mine < 0) {
            return self + " has none";
        }
        return theirs < mine ? other + " before " + self : self + " before " + other;
    }
}
