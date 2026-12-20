package so.alaz.glintwork.engine;

/**
 * The turns one projectile took: which bindings it already let start an enchantment under the {@code per} option of
 * a projectile trigger. A turn is a text such as {@code shot:boom#0#projectile_hit}. The turns live as long as the
 * projectile.
 */
public interface ProjectileTurns {

    /**
     * Takes {@code turn}. Runs on the thread that owns the projectile.
     *
     * @return {@code true} when the turn was free and is now taken, {@code false} when the projectile already took it
     */
    boolean take(String turn);

    /**
     * Gives {@code turn} back, so it may be taken again; nothing happens when it is not taken. Runs on the thread that
     * owns the projectile.
     */
    void giveBack(String turn);

    /** Whether the calling thread owns the projectile, so it may give a turn back. Callable from any thread. */
    boolean owned();
}
