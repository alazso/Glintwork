package so.alaz.glintwork.hook;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Dispatcher;
import so.alaz.taffy.platform.ThreadTag;

/**
 * Runs every exchange of value, in this order: the checks, the withdrawal of the price, the checks of the goods
 * again, the goods, and a refund when the goods did not change hands. An exchange with a payout runs the checks,
 * the checks of the goods again, the goods, the deposit of the payout, and takes the goods back when the deposit
 * declined or never ran. The checks and the goods run on the thread of the player, the price and the payout on
 * the thread their currency names. A withdrawal that throws is never followed by goods, a refund or a second try,
 * and a deposit of a payout that throws is never followed by a take back or a second try. It keeps nothing
 * between two exchanges and holds no item.
 */
public final class ExchangeCoordinator {

    private static final String VALIDATE = "exchange:validate";
    private static final String TAKE = "exchange:take";
    private static final String GIVE = "exchange:give";
    private static final String UNDO = "exchange:undo";
    private static final String PAY = "exchange:pay";
    private static final String LOG = "exchange:log";

    private final Currencies currencies;
    private final Dispatcher threads;
    private final ReviewList reviews;
    private final BooleanSupplier standby;
    private final BiConsumer<String, Throwable> errors;

    /**
     * @param currencies the currencies by id
     * @param threads runs a step on the thread a tag names. A future it completes with a failure means the step
     *     never ran
     * @param reviews lists the exchanges an admin has to look at
     * @param standby whether Glintwork stands by, which refuses every exchange
     * @param errors takes a failure with the name of its source
     */
    public ExchangeCoordinator(Currencies currencies, Dispatcher threads, ReviewList reviews, BooleanSupplier standby,
                               BiConsumer<String, Throwable> errors) {
        this.currencies = currencies;
        this.threads = threads;
        this.reviews = reviews;
        this.standby = standby;
        this.errors = errors;
    }

    /** What the checks before the withdrawal found: the result that ends the exchange, or the currency to ask. */
    private record Checked(@Nullable ExchangeResult stop, @Nullable Currency currency, @Nullable ThreadTag thread) {
    }

    /**
     * What became of the goods.
     *
     * @param done whether they changed hands
     * @param refusal the check that said no, or {@code null} when the commit ran
     * @param itemsBack whether a commit that threw was undone
     * @param error what went wrong, for the log
     */
    private record Given(boolean done, @Nullable Refusal refusal, boolean itemsBack, String error) {
    }

    /**
     * What became of the refund.
     *
     * @param moved whether the currency answered that it moved
     * @param unknown whether the deposit threw, so that whether it moved is unknown
     * @param error what stood in the way
     */
    private record Undone(boolean moved, boolean unknown, String error) {
    }

    /**
     * What became of a payout.
     *
     * @param move the answer of the currency, or {@code null} when the deposit threw, so that whether it moved is
     *     unknown
     * @param error what the currency said or threw, for the log
     */
    private record Paid(Currency.@Nullable Move move, String error) {
    }

    /**
     * Runs {@code exchange}. Call it on the thread of the player. The future is never completed with a failure,
     * and is completed on the thread of the last step that ran, which is not always the thread of the player.
     */
    public CompletableFuture<ExchangeResult> run(Exchange exchange) {
        CompletableFuture<ExchangeResult> result = new CompletableFuture<>();
        ThreadTag player = ThreadTag.entity(exchange.player());
        step(player, () -> validate(exchange), checked -> {
            Currency currency = checked.currency();
            ThreadTag thread = checked.thread();
            if (checked.stop() != null) {
                result.complete(checked.stop());
            } else if (currency == null || thread == null) {
                give(exchange, player, given -> result.complete(withoutPrice(exchange, given)));
            } else if (exchange.payment().payout()) {
                payout(exchange, player, currency, thread, result::complete);
            } else {
                step(thread, () -> take(exchange, currency), stop -> {
                    if (stop.isPresent()) {
                        result.complete(stop.get());
                    } else {
                        give(exchange, player, given -> {
                            if (given.done()) {
                                result.complete(ExchangeResult.of(ExchangeOutcome.SUCCESS, exchange, null, "", null));
                            } else {
                                step(thread, () -> refund(exchange, currency),
                                    undone -> result.complete(settle(exchange, given, undone)),
                                    () -> {
                                        errors.accept(UNDO, new IllegalStateException("the refund did not run"));
                                        result.complete(settle(exchange, given, new Undone(false, false, "not run")));
                                    });
                            }
                        });
                    }
                }, () -> result.complete(refused(exchange, Refusal.Reason.UNAVAILABLE, "")));
            }
        }, () -> result.complete(refused(exchange, Refusal.Reason.OFFLINE, "")));
        return result;
    }

