package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.ProjectileLines;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.bukkit.ShotFriends.Reach;

class ShotFriendsTest {

    private static final UUID SHOT = id("shot");
    private static final UUID OTHER_SHOT = id("other shot");
    private static final UUID ARROW = id("arrow");
    private static final UUID SIDE = id("side arrow");
    private static final UUID ALEX = id("Alex");
    private static final UUID SAM = id("Sam");
    private static final String TWO_UNCHECKED = ", 2 reached unchecked while the record of shots was full";

    private final AtomicLong clock = new AtomicLong(1_000);
    private final ProjectileStats stats = new ProjectileStats();
    private final ShotFriends friends = new ShotFriends(clock::get, stats);

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private void later(Duration by) {
        clock.addAndGet(by.toNanos());
    }

    @Test
    void aShotReachesEachFriendOnce() {
        assertThat(friends.reach(SHOT, ARROW, ALEX)).isEqualTo(Reach.FIRST);
        assertThat(friends.reach(SHOT, SIDE, ALEX)).isEqualTo(Reach.OTHER);
        later(Duration.ofSeconds(29));
        assertThat(friends.reach(SHOT, ARROW, ALEX)).isEqualTo(Reach.SAME);
        assertThat(friends.reach(SHOT, ARROW, SAM)).isEqualTo(Reach.FIRST);
        assertThat(friends.size()).isEqualTo(2);
    }

    @Test
    void aProjectileReachingAFriendAgainIsTheSameAndAnotherOfTheShotIsOther() {
        assertThat(friends.reach(SHOT, ARROW, ALEX)).isEqualTo(Reach.FIRST);
        assertThat(friends.reach(SHOT, ARROW, ALEX)).isEqualTo(Reach.SAME);
        assertThat(friends.reach(SHOT, SIDE, ALEX)).isEqualTo(Reach.OTHER);
        assertThat(friends.reach(SHOT, SIDE, ALEX)).isEqualTo(Reach.SAME);
        assertThat(friends.reach(SHOT, ARROW, ALEX)).isEqualTo(Reach.SAME);
        assertThat(friends.size()).isOne();
    }

    @Test
    void anotherShotReachesTheSameFriendAgain() {
        assertThat(friends.reach(SHOT, ARROW, ALEX)).isEqualTo(Reach.FIRST);
        assertThat(friends.reach(OTHER_SHOT, SIDE, ALEX)).isEqualTo(Reach.FIRST);
        assertThat(friends.reach(OTHER_SHOT, ARROW, ALEX)).isEqualTo(Reach.OTHER);
    }

    @Test
    void aReleasedFriendMayBeReachedAgainByTheShot() {
        friends.reach(SHOT, ARROW, ALEX);
        friends.reach(SHOT, ARROW, SAM);

        friends.release(SHOT, ALEX);
        friends.release(OTHER_SHOT, SAM);

        assertThat(friends.reach(SHOT, SIDE, ALEX)).isEqualTo(Reach.FIRST);
        assertThat(friends.reach(SHOT, ARROW, ALEX)).isEqualTo(Reach.OTHER);
        assertThat(friends.reach(SHOT, SIDE, SAM)).isEqualTo(Reach.OTHER);
    }

    @Test
    void aRecordOlderThan30SecondsIsDroppedWhenAnotherIsKept() {
        friends.reach(SHOT, ARROW, ALEX);
        later(ShotFriends.KEPT);

        assertThat(friends.reach(OTHER_SHOT, ARROW, SAM)).isEqualTo(Reach.FIRST);
        assertThat(friends.size()).isEqualTo(1);
        assertThat(friends.reach(SHOT, ARROW, ALEX)).isEqualTo(Reach.FIRST);
        assertThat(friends.reach(SHOT, SIDE, ALEX)).isEqualTo(Reach.OTHER);
    }

    @Test
    void aRecordOlderThan30SecondsCountsAsNotReached() {
        friends.reach(SHOT, ARROW, ALEX);
        friends.reach(SHOT, SIDE, ALEX);
        later(ShotFriends.KEPT);

        assertThat(friends.reach(SHOT, SIDE, ALEX)).isEqualTo(Reach.FIRST);
        assertThat(friends.reach(SHOT, ARROW, ALEX)).isEqualTo(Reach.OTHER);
        assertThat(friends.reach(SHOT, SIDE, ALEX)).isEqualTo(Reach.SAME);
    }

    @Test
    void aFullRecordReachesWithoutTheCheckAndCountsIt() {
        for (int shot = 0; shot < ShotFriends.MOST; shot++) {
            assertThat(friends.reach(id("shot " + shot), ARROW, ALEX)).isEqualTo(Reach.FIRST);
        }

        assertThat(friends.reach(SHOT, ARROW, SAM)).isEqualTo(Reach.FIRST);
        assertThat(friends.reach(SHOT, ARROW, SAM)).isEqualTo(Reach.FIRST);
        assertThat(friends.reach(id("shot 7"), SIDE, ALEX)).isEqualTo(Reach.OTHER);

        assertThat(ProjectileLines.value(stats, "Friends")).endsWith(TWO_UNCHECKED);
        assertThat(friends.size()).isEqualTo(ShotFriends.MOST);

        later(ShotFriends.KEPT);
        assertThat(friends.reach(SHOT, ARROW, SAM)).isEqualTo(Reach.FIRST);
        assertThat(friends.reach(SHOT, SIDE, SAM)).isEqualTo(Reach.OTHER);
        assertThat(friends.size()).isEqualTo(1);
        assertThat(ProjectileLines.value(stats, "Friends")).endsWith(TWO_UNCHECKED);
    }
}
