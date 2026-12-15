package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.OptionalLong;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PurchaseGuardTest {

    private static final UUID STEVE = new UUID(1, 1);
    private static final UUID ALEX = new UUID(2, 2);

    private final PurchaseGuard guard = new PurchaseGuard();

    @Test
    void aSecondEnterIsRefusedUntilLeave() {
        OptionalLong first = guard.enter(STEVE);

        assertThat(first).isPresent();
        assertThat(guard.held(STEVE)).isTrue();
        assertThat(guard.enter(STEVE)).isEmpty();
        guard.leave(STEVE, first.getAsLong());
        assertThat(guard.held(STEVE)).isFalse();
        assertThat(guard.enter(STEVE)).isPresent();
    }

    @Test
    void playersDoNotBlockEachOther() {
        guard.enter(STEVE);

        assertThat(guard.enter(ALEX)).isPresent();
        assertThat(guard.held(ALEX)).isTrue();
    }

    @Test
    void forgetReleasesTheHold() {
        guard.enter(STEVE);

        guard.forget(STEVE);
        guard.forget(ALEX);

        assertThat(guard.held(STEVE)).isFalse();
        assertThat(guard.enter(STEVE)).isPresent();
    }

    @Test
    void anOldTokenDoesNotReleaseANewerHold() {
        long old = guard.enter(STEVE).getAsLong();
        guard.forget(STEVE);
        long newer = guard.enter(STEVE).getAsLong();

        guard.leave(STEVE, old);
        assertThat(guard.held(STEVE)).isTrue();
        assertThat(guard.enter(STEVE)).isEmpty();
        guard.leave(STEVE, newer);

        assertThat(newer).isNotEqualTo(old);
        assertThat(guard.held(STEVE)).isFalse();
    }
}
