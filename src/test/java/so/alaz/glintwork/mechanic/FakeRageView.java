package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.entity.LivingEntity;

/** A rage view that records what it shows and forgets, for tests without a server. */
public final class FakeRageView implements RageView {

    /**
     * What the view was asked, in order: {@code shown <holder> <display> x<multiplier> <hits>/<most>} and
     * {@code forget <id>}.
     */
    public final List<String> calls = new ArrayList<>();

    @Override
    public void shown(LivingEntity holder, Shown shown) {
        calls.add("shown " + holder.getName() + " " + shown.display() + " x" + Rage.times(shown.multiplier()) + " "
            + shown.hits() + "/" + shown.most());
    }

    @Override
    public void forget(UUID holder) {
        calls.add("forget " + holder);
    }
}