    /**
     * The rest of an exchange with a payout: the goods on the thread of the player, then the deposit on the thread
     * of the currency. A deposit that declines or never runs is followed by the goods taken back on the thread of
     * the player; a deposit that throws keeps the goods where the commit put them.
     */
    private void payout(Exchange exchange, ThreadTag player, Currency currency, ThreadTag thread,
                        Consumer<ExchangeResult> end) {
        give(exchange, player, given -> {
            if (!given.done()) {
                end.accept(withoutPrice(exchange, given));
                return;
            }
            step(thread, () -> deposit(exchange, currency), paid -> {
                Currency.Move move = paid.move();
                if (move == null) {
                    end.accept(listed(ExchangeOutcome.PAYMENT_UNKNOWN, exchange, null, paid.error()));
                } else if (move.moved()) {
                    end.accept(ExchangeResult.of(ExchangeOutcome.SUCCESS, exchange, null, "", null));
                } else {
                    takeBack(exchange, player, back -> end.accept(back
                        ? ExchangeResult.of(ExchangeOutcome.PAYMENT_FAILED, exchange, null, move.detail(), null)
                        : listed(ExchangeOutcome.NEEDS_REVIEW, exchange, null,
                            "pay: " + paid.error() + "; undo: goods not taken back")));
                }
            }, () -> takeBack(exchange, player, back -> end.accept(back
                ? ExchangeResult.of(ExchangeOutcome.REVERTED, exchange, null, "", null)
                : listed(ExchangeOutcome.NEEDS_REVIEW, exchange, null,
                    "pay: not run; undo: goods not taken back"))));
        });
    }

    /** Pays the payout. */
    private Paid deposit(Exchange exchange, Currency currency) {
        try {
            Currency.Move move = currency.deposit(exchange.player(), exchange.payment().amount());
            return new Paid(move, move.kind() + ": " + move.detail());
        } catch (Throwable failure) {
            errors.accept(PAY, failure);
            return new Paid(null, text(failure));
        }
    }

    /** Takes back the goods on the thread of the player and gives whether all of them are back. */
    private void takeBack(Exchange exchange, ThreadTag player, Consumer<Boolean> then) {
        step(player, () -> {
            try {
                return exchange.goods().undo();
            } catch (Throwable failure) {
                errors.accept(UNDO, failure);
                return false;
            }
        }, then, () -> {
            errors.accept(UNDO, new IllegalStateException("the goods were not taken back"));
            then.accept(false);
        });
    }

    /**
     * Runs {@code task} on the thread of {@code tag}, then {@code ran} with its value, or {@code refused} when the
     * task never ran.
     */
    private <T> void step(ThreadTag tag, Supplier<T> task, Consumer<T> ran, Runnable refused) {
        CompletableFuture<T> hop;
        try {
            hop = threads.dispatch(tag, task);
        } catch (RuntimeException failure) {
            hop = CompletableFuture.failedFuture(failure);
        }
        hop.whenComplete((value, failure) -> {
            if (failure == null) {
                ran.accept(value);
            } else {
                refused.run();
            }
        });
    }

    private Checked validate(Exchange exchange) {
        try {
            if (standby.getAsBoolean()) {
                return stop(refused(exchange, Refusal.Reason.STANDBY, ""));
            }
            Optional<Refusal> policy = exchange.policy().get();
            if (policy.isPresent()) {
                return stop(ExchangeResult.of(ExchangeOutcome.REFUSED, exchange, policy.get(), "", null));
            }
            Optional<Refusal> goods = exchange.goods().check();
            if (goods.isPresent()) {
                return stop(ExchangeResult.of(ExchangeOutcome.REFUSED, exchange, goods.get(), "", null));
            }
            Exchange.Payment payment = exchange.payment();
            if (payment == null) {
                return new Checked(null, null, null);
            }
            Optional<Currency> found = currencies.resolve(payment.currency());
            if (found.isEmpty()) {
                return stop(refused(exchange, Refusal.Reason.CURRENCY_UNAVAILABLE, "no currency has that id"));
            }
            Currency currency = found.get();
            if (!currency.ready()) {
                return stop(refused(exchange, Refusal.Reason.CURRENCY_UNAVAILABLE, currency.detail()));
            }
            Optional<String> invalid = currency.invalid(payment.amount());
            if (invalid.isPresent()) {
                return stop(refused(exchange, Refusal.Reason.AMOUNT, invalid.get()));
            }
            return new Checked(null, currency, currency.thread(exchange.player()));
        } catch (Throwable failure) {
            errors.accept(VALIDATE, failure);
            return stop(refused(exchange, Refusal.Reason.ERROR, ""));
        }
    }

