package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.ProjectileLines;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.mechanic.WebLedger.Replaced;
import so.alaz.glintwork.mechanic.WebLedger.Spot;
import so.alaz.glintwork.mechanic.WebLedger.Web;

/** The ledger of webs over a world of maps and a clock a test moves. */
class WebLedgerTest {

    private static final Pos SPOT = new Pos(5, 64, 5);
    private static final Duration FIVE = Duration.ofSeconds(5);

    private final FakeWebs world = new FakeWebs();
    private final ProjectileStats stats = new ProjectileStats();
    private WebLedger ledger = world.ledger(stats);

    /** Places a web at {@code pos} over the block {@code replaced} stood for, as a place that stood leaves it. */
    private Web web(Pos pos, Duration duration, Replaced replaced) {
        world.set(pos, WebLedger.COBWEB);
        ledger.placed(FakeWebs.spot(pos), duration, replaced);
        return new Web(FakeWebs.spot(pos), world.now + duration.toMillis(), replaced);
    }

    private Web web(Pos pos) {
        return web(pos, FIVE, Replaced.AIR);
    }

    /** The lines of the stats on webs, without their labels. */
    private List<String> counts() {
        return List.of(ProjectileLines.value(stats, "Webs"), ProjectileLines.value(stats, "Webs removed"),
            ProjectileLines.value(stats, "Web drops stopped"));
    }

    /** A new ledger over the same world with an empty memory, as after a restart. */
    private void restart() {
        world.tasks.clear();
        ledger = world.ledger(stats);
    }

    @Test
    void positionsAndReplacedCodesPackAndUnpack() {
        UUID id = FakeWebs.WORLD;
        for (int x : new int[] {0, 1, -1, 15, -16, 29_999_999, -30_000_000}) {
            for (int y : new int[] {-64, -1, 0, 63, 319}) {
                for (int z : new int[] {0, -1, 7, -29_999_984, 30_000_000}) {
                    assertThat(WebLedger.unpack(id, WebLedger.pack(x, y, z))).isEqualTo(new Spot(id, x, y, z));
                }
            }
        }
        assertThat(WebLedger.pack(1, 2, 3)).isEqualTo((1L << 38) | (3L << 12) | 2L);
        for (Replaced replaced : Replaced.values()) {
            assertThat(Replaced.code(replaced.ordinal())).isEqualTo(replaced);
        }
        assertThat(Replaced.code(-1)).isEqualTo(Replaced.AIR);
        assertThat(Replaced.code(Replaced.values().length)).isEqualTo(Replaced.AIR);
        assertThat(Replaced.values()).extracting(Replaced::type).containsExactly("air", "cave_air", "short_grass",
            "fern", "short_dry_grass", "snow");
        assertThat(Replaced.of("snow", 1)).isEqualTo(Replaced.SNOW);
        assertThat(Replaced.of("snow", 2)).isNull();
        assertThat(Replaced.of("poppy", 0)).isNull();

        Web first = new Web(new Spot(id, -3, -64, 17), 99, Replaced.SNOW);
        Web second = new Web(new Spot(id, -3, 319, 17), 100, Replaced.FERN);
        long[] records = WebLedger.with(WebLedger.with(new long[0], first), second);
        assertThat(records).hasSize(6);
        assertThat(WebLedger.read(id, records)).containsExactly(first, second);
        long[] torn = new long[records.length + 2];
        System.arraycopy(records, 0, torn, 0, records.length);
        assertThat(WebLedger.read(id, torn)).containsExactly(first, second);
        assertThat(WebLedger.without(torn, first.spot())).containsExactly(records[3], records[4], records[5]);
        Web again = new Web(first.spot(), 500, Replaced.AIR);
        assertThat(WebLedger.read(id, WebLedger.with(records, again))).containsExactly(second, again);
    }

