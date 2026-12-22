package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.mechanic.Allies.Ally;
import so.alaz.glintwork.mechanic.Allies.ChunkKey;
import so.alaz.glintwork.mechanic.Allies.Counts;
import so.alaz.glintwork.mechanic.Allies.Grant;
import so.alaz.glintwork.mechanic.Allies.Limit;
import so.alaz.glintwork.mechanic.Allies.Removal;

class AlliesTest {

    private static final int PER_PLAYER = 16;
    private static final int PER_CHUNK = 24;
    private static final Counts NOTHING = new Counts(Map.of(), Map.of());
    private static final String NONE_REMOVED = "lifetime 0, quit 0, death 0, world change 0, game mode 0, stung 0,"
        + " standby 0, reload 0, disable 0, owner gone 0, killed 0, other 0";

    private final AtomicLong clock = new AtomicLong(1_000);
    private final AllyStats stats = new AllyStats();
    private final Allies allies = new Allies(clock::get, stats);
    private final LivingEntity mob = mock(LivingEntity.class);
    private final UUID world = id("world");
    private final UUID steve = id("Steve");
    private final UUID alex = id("Alex");
    private final UUID kai = id("Kai");
    private final UUID noor = id("Noor");
    private final UUID zombie = id("zombie");
    private final ChunkKey home = at(0, 0);

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private ChunkKey at(int x, int z) {
        return new ChunkKey(world, x, z);
    }

    private Grant reserve(UUID owner, ChunkKey from, int wanted) {
        return allies.reserve(owner, from, wanted, PER_PLAYER, PER_CHUNK);
    }

    /** Records a new wolf of {@code owner} called from {@code from} and gives its id. */
    private UUID enlist(UUID owner, ChunkKey from) {
        UUID ally = UUID.randomUUID();
        allies.enlist(ally, owner, from, "tamer", AllyProfile.WOLF, mob);
        return ally;
    }

    /** Reserves and records {@code count} wolves of {@code owner} called from {@code from}. */
    private List<UUID> summon(UUID owner, ChunkKey from, int count) {
        assertThat(reserve(owner, from, count)).isEqualTo(new Grant(count, Limit.NONE));
        return IntStream.range(0, count).mapToObj(wolf -> enlist(owner, from)).toList();
    }

    private int held(UUID owner) {
        return allies.snapshot().held().getOrDefault(owner, 0);
    }

    private int called(ChunkKey from) {
        return allies.snapshot().called().getOrDefault(from, 0);
    }

    private void pass(Duration time) {
        clock.addAndGet(time.toNanos());
    }

    /** The value of the line of the stats labelled {@code label}. */
    private String line(String label) {
        return stats.lines().stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow().value();
    }

    /**
     * No player of {@code counts} is past the cap per player, and no square of 3 by 3 chunks past the cap per chunk.
     * Every chunk of {@code counts} lies in the square of 4 by 4 chunks from (0, 0) to (3, 3).
     */
    private void assertTheCapsHold(Counts counts) {
        int most = counts.held().values().stream().mapToInt(Integer::intValue).max().orElse(0);
        int[][] square = new int[4][4];
        counts.called().forEach((chunk, slots) -> square[chunk.x()][chunk.z()] = slots);
        int fullest = 0;
        for (int centreX = 0; centreX < 4; centreX++) {
            for (int centreZ = 0; centreZ < 4; centreZ++) {
                int sum = 0;
                for (int x = Math.max(0, centreX - 1); x <= Math.min(3, centreX + 1); x++) {
                    for (int z = Math.max(0, centreZ - 1); z <= Math.min(3, centreZ + 1); z++) {
                        sum += square[x][z];
                    }
                }
                fullest = Math.max(fullest, sum);
            }
        }
        assertThat(most).as("the slots of one player in %s", counts).isLessThanOrEqualTo(PER_PLAYER);
        assertThat(fullest).as("the slots of one square in %s", counts).isLessThanOrEqualTo(PER_CHUNK);
    }

