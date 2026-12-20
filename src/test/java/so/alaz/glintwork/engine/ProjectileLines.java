package so.alaz.glintwork.engine;

/** Reads the diagnostics lines of a {@link ProjectileStats} by their labels. */
public final class ProjectileLines {

    private ProjectileLines() {
    }

    /** The value of the line of {@code stats} labelled {@code label}; throws when it has none. */
    public static String value(ProjectileStats stats, String label) {
        return stats.lines().stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow().value();
    }
}