    @Test
    void aPlacedWebIsRecordedInMemoryAndInItsChunkAndGoesAtItsTime() {
        Web web = web(SPOT, FIVE, Replaced.SHORT_GRASS);
        world.set(SPOT.offset(0, -1, 0), "grass_block");

        assertThat(ledger.recorded(FakeWebs.spot(SPOT))).isTrue();
        assertThat(ledger.waiting()).isEqualTo(1);
        assertThat(WebLedger.read(FakeWebs.WORLD, world.recordsAt(SPOT))).containsExactly(web);
        assertThat(world.tasks).singleElement().satisfies(task -> assertThat(task.at()).isEqualTo(web.until()));

        world.pass(Duration.ofMillis(4_999));
        assertThat(world.type(SPOT)).isEqualTo("cobweb");
        world.pass(Duration.ofMillis(1));
        assertThat(world.type(SPOT)).isEqualTo("short_grass");
        assertThat(world.recordsAt(SPOT)).isEmpty();
        assertThat(ledger.waiting()).isZero();
        assertThat(counts()).containsExactly("1 placed, 0 refused, 0 waiting now (no new web while 512 wait)",
            "1 on time, 0 when their chunk loaded, 0 at shutdown, 0 already gone, 0 left for a later load",
            "0 broken by a player, 0 broken by a piston, a fluid, a wither or a command, 0 kept from a blast");
    }

    @Test
    void theFiveHundredThirteenthNewWebIsRefused() {
        for (int index = 0; index < WebLedger.MOST - 1; index++) {
            web(new Pos(index % 64, 64, index / 64));
        }
        assertThat(ledger.full()).isFalse();
        web(new Pos(0, 70, 0));
        assertThat(ledger.full()).isTrue();
        assertThat(ledger.waiting()).isEqualTo(512);
        assertThat(ProjectileLines.value(stats, "Webs")).endsWith("(no new web while " + WebLedger.MOST + " wait)");

        world.pass(FIVE);
        assertThat(ledger.full()).isFalse();
    }

    @Test
    void websPutBackAtALoadAreAlwaysScheduled() {
        for (int index = 0; index < WebLedger.MOST; index++) {
            web(new Pos(index % 64, 64, index / 64));
        }
        Pos far = new Pos(100, 64, 100);
        world.set(far, WebLedger.COBWEB);
        long[] records = WebLedger.with(new long[0], new Web(FakeWebs.spot(far), world.now + 2_000, Replaced.AIR));
        world.chunks.put((6L << 32) ^ 6, records);

        ledger.loaded(FakeWebs.WORLD, records);

        assertThat(ledger.waiting()).isEqualTo(513);
        assertThat(world.tasks).hasSize(513);
        world.pass(Duration.ofSeconds(2));
        assertThat(world.type(far)).isEqualTo("air");
        assertThat(ledger.waiting()).isEqualTo(512);
    }

    @Test
    void theTimeLeftAtALoadIsClampedToSixtySeconds() {
        world.set(SPOT, WebLedger.COBWEB);
        Web web = new Web(FakeWebs.spot(SPOT), world.now + Duration.ofDays(3).toMillis(), Replaced.AIR);
        world.records(web.spot(), WebLedger.with(new long[0], web));

        ledger.loaded(FakeWebs.WORLD, world.recordsAt(SPOT));

        assertThat(world.tasks).singleElement()
            .satisfies(task -> assertThat(task.at()).isEqualTo(world.now + 60_000));
        world.pass(WebLedger.LONGEST);
        assertThat(world.type(SPOT)).isEqualTo("air");
        assertThat(world.recordsAt(SPOT)).isEmpty();
    }

    @Test
    void aWebIsRemovedOnlyWhileItIsStillACobwebAndTheSameRecord() {
        Web web = web(SPOT);
        world.chunks.clear();
        world.pass(FIVE);
        assertThat(world.type(SPOT)).isEqualTo("cobweb");

        web(SPOT);
        world.records(web.spot(), WebLedger.with(new long[0], new Web(web.spot(), 1, Replaced.AIR)));
        world.pass(FIVE);
        assertThat(world.type(SPOT)).isEqualTo("cobweb");
        assertThat(world.recordsAt(SPOT)).hasSize(3);

        world.chunks.clear();
        web(SPOT);
        world.set(SPOT, "air");
        world.pass(FIVE);
        assertThat(world.type(SPOT)).isEqualTo("air");
        assertThat(world.recordsAt(SPOT)).isEmpty();
        assertThat(world.changes).isEmpty();
        assertThat(counts().get(1)).isEqualTo("0 on time, 0 when their chunk loaded, 0 at shutdown, 3 already gone,"
            + " 0 left for a later load");
    }

