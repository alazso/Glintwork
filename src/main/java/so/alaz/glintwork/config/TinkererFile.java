package so.alaz.glintwork.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Strict;
import so.alaz.glintwork.engine.Ids;
import so.alaz.glintwork.engine.OptionType;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigReader;

/**
 * What the tinkerer pays, as {@code tinkerer.yml} gives it: for books and for enchanted items, the kind of reward
 * and an amount of it made of a base and an amount per level of each enchantment. An entry under
 * {@code enchantments} is an amount per level, or a base for holding the enchantment and an amount per level.
 *
 * @param currency the id of the currency a reward of {@link Reward#CURRENCY} is paid in
 * @param dustPercent the percent of each mystery dust a reward of {@link Reward#MYSTERY_DUST} pays, 1 to 100
 * @param books the rates of an enchantment book
 * @param items the rates of an enchanted item
 * @param dust whether mystery dust is handed out. While it is not, an item whose reward is
 *     {@link Reward#MYSTERY_DUST} cannot be sold
 */
public record TinkererFile(String currency, int dustPercent, Rates books, Rates items, boolean dust) {

    /** A file under which mystery dust is handed out. */
    public TinkererFile(String currency, int dustPercent, Rates books, Rates items) {
        this(currency, dustPercent, books, items, true);
    }

    /** This file with mystery dust handed out or not. */
    public TinkererFile withDust(boolean handedOut) {
        return handedOut == dust ? this : new TinkererFile(currency, dustPercent, books, items, handedOut);
    }

    /** The name of the file in the data folder and in the plugin jar. */
    public static final String NAME = "tinkerer.yml";
    /** The key that holds the layout version of the file. */
    public static final String VERSION_KEY = "config-version";
    /** The layout version this build reads. */
    public static final int VERSION = 1;
    /** The highest amount the file accepts. */
    public static final int MOST = 1_000_000_000;

    private static final List<String> KEYS = List.of(VERSION_KEY, "currency", "mystery-dust-percent", "books",
        "items", "reward", "base", "per-level", "enchantments");
    private static final OptionType<Integer> AMOUNT = OptionTypes.integer(0, MOST);
    private static final Pattern KEY = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    /** What an item is paid in. */
    public enum Reward {
        /** A bottle of experience that holds the amount in experience points. */
        XP_BOTTLE,
        /** The amount in mystery dust. Books only. */
        MYSTERY_DUST,
        /** The amount in the currency of the file. */
        CURRENCY;

        /** The name of the reward in the file, such as {@code xp-bottle}. */
        public String id() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }

