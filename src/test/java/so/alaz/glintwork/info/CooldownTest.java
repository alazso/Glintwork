package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class CooldownTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.EPOCH);
    private final Cooldown cooldown = new Cooldown(now::get, Duration.ofSeconds(1));

    @Test
    void aPlayerPassesOncePerPeriod() {
        UUID alex = UUID.randomUUID();
        UUID sam = UUID.randomUUID();

        assertThat(cooldown.pass(alex)).isTrue();
        assertThat(cooldown.pass(alex)).isFalse();
        assertThat(cooldown.pass(sam)).isTrue();
        now.set(Instant.EPOCH.plusMillis(999));
        assertThat(cooldown.pass(alex)).isFalse();
        now.set(Instant.EPOCH.plusSeconds(1));
        assertThat(cooldown.pass(alex)).isTrue();
        assertThat(cooldown.pass(alex)).isFalse();
    }

    @Test
    void aForgottenPlayerPassesAgainAndIsNoLongerHeld() {
        UUID alex = UUID.randomUUID();
        UUID sam = UUID.randomUUID();
        cooldown.pass(alex);
        cooldown.pass(sam);

        cooldown.forget(alex);

        assertThat(cooldown.size()).isEqualTo(1);
        assertThat(cooldown.pass(alex)).isTrue();
        assertThat(cooldown.pass(sam)).isFalse();
        cooldown.forget(UUID.randomUUID());
        assertThat(cooldown.size()).isEqualTo(2);
    }

    @Test
    void expiredPlayersAreDroppedOnceManyAreHeld() {
        for (int player = 0; player < Cooldown.PRUNE_AT; player++) {
            cooldown.pass(UUID.randomUUID());
        }
        assertThat(cooldown.size()).isEqualTo(Cooldown.PRUNE_AT);

        now.set(Instant.EPOCH.plusSeconds(5));
        cooldown.pass(UUID.randomUUID());

        assertThat(cooldown.size()).isEqualTo(1);
    }
}