    @Test
    void anOlderWebsTaskNeverRemovesANewerWebAtTheSameSpot() {
        web(SPOT, Duration.ofSeconds(10), Replaced.AIR);
        world.pass(Duration.ofSeconds(2));
        world.set(SPOT, "air");
        Web newer = web(SPOT, Duration.ofSeconds(20), Replaced.AIR);

        world.pass(Duration.ofSeconds(10));
        assertThat(world.type(SPOT)).isEqualTo("cobweb");
        assertThat(WebLedger.read(FakeWebs.WORLD, world.recordsAt(SPOT))).containsExactly(newer);

        world.pass(Duration.ofSeconds(10));
        assertThat(world.type(SPOT)).isEqualTo("air");
        assertThat(counts().get(1)).startsWith("1 on time, 0 when their chunk loaded, 0 at shutdown, 0 already gone");
    }

    @Test
    void theReplacedBlockComesBackWhenSupportedAndAirOtherwise() {
        Pos lawn = SPOT;
        Pos stone = SPOT.offset(3, 0, 0);
        Pos snowOnStone = SPOT.offset(6, 0, 0);
        Pos snowOnIce = SPOT.offset(9, 0, 0);
        Pos cave = SPOT.offset(0, 0, 3);
        world.set(lawn.offset(0, -1, 0), "grass_block").set(stone.offset(0, -1, 0), "stone")
            .set(snowOnStone.offset(0, -1, 0), "stone").set(snowOnIce.offset(0, -1, 0), "ice");
        web(lawn, FIVE, Replaced.FERN);
        web(stone, FIVE, Replaced.SHORT_DRY_GRASS);
        web(snowOnStone, FIVE, Replaced.SNOW);
        web(snowOnIce, FIVE, Replaced.SNOW);
        web(cave, FIVE, Replaced.CAVE_AIR);

        world.pass(FIVE);

        assertThat(world.type(lawn)).isEqualTo("fern");
        assertThat(world.type(stone)).isEqualTo("air");
        assertThat(world.type(snowOnStone)).isEqualTo("snow");
        assertThat(world.layers(snowOnStone)).isEqualTo(1);
        assertThat(world.type(snowOnIce)).isEqualTo("air");
        assertThat(world.type(cave)).isEqualTo("cave_air");
    }

    @Test
    void aWebOnTheEdgeOfAChunkWhoseNeighbourIsNotLoadedIsRemovedWithoutUpdates() {
        Pos edge = new Pos(15, 64, 5);
        web(edge);
        web(SPOT);
        world.unload(1, 0);

        world.pass(FIVE);

        assertThat(world.changes).containsExactlyInAnyOrder("15 64 5 air without updates", "5 64 5 air");
    }

    @Test
    void aCobwebAPlayerPlacedWhereAWebWasStays() {
        web(SPOT);
        Spot spot = FakeWebs.spot(SPOT);
        assertThat(ledger.broken(spot, "cobweb")).isTrue();
        world.set(SPOT, "air");
        ledger.placedOver(spot, "air");
        world.set(SPOT, "cobweb");

        world.pass(FIVE);

        assertThat(world.type(SPOT)).isEqualTo("cobweb");
        assertThat(world.changes).isEmpty();
        assertThat(ledger.recorded(spot)).isFalse();
    }

    @Test
    void aForgottenWebLeavesNoChunkRecord() {
        web(SPOT);
        Web other = web(SPOT.offset(1, 0, 0));
        Spot spot = FakeWebs.spot(SPOT);

        ledger.placedOver(spot, "air");

        assertThat(WebLedger.read(FakeWebs.WORLD, world.recordsAt(SPOT))).containsExactly(other);
        ledger.placedOver(other.spot(), "short_grass");
        assertThat(world.chunks).isEmpty();
        assertThat(ledger.waiting()).isZero();
    }

    @Test
    void aPlaceEventOverALiveWebKeepsTheRecord() {
        Web web = web(SPOT);
        ledger.placedOver(web.spot(), "cobweb");
        ledger.placedOver(FakeWebs.spot(SPOT.offset(0, 1, 0)), "air");

        assertThat(ledger.recorded(web.spot())).isTrue();
        assertThat(WebLedger.read(FakeWebs.WORLD, world.recordsAt(SPOT))).containsExactly(web);
        world.pass(FIVE);
        assertThat(world.type(SPOT)).isEqualTo("air");
    }

    @Test
    void aBreakEventKeepsTheRecord() {
        world.set(SPOT.offset(0, -1, 0), "grass_block");
        Web web = web(SPOT, FIVE, Replaced.SHORT_GRASS);

        assertThat(ledger.broken(web.spot(), "cobweb")).isTrue();
        assertThat(ledger.recorded(web.spot())).isTrue();
        assertThat(world.recordsAt(SPOT)).hasSize(3);

        world.set(SPOT, "air");
        world.pass(FIVE);
        assertThat(world.type(SPOT)).isEqualTo("air");
        assertThat(world.recordsAt(SPOT)).isEmpty();
        assertThat(counts().get(1)).startsWith("0 on time, 0 when their chunk loaded, 0 at shutdown, 1 already gone");
    }

