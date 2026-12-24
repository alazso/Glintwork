package so.alaz.glintwork.enchanter;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.hook.Goods;
import so.alaz.glintwork.hook.Refusal;

/**
 * The goods of one claim or one give of a kit: the items, and for a claim of a kit with a cooldown the wait that
 * begins with them. The wait begins in memory in the same call that gives the items and is taken back in the call
 * that takes the items back, so a claim never ends with one of the two alone. Every method is called on the thread
 * of the player.
 */
public final class KitGoods implements Goods {

    /** The name of the source a failure to save a wait is reported with. */
    public static final String SAVE = "kit:save";

    private final String kit;
    private final Goods items;
    private final Supplier<Optional<Refusal>> gate;
    private final BooleanSupplier dead;
    private final @Nullable Wait wait;
    private final BiConsumer<String, Throwable> errors;
    private boolean began;
    private OptionalLong earlier = OptionalLong.empty();

    /**
     * The wait a claim begins.
     *
     * @param cooldowns the waits
     * @param player the id of the claimer
     * @param endsAt the end of the wait, in milliseconds since the epoch
     */
    public record Wait(KitCooldowns cooldowns, UUID player, long endsAt) {
    }

    /**
     * @param kit the id of the kit
     * @param items the items of the kit, which check that the player is on the server and has room
     * @param gate why the receiver cannot have the kit now, asked at every check before the items
     * @param dead whether the receiver is dead, which refuses the goods
     * @param wait the wait the commit begins, or {@code null} for a give and for a kit without a cooldown
     * @param errors takes a failure to save the wait with {@link #SAVE}
     */
    public KitGoods(String kit, Goods items, Supplier<Optional<Refusal>> gate, BooleanSupplier dead,
                    @Nullable Wait wait, BiConsumer<String, Throwable> errors) {
        this.kit = Objects.requireNonNull(kit, "kit");
        this.items = Objects.requireNonNull(items, "items");
        this.gate = Objects.requireNonNull(gate, "gate");
        this.dead = Objects.requireNonNull(dead, "dead");
        this.wait = wait;
        this.errors = Objects.requireNonNull(errors, "errors");
    }

    /** The refusal of the gate, then of a dead receiver, then of the items. */
    @Override
    public Optional<Refusal> check() {
        Optional<Refusal> refused = gate.get();
        if (refused.isPresent()) {
            return refused;
        }
        if (dead.getAsBoolean()) {
            return Optional.of(KitNotices.dead());
        }
        return items.check();
    }

    /**
     * Begins the wait in memory, gives the items, then queues the write of the wait. A throw means the items did
     * not all change hands. A write that cannot be queued is reported and marks the pair as failed: neither it nor
     * a failure to report it makes this method throw, since the items are given by then.
     */
    @Override
    public void commit() {
        Wait held = wait;
        if (held != null) {
            earlier = held.cooldowns().begin(held.player(), kit, held.endsAt());
            began = true;
        }
        items.commit();
        if (held != null) {
            save(held);
        }
    }

    /**
     * Takes back the items of a commit that threw. When all of them are back, the wait in memory is what it was
     * before the commit. When they are not, the wait stays and its write is queued.
     */
    @Override
    public boolean rollback() {
        boolean back = false;
        try {
            back = items.rollback();
        } finally {
            Wait held = wait;
            if (held != null && began) {
                began = false;
                if (back) {
                    held.cooldowns().revert(held.player(), kit, earlier);
                } else {
                    save(held);
                }
            }
        }
        return back;
    }

    /** Takes back the items of a commit that went through. The wait stays as the commit set it. */
    @Override
    public boolean undo() {
        return items.undo();
    }

    @Override
    public String describe() {
        return "kit " + kit + (wait == null ? "" : " until " + Instant.ofEpochMilli(wait.endsAt())) + ": "
            + items.describe();
    }

    private void save(Wait held) {
        try {
            held.cooldowns().save(held.player(), kit);
        } catch (Throwable failure) {
            try {
                errors.accept(SAVE, failure);
            } catch (Throwable unreported) {
                // The items are given by now, so a failure to report must not leave this method.
            } finally {
                held.cooldowns().failed(held.player(), kit);
            }
        }
    }
}
