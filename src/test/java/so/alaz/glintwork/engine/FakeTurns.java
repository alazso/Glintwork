package so.alaz.glintwork.engine;

import java.util.ArrayList;
import java.util.List;

/** The turns of one projectile, kept in a list, owned by the calling thread while {@link #owned} is true. */
final class FakeTurns implements ProjectileTurns {

    /** The turns taken, in the order they were taken. */
    final List<String> taken = new ArrayList<>();
    /** Whether the calling thread owns the projectile. */
    boolean owned = true;

    @Override
    public boolean take(String turn) {
        if (taken.contains(turn)) {
            return false;
        }
        taken.add(turn);
        return true;
    }

    @Override
    public void giveBack(String turn) {
        if (!owned) {
            throw new IllegalStateException("the calling thread does not own the projectile");
        }
        taken.remove(turn);
    }

    @Override
    public boolean owned() {
        return owned;
    }
}
