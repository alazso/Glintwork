package so.alaz.glintwork.item;

/** Roman numerals for enchantment levels. */
public final class Roman {

    private static final int[] VALUES = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
    private static final String[] SYMBOLS = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

    private Roman() {
    }

    /** {@code number} as a Roman numeral from 1 to 3999, and in digits outside that range. */
    public static String of(int number) {
        if (number < 1 || number > 3999) {
            return Integer.toString(number);
        }
        StringBuilder numeral = new StringBuilder();
        int rest = number;
        for (int index = 0; index < VALUES.length; index++) {
            while (rest >= VALUES[index]) {
                numeral.append(SYMBOLS[index]);
                rest -= VALUES[index];
            }
        }
        return numeral.toString();
    }
}