    /** Reads the balance and withdraws the price. Gives the result that ends the exchange, or empty when it is paid. */
    private Optional<ExchangeResult> take(Exchange exchange, Currency currency) {
        BigDecimal amount = exchange.payment().amount();
        try {
            if (currency.balance(exchange.player()).compareTo(amount) < 0) {
                return Optional.of(refused(exchange, Refusal.Reason.BALANCE, ""));
            }
        } catch (Throwable failure) {
            errors.accept(VALIDATE, failure);
            return Optional.of(refused(exchange, Refusal.Reason.ERROR, ""));
        }
        Currency.Move move;
        try {
            move = currency.withdraw(exchange.player(), amount);
        } catch (Throwable failure) {
            errors.accept(TAKE, failure);
            return Optional.of(listed(ExchangeOutcome.PAYMENT_UNKNOWN, exchange, null, text(failure)));
        }
        return move.moved() ? Optional.empty()
            : Optional.of(ExchangeResult.of(ExchangeOutcome.PAYMENT_FAILED, exchange, null, move.detail(), null));
    }

    /** Checks the goods again and commits them on the thread of the player, in one task. */
    private void give(Exchange exchange, ThreadTag player, Consumer<Given> then) {
        step(player, () -> {
            Goods goods = exchange.goods();
            try {
                Optional<Refusal> refusal = goods.check();
                if (refusal.isPresent()) {
                    return new Given(false, refusal.get(), true, name(refusal.get().reason()));
                }
            } catch (Throwable failure) {
                errors.accept(GIVE, failure);
                return new Given(false, Refusal.of(Refusal.Reason.ERROR), true, text(failure));
            }
            try {
                goods.commit();
                return new Given(true, null, true, "");
            } catch (Throwable failure) {
                errors.accept(GIVE, failure);
                return new Given(false, null, rolledBack(goods), text(failure));
            }
        }, then, () -> then.accept(new Given(false, Refusal.of(Refusal.Reason.OFFLINE), true,
            name(Refusal.Reason.OFFLINE))));
    }

    private boolean rolledBack(Goods goods) {
        try {
            return goods.rollback();
        } catch (Throwable failure) {
            errors.accept(GIVE, failure);
            return false;
        }
    }

    private Undone refund(Exchange exchange, Currency currency) {
        try {
            Currency.Move move = currency.deposit(exchange.player(), exchange.payment().amount());
            if (move.moved()) {
                return new Undone(true, false, "");
            }
            String declined = move.kind() + ": " + move.detail();
            errors.accept(UNDO, new IllegalStateException("the refund did not move, " + declined));
            return new Undone(false, false, declined);
        } catch (Throwable failure) {
            errors.accept(UNDO, failure);
            return new Undone(false, true, text(failure));
        }
    }

    /** The end of an exchange with a price whose goods did not change hands. */
    private ExchangeResult settle(Exchange exchange, Given given, Undone undone) {
        if (undone.moved() && given.itemsBack()) {
            return ExchangeResult.of(ExchangeOutcome.REVERTED, exchange, given.refusal(), "", null);
        }
        return listed(ExchangeOutcome.NEEDS_REVIEW, exchange, given.refusal(),
            review(given, undone.error(), undone.moved() ? "moved" : undone.unknown() ? "unknown" : "not moved"));
    }

    /** The end of an exchange without a price. */
    private ExchangeResult withoutPrice(Exchange exchange, Given given) {
        if (given.done()) {
            return ExchangeResult.of(ExchangeOutcome.SUCCESS, exchange, null, "", null);
        }
        if (given.refusal() != null) {
            return ExchangeResult.of(ExchangeOutcome.REFUSED, exchange, given.refusal(), "", null);
        }
        return given.itemsBack() ? ExchangeResult.of(ExchangeOutcome.REVERTED, exchange, null, "", null)
            : listed(ExchangeOutcome.NEEDS_REVIEW, exchange, null, review(given, "", "none"));
    }

    private static String review(Given given, String refundError, String refund) {
        List<String> undo = new ArrayList<>();
        if (!given.itemsBack()) {
            undo.add("items not put back");
        }
        if (!refundError.isEmpty()) {
            undo.add(refundError);
        }
        return "give: " + given.error() + "; undo: " + (undo.isEmpty() ? "done" : String.join(", ", undo))
            + "; refund: " + refund;
    }

    /** Lists the exchange for an admin and gives the result with the reference of the entry. */
    private ExchangeResult listed(ExchangeOutcome outcome, Exchange exchange, @Nullable Refusal refusal, String error) {
        String reference = null;
        try {
            reference = reviews.add(outcome, exchange, error).reference();
        } catch (Throwable failure) {
            errors.accept(LOG, failure);
        }
        return ExchangeResult.of(outcome, exchange, refusal, error, reference);
    }

    private static Checked stop(ExchangeResult result) {
        return new Checked(result, null, null);
    }

    private static ExchangeResult refused(Exchange exchange, Refusal.Reason reason, String detail) {
        return ExchangeResult.of(ExchangeOutcome.REFUSED, exchange, Refusal.of(reason), detail, null);
    }

    private static String name(Refusal.Reason reason) {
        return reason.name().toLowerCase(Locale.ROOT);
    }

    private static String text(Throwable failure) {
        return failure.getClass().getName() + ": " + failure.getMessage();
    }
}
