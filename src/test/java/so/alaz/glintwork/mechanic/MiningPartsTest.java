package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

class MiningPartsTest {

    private static final UUID PLAYER = UUID.randomUUID();
    private static final UUID WORLD = UUID.randomUUID();

    @Test
    void theRecordOfADigIsTakenOnceAndOnlyForItsBlock() {
        MinedFaces faces = new MinedFaces();
        faces.record(PLAYER, WORLD, 1, 2, 3, BlockFace.NORTH);

        assertThat(faces.take(PLAYER, WORLD, 1, 2, 4)).isEmpty();
        assertThat(faces.take(PLAYER, UUID.randomUUID(), 1, 2, 3)).isEmpty();
        assertThat(faces.take(UUID.randomUUID(), WORLD, 1, 2, 3)).isEmpty();
        assertThat(faces.take(PLAYER, WORLD, 1, 2, 3)).contains(BlockFace.NORTH);
        assertThat(faces.take(PLAYER, WORLD, 1, 2, 3)).isEmpty();

        faces.record(PLAYER, WORLD, 1, 2, 3, BlockFace.SELF);
        assertThat(faces.take(PLAYER, WORLD, 1, 2, 3)).isEmpty();
        faces.record(PLAYER, WORLD, 1, 2, 3, BlockFace.UP);
        faces.record(PLAYER, WORLD, 5, 2, 3, BlockFace.DOWN);
        assertThat(faces.take(PLAYER, WORLD, 1, 2, 3)).isEmpty();
        faces.forget(PLAYER);
        assertThat(faces.take(PLAYER, WORLD, 5, 2, 3)).isEmpty();
    }

    @Test
    void aDigRecordIsForgottenOnlyForItsBlock() {
        MinedFaces faces = new MinedFaces();
        UUID other = UUID.randomUUID();
        faces.record(PLAYER, WORLD, 1, 2, 3, BlockFace.NORTH);
        faces.record(other, WORLD, 1, 2, 3, BlockFace.UP);

        faces.forget(PLAYER, WORLD, 1, 2, 4);
        faces.forget(PLAYER, UUID.randomUUID(), 1, 2, 3);
        assertThat(faces.take(PLAYER, WORLD, 1, 2, 3)).contains(BlockFace.NORTH);

        faces.record(PLAYER, WORLD, 1, 2, 3, BlockFace.NORTH);
        faces.forget(PLAYER, WORLD, 1, 2, 3);
        assertThat(faces.take(PLAYER, WORLD, 1, 2, 3)).isEmpty();
        assertThat(faces.take(other, WORLD, 1, 2, 3)).contains(BlockFace.UP);

        faces.forget(PLAYER, WORLD, 1, 2, 3);
        assertThat(faces.take(PLAYER, WORLD, 1, 2, 3)).isEmpty();
    }

    @Test
    void theFaceAPlayerLooksAtFollowsPitchThenYaw() {
        assertThat(Faces.looking(60, 0)).isEqualTo(BlockFace.UP);
        assertThat(Faces.looking(-60, 0)).isEqualTo(BlockFace.DOWN);
        assertThat(Faces.looking(0, 0)).isEqualTo(BlockFace.NORTH);
        assertThat(Faces.looking(0, 90)).isEqualTo(BlockFace.EAST);
        assertThat(Faces.looking(0, 180)).isEqualTo(BlockFace.SOUTH);
        assertThat(Faces.looking(0, -90)).isEqualTo(BlockFace.WEST);
        assertThat(Faces.looking(45, 270)).isEqualTo(BlockFace.WEST);
    }

