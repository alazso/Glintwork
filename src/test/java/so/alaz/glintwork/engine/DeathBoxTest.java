package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeathBoxTest {

    private static final UUID STEVE = UUID.nameUUIDFromBytes(new byte[] {1});
    private static final UUID ALEX = UUID.nameUUIDFromBytes(new byte[] {2});

    private static DeathBox zombie(int xp) {
        return new DeathBox("zombie", null, xp, Set.of(), Set.of());
    }

    @Test
    void xpKeepsTheLargestRequestAndDoesNotCompound() {
        DeathBox box = zombie(10);

        assertThat(box.xp(3, 1000)).isTrue();
        assertThat(box.xp(2, 1000)).isFalse();
        assertThat(box.xp()).isEqualTo(30);
        assertThat(box.xp(6, 1000)).isTrue();
        assertThat(box.xp(6, 1000)).isFalse();

        assertThat(box.xp()).isEqualTo(60);
        assertThat(box.baseXp()).isEqualTo(10);
        assertThat(box.changed()).isTrue();
    }

    @Test
    void xpAddsAtMostMostPoints() {
        DeathBox boss = zombie(500);

        assertThat(boss.xp(6, 1000)).isTrue();
        assertThat(boss.xp()).isEqualTo(1500);

        DeathBox small = zombie(3);
        assertThat(small.xp(1.1, 1000)).isFalse();
        assertThat(small.xp(1.5, 1000)).isTrue();
        assertThat(small.xp()).isEqualTo(5);
        assertThat(small.xp(100, 1)).isFalse();
        assertThat(small.xp()).isEqualTo(5);
    }

    @Test
    void xpOfZeroStaysZero() {
        DeathBox box = zombie(0);

        assertThat(box.xp(100, 100_000)).isFalse();
        assertThat(box.xp()).isZero();
        assertThat(box.changed()).isFalse();
        assertThat(zombie(-4).baseXp()).isZero();
    }

    @Test
    void xpClampsAtTheLargestInt() {
        DeathBox box = zombie(Integer.MAX_VALUE - 10);

        assertThat(box.xp(2, 1000)).isTrue();

        assertThat(box.xp()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void aHeadIsTakenOnce() {
        DeathBox box = zombie(5);
        assertThat(box.changed()).isFalse();
        assertThat(box.head()).isNull();

        assertThat(box.head("zombie_head")).isTrue();
        assertThat(box.head("skeleton_skull")).isFalse();

        assertThat(box.head()).isEqualTo("zombie_head");
        assertThat(box.changed()).isTrue();
        assertThat(box.xp()).isEqualTo(5);
    }

    @Test
    void aHeadAlreadyInTheDropsIsSeen() {
        DeathBox box = new DeathBox("creeper", null, 5, Set.of("creeper_head", DeathBox.PLAYER_HEAD), Set.of(ALEX));

        assertThat(box.victimType()).isEqualTo("creeper");
        assertThat(box.player()).isNull();
        assertThat(box.holds("creeper_head")).isTrue();
        assertThat(box.holds("zombie_head")).isFalse();
        assertThat(box.holds(DeathBox.PLAYER_HEAD)).isTrue();
    }

    @Test
    void aPlayerHeadIsMatchedByTheVictimsId() {
        DeathBox carried = new DeathBox("player", STEVE, 7, Set.of(DeathBox.PLAYER_HEAD), Set.of(ALEX));
        DeathBox own = new DeathBox("player", STEVE, 7, Set.of(), Set.of(STEVE));

        assertThat(carried.player()).isEqualTo(STEVE);
        assertThat(carried.holds(DeathBox.PLAYER_HEAD)).isFalse();
        assertThat(own.holds(DeathBox.PLAYER_HEAD)).isTrue();
        assertThat(own.holds("zombie_head")).isFalse();
    }
}
