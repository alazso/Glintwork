package so.alaz.glintwork.ce;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.random.RandomGenerator;

/** The codes that confirm a finalize. One code waits for each sender. Thread-safe. */
public final class FinalizeConfirm {

    /** How long a code stays valid. */
    public static final Duration LIFE = Duration.ofSeconds(60);
    /** The number of characters of a code. */
    public static final int LENGTH = 6;

    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final InstantSource clock;
    private final RandomGenerator random;
    private final Map<String, Waiting> waiting = new HashMap<>();

    /** What a typed code did. */
    public enum Answer {
        /** The code is the one that waited and was still valid. */
        CONFIRMED,
        /** No code waited for the sender. */
        NONE,
        /** The code is not the one that waited. */
        WRONG,
        /** The code is the one that waited, and it was no longer valid. */
        EXPIRED
    }

    private record Waiting(String code, Instant end) {
    }

    /**
     * @param clock gives the time a code is made and used at
     * @param random draws the characters of a code
     */
    public FinalizeConfirm(InstantSource clock, RandomGenerator random) {
        this.clock = clock;
        this.random = random;
    }

    /** A new code for {@code sender}, which replaces the one that waited. */
    public synchronized String request(String sender) {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int index = 0; index < LENGTH; index++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        waiting.put(sender, new Waiting(code.toString(), clock.instant().plus(LIFE)));
        return code.toString();
    }

    /** Uses up the code that waits for {@code sender}, whatever the answer. Letters match in either case. */
    public synchronized Answer confirm(String sender, String typed) {
        Waiting held = waiting.remove(sender);
        if (held == null) {
            return Answer.NONE;
        }
        if (!held.code().equals(typed.toUpperCase(Locale.ROOT))) {
            return Answer.WRONG;
        }
        return clock.instant().isAfter(held.end()) ? Answer.EXPIRED : Answer.CONFIRMED;
    }

    /** Drops every waiting code. */
    public synchronized void clear() {
        waiting.clear();
    }
}
