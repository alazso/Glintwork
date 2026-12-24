package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class KitCommandsTest {

    private static final UUID STEVE = new UUID(3, 4);

    private final List<Runnable> tasks = new ArrayList<>();
    private final List<String> ran = new ArrayList<>();
    private final List<String> logged = new ArrayList<>();
    private boolean accepting = true;
    private @Nullable String unknown;
    private @Nullable String throwing;
    private final KitCommands commands = new KitCommands(task -> {
        if (accepting) {
            tasks.add(task);
        }
        return accepting;
    }, line -> {
        ran.add(line);
        if (line.equals(throwing)) {
            throw new IllegalStateException("no such world");
        }
        return !line.equals(unknown);
    }, logged::add);

    private static KitClaim.Claimed claimed(String name, String... lines) {
        Kit kit = new Kit("scout", true, 0, Duration.ZERO, false, new Kit.Icon("chest", false, null, List.of()),
            List.of(), List.of(), List.of(lines), List.of());
        return new KitClaim.Claimed(STEVE, name, kit);
    }

    @Test
    void theCommandsRunInFileOrderInOneTaskOfTheGlobalThread() {
        commands.run(claimed("Steve", "say hi <player>", "fly <player> on", "tag <uuid> add scout"));

        assertThat(ran).isEmpty();
        assertThat(tasks).hasSize(1);
        tasks.getFirst().run();
        assertThat(ran).containsExactly("say hi Steve", "fly Steve on", "tag " + STEVE + " add scout");
        assertThat(logged).isEmpty();
    }

    @Test
    void aNameIsPutInAsPlainText() {
        commands.run(claimed("*Steve $1 \\Jr", "say <player> and <player>", "say <uuid><player>"));
        tasks.getFirst().run();

        assertThat(ran).containsExactly("say *Steve $1 \\Jr and *Steve $1 \\Jr", "say " + STEVE + "*Steve $1 \\Jr");
    }

    @Test
    void aNameThatHoldsTheOtherPlaceholderIsNotFilledTwice() {
        commands.run(claimed("<uuid>", "say <player>"));
        tasks.getFirst().run();

        assertThat(ran).containsExactly("say <uuid>");
    }

    @Test
    void aCommandTheServerDoesNotKnowIsLoggedAndTheNextOneStillRuns() {
        unknown = "fly Steve";

        commands.run(claimed("Steve", "fly <player>", "say hi"));
        tasks.getFirst().run();

        assertThat(ran).containsExactly("fly Steve", "say hi");
        assertThat(logged).singleElement().asString().contains("scout", "\"fly Steve\"", "Steve", "no command");
    }

    @Test
    void aCommandThatThrowsIsLoggedAndTheNextOneStillRuns() {
        throwing = "fly Steve";

        commands.run(claimed("Steve", "fly <player>", "say hi"));
        tasks.getFirst().run();

        assertThat(ran).containsExactly("fly Steve", "say hi");
        assertThat(logged).singleElement().asString().contains("scout", "\"fly Steve\"", "no such world");
    }

    @Test
    void aKitWithoutCommandsAsksForNoTask() {
        commands.run(claimed("Steve"));

        assertThat(tasks).isEmpty();
        assertThat(logged).isEmpty();
    }

    @Test
    void commandsTheServerTakesNoTaskForAreLogged() {
        accepting = false;

        commands.run(claimed("Steve", "say hi", "say bye"));

        assertThat(ran).isEmpty();
        assertThat(logged).singleElement().asString().contains("scout", "Steve", "2 commands");
    }
}
