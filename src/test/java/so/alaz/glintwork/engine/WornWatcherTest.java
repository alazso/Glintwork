package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.Collections;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class WornWatcherTest {

    @Test
    void noneTouchesNoPlayer() {
        Player player = Fakes.player("Steve");

        assertThatCode(() -> {
            WornWatcher.NONE.worn(player, Collections.emptySortedSet());
            WornWatcher.NONE.left(player);
        }).doesNotThrowAnyException();
    }
}
