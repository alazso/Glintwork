package so.alaz.glintwork.hook;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * The conservation check of the dupe and loss tests. A {@link Snapshot} holds every item a test can see, by place,
 * and every balance, by currency. {@link #assertConserved} checks that the items and balances after an action are
 * those before it plus what the action states: the items it gives, the items it takes and the price it is paid. An
 * item is a text such as {@code diamond*3}, as {@link MemorySlots} holds it, and two items of the same name are
 * the same item. The owner of a place is the text before its colon, such as {@code steve} for {@code steve:11}.
 * {@link #assertOwned} checks the totals of each owner, and {@link #assertKept} the stacks of the places of one.
 */
public final class Ledger {

    private Ledger() {
    }

    /**
     * Every item by place and every balance by currency at one moment.
     *
     * @param places the item in each place that holds one, such as {@code steve:11} or {@code ground:0}
     * @param balances the balance of each currency, such as {@code money}
     */
    public record Snapshot(Map<String, String> places, Map<String, BigDecimal> balances) {

        /** Copies the maps and keeps their order. */
        public Snapshot {
            places = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(places));
            balances = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(balances));
        }

        /** How many of each item the snapshot holds, by name, wherever they are. */
        public Map<String, Integer> totals() {
            Map<String, Integer> totals = new TreeMap<>();
            places.values().forEach(item -> totals.merge(name(item), amount(item), Integer::sum));
            return totals;
        }
    }

    /** What an action states it moves: items given and taken, and currency paid. Empty when it moves nothing. */
    public static final class Outcome {

        private final Map<String, Integer> items = new TreeMap<>();
        private final Map<String, BigDecimal> balances = new TreeMap<>();
        private final List<String> parts = new ArrayList<>();

        private Outcome() {
        }

        /** An action that moves nothing. */
        public static Outcome none() {
            return new Outcome();
        }

        /** Adds {@code item}, such as {@code book_viper_3_40_25*1}, to what the action gives. */
        public Outcome gives(String item) {
            items.merge(name(item), amount(item), Integer::sum);
            parts.add("gives " + item);
            return this;
        }

        /** Adds {@code item} to what the action takes. */
        public Outcome takes(String item) {
            items.merge(name(item), -amount(item), Integer::sum);
            parts.add("takes " + item);
            return this;
        }

        /** Everything {@code one} and {@code other} move together. */
        public static Outcome both(Outcome one, Outcome other) {
            Outcome both = new Outcome();
            for (Outcome part : List.of(one, other)) {
                part.items.forEach((name, amount) -> both.items.merge(name, amount, Integer::sum));
                part.balances.forEach((currency, amount) -> both.balances.merge(currency, amount, BigDecimal::add));
                both.parts.addAll(part.parts);
            }
            return both;
        }

        /** Whether the action moves nothing. */
        public boolean empty() {
            return parts.isEmpty();
        }

        /** Whether the player pays some of {@code currency}. */
        public boolean charges(String currency) {
            return balances.getOrDefault(currency, BigDecimal.ZERO).signum() < 0;
        }

        /** Takes {@code from} and gives {@code to}: one item changed into another. */
        public Outcome changes(String from, String to) {
            return takes(from).gives(to);
        }

        /** Adds {@code amount} of {@code currency} to what the player pays. */
        public Outcome pays(String currency, String amount) {
            balances.merge(currency, new BigDecimal(amount).negate(), BigDecimal::add);
            parts.add("pays " + amount + " " + currency);
            return this;
        }

        /** The places of {@code snapshot} that hold an item the action takes some of. */
        public Set<String> from(Snapshot snapshot) {
            Set<String> places = new TreeSet<>();
            snapshot.places().forEach((place, item) -> {
                if (items.getOrDefault(name(item), 0) < 0) {
                    places.add(place);
                }
            });
            return places;
        }

        /** Adds {@code amount} of {@code currency} to what the player is paid. */
        public Outcome earns(String currency, String amount) {
            balances.merge(currency, new BigDecimal(amount), BigDecimal::add);
            parts.add("earns " + amount + " " + currency);
            return this;
        }

        @Override
        public String toString() {
            return parts.isEmpty() ? "nothing" : String.join(", ", parts);
        }
    }

    /**
     * Checks that {@code after} holds exactly the items and balances of {@code before} plus {@code outcome}.
     *
     * @throws AssertionError with every item and balance that differs, and every place that changed
     */
    public static void assertConserved(Snapshot before, Snapshot after, Outcome outcome) {
        List<String> wrong = new ArrayList<>();
        Map<String, Integer> was = before.totals();
        Map<String, Integer> is = after.totals();
        TreeSet<String> names = new TreeSet<>(was.keySet());
        names.addAll(is.keySet());
        names.addAll(outcome.items.keySet());
        for (String name : names) {
            int expected = was.getOrDefault(name, 0) + outcome.items.getOrDefault(name, 0);
            int actual = is.getOrDefault(name, 0);
            if (expected != actual) {
                wrong.add("  " + name + ": " + was.getOrDefault(name, 0) + " before, " + expected + " expected, "
                    + actual + " after (" + (actual > expected ? "dupe of " + (actual - expected)
                    : "loss of " + (expected - actual)) + ")");
            }
        }
        TreeSet<String> currencies = new TreeSet<>(before.balances().keySet());
        currencies.addAll(after.balances().keySet());
        currencies.addAll(outcome.balances.keySet());
        for (String currency : currencies) {
            BigDecimal expected = before.balances().getOrDefault(currency, BigDecimal.ZERO)
                .add(outcome.balances.getOrDefault(currency, BigDecimal.ZERO));
            BigDecimal actual = after.balances().getOrDefault(currency, BigDecimal.ZERO);
            if (expected.compareTo(actual) != 0) {
                wrong.add("  " + currency + ": " + before.balances().get(currency) + " before, "
                    + expected.toPlainString() + " expected, " + actual.toPlainString() + " after");
            }
        }
        if (!wrong.isEmpty()) {
            throw new AssertionError("not conserved for the outcome " + outcome + ":\n" + String.join("\n", wrong)
                + "\nplaces that changed:\n" + moves(before, after));
        }
    }

    /**
     * Checks that the items of each owner in {@code after} are those it held in {@code before} plus what
     * {@code outcomes} states for it, by name; an owner {@code outcomes} leaves out holds what it held. Balances are
     * not checked.
     *
     * @throws AssertionError with every owner and item that differs, and every place that changed
     */
    public static void assertOwned(Snapshot before, Snapshot after, Map<String, Outcome> outcomes) {
        TreeSet<String> owners = new TreeSet<>(outcomes.keySet());
        before.places().keySet().forEach(place -> owners.add(owner(place)));
        after.places().keySet().forEach(place -> owners.add(owner(place)));
        List<String> wrong = new ArrayList<>();
        for (String owner : owners) {
            Map<String, Integer> was = totals(before, owner);
            Map<String, Integer> is = totals(after, owner);
            Outcome outcome = outcomes.getOrDefault(owner, Outcome.none());
            TreeSet<String> names = new TreeSet<>(was.keySet());
            names.addAll(is.keySet());
            names.addAll(outcome.items.keySet());
            for (String name : names) {
                int expected = was.getOrDefault(name, 0) + outcome.items.getOrDefault(name, 0);
                int actual = is.getOrDefault(name, 0);
                if (expected != actual) {
                    wrong.add("  " + owner + " " + name + ": " + was.getOrDefault(name, 0) + " before, " + expected
                        + " expected, " + actual + " after");
                }
            }
        }
        if (!wrong.isEmpty()) {
            throw new AssertionError("not owned as stated " + outcomes + ":\n" + String.join("\n", wrong)
                + "\nplaces that changed:\n" + moves(before, after));
        }
    }

    /**
     * Checks that every place of {@code owner} that held a stack in {@code before}, other than {@code except},
     * holds the same stack in {@code after}.
     *
     * @throws AssertionError with every such place that changed
     */
    public static void assertKept(Snapshot before, Snapshot after, String owner, Set<String> except) {
        List<String> wrong = new ArrayList<>();
        before.places().forEach((place, item) -> {
            if (owner(place).equals(owner) && !except.contains(place) && !item.equals(after.places().get(place))) {
                @Nullable String is = after.places().get(place);
                wrong.add("  " + place + ": " + item + " -> " + (is == null ? "empty" : is));
            }
        });
        if (!wrong.isEmpty()) {
            throw new AssertionError("places of " + owner + " changed:\n" + String.join("\n", wrong));
        }
    }

    private static String owner(String place) {
        int colon = place.indexOf(':');
        return colon < 0 ? place : place.substring(0, colon);
    }

    private static Map<String, Integer> totals(Snapshot snapshot, String owner) {
        Map<String, Integer> totals = new TreeMap<>();
        snapshot.places().forEach((place, item) -> {
            if (owner(place).equals(owner)) {
                totals.merge(name(item), amount(item), Integer::sum);
            }
        });
        return totals;
    }

    /**
     * Checks that {@code after} holds exactly the items and balances of {@code before}, either plus all of
     * {@code outcome} or plus nothing, and answers which.
     *
     * @return whether {@code outcome} happened
     * @throws AssertionError with what differs from both, when {@code after} matches neither
     */
    public static boolean assertAllOrNothing(Snapshot before, Snapshot after, Outcome outcome) {
        try {
            assertConserved(before, after, outcome);
            return true;
        } catch (AssertionError all) {
            try {
                assertConserved(before, after, Outcome.none());
                return false;
            } catch (AssertionError nothing) {
                throw new AssertionError("neither all nor nothing happened\n" + all.getMessage() + "\n"
                    + nothing.getMessage());
            }
        }
    }

    /**
     * Checks that {@code after} holds every item in the place {@code before} held it, and the same balances.
     *
     * @throws AssertionError with every place and balance that changed
     */
    public static void assertUnchanged(Snapshot before, Snapshot after) {
        if (!before.places().equals(after.places()) || !same(before.balances(), after.balances())) {
            throw new AssertionError("changed:\n" + moves(before, after) + "\nbalances " + before.balances()
                + " before, " + after.balances() + " after");
        }
    }

    private static boolean same(Map<String, BigDecimal> one, Map<String, BigDecimal> other) {
        if (!one.keySet().equals(other.keySet())) {
            return false;
        }
        return one.entrySet().stream().allMatch(entry -> entry.getValue().compareTo(other.get(entry.getKey())) == 0);
    }

    private static String moves(Snapshot before, Snapshot after) {
        TreeSet<String> places = new TreeSet<>(before.places().keySet());
        places.addAll(after.places().keySet());
        List<String> lines = new ArrayList<>();
        for (String place : places) {
            @Nullable String was = before.places().get(place);
            @Nullable String is = after.places().get(place);
            if (!Objects.equals(was, is)) {
                lines.add("  " + place + ": " + (was == null ? "empty" : was) + " -> " + (is == null ? "empty" : is));
            }
        }
        return lines.isEmpty() ? "  none" : String.join("\n", lines);
    }

    /** The name of {@code item}: the text before the amount. */
    static String name(String item) {
        int star = item.lastIndexOf('*');
        return star < 0 ? item : item.substring(0, star);
    }

    /** The amount of {@code item}: the number after its name, 1 when it has none. */
    static int amount(String item) {
        int star = item.lastIndexOf('*');
        return star < 0 ? 1 : Integer.parseInt(item.substring(star + 1));
    }
}
