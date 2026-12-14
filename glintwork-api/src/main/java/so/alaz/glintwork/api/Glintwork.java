package so.alaz.glintwork.api;

/**
 * The entry point of the Glintwork API. The plugin registers one instance with the server's services manager while it
 * is enabled:
 *
 * <pre>{@code
 * Glintwork glintwork = Bukkit.getServicesManager().load(Glintwork.class);
 * }</pre>
 *
 * The result is {@code null} when Glintwork is not installed or not enabled.
 */
public interface Glintwork {

    /**
     * Returns the version of the running plugin, as written in its descriptor.
     *
     * @return the plugin version, never empty
     */
    String version();
}
