package so.alaz.glintwork.hook;

import java.time.InstantSource;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/**
 * The exchanges an admin has to look at, until each is marked resolved. Safe from any thread. Each listing and each
 * resolution is handed to the file as one line.
 */
public final class ReviewList {

    /** The letters and digits of a reference. None is easily taken for another. */
    public static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    /** The length of a reference. */
    public static final int REFERENCE_LENGTH = 6;
    /** The start of the amount of an entry whose amount was to be paid to the player rather than charged. */
    public static final String PAYOUT = "payout ";

    private final Map<String, ReviewEntry> open = new LinkedHashMap<>();
    private final Set<String> used = new HashSet<>();
    private final Consumer<String> append;
    private final Consumer<String> warn;
    private final InstantSource clock;
    private final Supplier<String> references;
    private final int unreadable;

    /**
     * @param existingLines the lines of the file as it is
     * @param append takes a new line of the file
     * @param warn takes a line for the console
     * @param clock the time of a listing and of a resolution
     * @param references draws a new reference
     */
    public ReviewList(List<String> existingLines, Consumer<String> append, Consumer<String> warn, InstantSource clock,
                      Supplier<String> references) {
        ReviewLine.Replay replay = ReviewLine.replay(existingLines);
        replay.open().forEach(entry -> open.put(entry.reference(), entry));
        used.addAll(replay.references());
        this.unreadable = replay.unreadable();
        this.append = append;
        this.warn = warn;
        this.clock = clock;
        this.references = references;
    }

    /** A source of references of {@link #REFERENCE_LENGTH} characters of {@link #ALPHABET}, drawn from {@code random}. */
    public static Supplier<String> references(RandomGenerator random) {
        return () -> {
            StringBuilder reference = new StringBuilder();
            for (int index = 0; index < REFERENCE_LENGTH; index++) {
                reference.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
            return reference.toString();
        };
    }

    /**
     * Lists {@code exchange}, which ended as {@code outcome}: keeps the entry, warns the console and hands the
     * line to the file.
     *
     * @param error what went wrong
     * @return the entry, with a reference no other entry has, open or resolved
     */
    public synchronized ReviewEntry add(ExchangeOutcome outcome, Exchange exchange, String error) {
        String reference = references.get();
        while (!used.add(reference)) {
            reference = references.get();
        }
        Exchange.Payment payment = exchange.payment();
        ReviewEntry entry = new ReviewEntry(reference, clock.instant(), outcome, exchange.player(),
            exchange.playerName(), exchange.kind(), payment == null ? ReviewEntry.NONE : payment.currency(),
            payment == null ? ReviewEntry.NONE
                : (payment.payout() ? PAYOUT : "") + payment.amount().toPlainString(), describe(exchange.goods()),
            error);
        open.put(entry.reference(), entry);
        warn.accept("Transaction " + entry.reference() + " needs an admin: " + entry.outcome() + ", "
            + entry.playerName() + " (" + entry.player() + "), " + entry.kind() + ", " + entry.amount() + " "
            + entry.currency() + ", items: " + entry.items() + ", error: " + entry.error()
            + ". See /glintwork transactions.");
        append.accept(ReviewLine.open(entry));
        return entry;
    }

    private static String describe(Goods goods) {
        try {
            return goods.describe();
        } catch (RuntimeException failure) {
            return "not described: " + failure;
        }
    }

    /** The entries that are not resolved, oldest first. */
    public synchronized List<ReviewEntry> open() {
        return List.copyOf(open.values());
    }

    /**
     * Marks the entry of {@code reference} resolved by {@code admin} and hands the line to the file. The case of
     * the reference does not matter.
     *
     * @return whether an open entry had the reference
     */
    public synchronized boolean resolve(String reference, String admin) {
        ReviewEntry entry = open.remove(reference.toUpperCase(Locale.ROOT));
        if (entry == null) {
            return false;
        }
        append.accept(ReviewLine.resolved(entry.reference(), clock.instant(), admin));
        return true;
    }

    /** How many lines of the file as it was could not be read. */
    public int unreadable() {
        return unreadable;
    }
}
