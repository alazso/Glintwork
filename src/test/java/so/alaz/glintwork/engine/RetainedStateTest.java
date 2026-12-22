package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.glintwork.mechanic.MinedFaces;
import so.alaz.glintwork.mechanic.MiningLimit;
import so.alaz.glintwork.mechanic.RageStore;

/**
 * What the engine keeps of a player goes when the player leaves, and reloads do not add to it. The stores are wired
 * to {@link Pipeline#forget} as the plugin wires them, and each join leaves an entry in every one of them.
 */
class RetainedStateTest {

    private static final int JOINS = 1_000;
    private static final int RELOADS = 100;
    private static final int ONLINE = 20;
    private static final UUID WORLD = UUID.nameUUIDFromBytes("world".getBytes(StandardCharsets.UTF_8));

    private final long[] clock = {0};
    private final EngineTypes types = EngineTypes.empty();
    private final Marks marks = new Marks(() -> clock[0]);
    private final MinedFaces faces = new MinedFaces();
    private final MiningLimit limit = new MiningLimit(() -> 64, () -> clock[0]);
    private final RageStore rages = new RageStore(() -> clock[0]);
    private final IntervalStats intervalStats = new IntervalStats();
    private final IntervalTickets<LivingEntity> tickets = new IntervalTickets<>(RetainedStateTest::start,
        intervalStats);
    private final OpenEvents<String> open = new OpenEvents<>(dropped -> { }, () -> clock[0]);
    private final List<String> errors = new ArrayList<>();
    private EnchantmentRegistry registry = registry();
    private final Pipeline pipeline = new Pipeline(() -> registry, types, new Random(7), (actor, id) -> false,
        () -> new Budget(8, 64), (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
    private final WornDenials denials = new WornDenials(pipeline.trace());

    RetainedStateTest() {
        types.effects().register(Types.effect("mark", "Marks the actor.", OptionSchema.NONE,
            (activation, options) -> marks.set(activation.actor().getUniqueId(), "guarded", Duration.ofSeconds(10))));
        pipeline.onForget(marks::forget);
        pipeline.onForget(faces::forget);
        pipeline.onForget(limit::forget);
        pipeline.onForget(denials::forget);
        pipeline.onForget(rages::forget);
    }

    private static IntervalTickets.@Nullable Handle start(IntervalTickets.Ticket<LivingEntity> ticket,
                                                          Runnable retired, Duration delay) {
        return new IntervalTickets.Handle() {
            private boolean cancelled;

            @Override
            public void cancel() {
                cancelled = true;
            }

            @Override
            public boolean cancelled() {
                return cancelled;
            }
        };
    }

    /** A catalog of one enchantment, {@code guard}, that marks its wearer on a hit and then waits 5 seconds. */
    private static EnchantmentRegistry registry() {
        return EnchantmentRegistry.of(List.of(new EnchantmentDefinition("guard", true, 1, Set.of("armor"), Set.of(),
            Set.of(), Set.of(), List.of(new TriggerBinding("damage_taken", Scaled.constant(100), Duration.ofSeconds(5),
                false, false, Options.NONE, List.of(), List.of(new TypeUse("mark", Options.NONE)))), List.of(),
            null)));
    }

    /** Leaves an entry of {@code player} in every store, as a player who plays a while does. */
    private void play(LivingEntity player) {
        UUID id = player.getUniqueId();
        pipeline.fire("damage_taken", player, List.of(new Held(Slot.CHEST,
            StoredEnchant.of(ItemState.EMPTY.with("guard", 1), registry))), activation -> { });
        faces.record(id, WORLD, 0, 64, 0, BlockFace.UP);
        limit.take(id);
        rages.raise(id, 5, Duration.ofSeconds(5), "", "");
        denials.record(id, Map.of("guard", 1), Set.of("wings"));
        tickets.refresh(id, player, true);
        Object click = new Object();
        open.keep(click, "click");
        open.take(click);
    }

    /** What the plugin does when {@code player} leaves. */
    private void leave(LivingEntity player) {
        pipeline.forget(player.getUniqueId());
        tickets.stop(player.getUniqueId(), IntervalStats.Ended.LEFT_OR_DIED);
    }

    @Test
    void aThousandJoinsAndQuitsLeaveNothingBehind() {
        List<UUID> seen = new ArrayList<>();
        for (int join = 0; join < JOINS; join++) {
            LivingEntity player = Fakes.living("player-" + join);
            seen.add(player.getUniqueId());
            play(player);
            if (join == 0) {
                assertThat(List.of(pipeline.tracked(), pipeline.trace().actors(), marks.tracked(), faces.tracked(),
                    limit.tracked(), denials.watched(), tickets.live())).containsOnly(1);
                assertThat(rages.holds(player.getUniqueId())).isTrue();
            }
            leave(player);
        }

        assertThat(pipeline.tracked()).isZero();
        assertThat(pipeline.trace().actors()).isZero();
        assertThat(marks.tracked()).isZero();
        assertThat(faces.tracked()).isZero();
        assertThat(limit.tracked()).isZero();
        assertThat(denials.watched()).isZero();
        assertThat(denials.withheld()).isZero();
        assertThat(seen).noneMatch(rages::holds);
        assertThat(tickets.live()).isZero();
        assertThat(open.size()).isZero();
        assertThat(errors).isEmpty();
    }

    @Test
    void aHundredReloadsKeepOneEntryForEachPlayerOnline() {
        List<LivingEntity> online = new ArrayList<>();
        for (int player = 0; player < ONLINE; player++) {
            online.add(Fakes.living("online-" + player));
        }
        online.forEach(this::play);

        for (int reload = 0; reload < RELOADS; reload++) {
            registry = registry();
            online.forEach(player -> tickets.refresh(player.getUniqueId(), player, true));
            clock[0] += Duration.ofSeconds(6).toNanos();
            online.forEach(this::play);
        }

        assertThat(List.of(pipeline.tracked(), pipeline.trace().actors(), marks.tracked(), faces.tracked(),
            limit.tracked(), denials.watched(), tickets.live())).containsOnly(ONLINE);
        assertThat(open.size()).isZero();
        online.forEach(this::leave);
        assertThat(List.of(pipeline.tracked(), pipeline.trace().actors(), marks.tracked(), faces.tracked(),
            limit.tracked(), denials.watched(), tickets.live())).containsOnly(0);
        assertThat(errors).isEmpty();
    }
}
