package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.junit.jupiter.api.Test;

class EventsTest {

    private static final HandlerList HANDLERS = new HandlerList();

    static final class Ping extends Event {

        @Override
        public HandlerList getHandlers() {
            return HANDLERS;
        }
    }

    private final List<String> ran = new ArrayList<>();

    final class NeedsServer implements Listener {

        @EventHandler(priority = EventPriority.HIGH)
        public void onPing(Ping ping) {
            ran.add("needs-server");
            throw new NoClassDefFoundError("org/bukkit/Sound");
        }
    }

    final class Fails implements Listener {

        @EventHandler(priority = EventPriority.HIGH)
        public void onPing(Ping ping) {
            ran.add("fails");
            throw new IllegalStateException("broken");
        }
    }

    final class Watches implements Listener {

        @EventHandler(priority = EventPriority.MONITOR)
        public void onPing(Ping ping) {
            ran.add("watches");
        }
    }

    @Test
    void aHandlerThatNeedsAServerIsWrittenDownAndTheLaterOnesRun() {
        Events events = new Events();
        events.add(new NeedsServer());
        events.add(new Watches());

        events.post(new Ping());

        assertThat(ran).containsExactly("needs-server", "watches");
        assertThat(events.needsServer).containsExactly("NeedsServer.onPing");
    }

    @Test
    void aFailureIsThrownOnceEveryHandlerRan() {
        Events events = new Events();
        events.add(new Fails());
        events.add(new Fails());
        events.add(new Watches());

        assertThatThrownBy(() -> events.post(new Ping())).isInstanceOf(IllegalStateException.class)
            .hasMessage("broken").satisfies(thrown -> assertThat(thrown.getSuppressed()).hasSize(1));
        assertThat(ran).containsExactly("fails", "fails", "watches");
    }

    @Test
    void oneFailureThrownByTwoHandlersIsThrownOnceAndNotSuppressedInItself() {
        IllegalStateException shared = new IllegalStateException("shared");
        Listener throwsShared = new Listener() {
            @EventHandler
            public void onPing(Ping ping) {
                ran.add("shared");
                throw shared;
            }
        };
        Events events = new Events();
        events.add(throwsShared);
        events.add(throwsShared);
        events.add(new Watches());

        assertThatThrownBy(() -> events.post(new Ping())).isSameAs(shared)
            .satisfies(thrown -> assertThat(thrown.getSuppressed()).isEmpty());
        assertThat(ran).containsExactly("shared", "shared", "watches");
    }
}
