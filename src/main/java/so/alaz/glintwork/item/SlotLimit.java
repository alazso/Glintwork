package so.alaz.glintwork.item;

import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalInt;
import so.alaz.glintwork.config.EnchantSettings;

/**
 * How many enchantments one item may hold for one applicant, and where each number came from. The limit is the
 * lower of the base adjusted by the slot value of the item and the maximum, and never below 0.
 *
 * @param base the places every item has: the higher of {@link #BASE_KEY} and the highest
 *     {@code glintwork.base-limit.<n>} the applicant holds
 * @param baseSource the permission or the config key that set {@code base}
 * @param value the slot value the item stores: slots slot crystals added, less slots failed books took
 * @param maximum the most places an item has: the highest of {@link #MAXIMUM_KEY}, the highest
 *     {@code glintwork.limit.<n>} the applicant holds, and {@code base}
 * @param maximumSource the permission or the config key that set {@code maximum}; {@code baseSource} when the base
 *     lifted it
 */
public record SlotLimit(int base, String baseSource, int value, int maximum, String maximumSource) {

    /** The start of the permission that sets the base, followed by a whole number. */
    public static final String BASE_PERMISSION = "glintwork.base-limit.";
    /** The start of the permission that sets the maximum, followed by a whole number. */
    public static final String MAXIMUM_PERMISSION = "glintwork.limit.";
    /** The config key of the base. */
    public static final String BASE_KEY = "enchanting.base-limit";
    /** The config key of the maximum. */
    public static final String MAXIMUM_KEY = "enchanting.limit";
    /** The highest number a limit permission sets. A permission with a higher number is not read. */
    public static final int HIGHEST = 1000;

    /** Checks the sources. */
    public SlotLimit {
        Objects.requireNonNull(baseSource, "baseSource");
        Objects.requireNonNull(maximumSource, "maximumSource");
    }

    /**
     * The numbers for an item with the slot value {@code value}, for an applicant who holds the permissions
     * {@code granted} with the value true. A limit permission only raises a number: the base is the higher of the
     * settings and the highest {@code glintwork.base-limit.<n>}, the maximum the higher of the settings and the
     * highest {@code glintwork.limit.<n>}, and a base above that maximum lifts the maximum to the base. A limit
     * permission whose number is not a whole number from 0 to {@link #HIGHEST}, written in digits, is not read.
     */
    public static SlotLimit of(EnchantSettings settings, int value, Collection<String> granted) {
        String baseSource = BASE_KEY;
        int base = settings.baseLimit();
        String maximumSource = MAXIMUM_KEY;
        int maximum = settings.limit();
        for (String permission : granted) {
            OptionalInt number = number(BASE_PERMISSION, permission);
            if (number.isPresent() && number.getAsInt() > base) {
                base = number.getAsInt();
                baseSource = BASE_PERMISSION + base;
            }
            number = number(MAXIMUM_PERMISSION, permission);
            if (number.isPresent() && number.getAsInt() > maximum) {
                maximum = number.getAsInt();
                maximumSource = MAXIMUM_PERMISSION + maximum;
            }
        }
        if (base > maximum) {
            maximum = base;
            maximumSource = baseSource;
        }
        return new SlotLimit(base, baseSource, value, maximum, maximumSource);
    }

    /**
     * The number of {@code permission} when it is {@code prefix} followed by a whole number from 0 to
     * {@link #HIGHEST} in digits, without regard to letter case. Empty for any other permission.
     */
    public static OptionalInt number(String prefix, String permission) {
        String lower = permission.toLowerCase(Locale.ROOT);
        if (!lower.startsWith(prefix)) {
            return OptionalInt.empty();
        }
        String digits = lower.substring(prefix.length());
        if (digits.isEmpty() || digits.length() > 4 || !digits.chars().allMatch(c -> c >= '0' && c <= '9')) {
            return OptionalInt.empty();
        }
        int number = Integer.parseInt(digits);
        return number <= HIGHEST ? OptionalInt.of(number) : OptionalInt.empty();
    }

    /** The most enchantments the item holds, from 0 to {@code maximum}. */
    public int limit() {
        return (int) Math.max(0, Math.min(maximum, (long) base + value));
    }

    /**
     * The places of {@link #limit} an item that uses {@code used} of them has free, and 0 when it uses as many or
     * more.
     *
     * @param used the places the item uses, 0 or more
     */
    public int free(int used) {
        return Math.max(0, limit() - used);
    }

    /**
     * Whether one more slot on the item raises the base adjusted by its slot value without passing the maximum. A
     * maximum of 0 leaves no room.
     */
    public boolean room() {
        return maximum > 0 && (long) base + value < maximum;
    }

    /** Whether {@code base} came from a permission. */
    public boolean baseFromPermission() {
        return baseSource.startsWith(BASE_PERMISSION);
    }

    /** Whether {@code maximum} came from a permission. */
    public boolean maximumFromPermission() {
        return maximumSource.startsWith(MAXIMUM_PERMISSION);
    }

    /** Whether the base lifted {@code maximum} to its own number. */
    public boolean maximumFromBase() {
        return maximumSource.equals(baseSource);
    }
}
