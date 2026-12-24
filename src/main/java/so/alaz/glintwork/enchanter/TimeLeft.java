package so.alaz.glintwork.enchanter;

import java.util.Locale;
import java.util.Map;

/**
 * How long a wait still runs, as a message shows it. The time is rounded up to what its largest unit shows, so a
 * message never names less than what is left: seconds below a minute, minutes below an hour, hours and minutes
 * below a day, and days and hours from a day on.
 *
 * @param unit the largest part that is not zero, which names the message
 * @param days the whole days
 * @param hours the hours beside the days, 0 to 23
 * @param minutes the minutes beside the hours, 0 to 59; 0 from a day on
 * @param seconds the seconds, 1 to 59 below a minute and 0 from a minute on
 */
public record TimeLeft(Unit unit, long days, long hours, long minutes, long seconds) {

    private static final long SECOND = 1000;
    private static final long MINUTE = 60;
    private static final long HOUR = 60;
    private static final long DAY = 24;

    /** The largest part of a time that is not zero. */
    public enum Unit {
        /** A day or more. */
        DAYS,
        /** An hour or more and less than a day. */
        HOURS,
        /** A minute or more and less than an hour. */
        MINUTES,
        /** Less than a minute. */
        SECONDS;

        /** The end of the key of a message for this unit, such as {@code minutes}. */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * The time left of {@code millis} milliseconds. Anything under a second, zero and below included, is one
     * second.
     */
    public static TimeLeft of(long millis) {
        long seconds = Math.max(1, up(millis, SECOND));
        if (seconds < MINUTE) {
            return new TimeLeft(Unit.SECONDS, 0, 0, 0, seconds);
        }
        long minutes = up(seconds, MINUTE);
        if (minutes < HOUR) {
            return new TimeLeft(Unit.MINUTES, 0, 0, minutes, 0);
        }
        if (minutes < DAY * HOUR) {
            return new TimeLeft(Unit.HOURS, 0, minutes / HOUR, minutes % HOUR, 0);
        }
        long hours = up(minutes, HOUR);
        return new TimeLeft(Unit.DAYS, hours / DAY, hours % DAY, 0, 0);
    }

    /** The parts by placeholder: {@code days}, {@code hours}, {@code minutes} and {@code seconds}. */
    public Map<String, String> tags() {
        return Map.of("days", Long.toString(days), "hours", Long.toString(hours), "minutes",
            Long.toString(minutes), "seconds", Long.toString(seconds));
    }

    private static long up(long amount, long unit) {
        return amount <= 0 ? 0 : (amount - 1) / unit + 1;
    }
}