        /** The reward with the name {@code id}, or empty. */
        public static Optional<Reward> of(String id) {
            return Arrays.stream(values()).filter(reward -> reward.id().equals(id)).findFirst();
        }
    }

    /**
     * What one kind of item pays.
     *
     * @param reward what it is paid in
     * @param base the amount every such item pays
     * @param perLevel the amount for each level of an enchantment {@code enchantments} does not name
     * @param enchantments the amount for each level of an enchantment, by the id of a Glintwork enchantment or the
     *     key of a vanilla one, such as {@code minecraft:sharpness}
     * @param bases the amount an item is paid once for holding an enchantment, by the same ids, for the entries
     *     that give a base above 0
     */
    public record Rates(Reward reward, int base, int perLevel, Map<String, Integer> enchantments,
                        Map<String, Integer> bases) {

        /** Copies the maps, keeps their order and drops each base of 0. */
        public Rates {
            Objects.requireNonNull(reward, "reward");
            enchantments = Collections.unmodifiableMap(new LinkedHashMap<>(enchantments));
            Map<String, Integer> held = new LinkedHashMap<>(bases);
            held.values().removeIf(amount -> amount == 0);
            bases = Collections.unmodifiableMap(held);
        }

        /** Rates whose entries pay per level only. */
        public Rates(Reward reward, int base, int perLevel, Map<String, Integer> enchantments) {
            this(reward, base, perLevel, enchantments, Map.of());
        }

        /** The amount for each level of the enchantment {@code id}. */
        public int perLevel(String id) {
            return enchantments.getOrDefault(id, perLevel);
        }

        /**
         * The amount an item pays once for holding the enchantment {@code id}, whatever its level: 0 unless its
         * entry gives a base.
         */
        public int baseOf(String id) {
            return bases.getOrDefault(id, 0);
        }
    }

    /**
     * The warning for books that are paid in mystery dust while none is handed out, so that no book can be sold.
     * Empty otherwise.
     */
    public Optional<String> dustWarning() {
        return dust || books.reward() != Reward.MYSTERY_DUST ? Optional.empty()
            : Optional.of("books.reward is mystery-dust, and no mystery dust is handed out while books.chances is"
                + " false in config.yml, so the tinkerer takes no book. Set books.reward to xp-bottle or currency.");
    }

    /**
     * The warnings of this file for a server on which books have percents or not: {@code unknown}, then
     * {@link #dustWarning()} as it reads with mystery dust handed out only while {@code chances} holds.
     *
     * @param unknown the warnings of {@link #unknownEnchantments}
     * @param chances whether books have percents
     */
    public List<String> warnings(List<String> unknown, boolean chances) {
        List<String> warnings = new ArrayList<>(unknown);
        withDust(chances).dustWarning().ifPresent(warnings::add);
        return warnings;
    }

    /**
     * A warning for each key under {@code books.enchantments} and {@code items.enchantments} that is neither the id
     * of a Glintwork enchantment nor the key of an enchantment of the server, in the order of the file. Such an
     * entry matches no enchantment, so the enchantment it meant pays {@code per-level}. A key without a namespace
     * whose name is the path of a key of the server names that key as the fix, the {@code minecraft} one first.
     *
     * @param catalog the ids of the Glintwork enchantments
     * @param server the keys of the enchantments of the server, such as {@code minecraft:sharpness}
     */
    public List<String> unknownEnchantments(Set<String> catalog, Set<String> server) {
        List<String> warnings = new ArrayList<>();
        unknown("books", books, catalog, server, warnings);
        unknown("items", items, catalog, server, warnings);
        return warnings;
    }

    private static void unknown(String path, Rates rates, Set<String> catalog, Set<String> server,
                                List<String> warnings) {
        for (String id : rates.enchantments().keySet()) {
            if (catalog.contains(id) || server.contains(id)) {
                continue;
            }
            String warning = path + ".enchantments." + id + " is neither a Glintwork enchantment nor an enchantment"
                + " of the server, so it matches nothing";
            Optional<String> meant = id.indexOf(':') >= 0 ? Optional.empty()
                : server.contains("minecraft:" + id) ? Optional.of("minecraft:" + id)
                : server.stream().filter(key -> key.endsWith(":" + id)).sorted().findFirst();
            warnings.add(meant.map(key -> warning + "; did you mean " + key + "?").orElse(warning + "."));
        }
    }

    /**
     * Reads a parsed {@code tinkerer.yml}.
     *
     * @param fileName the name of the file, for the problems
     * @throws ConfigLoadException when the file has an error, with a message that starts with {@code fileName} and
     *     every error as a problem that names its path
     */
    public static TinkererFile read(YamlConfiguration yaml, String fileName) throws ConfigLoadException {
        ConfigReader reader = new ConfigReader(yaml, fileName, line -> { });
        reader.value(VERSION_KEY);
        String currency = required(reader, "currency",
            OptionTypes.choice("a currency", () -> Categories.CURRENCIES));
        Integer percent = required(reader, "mystery-dust-percent", OptionTypes.integer(1, 100));
        Rates books = rates(reader, "books", true);
        Rates items = rates(reader, "items", false);
        Strict.rejectUnreadKeys(reader, KEYS);
        try {
            Strict.requireClean(reader);
        } catch (ConfigLoadException failure) {
            throw ConfigLoadException.withProblems(fileName + ": " + failure.getMessage(), failure.problems());
        }
        return new TinkererFile(currency, percent, books, items);
    }

    private static @Nullable Rates rates(ConfigReader reader, String path, boolean books) {
        if (!reader.isSection(path)) {
            reader.error(path, reader.value(path) == null ? "is missing"
                    : "is " + ConfigReader.describe(reader.value(path)) + ", which is not a group of keys",
                "put reward, base, per-level and enchantments beneath it");
            return null;
        }
        Reward reward = reward(reader, path + ".reward", books);
        Integer base = required(reader, path + ".base", AMOUNT);
        Integer perLevel = required(reader, path + ".per-level", AMOUNT);
        Map<String, Integer> enchantments = new LinkedHashMap<>();
        Map<String, Integer> bases = new LinkedHashMap<>();
        String listed = path + ".enchantments";
        Object value = reader.value(listed);
        if (value != null && !reader.isSection(listed)) {
            reader.error(listed, "is " + ConfigReader.describe(value) + ", which is not a group of keys",
                "put one enchantment id or key beneath it for each amount, such as viper: 20");
        }
        for (String id : reader.isSection(listed) ? reader.children(listed) : List.<String>of()) {
            String entry = listed + "." + id;
            if (!Ids.valid(id) && !KEY.matcher(id).matches()) {
                reader.error(entry, "is not an enchantment id or key",
                    "use the id of a Glintwork enchantment, such as viper, or the key of a vanilla one, such as"
                        + " minecraft:sharpness");
                reader.value(entry);
                continue;
            }
            Integer held = reader.isSection(entry) ? required(reader, entry + ".base", AMOUNT) : Integer.valueOf(0);
            Integer amount = required(reader, reader.isSection(entry) ? entry + ".per-level" : entry, AMOUNT);
            if (amount != null && held != null) {
                enchantments.put(id, amount);
                bases.put(id, held);
            }
        }
        return reward == null || base == null || perLevel == null ? null
            : new Rates(reward, base, perLevel, enchantments, bases);
    }

    private static @Nullable Reward reward(ConfigReader reader, String path, boolean books) {
        List<String> names = Arrays.stream(Reward.values())
            .filter(reward -> books || reward != Reward.MYSTERY_DUST).map(Reward::id).toList();
        if (!books && Reward.MYSTERY_DUST.id().equals(reader.value(path))) {
            reader.error(path, "is mystery-dust, which only books are paid in", "use xp-bottle or currency");
            return null;
        }
        String name = required(reader, path, OptionTypes.choice("a reward", () -> names));
        return name == null ? null : Reward.of(name).orElse(null);
    }

    private static <T> @Nullable T required(ConfigReader reader, String path, OptionType<T> type) {
        if (reader.value(path) == null) {
            reader.error(path, "is missing", "add " + type.expected());
            return null;
        }
        return type.read(reader, path);
    }
}