    @Test
    void aBlockThatTookTheWebsPlaceStays() {
        web(SPOT);
        world.set(SPOT, "stone");
        web(SPOT.offset(2, 0, 0));
        world.set(SPOT.offset(2, 0, 0), "water");

        world.pass(FIVE);

        assertThat(world.type(SPOT)).isEqualTo("stone");
        assertThat(world.type(SPOT.offset(2, 0, 0))).isEqualTo("water");
        assertThat(world.chunks).isEmpty();
        assertThat(world.changes).isEmpty();
    }

    @Test
    void aChunkLoadRemovesExpiredWebsOnTheNextTickAndReschedulesTheRest() {
        world.set(SPOT.offset(0, -1, 0), "grass_block");
        world.set(SPOT.offset(1, -1, 0), "stone");
        web(SPOT, FIVE, Replaced.SHORT_GRASS);
        web(SPOT.offset(1, 0, 0), FIVE, Replaced.SNOW);
        Web later = web(SPOT.offset(2, 0, 0), Duration.ofSeconds(30), Replaced.AIR);
        restart();
        world.now += 10_000;

        ledger.loaded(FakeWebs.WORLD, world.recordsAt(SPOT));

        assertThat(world.changes).isEmpty();
        assertThat(ledger.waiting()).isEqualTo(3);
        world.pass(Duration.ofMillis(50));
        assertThat(world.type(SPOT)).isEqualTo("short_grass");
        assertThat(world.type(SPOT.offset(1, 0, 0))).isEqualTo("snow");
        assertThat(world.type(SPOT.offset(2, 0, 0))).isEqualTo("cobweb");
        assertThat(WebLedger.read(FakeWebs.WORLD, world.recordsAt(SPOT))).containsExactly(later);

        world.pass(Duration.ofSeconds(20));
        assertThat(world.type(SPOT.offset(2, 0, 0))).isEqualTo("air");
        assertThat(world.chunks).isEmpty();
        assertThat(counts().get(1)).startsWith("1 on time, 2 when their chunk loaded, 0 at shutdown");
    }

    @Test
    void aWebWhoseChunkIsNotLoadedAtItsTimeGoesAtTheNextLoad() {
        web(SPOT);
        world.unload(0, 0);
        world.pass(FIVE);
        assertThat(ledger.waiting()).isZero();
        assertThat(world.recordsAt(SPOT)).hasSize(3);
        assertThat(world.type(SPOT)).isEqualTo("cobweb");

        world.load(0, 0);
        ledger.loaded(FakeWebs.WORLD, world.recordsAt(SPOT));
        world.pass(Duration.ofMillis(50));

        assertThat(world.type(SPOT)).isEqualTo("air");
        assertThat(world.chunks).isEmpty();
        assertThat(counts().get(1)).isEqualTo("0 on time, 1 when their chunk loaded, 0 at shutdown, 0 already gone,"
            + " 1 left for a later load");
    }

    @Test
    void anUnloadedChunkLetsGoOfItsWebsAndALoadBeforeTheirTimePutsThemBack() {
        Web web = web(SPOT);
        web(new Pos(40, 64, 40));

        ledger.unloaded(FakeWebs.WORLD, 0, 0);
        ledger.unloaded(UUID.randomUUID(), 2, 2);
        assertThat(ledger.recorded(web.spot())).isFalse();
        assertThat(ledger.waiting()).isEqualTo(1);

        world.pass(Duration.ofSeconds(2));
        ledger.loaded(FakeWebs.WORLD, world.recordsAt(SPOT));
        assertThat(ledger.recorded(web.spot())).isTrue();
        world.pass(Duration.ofSeconds(3));

        assertThat(world.type(SPOT)).isEqualTo("air");
        assertThat(counts().get(1)).isEqualTo("2 on time, 0 when their chunk loaded, 0 at shutdown, 0 already gone,"
            + " 1 left for a later load");
    }

    @Test
    void aLoadOfAWebStillInMemorySchedulesNothingMore() {
        web(SPOT);
        ledger.loaded(FakeWebs.WORLD, world.recordsAt(SPOT));

        assertThat(world.tasks).hasSize(1);
    }

