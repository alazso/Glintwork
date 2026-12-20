package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class FriendPathTest {

    private static final UUID OVERWORLD = id("overworld");
    private static final UUID NETHER = id("nether");

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    /** The box of a standing player whose feet are at {@code x} 64 {@code z}. */
    private static BoundingBox player(double x, double z) {
        return new BoundingBox(x - 0.3, 64, z - 0.3, x + 0.3, 65.8, z + 0.3);
    }

    private static FriendPath.Segment segment(double fromX, double fromY, double fromZ, double toX, double toY,
                                              double toZ) {
        return new FriendPath.Segment(new Vector(fromX, fromY, fromZ), new Vector(toX, toY, toZ));
    }

    private static FriendPath.Place at(UUID world, double x, double y, double z) {
        return new FriendPath.Place(world, new Vector(x, y, z));
    }

    @Test
    void aSegmentThroughAPlayersBoxGrownByThreeTenthsCrossesIt() {
        List<FriendPath.Box<String>> alex = List.of(new FriendPath.Box<>("Alex", player(0, 0)));

        assertThat(FriendPath.crossed(segment(-5, 65, 0, 5, 65, 0), alex)).containsExactly("Alex");
        assertThat(FriendPath.crossed(segment(-5, 65, 0.59, 5, 65, 0.59), alex)).containsExactly("Alex");
        assertThat(FriendPath.crossed(segment(-5, 66.09, 0, 5, 66.09, 0), alex)).containsExactly("Alex");
    }

    @Test
    void aSegmentThreeTenthsAndAHundredthBesideTheBoxMissesIt() {
        List<FriendPath.Box<String>> alex = List.of(new FriendPath.Box<>("Alex", player(0, 0)));

        assertThat(FriendPath.crossed(segment(-5, 65, 0.61, 5, 65, 0.61), alex)).isEmpty();
        assertThat(FriendPath.crossed(segment(-5, 66.11, 0, 5, 66.11, 0), alex)).isEmpty();
        assertThat(FriendPath.crossed(segment(-5, 65, -0.61, 5, 65, -0.61), alex)).isEmpty();
        assertThat(FriendPath.crossed(segment(-5, 65, 3, -1, 65, 3), alex)).isEmpty();
    }

    @Test
    void theBoxesCrossedComeNearestFirst() {
        List<FriendPath.Box<String>> boxes = List.of(new FriendPath.Box<>("far", player(8, 0)),
            new FriendPath.Box<>("beside", player(4, 3)), new FriendPath.Box<>("near", player(2, 0)),
            new FriendPath.Box<>("middle", player(5, 0.2)));

        assertThat(FriendPath.crossed(segment(0, 65, 0, 10, 65, 0), boxes)).containsExactly("near", "middle", "far");
        assertThat(FriendPath.crossed(segment(10, 65, 0, 0, 65, 0), boxes)).containsExactly("far", "middle", "near");
    }

    @Test
    void aSegmentOfNoLengthCrossesNothing() {
        List<FriendPath.Box<String>> alex = List.of(new FriendPath.Box<>("Alex", player(0, 0)));

        assertThat(FriendPath.crossed(segment(0, 65, 0, 0, 65, 0), alex)).isEmpty();
    }

    @Test
    void aProjectileThatDoesNotMoveFollowsNoPart() {
        FriendPath.Plan still = FriendPath.plan(at(OVERWORLD, 1, 65, 1), at(OVERWORLD, 1, 65, 1), new Vector());

        assertThat(still.restart()).isFalse();
        assertThat(still.parts()).isEmpty();
    }

    @Test
    void aSegmentThatStartsInsideABoxCrossesIt() {
        List<FriendPath.Box<String>> alex = List.of(new FriendPath.Box<>("Alex", player(0, 0)));

        assertThat(FriendPath.crossed(segment(0, 65, 0, 4, 65, 0), alex)).containsExactly("Alex");
        assertThat(FriendPath.entry(segment(0, 65, 0, 4, 65, 0), player(0, 0).expand(FriendPath.GROWTH)))
            .hasValue(0);
    }

    @Test
    void aSegmentCutShortOfABoxDoesNotReachIt() {
        List<FriendPath.Box<String>> alex = List.of(new FriendPath.Box<>("Alex", player(6, 0)));
        FriendPath.Segment flight = segment(0, 65, 0, 10, 65, 0);

        FriendPath.Segment walled = flight.cut(4);

        assertThat(FriendPath.crossed(flight, alex)).containsExactly("Alex");
        assertThat(walled.to()).isEqualTo(new Vector(4, 65, 0));
        assertThat(FriendPath.crossed(walled, alex)).isEmpty();
        assertThat(flight.cut(12)).isSameAs(flight);
        assertThat(flight.cut(-1).length()).isZero();
    }

    @Test
    void aStepFollowsTheMoveThenTheNextMoveAlongTheVelocity() {
        FriendPath.Plan plan = FriendPath.plan(at(OVERWORLD, 0, 65, 0), at(OVERWORLD, 3, 65, 0), new Vector(2, -1, 0));

        assertThat(plan.restart()).isFalse();
        assertThat(plan.parts()).containsExactly(segment(0, 65, 0, 3, 65, 0), segment(3, 65, 0, 5, 64, 0));
    }

    @Test
    void aMoveLongerThanTenBlocksRestartsWithoutATrace() {
        FriendPath.Plan gateway = FriendPath.plan(at(OVERWORLD, 0, 65, 0), at(OVERWORLD, 10.01, 65, 0),
            new Vector(3, 0, 0));
        FriendPath.Plan longest = FriendPath.plan(at(OVERWORLD, 0, 65, 0), at(OVERWORLD, 10, 65, 0),
            new Vector(3, 0, 0));

        assertThat(gateway.restart()).isTrue();
        assertThat(gateway.parts()).isEmpty();
        assertThat(longest.restart()).isFalse();
        assertThat(longest.parts()).hasSize(2);
    }

    @Test
    void anotherWorldRestartsWithoutATrace() {
        FriendPath.Plan portal = FriendPath.plan(at(OVERWORLD, 0, 65, 0), at(NETHER, 0.5, 65, 0), new Vector(1, 0, 0));

        assertThat(portal.restart()).isTrue();
        assertThat(portal.parts()).isEmpty();
    }

    @Test
    void theVelocityPartIsCappedAtTenBlocks() {
        FriendPath.Plan plan = FriendPath.plan(at(OVERWORLD, 0, 65, 0), at(OVERWORLD, 0, 65, 0), new Vector(30, 0, 40));

        assertThat(plan.parts()).singleElement().satisfies(part -> {
            assertThat(part.length()).isCloseTo(FriendPath.LONGEST, within(1.0E-9));
            assertThat(part.to().getX()).isCloseTo(6, within(1.0E-9));
            assertThat(part.to().getZ()).isCloseTo(8, within(1.0E-9));
        });
    }

    @Test
    void chunksOfASegmentBoxListEveryChunkItsSearchTouches() {
        assertThat(FriendPath.chunks(segment(15.5, 64, 15.5, 16.5, 70, 40))).containsExactly(
            new FriendPath.Chunk(0, 0), new FriendPath.Chunk(0, 1), new FriendPath.Chunk(0, 2),
            new FriendPath.Chunk(1, 0), new FriendPath.Chunk(1, 1), new FriendPath.Chunk(1, 2));
        assertThat(FriendPath.chunks(segment(-1.5, 64, 4, -3, 64, 5))).containsExactly(new FriendPath.Chunk(-1, 0));
        assertThat(FriendPath.chunks(segment(0.5, 64, 4, 3, 64, 5))).containsExactly(new FriendPath.Chunk(-1, 0),
            new FriendPath.Chunk(0, 0));
    }

    @Test
    void aSegmentAlongOneAxisOutsideTheBoxOnAnotherMissesIt() {
        assertThat(FriendPath.entry(segment(-5, 70, 0, 5, 70, 0), player(0, 0))).isEmpty();
        assertThat(FriendPath.entry(segment(0, 70, 0, 0, 60, 0), player(0, 0))).hasValueCloseTo(4.2, within(1.0E-9));
        assertThat(FriendPath.entry(segment(0, 65, 5, 0, 65, -5), player(0, 0))).hasValueCloseTo(4.7, within(1.0E-9));
    }

    @Test
    void placesAndSegmentsKeepTheirOwnCopies() {
        Vector shared = new Vector(1, 2, 3);
        FriendPath.Place place = new FriendPath.Place(OVERWORLD, shared);
        FriendPath.Segment segment = new FriendPath.Segment(shared, shared);

        shared.setX(9);
        place.position().setX(8);
        segment.from().setX(7);
        segment.to().setX(7);

        assertThat(place.position()).isEqualTo(new Vector(1, 2, 3));
        assertThat(segment.from()).isEqualTo(new Vector(1, 2, 3));
        assertThat(segment.to()).isEqualTo(new Vector(1, 2, 3));
        assertThat(segment.direction()).isEqualTo(new Vector());
        assertThat(segment.box(1)).isEqualTo(new BoundingBox(0, 1, 2, 2, 3, 4));
    }

    @Test
    void aPlanCopiesItsParts() {
        List<FriendPath.Segment> parts = new ArrayList<>(List.of(segment(0, 0, 0, 1, 0, 0)));
        FriendPath.Plan plan = new FriendPath.Plan(false, parts);

        parts.clear();

        assertThat(plan.parts()).hasSize(1);
    }
}
