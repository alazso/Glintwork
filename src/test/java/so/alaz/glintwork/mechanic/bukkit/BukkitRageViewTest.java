package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.mechanic.Rage;
import so.alaz.glintwork.mechanic.RageView;

class BukkitRageViewTest {

    private final Player steve = mock(Player.class);
    private final Component line = Component.text("Rage x1.2 (1/5)");
    private final List<String> asked = new ArrayList<>();
    /** The line the language file gives, or {@code null} for an empty one. */
    private Component given = line;
    private final BukkitRageView view = new BukkitRageView((player, key, tags) -> {
        asked.add(key + " " + tags);
        return given;
    });

    private static RageView.Shown shown(String display) {
        return new RageView.Shown(display, 1.2, 1, 5);
    }

    @Test
    void theActionBarShowsTheRageAndNothingGoesToChat() {
        view.shown(steve, shown(Rage.ACTION_BAR));

        verify(steve).sendActionBar(line);
        verifyNoMoreInteractions(steve);
        assertThat(asked).singleElement().asString().startsWith(BukkitRageView.BAR + " ");
        assertThat(asked.getFirst()).contains("multiplier=1.2", "hits=1", "most=5");
    }

    @Test
    void anEmptyLineShowsNothing() {
        given = null;

        view.shown(steve, shown(Rage.ACTION_BAR));

        assertThat(asked).hasSize(1);
        verifyNoInteractions(steve);
    }

    @Test
    void aDisplayOfNoneShowsNothing() {
        view.shown(steve, shown(Rage.NONE));

        assertThat(asked).isEmpty();
        verifyNoInteractions(steve);
    }

    @Test
    void aMobHolderIsShownNothing() {
        Zombie zombie = mock(Zombie.class);

        view.shown(zombie, shown(Rage.ACTION_BAR));
        view.forget(UUID.randomUUID());

        assertThat(asked).isEmpty();
        verifyNoInteractions(zombie);
    }

    @Test
    void theViewHasNoWayToWriteInChat() throws Exception {
        String source = Files.readString(
            Path.of("src/main/java/so/alaz/glintwork/mechanic/bukkit/BukkitRageView.java"));

        assertThat(source).contains("sendActionBar(").doesNotContain("sendMessage(", "sendRichMessage(",
            "sendPlainMessage(", "sendRawMessage(", "spigot()", "broadcast");
    }
}