    @Test
    void eachFaceSpansAPlaneAndDigsIntoTheBlock() {
        assertThat(Faces.axes(BlockFace.UP)).containsExactly(new Pos(1, 0, 0), new Pos(0, 0, 1));
        assertThat(Faces.axes(BlockFace.SOUTH)).containsExactly(new Pos(1, 0, 0), new Pos(0, 1, 0));
        assertThat(Faces.axes(BlockFace.EAST)).containsExactly(new Pos(0, 0, 1), new Pos(0, 1, 0));
        assertThat(Faces.dig(BlockFace.UP)).isEqualTo(new Pos(0, -1, 0));
        assertThat(Faces.dig(BlockFace.WEST)).isEqualTo(new Pos(1, 0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> Faces.axes(BlockFace.NORTH_EAST));
    }

    @Test
    void aPositionHasTwentySixNeighboursByYThenXThenZ() {
        Pos pos = new Pos(4, 64, -2);

        List<Pos> around = pos.around();

        assertThat(around).hasSize(26).doesNotHaveDuplicates().doesNotContain(pos)
            .allSatisfy(near -> {
                assertThat(Math.abs(near.x() - pos.x())).isLessThanOrEqualTo(1);
                assertThat(Math.abs(near.y() - pos.y())).isLessThanOrEqualTo(1);
                assertThat(Math.abs(near.z() - pos.z())).isLessThanOrEqualTo(1);
            })
            .isSortedAccordingTo(Comparator.comparingInt(Pos::y).thenComparingInt(Pos::x).thenComparingInt(Pos::z));
        assertThat(around.get(0)).isEqualTo(new Pos(3, 63, -3));
        assertThat(around.get(13)).isEqualTo(new Pos(4, 64, -1));
        assertThat(around.get(25)).isEqualTo(new Pos(5, 65, -1));
    }

    @Test
    void aPlayerBreaksAtMostTheBlocksOfOneWindow() {
        long[] now = {0};
        int[] allowance = {2};
        MiningLimit limit = new MiningLimit(() -> allowance[0], () -> now[0]);
        UUID other = UUID.randomUUID();

        assertThat(limit.take(PLAYER)).isTrue();
        assertThat(limit.take(PLAYER)).isTrue();
        assertThat(limit.take(PLAYER)).isFalse();
        assertThat(limit.take(other)).isTrue();
        now[0] = MiningLimit.WINDOW_NANOS - 1;
        assertThat(limit.take(PLAYER)).isFalse();
        now[0] = MiningLimit.WINDOW_NANOS;
        assertThat(limit.take(PLAYER)).isTrue();
        allowance[0] = 1;
        assertThat(limit.take(PLAYER)).isFalse();
        limit.forget(PLAYER);
        assertThat(limit.take(PLAYER)).isTrue();
    }

    @Test
    void aBlockGivenBackCanBeTakenAgainInTheSameWindow() {
        long[] now = {0};
        MiningLimit limit = new MiningLimit(() -> 2, () -> now[0]);
        UUID other = UUID.randomUUID();

        limit.giveBack(other);
        assertThat(limit.take(PLAYER)).isTrue();
        assertThat(limit.take(PLAYER)).isTrue();
        assertThat(limit.take(PLAYER)).isFalse();
        limit.giveBack(PLAYER);
        assertThat(limit.take(PLAYER)).isTrue();
        assertThat(limit.take(PLAYER)).isFalse();

        now[0] = MiningLimit.WINDOW_NANOS;
        limit.giveBack(PLAYER);
        assertThat(limit.take(PLAYER)).isTrue();
        assertThat(limit.take(PLAYER)).isTrue();
        assertThat(limit.take(PLAYER)).isFalse();

        now[0] = 2 * MiningLimit.WINDOW_NANOS;
        assertThat(limit.take(PLAYER)).isTrue();
        limit.giveBack(PLAYER);
        limit.giveBack(PLAYER);
        assertThat(limit.take(PLAYER)).isTrue();
        assertThat(limit.take(PLAYER)).isTrue();
        assertThat(limit.take(PLAYER)).isFalse();

        assertThat(limit.take(other)).isTrue();
        assertThat(limit.take(other)).isTrue();
        assertThat(limit.take(other)).isFalse();
    }

    @Test
    void aPlayerIsSparedOnlyWhileTheTaskRuns() {
        UUID other = UUID.randomUUID();

        String inside = Spared.during(PLAYER, () -> Spared.covers(PLAYER) + " " + Spared.covers(other) + " "
            + Spared.during(other, () -> Spared.covers(other) + " " + Spared.covers(PLAYER)) + " "
            + Spared.covers(PLAYER));

        assertThat(inside).isEqualTo("true false true false true");
        assertThat(Spared.covers(PLAYER)).isFalse();
        assertThatIllegalStateException().isThrownBy(() -> Spared.during(PLAYER, () -> {
            throw new IllegalStateException("the break failed");
        }));
        assertThat(Spared.covers(PLAYER)).isFalse();
    }

    @Test
    void theSmallPartsSayWhatTheyHold() {
        assertThat(Wear.ids()).containsExactly("per_block", "once");
        assertThat(Wear.find("once")).contains(Wear.ONCE);
        assertThat(Wear.find("never")).isEmpty();
        BlockSet set = new BlockSet(java.util.Set.of("stone", "granite"), java.util.Set.of("granite"));
        assertThat(set.takes("stone")).isTrue();
        assertThat(set.takes("granite")).isFalse();
        assertThat(set.takes("dirt")).isFalse();
        Pos pos = new Pos(-1, 5, 17);
        assertThat(pos.chunkX()).isEqualTo(-1);
        assertThat(pos.chunkZ()).isEqualTo(1);
        assertThat(pos.horizontal(new Pos(3, 100, 15))).isEqualTo(4);
        Plan plan = new Plan(List.of(), Map.of(Skip.UNBREAKABLE, 2), 0, 0, false, false, false, pos, true, false);
        assertThat(plan.skipped(Skip.UNBREAKABLE)).isEqualTo(2);
        assertThat(plan.skipped(Skip.WRONG_TOOL)).isZero();
        assertThat(BlockView.Cell.unread(BlockView.Access.UNOWNED).read()).isFalse();
        assertThat(BlockView.Cell.plain("stone", false).read()).isTrue();
        assertThat(BlockView.Cell.plain("vine", true).passable()).isTrue();
        assertThat(BlockView.Cell.unread(BlockView.Access.OUTSIDE).passable()).isFalse();
        assertThat(BlockView.Cell.plain("stone", false).hangs()).isFalse();
        assertThat(BlockView.Cell.unread(BlockView.Access.UNLOADED).hangs()).isFalse();
    }
}
