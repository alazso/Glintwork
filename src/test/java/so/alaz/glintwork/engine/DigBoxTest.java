package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DigBoxTest {

    @Test
    void aNewBoxAsksNothingAndKeepsWhatTheServerDecided() {
        DigBox slow = new DigBox(false);
        DigBox instant = new DigBox(true);

        assertThat(slow.asked()).isFalse();
        assertThat(slow.instant()).isFalse();
        assertThat(instant.asked()).isFalse();
        assertThat(instant.instant()).isTrue();
    }

    @Test
    void breakNowAsksOnceAndLeavesWhatTheServerDecided() {
        DigBox box = new DigBox(false);

        box.breakNow();
        box.breakNow();

        assertThat(box.asked()).isTrue();
        assertThat(box.instant()).isFalse();
    }
}
