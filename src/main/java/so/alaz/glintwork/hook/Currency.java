package so.alaz.glintwork.hook;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import so.alaz.taffy.hooks.EconomyResult;
import so.alaz.taffy.platform.ThreadTag;

/**
 * One source a price is paid from, bound to that source for one exchange, so a refund goes where the payment came
 * from. {@link #balance}, {@link #withdraw} and {@link #deposit} run on the thread {@link #thread} names. A
 * {@link Move} they return is the answer of the source; a throw from {@link #withdraw} or {@link #deposit} means
 * that whether the amount moved is unknown. The other methods are safe on any thread and move nothing.
 */
public interface Currency {

    /** The id a file names the currency by, such as {@code money}. */
    String id();

    /** Whether the source can be asked now. */
    boolean ready();

    /** The state of the source in plain text, for a refusal and for the log. Empty when there is nothing to say. */
    String detail();

    /** The thread the balance of {@code player} is read and moved on. */
    ThreadTag thread(UUID player);

    /** Why {@code amount} cannot be moved exactly, or empty when it can. */
    Optional<String> invalid(BigDecimal amount);

    /**
     * What {@code player} holds.
     *
     * @throws IllegalStateException when the source cannot be read, such as for an XP currency of an offline player
     */
    BigDecimal balance(UUID player);

    /** Takes {@code amount} from {@code player}. Nothing is taken unless the answer says it moved. */
    Move withdraw(UUID player, BigDecimal amount);

    /** Gives {@code amount} to {@code player}. Nothing is given unless the answer says it moved. */
    Move deposit(UUID player, BigDecimal amount);

    /**
     * The answer of a source to a withdrawal or a deposit.
     *
     * @param kind what happened
     * @param detail the words of the source, as plain text, or empty
     */
    record Move(Kind kind, String detail) {

        /** What a withdrawal or a deposit did. */
        public enum Kind {
            /** The amount moved. */
            MOVED,
            /** The balance did not cover the amount, and nothing moved. */
            SHORT,
            /** The source refused, and nothing moved. */
            DECLINED
        }

        /** Whether the amount moved. */
        public boolean moved() {
            return kind == Kind.MOVED;
        }

        /** The amount moved. */
        public static Move ok() {
            return new Move(Kind.MOVED, "");
        }

        /** An answer of {@code kind} with the words of the source. */
        public static Move of(Kind kind, String detail) {
            return new Move(kind, detail);
        }

        /**
         * The answer an economy gave. An overdrawn withdrawal moved. The detail is the message of the economy, or
         * the name of the status in lower case when it gave none.
         */
        public static Move of(EconomyResult result) {
            Kind kind = result.moved() ? Kind.MOVED
                : result.status() == EconomyResult.Status.INSUFFICIENT ? Kind.SHORT : Kind.DECLINED;
            String message = result.message();
            return new Move(kind, message == null || message.isBlank()
                ? result.status().name().toLowerCase(Locale.ROOT).replace('_', ' ') : message);
        }
    }
}