    @Test
    void shutdownRemovesOwnedLoadedWebsAndLeavesTheRest() {
        world.set(SPOT.offset(0, -1, 0), "grass_block");
        web(SPOT, FIVE, Replaced.SHORT_GRASS);
        Pos away = new Pos(40, 64, 40);
        web(away);
        world.unowned.add((2L << 32) ^ 2);

        ledger.close();

        assertThat(world.type(SPOT)).isEqualTo("short_grass");
        assertThat(world.recordsAt(SPOT)).isEmpty();
        assertThat(world.type(away)).isEqualTo("cobweb");
        assertThat(ledger.waiting()).isZero();
        world.unowned.clear();
        assertThat(world.recordsAt(away)).hasSize(3);
        assertThat(counts().get(1)).isEqualTo("0 on time, 0 when their chunk loaded, 1 at shutdown, 0 already gone,"
            + " 1 left for a later load");

        world.pass(FIVE);
        assertThat(world.type(away)).isEqualTo("cobweb");
        restart();
        ledger.loaded(FakeWebs.WORLD, world.recordsAt(away));
        world.pass(Duration.ofMillis(50));
        assertThat(world.type(away)).isEqualTo("air");
    }

    @Test
    void aRecordedWebDropsNothing() {
        Web web = web(SPOT);
        Spot spot = web.spot();
        Spot other = FakeWebs.spot(SPOT.offset(0, 1, 0));

        assertThat(ledger.broken(spot, "cobweb")).isTrue();
        assertThat(ledger.broken(spot, "stone")).isFalse();
        assertThat(ledger.broken(other, "cobweb")).isFalse();
        assertThat(ledger.dropped(spot, "cobweb")).isTrue();
        assertThat(ledger.dropped(spot, "stone")).isFalse();
        assertThat(ledger.dropped(other, "cobweb")).isFalse();
        assertThat(ledger.blasted(spot, "cobweb")).isTrue();
        assertThat(ledger.blasted(spot, "air")).isFalse();
        assertThat(ledger.blasted(other, "cobweb")).isFalse();
        assertThat(ledger.destroyed(other, "cobweb")).isFalse();
        assertThat(ledger.destroyed(spot, "cobweb")).isTrue();
        assertThat(ledger.recorded(spot)).isFalse();
        assertThat(world.chunks).isEmpty();

        Web stone = web(SPOT.offset(3, 0, 0));
        assertThat(ledger.destroyed(stone.spot(), "stone")).isFalse();
        assertThat(ledger.recorded(stone.spot())).isFalse();
        assertThat(counts().get(2)).isEqualTo("1 broken by a player, 1 broken by a piston, a fluid, a wither or a"
            + " command, 1 kept from a blast");
    }

    @Test
    void theCountersMoveOncePerWeb() {
        Web web = web(SPOT);
        ledger.unloaded(FakeWebs.WORLD, 0, 0);
        ledger.loaded(FakeWebs.WORLD, world.recordsAt(SPOT));
        ledger.loaded(FakeWebs.WORLD, world.recordsAt(SPOT));
        assertThat(world.tasks).hasSize(2);

        world.pass(FIVE);

        assertThat(world.type(SPOT)).isEqualTo("air");
        List<String> removed = new ArrayList<>(counts());
        assertThat(removed.get(0)).isEqualTo("1 placed, 0 refused, 0 waiting now (no new web while 512 wait)");
        assertThat(removed.get(1)).isEqualTo("1 on time, 0 when their chunk loaded, 0 at shutdown, 0 already gone,"
            + " 1 left for a later load");
        ledger.remove(web, ProjectileStats.WebRemoval.ON_TIME);
        assertThat(counts()).isEqualTo(removed);
    }

    @Test
    void aSpotKnowsItsChunk() {
        Spot spot = new Spot(FakeWebs.WORLD, -1, 64, -17);

        assertThat(spot.chunkX()).isEqualTo(-1);
        assertThat(spot.chunkZ()).isEqualTo(-2);
        assertThat(spot.sameChunk(new Spot(FakeWebs.WORLD, -16, 0, -32))).isTrue();
        assertThat(spot.sameChunk(new Spot(UUID.randomUUID(), -1, 64, -17))).isFalse();
        assertThat(spot.sameChunk(new Spot(FakeWebs.WORLD, 0, 64, -17))).isFalse();
        assertThat(Spot.of(world.block(3, -5, -40))).isEqualTo(new Spot(FakeWebs.WORLD, 3, -5, -40));
    }
}
