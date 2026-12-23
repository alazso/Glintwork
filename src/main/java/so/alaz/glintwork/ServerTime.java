package so.alaz.glintwork;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** How Glintwork shows a time to an owner: date and time of day in a zone, with the offset of that zone. */
public final class ServerTime {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss xxx", Locale.ROOT);

    private ServerTime() {
    }

    /** {@code time} in {@code zone}, such as {@code 2026-12-22 21:26:32 -08:00}. */
    public static String text(Instant time, ZoneId zone) {
        return TIME.format(time.atZone(zone));
    }
}
