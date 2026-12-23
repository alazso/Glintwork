package so.alaz.glintwork.ce;

import java.io.IOException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The finalize of the CrazyEnchantments import: asks for a confirmation, then ends mirroring for good.
 * Thread-safe.
 */
public final class CeFinalize {

    private final CeMirror mirror;
    private final BooleanSupplier standby;
    private final FinalizeConfirm confirm;
    private final Runnable finished;
    private final Consumer<IOException> failure;

    /** What a step of the finalize did. */
    public enum Result {
        /** A code waits for the sender. Nothing changed. */
        ASKED,
        /** The import is finalized. */
        DONE,
        /** The import was finalized before. */
        ALREADY,
        /** Glintwork stands by, and nothing changed. */
        STANDBY,
        /** No code waited for the sender, and nothing changed. */
        NO_CODE,
        /** The code was not the one that waited, and nothing changed. */
        WRONG_CODE,
        /** The code was no longer valid, and nothing changed. */
        EXPIRED,
        /** The finalized state could not be stored, and nothing changed. */
        FAILED
    }

    /**
     * The answer to a request.
     *
     * @param result {@link Result#ASKED}, {@link Result#ALREADY} or {@link Result#STANDBY}
     * @param code the code that confirms, empty unless the result is {@link Result#ASKED}
     */
    public record Asked(Result result, String code) {
    }

    /**
     * @param mirror stores the finalized state
     * @param standby whether Glintwork stands by, asked at each step
     * @param confirm holds the waiting codes
     * @param finished runs once, right after the import is finalized
     * @param failure gets the reason when the state cannot be stored
     */
    public CeFinalize(CeMirror mirror, BooleanSupplier standby, FinalizeConfirm confirm, Runnable finished,
                      Consumer<IOException> failure) {
        this.mirror = mirror;
        this.standby = standby;
        this.confirm = confirm;
        this.finished = finished;
        this.failure = failure;
    }

    /**
     * Makes a code for {@code sender}, which replaces the one that waited. Finalizes nothing.
     *
     * @param sender names who asks: the code confirms only for the same name
     */
    public synchronized Asked ask(String sender) {
        if (mirror.finalized()) {
            return new Asked(Result.ALREADY, "");
        }
        if (standby.getAsBoolean()) {
            return new Asked(Result.STANDBY, "");
        }
        return new Asked(Result.ASKED, confirm.request(sender));
    }

    /**
     * Finalizes the import when {@code code} is the valid code that waits for {@code sender}. The waiting code
     * of the sender is used up whatever the result.
     */
    public synchronized Result confirm(String sender, String code) {
        FinalizeConfirm.Answer answer = confirm.confirm(sender, code);
        if (mirror.finalized()) {
            return Result.ALREADY;
        }
        if (standby.getAsBoolean()) {
            return Result.STANDBY;
        }
        if (answer != FinalizeConfirm.Answer.CONFIRMED) {
            return answer == FinalizeConfirm.Answer.NONE ? Result.NO_CODE
                : answer == FinalizeConfirm.Answer.WRONG ? Result.WRONG_CODE : Result.EXPIRED;
        }
        if (!mirror.finish(failure)) {
            return Result.FAILED;
        }
        confirm.clear();
        finished.run();
        return Result.DONE;
    }
}