    /** Runs {@code task} on 8 threads at once, each with its own number from 0 to 7, and waits for all of them. */
    private static void onEightThreads(ThreadTask task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> runs = new ArrayList<>();
        try {
            for (int thread = 0; thread < 8; thread++) {
                int number = thread;
                runs.add(pool.submit(() -> {
                    start.await();
                    task.run(number);
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> run : runs) {
                run.get(120, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private interface ThreadTask {
        void run(int thread) throws Exception;
    }

    @Test
    void reserveGrantsUpToThePlayerCap() {
        assertThat(reserve(steve, home, 10)).isEqualTo(new Grant(10, Limit.NONE));
        assertThat(reserve(steve, at(8, 8), 10)).isEqualTo(new Grant(6, Limit.PLAYER));
        assertThat(reserve(steve, at(16, 16), 1)).isEqualTo(new Grant(0, Limit.PLAYER));

        assertThat(held(steve)).isEqualTo(16);
        assertThat(called(home)).isEqualTo(10);
        assertThat(called(at(8, 8))).isEqualTo(6);
        assertThat(called(at(16, 16))).isZero();
        assertThat(reserve(alex, at(16, 16), 16)).isEqualTo(new Grant(16, Limit.NONE));
    }

    @Test
    void theChunkCapCountsEveryWindowThatHoldsTheChunk() {
        assertThat(reserve(steve, home, 16)).isEqualTo(new Grant(16, Limit.NONE));
        assertThat(reserve(alex, home, 16)).isEqualTo(new Grant(8, Limit.CHUNK));

        assertThat(reserve(kai, home, 1)).isEqualTo(new Grant(0, Limit.CHUNK));
        assertThat(reserve(kai, at(1, 1), 1)).isEqualTo(new Grant(0, Limit.CHUNK));
        assertThat(reserve(kai, at(2, 0), 1)).isEqualTo(new Grant(0, Limit.CHUNK));
        assertThat(reserve(kai, at(-2, -2), 1)).isEqualTo(new Grant(0, Limit.CHUNK));
        assertThat(allies.leads(kai)).isFalse();

        assertThat(reserve(kai, at(3, 0), 16)).isEqualTo(new Grant(16, Limit.NONE));
        assertThat(reserve(noor, at(3, 0), 16)).isEqualTo(new Grant(8, Limit.CHUNK));
        assertThat(called(home)).isEqualTo(24);
        assertThat(called(at(3, 0))).isEqualTo(24);
    }

    @Test
    void aNeighbourTakesWhatTheFullestWindowLeaves() {
        reserve(steve, home, 16);
        reserve(alex, home, 4);

        assertThat(reserve(kai, at(2, 2), 10)).isEqualTo(new Grant(4, Limit.CHUNK));
        assertThat(reserve(noor, at(4, 4), 16)).isEqualTo(new Grant(16, Limit.NONE));
        assertThat(reserve(id("Uma"), at(4, 4), 16)).isEqualTo(new Grant(4, Limit.CHUNK));
    }

    @Test
    void aCornerOfFourChunksHoldsTwentyFour() {
        List<Grant> grants = List.of(reserve(steve, at(-1, -1), 16), reserve(alex, at(0, -1), 16),
            reserve(kai, at(-1, 0), 16), reserve(noor, home, 16));

        assertThat(grants).containsExactly(new Grant(16, Limit.NONE), new Grant(8, Limit.CHUNK),
            new Grant(0, Limit.CHUNK), new Grant(0, Limit.CHUNK));
        assertThat(grants.stream().mapToInt(Grant::granted).sum()).isEqualTo(24);
    }

    @Test
    void aChunkOfAnotherWorldCountsApart() {
        reserve(steve, home, 16);
        reserve(alex, home, 8);

        assertThat(reserve(kai, new ChunkKey(id("nether"), 0, 0), 16)).isEqualTo(new Grant(16, Limit.NONE));
    }

    @Test
    void theCapPerPlayerIsNamedWhenBothCapsLeaveTheSame() {
        reserve(steve, at(8, 8), 8);
        reserve(alex, home, 16);

        assertThat(reserve(steve, home, 10)).isEqualTo(new Grant(8, Limit.PLAYER));
    }

    @Test
    void aCapLoweredBelowTheSlotsTakenGrantsNothingAndTakesNothing() {
        reserve(steve, home, 10);

        assertThat(allies.reserve(steve, at(8, 8), 4, 8, PER_CHUNK)).isEqualTo(new Grant(0, Limit.PLAYER));
        assertThat(allies.reserve(alex, home, 4, PER_PLAYER, 6)).isEqualTo(new Grant(0, Limit.CHUNK));
        assertThat(allies.snapshot()).isEqualTo(new Counts(Map.of(steve, 10), Map.of(home, 10)));
    }

    @Test
    void theCapsHoldUnderConcurrentReserves() throws Exception {
        List<UUID> owners = List.of(steve, alex, kai, noor);

        onEightThreads(thread -> {
            Random random = new Random(thread);
            for (int pair = 0; pair < 10_000; pair++) {
                UUID owner = owners.get(random.nextInt(owners.size()));
                ChunkKey from = at(random.nextInt(4), random.nextInt(4));
                int wanted = 1 + random.nextInt(PER_PLAYER);
                Grant grant = reserve(owner, from, wanted);
                assertThat(grant.granted()).isBetween(0, wanted);
                assertTheCapsHold(allies.snapshot());
                allies.release(owner, from, grant.granted());
                assertTheCapsHold(allies.snapshot());
            }
        });

        assertThat(allies.snapshot()).isEqualTo(NOTHING);
        assertThat(owners).noneMatch(allies::leads);
    }

    @Test
    void theCapsHoldUnderConcurrentSummonsAndRemovals() throws Exception {
        List<UUID> owners = List.of(steve, alex, kai, noor);
        AtomicLong made = new AtomicLong();

        onEightThreads(thread -> {
            Random random = new Random(thread);
            for (int summon = 0; summon < 2_000; summon++) {
                UUID owner = owners.get(random.nextInt(owners.size()));
                ChunkKey from = at(random.nextInt(4), random.nextInt(4));
                int granted = reserve(owner, from, 1 + random.nextInt(PER_PLAYER)).granted();
                List<UUID> wolves = new ArrayList<>();
                for (int slot = 0; slot < granted; slot++) {
                    UUID wolf = enlist(owner, from);
                    if (random.nextInt(4) == 0) {
                        assertThat(allies.cancel(wolf)).isTrue();
                    } else {
                        wolves.add(wolf);
                    }
                }
                allies.release(owner, from, granted - wolves.size());
                assertTheCapsHold(allies.snapshot());
                assertThat(allies.of(owner)).extracting(Ally::id).containsAll(wolves);
                for (UUID wolf : wolves) {
                    assertThat(allies.drop(wolf, Removal.LIFETIME)).isTrue();
                }
                made.addAndGet(wolves.size());
                assertTheCapsHold(allies.snapshot());
            }
        });

        assertThat(allies.snapshot()).isEqualTo(NOTHING);
        assertThat(allies.size()).isZero();
        assertThat(owners).noneMatch(allies::leads);
        assertThat(line("Allies removed")).startsWith("lifetime " + made.get() + ", quit 0,");
    }

    @Test
    void anAllyIsFoundByItsIdAndByItsOwner() {
        reserve(steve, home, 2);
        reserve(alex, at(8, 8), 1);
        UUID wolf = enlist(steve, home);
        UUID bee = UUID.randomUUID();
        allies.enlist(bee, steve, home, "beekeeper", AllyProfile.BEE, mob);
        UUID golem = UUID.randomUUID();
        allies.enlist(golem, alex, at(8, 8), "guards", AllyProfile.IRON_GOLEM, mob);

        assertThat(allies.known(wolf)).isTrue();
        assertThat(allies.known(zombie)).isFalse();
        assertThat(allies.owner(wolf)).isEqualTo(steve);
        assertThat(allies.owner(golem)).isEqualTo(alex);
        assertThat(allies.owner(zombie)).isNull();
        assertThat(allies.of(steve)).containsExactlyInAnyOrder(
            new Ally(wolf, steve, home, "tamer", AllyProfile.WOLF, mob),
            new Ally(bee, steve, home, "beekeeper", AllyProfile.BEE, mob));
        assertThat(allies.of(alex)).containsExactly(
            new Ally(golem, alex, at(8, 8), "guards", AllyProfile.IRON_GOLEM, mob));
        assertThat(allies.of(kai)).isEmpty();
        assertThat(allies.all()).extracting(Ally::id).containsExactlyInAnyOrder(wolf, bee, golem);
        assertThat(allies.size()).isEqualTo(3);
        assertThat(allies.owners()).isEqualTo(2);
    }

    @Test
    void aPlayerWithOnlyASlotReservedLeadsAndOwnsNoAlly() {
        reserve(steve, home, 3);

        assertThat(allies.leads(steve)).isTrue();
        assertThat(allies.of(steve)).isEmpty();
        assertThat(allies.owners()).isZero();
        assertThat(allies.size()).isZero();
    }

    @Test
    void aCancelledSpawnGivesItsSlotBack() {
        reserve(steve, home, 1);
        UUID wolf = enlist(steve, home);

        assertThat(allies.cancel(wolf)).isTrue();

        assertThat(allies.known(wolf)).isFalse();
        assertThat(allies.of(steve)).isEmpty();
        assertThat(allies.snapshot()).isEqualTo(new Counts(Map.of(steve, 1), Map.of(home, 1)));
        assertThat(line("Allies removed")).isEqualTo(NONE_REMOVED);

        allies.release(steve, home, 1);

        assertThat(allies.snapshot()).isEqualTo(NOTHING);
        assertThat(reserve(steve, home, 16)).isEqualTo(new Grant(16, Limit.NONE));
    }

    @Test
    void aCancelOfAnAllyThatIsNotRecordedKeepsEverySlot() {
        List<UUID> wolves = summon(steve, home, 2);

        assertThat(allies.cancel(zombie)).isFalse();

        assertThat(allies.of(steve)).extracting(Ally::id).containsExactlyInAnyOrderElementsOf(wolves);
        assertThat(held(steve)).isEqualTo(2);
    }

    @Test
    void aDropReleasesBothCounts() {
        List<UUID> wolves = summon(steve, home, 16);
        summon(alex, home, 8);
        assertThat(reserve(kai, at(1, 1), 2)).isEqualTo(new Grant(0, Limit.CHUNK));

        assertThat(allies.drop(wolves.get(0), Removal.KILLED)).isTrue();

        assertThat(allies.known(wolves.get(0))).isFalse();
        assertThat(allies.of(steve)).hasSize(15);
        assertThat(allies.snapshot()).isEqualTo(new Counts(Map.of(steve, 15, alex, 8), Map.of(home, 23)));
        assertThat(reserve(kai, at(1, 1), 2)).isEqualTo(new Grant(1, Limit.CHUNK));
        assertThat(reserve(steve, at(8, 8), 2)).isEqualTo(new Grant(1, Limit.PLAYER));
    }

    @Test
    void aDropTakesTheSlotOfTheChunkTheAllyWasCalledFrom() {
        summon(steve, home, 2);
        List<UUID> far = summon(steve, at(8, 8), 3);

        allies.drop(far.get(0), Removal.LIFETIME);

        assertThat(allies.snapshot()).isEqualTo(new Counts(Map.of(steve, 4), Map.of(home, 2, at(8, 8), 2)));
    }

    @Test
    void aRemovalIsCountedOnce() {
        List<UUID> wolves = summon(steve, home, 2);

        assertThat(allies.drop(wolves.get(0), Removal.LIFETIME)).isTrue();
        assertThat(allies.drop(wolves.get(0), Removal.OTHER)).isFalse();
        assertThat(allies.drop(zombie, Removal.KILLED)).isFalse();

        assertThat(line("Allies removed")).isEqualTo("lifetime 1, quit 0, death 0, world change 0, game mode 0,"
            + " stung 0, standby 0, reload 0, disable 0, owner gone 0, killed 0, other 0");
        assertThat(allies.snapshot()).isEqualTo(new Counts(Map.of(steve, 1), Map.of(home, 1)));
        assertThat(allies.of(steve)).extracting(Ally::id).containsExactly(wolves.get(1));
    }

    @Test
    void aReleaseNeverGivesBackTheSlotOfAnAlly() {
        summon(steve, home, 2);
        reserve(steve, home, 3);

        allies.release(steve, home, 5);

        assertThat(allies.snapshot()).isEqualTo(new Counts(Map.of(steve, 2), Map.of(home, 2)));
        assertThat(allies.of(steve)).hasSize(2);

        allies.release(steve, home, 1);
        allies.release(alex, home, 1);
        allies.release(steve, home, -1);

        assertThat(allies.snapshot()).isEqualTo(new Counts(Map.of(steve, 2), Map.of(home, 2)));
    }

    @Test
    void anAllyDroppedBeforeItsSpawnFailedIsGivenBackOnce() {
        summon(alex, home, 8);
        reserve(steve, home, 2);
        UUID wolf = enlist(steve, home);

        assertThat(allies.drop(wolf, Removal.OTHER)).isTrue();
        assertThat(allies.cancel(wolf)).isFalse();
        allies.release(steve, home, 2);

        assertThat(allies.snapshot()).isEqualTo(new Counts(Map.of(alex, 8), Map.of(home, 8)));
        assertThat(allies.leads(steve)).isFalse();
    }

    @Test
    void anAllyRecordedWithoutAFreeSlotTakesOne() {
        reserve(steve, home, 1);
        UUID first = enlist(steve, home);
        UUID second = enlist(steve, home);
        UUID third = enlist(alex, at(8, 8));

        assertThat(allies.snapshot()).isEqualTo(new Counts(Map.of(steve, 2, alex, 1), Map.of(home, 2, at(8, 8), 1)));
        assertThat(allies.leads(alex)).isTrue();
        assertThat(allies.of(alex)).extracting(Ally::id).containsExactly(third);

        allies.drop(first, Removal.LIFETIME);
        allies.drop(second, Removal.LIFETIME);
        allies.drop(third, Removal.LIFETIME);

        assertThat(allies.snapshot()).isEqualTo(NOTHING);
    }

    @Test
    void foesExpireAfter30Seconds() {
        summon(steve, home, 1);

        allies.foe(steve, zombie);

        assertThat(allies.isFoe(steve, zombie)).isTrue();
        assertThat(allies.isFoe(steve, alex)).isFalse();
        assertThat(allies.isFoe(alex, zombie)).isFalse();
        pass(Duration.ofSeconds(30).minusNanos(1));
        assertThat(allies.isFoe(steve, zombie)).isTrue();
        pass(Duration.ofNanos(1));
        assertThat(allies.isFoe(steve, zombie)).isFalse();
    }

    @Test
    void aFoeRecordedAgainStaysAFoeFor30SecondsMore() {
        summon(steve, home, 1);
        allies.foe(steve, zombie);
        pass(Duration.ofSeconds(20));

        allies.foe(steve, zombie);

        pass(Duration.ofSeconds(30).minusNanos(1));
        assertThat(allies.isFoe(steve, zombie)).isTrue();
        pass(Duration.ofNanos(1));
        assertThat(allies.isFoe(steve, zombie)).isFalse();
    }

    @Test
    void foesKeepTheNewestEight() {
        summon(steve, home, 1);
        List<UUID> foes = IntStream.range(0, 10).mapToObj(foe -> id("foe " + foe)).toList();
        for (UUID foe : foes.subList(0, 8)) {
            allies.foe(steve, foe);
            pass(Duration.ofSeconds(1));
        }
        assertThat(foes.subList(0, 8)).allMatch(foe -> allies.isFoe(steve, foe));

        allies.foe(steve, foes.get(8));

        assertThat(allies.isFoe(steve, foes.get(0))).isFalse();
        assertThat(foes.subList(1, 9)).allMatch(foe -> allies.isFoe(steve, foe));

        pass(Duration.ofSeconds(1));
        allies.foe(steve, foes.get(1));
        pass(Duration.ofSeconds(1));
        allies.foe(steve, foes.get(9));

        assertThat(allies.isFoe(steve, foes.get(2))).isFalse();
        assertThat(allies.isFoe(steve, foes.get(1))).isTrue();
        assertThat(foes.subList(3, 10)).allMatch(foe -> allies.isFoe(steve, foe));
    }

    @Test
    void theFoeJustRecordedIsNeverTheOneThatGoes() {
        summon(steve, home, 1);
        List<UUID> foes = IntStream.range(0, 72).mapToObj(foe -> id("foe " + foe)).toList();

        for (UUID foe : foes) {
            allies.foe(steve, foe);

            assertThat(allies.isFoe(steve, foe)).isTrue();
        }

        assertThat(foes.stream().filter(foe -> allies.isFoe(steve, foe))).hasSize(Allies.FOES);
    }

    @Test
    void theOwnerIsNeverItsOwnFoe() {
        summon(steve, home, 1);

        allies.foe(steve, steve);

        assertThat(allies.isFoe(steve, steve)).isFalse();
    }

    @Test
    void noFoesAreKeptForAPlayerWithoutAllies() {
        allies.foe(steve, zombie);

        assertThat(allies.isFoe(steve, zombie)).isFalse();
        assertThat(allies.leads(steve)).isFalse();

        summon(steve, home, 1);

        assertThat(allies.isFoe(steve, zombie)).isFalse();
    }

    @Test
    void forgetFoesDropsTheFoesAndKeepsTheAllies() {
        List<UUID> wolves = summon(steve, home, 1);
        summon(alex, at(8, 8), 1);
        allies.foe(steve, zombie);
        allies.foe(alex, zombie);

        allies.forgetFoes(steve);
        allies.forgetFoes(kai);

        assertThat(allies.isFoe(steve, zombie)).isFalse();
        assertThat(allies.isFoe(alex, zombie)).isTrue();
        assertThat(allies.of(steve)).extracting(Ally::id).containsExactlyElementsOf(wolves);
    }

    @Test
    void aPartyWithNothingLeftIsDropped() {
        List<UUID> wolves = summon(steve, home, 2);
        allies.foe(steve, zombie);

        allies.drop(wolves.get(0), Removal.KILLED);

        assertThat(allies.leads(steve)).isTrue();
        assertThat(allies.isFoe(steve, zombie)).isTrue();
        assertThat(allies.owners()).isOne();

        allies.drop(wolves.get(1), Removal.KILLED);

        assertThat(allies.leads(steve)).isFalse();
        assertThat(allies.isFoe(steve, zombie)).isFalse();
        assertThat(allies.owners()).isZero();
        assertThat(allies.snapshot()).isEqualTo(NOTHING);

        summon(steve, home, 1);

        assertThat(allies.leads(steve)).isTrue();
        assertThat(allies.isFoe(steve, zombie)).isFalse();
    }

    @Test
    void aPartyOfSlotsThatWereAllGivenBackIsDropped() {
        reserve(steve, home, 3);
        allies.foe(steve, zombie);

        allies.release(steve, home, 2);
        assertThat(allies.leads(steve)).isTrue();
        allies.release(steve, home, 1);

        assertThat(allies.leads(steve)).isFalse();
        assertThat(allies.isFoe(steve, zombie)).isFalse();
        assertThat(allies.snapshot()).isEqualTo(NOTHING);
    }
}
