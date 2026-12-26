package so.alaz.glintwork.ce;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.mechanic.AreaBreak;
import so.alaz.glintwork.mechanic.Flight;
import so.alaz.glintwork.mechanic.Rage;
import so.alaz.glintwork.mechanic.TreeBreak;
import so.alaz.glintwork.mechanic.VeinBreak;
import so.alaz.glintwork.mechanic.Wear;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries the options under {@code Settings.EnchantmentOptions} of the {@code config.yml} of CrazyEnchantments that a
 * server edited over to the effects of the definition files of Glintwork that do the same: the durability rule of
 * Blast, VeinMiner and TreeFeller, the enemy radius, regions and worlds of Wings, and the step, the most hits, the
 * reset and the display of Rage. A definition file is read only when one of its options is edited. Each edited value
 * is set in every effect of its type over what the file holds, a value the file already holds is not written again,
 * and every other key and comment of the file stays. Each file is written once. A value Glintwork cannot express
 * gets a skipped line that says why. The step and the most hits of Rage are counted for each level up to the
 * max-level the definition has once the import of {@code Enchantments.yml} has run.
 */
final class CeOptionImport {

    private static final String FILE = CeKeys.CONFIG;
    private static final String OPTIONS = "EnchantmentOptions.";
    private static final String WINGS = OPTIONS + "Wings.";
    /** The keys under {@link #WINGS} that name the worlds where CrazyEnchantments let the wearer fly anywhere. */
    private static final List<String> WORLD_LISTS = List.of("Worlds.Limitless-Flight-Worlds", "Worlds.Whitelisted");
    private static final String FOLDER = "enchantments/";
    private static final String RAGE = "rage";
    private static final String DURABILITY = "durability";
    private static final String RADIUS = "enemy-radius";
    private static final String REGIONS = "regions";
    private static final String WORLDS = "worlds";
    private static final String STEP = "step";
    private static final String HITS = "hits";
    /** The most levels a definition has. */
    private static final int MOST_LEVELS = 255;
    /** The {@code step} of rage when its effect sets none: its base, per-level and max. */
    private static final List<BigDecimal> STEP_DEFAULT = List.of(BigDecimal.valueOf(Rage.STEP_DEFAULT.base()),
        BigDecimal.valueOf(Rage.STEP_DEFAULT.perLevel()), BigDecimal.valueOf(Rage.STEP_DEFAULT.highest()));
    /** A name YAML reads as a text without quotes, unless it is one of {@link #WORDS}. */
    private static final Pattern PLAIN = Pattern.compile("[A-Za-z_][A-Za-z0-9_.-]*");
    /** The names YAML reads as a switch or as nothing. */
    private static final Set<String> WORDS = Set.of("true", "false", "yes", "no", "on", "off", "y", "n", "null");

    private final CeSettingsDefaults defaults;

    /** @param defaults the default values of CrazyEnchantments */
    CeOptionImport(CeSettingsDefaults defaults) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
    }

    /** Gives the value of a key from the definition as the values set before it in the same file left it. */
    private interface Value {

        /**
         * @param definition the parsed definition file
         * @param effects the effects of the type the value is for, at least one
         * @param report receives a skipped line when the value is not set
         * @return the value as YAML writes it on one line, or empty when it is not set
         */
        Optional<String> of(YamlConfiguration definition, List<Map<?, ?>> effects, ImportReport.Builder report);
    }

    /**
     * A value of CrazyEnchantments for one key of the effects of one type.
     *
     * @param type the type of the effects
     * @param key the key of the effects
     * @param sources the paths of the keys of CrazyEnchantments the value stands for
     * @param value gives the value
     */
    private record Wanted(String type, String key, List<String> sources, Value value) {

        /** The value {@code value}, which needs nothing of the definition. */
        static Wanted fixed(String type, String key, String source, String value) {
            return new Wanted(type, key, List.of(source), (definition, effects, report) -> Optional.of(value));
        }
    }

    /**
     * A definition file the run changed.
     *
     * @param definition the file with the changes, parsed
     * @param keys the keys of its effects that were set
     */
    private record Changed(YamlConfiguration definition, Set<String> keys) {
    }

    /**
     * Imports the options of {@code settings}, the {@code Settings} section of the file.
     *
     * @param maxLevel gives the max-level the import of {@code Enchantments.yml} sets in the definition of an id, or
     *     empty when it sets none
     * @param store the definition files
     * @param dryRun whether nothing is written
     * @param report receives one imported line for each key of a file set or to set, a skipped line for each value
     *     that is not carried over, and a warning for what holds once a file is written
     */
    void run(ConfigurationSection settings, Function<String, OptionalInt> maxLevel, CeEnchantmentImport.Store store,
             boolean dryRun, ImportReport.Builder report) {
        definition(RAGE, rage(settings, maxLevel.apply(RAGE), report), store, dryRun, report);
        definition("blast", durability(settings, "Blast", "blast", AreaBreak.ID, report), store, dryRun, report);
        definition("veinminer", durability(settings, "VeinMiner", "veinminer", VeinBreak.ID, report), store, dryRun,
            report);
        definition("treefeller", durability(settings, "TreeFeller", "treefeller", TreeBreak.ID, report), store,
            dryRun, report);
        Changed wings = definition("wings", wings(settings, report), store, dryRun, report);
        if (wings != null) {
            flight(settings, wings, report);
        }
    }

    /**
     * Warns of what the worlds of {@code wings}, the written {@code wings.yml}, allow that CrazyEnchantments did not.
     * With its worlds written, the enemy rule holds in them, where in CrazyEnchantments no enemy ended the flight. With
     * its regions written and the world lists of CrazyEnchantments left as shipped, the wearer flies anywhere in them,
     * where in CrazyEnchantments the wearer flew only in the regions.
     */
    private void flight(ConfigurationSection settings, Changed wings, ImportReport.Builder report) {
        List<Map<?, ?>> flights = effects(wings.definition(), Flight.ID);
        List<Object> worlds = flights.stream().map(effect -> (Object) effect.get(WORLDS))
            .filter(names -> names instanceof List<?> list && !list.isEmpty()).distinct().toList();
        if (worlds.isEmpty()) {
            return;
        }
        String file = file("wings");
        if (wings.keys().contains(WORLDS)) {
            int radius = flights.stream().map(effect -> effect.get(RADIUS)).filter(Number.class::isInstance)
                .map(number -> ((Number) number).intValue()).findFirst().orElse(Flight.ENEMY_RADIUS_DEFAULT);
            if (radius > 0) {
                report.warning("In CrazyEnchantments no enemy ended the flight in the worlds of"
                    + " Limitless-Flight-Worlds and Whitelisted. In Glintwork " + RADIUS + " " + radius + " of " + file
                    + " holds there too; " + RADIUS + ": 0 turns the rule off everywhere.");
            }
        } else if (wings.keys().contains(REGIONS)
            && WORLD_LISTS.stream().noneMatch(key -> defaults.read(FILE, settings, WINGS + key).edited())) {
            report.warning("CrazyEnchantments let the wearer fly outside its regions only in the worlds of"
                + " Limitless-Flight-Worlds and Whitelisted, which are left as it ships them. In Glintwork " + WORLDS
                + " " + worlds.stream().map(CeOptionImport::shown).collect(Collectors.joining(" and ")) + " of " + file
                + " lets the wearer fly anywhere in the worlds it names; " + WORLDS + ": [] keeps the flight to the"
                + " regions.");
        }
    }

    private static String file(String id) {
        return FOLDER + id + ".yml";
    }

    /** How a skipped line about the keys {@code paths} that names no value starts. */
    private static String lead(List<String> paths) {
        return CeConfigImport.SOURCE + joined(paths) + (paths.size() == 1 ? " is" : " are") + " not imported. ";
    }

    /** How a skipped line about the key {@code read} with its value starts. */
    private static String lead(CeSettingsDefaults.Read read) {
        return CeConfigImport.SOURCE + read.path() + " " + read.value() + " is not imported. ";
    }

    private List<Wanted> durability(ConfigurationSection settings, String name, String id, String type,
                                    ImportReport.Builder report) {
        CeSettingsDefaults.Read read = defaults.read(FILE, settings, OPTIONS + name + "-Full-Durability");
        if (!read.edited()) {
            return List.of();
        }
        Optional<Boolean> full = CeValues.bool(read.value());
        if (full.isEmpty()) {
            report.skipped(CeConfigImport.notSwitch(read, DURABILITY, file(id)));
            return List.of();
        }
        return List.of(Wanted.fixed(type, DURABILITY, read.path(), (full.get() ? Wear.PER_BLOCK : Wear.ONCE).id()));
    }

    private List<Wanted> wings(ConfigurationSection settings, ImportReport.Builder report) {
        String file = file("wings");
        List<Wanted> wanted = new ArrayList<>();
        CeSettingsDefaults.Read toggle = defaults.read(FILE, settings, WINGS + "Enemy-Toggle");
        Optional<Boolean> enemies = toggle.edited() ? CeValues.bool(toggle.value()) : Optional.of(true);
        if (enemies.isEmpty()) {
            report.skipped(CeConfigImport.notSwitch(toggle, RADIUS, file));
        }
        CeSettingsDefaults.Read distance = defaults.read(FILE, settings, WINGS + "Distance");
        int most = Flight.MOST_ENEMY_RADIUS;
        if (enemies.isPresent() && !enemies.get()) {
            wanted.add(Wanted.fixed(Flight.ID, RADIUS, toggle.path(), "0"));
            if (number(distance)) {
                report.skipped(lead(distance) + "With Wings.Enemy-Toggle false CrazyEnchantments did not use it.");
            }
        } else {
            OptionalInt blocks = CeValues.whole(distance.value());
            if (number(distance) && (blocks.isEmpty() || blocks.getAsInt() < 0 || blocks.getAsInt() > most)) {
                report.skipped(CeConfigImport.notWhole(distance, 0, most, RADIUS, file));
            } else if (number(distance)) {
                wanted.add(Wanted.fixed(Flight.ID, RADIUS, distance.path(), Integer.toString(blocks.getAsInt())));
            }
        }
        CeSettingsDefaults.Read regions = defaults.read(FILE, settings, WINGS + "Regions");
        if (regions.edited()) {
            List<String> names = names(List.of(Objects.requireNonNullElse(regions.value(), List.of())));
            List<String> colons = names.stream().filter(name -> name.indexOf(':') >= 0).toList();
            if (colons.isEmpty()) {
                wanted.add(Wanted.fixed(Flight.ID, REGIONS, regions.path(), list(names)));
            } else {
                report.skipped(lead(List.of(regions.path())) + "Glintwork reads a region with a colon as"
                    + " <world>:<id>, which affects " + joined(colons) + ". Set " + REGIONS + " in " + file
                    + " by hand.");
            }
        }
        List<CeSettingsDefaults.Read> lists = new ArrayList<>();
        for (String key : WORLD_LISTS) {
            CeSettingsDefaults.Read read = defaults.read(FILE, settings, WINGS + key);
            if (read.edited()) {
                lists.add(read);
            }
        }
        if (lists.isEmpty()) {
            return wanted;
        }
        List<String> sources = lists.stream().map(CeSettingsDefaults.Read::path).toList();
        List<String> names = names(lists.stream().map(read -> Objects.requireNonNullElse(read.value(), List.of()))
            .toList());
        List<String> patterns = names.stream()
            .filter(name -> name.contains("*") || name.contains("?") || name.startsWith("!")).toList();
        if (patterns.isEmpty()) {
            wanted.add(new Wanted(Flight.ID, WORLDS, sources, (definition, effects, lines) ->
                Optional.of(list(names))));
        } else {
            report.skipped(lead(sources) + "Glintwork reads * and ? in a world name as patterns and takes no name"
                + " that starts with !, which affects " + joined(patterns) + ". Set " + WORLDS + " in " + file
                + " by hand.");
        }
        return wanted;
    }

    /**
     * The values of the rage options.
     *
     * @param top the max-level the import of {@code Enchantments.yml} sets in the definition, or empty when it sets
     *     none, so that the step and the hits are counted up to the max-level the definition holds
     */
    private List<Wanted> rage(ConfigurationSection settings, OptionalInt top, ImportReport.Builder report) {
        String file = file(RAGE);
        List<Wanted> wanted = new ArrayList<>();
        CeSettingsDefaults.Read increase = defaults.read(FILE, settings, OPTIONS + "Rage-Increase");
        if (number(increase)) {
            Optional<BigDecimal> step = decimal(increase.value());
            if (step.isEmpty()) {
                report.skipped(CeConfigImport.SOURCE + increase.path() + " " + increase.value() + " is not a number,"
                    + " so it is not imported. Set " + STEP + " in " + file + " by hand.");
            } else if (step.get().signum() < 0) {
                report.skipped(lead(increase) + "Glintwork takes no " + STEP + " below 0. Set " + STEP + " in " + file
                    + " by hand.");
            } else {
                wanted.add(new Wanted(Rage.ID, STEP, List.of(increase.path()), (definition, effects, lines) ->
                    step(increase, step.get(), top.orElseGet(() -> levels(definition)), lines)));
            }
        }
        CeSettingsDefaults.Read most = defaults.read(FILE, settings, OPTIONS + "MaxRageLevel");
        if (number(most)) {
            OptionalInt cap = CeValues.whole(most.value());
            if (cap.isEmpty()) {
                report.skipped(CeConfigImport.SOURCE + most.path() + " " + most.value() + " is not a whole number, so"
                    + " it is not imported. Set " + HITS + " in " + file + " by hand.");
            } else if (cap.getAsInt() < 1) {
                report.skipped(lead(most) + "With it CrazyEnchantments never raised the damage of a hit. To match,"
                    + " set enabled: false in " + file + ".");
            } else {
                wanted.add(new Wanted(Rage.ID, HITS, List.of(most.path()), (definition, effects, lines) ->
                    hits(most, cap.getAsInt(), top.orElseGet(() -> levels(definition)), effects, lines)));
            }
        }
        CeSettingsDefaults.Read reset = defaults.read(FILE, settings, OPTIONS + "Break-Rage-On-Damage");
        if (reset.edited()) {
            Optional<Boolean> breaks = CeValues.bool(reset.value());
            if (breaks.isEmpty()) {
                report.skipped(CeConfigImport.notSwitch(reset, "reset", file));
            } else if (!breaks.get()) {
                report.skipped(lead(reset) + "Rage in Glintwork always ends when another entity damages the holder,"
                    + " with reset: " + Rage.ATTACKED + " in " + file + ", or at any damage, with reset: " + Rage.ANY
                    + ".");
            } else {
                wanted.add(Wanted.fixed(Rage.ID, "reset", reset.path(), Rage.ATTACKED));
            }
        }
        CeSettingsDefaults.Read bar = defaults.read(FILE, settings, OPTIONS + "Rage-Boss-Bar");
        if (bar.edited()) {
            Optional<Boolean> shown = CeValues.bool(bar.value());
            if (shown.isEmpty()) {
                report.skipped(CeConfigImport.notSwitch(bar, "display", file));
            } else {
                wanted.add(Wanted.fixed(Rage.ID, "display", bar.path(), shown.get() ? Rage.BOSS_BAR : Rage.ACTION_BAR));
            }
        }
        return wanted;
    }

    /**
     * The step of rage for {@code Rage-Increase}: CrazyEnchantments added the level times {@code step} to the
     * multiplier for each hit. Empty, with a skipped line, when that is above 1 at level {@code levels}, the highest.
     */
    private static Optional<String> step(CeSettingsDefaults.Read read, BigDecimal step, int levels,
                                         ImportReport.Builder report) {
        BigDecimal top = step.multiply(BigDecimal.valueOf(levels));
        if (top.compareTo(BigDecimal.ONE) > 0) {
            report.skipped(lead(read) + "CrazyEnchantments added " + plain(step) + " times the level to the multiplier"
                + " for each hit, which is " + plain(top) + " at level " + levels + ", and Glintwork adds at most 1."
                + " Set " + STEP + " in " + file(RAGE) + " by hand.");
            return Optional.empty();
        }
        return Optional.of("{base: " + plain(step) + ", per-level: " + plain(step) + "}");
    }

    /**
     * The most hits of rage for {@code MaxRageLevel} {@code cap}: CrazyEnchantments raised the multiplier for each
     * hit while it was at most {@code cap}, so at a step {@code s} that is {@code floor((cap - 1) / s) + 1} hits. The
     * hits of each level up to {@code levels} follow the step the rage effects hold at that level. Empty, with a
     * skipped line, when the effects hold different steps, or when the hits of the levels are not one whole number,
     * or not one that changes by the same whole number at each level, from 1 to {@value Rage#MOST}.
     */
    private static Optional<String> hits(CeSettingsDefaults.Read read, int cap, int levels, List<Map<?, ?>> effects,
                                         ImportReport.Builder report) {
        String file = file(RAGE);
        String hand = " Set " + HITS + " in " + file + " by hand.";
        List<Optional<List<BigDecimal>>> held = effects.stream().map(effect -> step(effect.get(STEP))).toList();
        if (held.stream().anyMatch(Optional::isEmpty)) {
            report.skipped(lead(read) + "The " + STEP + " of " + file + " is not one that rage reads." + hand);
            return Optional.empty();
        }
        List<List<BigDecimal>> steps = held.stream().map(Optional::orElseThrow).map(parts -> parts.stream()
            .map(BigDecimal::stripTrailingZeros).toList()).distinct().toList();
        if (steps.size() > 1) {
            report.skipped(lead(read) + "The rage effects of " + file + " hold different steps." + hand);
            return Optional.empty();
        }
        List<BigDecimal> step = steps.getFirst();
        List<BigInteger> counts = new ArrayList<>();
        for (int level = 1; level <= levels; level++) {
            BigDecimal at = step.get(0).add(step.get(1).multiply(BigDecimal.valueOf(level - 1L))).min(step.get(2))
                .max(BigDecimal.ZERO);
            if (at.signum() == 0) {
                report.skipped(lead(read) + "The " + STEP + " of " + file + " is 0 at level " + level + ", so rage"
                    + " raises no damage there." + hand);
                return Optional.empty();
            }
            counts.add(BigDecimal.valueOf(cap - 1L).divide(at, 0, RoundingMode.FLOOR).toBigInteger()
                .add(BigInteger.ONE));
        }
        String took = "CrazyEnchantments raised the multiplier of rage until it passed " + cap + ", which at the "
            + STEP + " of " + file + " takes " + joined(counts.stream().map(BigInteger::toString).toList())
            + " hits at " + (levels == 1 ? "level 1" : "levels "
            + joined(IntStream.rangeClosed(1, levels).mapToObj(Integer::toString).toList())) + ".";
        BigInteger most = BigInteger.valueOf(Rage.MOST);
        if (counts.stream().anyMatch(count -> count.signum() < 1 || count.compareTo(most) > 0)) {
            report.skipped(lead(read) + took + " Glintwork counts from 1 to " + Rage.MOST + " hits." + hand);
            return Optional.empty();
        }
        int first = counts.getFirst().intValue();
        int change = counts.size() > 1 ? counts.get(1).intValue() - first : 0;
        for (int index = 0; index < counts.size(); index++) {
            if (counts.get(index).intValue() != first + change * index) {
                report.skipped(lead(read) + took + " The import writes " + HITS + " only as one count, or as one that"
                    + " changes by the same whole number at each level." + hand);
                return Optional.empty();
            }
        }
        return Optional.of(change == 0 ? Integer.toString(first) : "{base: " + first + ", per-level: " + change + "}");
    }

    /**
     * The base, per-level and max of the step {@code written}, as rage reads a step from 0 to 1, or empty when rage
     * does not take it. A missing step is the step rage uses without one.
     */
    private static Optional<List<BigDecimal>> step(@Nullable Object written) {
        if (written == null) {
            return Optional.of(STEP_DEFAULT);
        }
        if (!(written instanceof Map<?, ?> parts)) {
            return decimal(written).filter(CeOptionImport::fraction)
                .map(value -> List.of(value, BigDecimal.ZERO, value));
        }
        Optional<BigDecimal> base = decimal(parts.get("base")).filter(CeOptionImport::fraction);
        Optional<BigDecimal> perLevel = parts.containsKey("per-level") ? decimal(parts.get("per-level"))
            : Optional.of(BigDecimal.ZERO);
        Optional<BigDecimal> highest = parts.containsKey("max") ? decimal(parts.get("max"))
            .filter(CeOptionImport::fraction) : Optional.of(BigDecimal.ONE);
        if (base.isEmpty() || perLevel.isEmpty() || highest.isEmpty() || highest.get().compareTo(base.get()) < 0) {
            return Optional.empty();
        }
        return Optional.of(List.of(base.get(), perLevel.get(), highest.get()));
    }

    private static boolean fraction(BigDecimal value) {
        return value.signum() >= 0 && value.compareTo(BigDecimal.ONE) <= 0;
    }

    /** The highest level of {@code definition}, from 1 to {@value #MOST_LEVELS}. */
    private static int levels(YamlConfiguration definition) {
        return Math.clamp(definition.getInt("max-level", 1), 1, MOST_LEVELS);
    }

    /** Whether {@code read} is edited and is no number equal to a default of its key. */
    private boolean number(CeSettingsDefaults.Read read) {
        if (!read.edited()) {
            return false;
        }
        Optional<BigDecimal> value = decimal(read.value());
        return value.isEmpty() || defaults.defaults(FILE, read.path()).stream().map(CeOptionImport::decimal)
            .noneMatch(standard -> standard.isPresent() && standard.get().compareTo(value.get()) == 0);
    }

    /** The number {@code value} stands for: a finite number, or a text that holds one. */
    private static Optional<BigDecimal> decimal(@Nullable Object value) {
        if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
            return Optional.of(BigDecimal.valueOf(((Number) value).longValue()));
        }
        String text;
        if (value instanceof Double || value instanceof Float) {
            if (!Double.isFinite(((Number) value).doubleValue())) {
                return Optional.empty();
            }
            text = value.toString();
        } else if (value instanceof String written) {
            text = written.strip();
        } else {
            return Optional.empty();
        }
        try {
            return Optional.of(new BigDecimal(text));
        } catch (NumberFormatException failure) {
            return Optional.empty();
        }
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    /**
     * The names {@code values} hold, each a list or one name, in their order: each without the spaces around it,
     * once without regard to letter case, and none that is blank.
     */
    private static List<String> names(List<Object> values) {
        Map<String, String> names = new LinkedHashMap<>();
        for (Object value : values) {
            List<?> items = value instanceof List<?> list ? list : List.of(value);
            for (Object item : items) {
                String name = String.valueOf(item).strip();
                if (!name.isEmpty()) {
                    names.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
                }
            }
        }
        return List.copyOf(names.values());
    }

    /** {@code names} as a YAML flow list, each name in single quotes where YAML would not read it as that text. */
    private static String list(List<String> names) {
        return names.stream().map(name -> PLAIN.matcher(name).matches()
            && !WORDS.contains(name.toLowerCase(Locale.ROOT)) ? name : "'" + name.replace("'", "''") + "'")
            .collect(Collectors.joining(", ", "[", "]"));
    }

    /**
     * Sets the values of {@code wanted} in the definition {@code id} and writes it once.
     *
     * @return the file with its changes, or {@code null} when it was not changed or not written
     */
    private @Nullable Changed definition(String id, List<Wanted> wanted, CeEnchantmentImport.Store store,
                                         boolean dryRun, ImportReport.Builder report) {
        if (wanted.isEmpty()) {
            return null;
        }
        String file = file(id);
        List<String> sources = wanted.stream().flatMap(one -> one.sources().stream()).toList();
        String before;
        try {
            before = store.read(id);
        } catch (IOException failure) {
            report.skipped(lead(sources) + file + " could not be read or written: " + failure.getMessage());
            return null;
        }
        if (before == null) {
            report.skipped(lead(sources) + file + " does not exist.");
            return null;
        }
        YamlConfiguration current = parse(before);
        if (current == null) {
            report.skipped(lead(sources) + file + " has errors. Fix it, then import again.");
            return null;
        }
        String text = before;
        List<String> lines = new ArrayList<>();
        Set<String> keys = new LinkedHashSet<>();
        for (Wanted one : wanted) {
            List<Map<?, ?>> effects = effects(current, one.type());
            if (effects.isEmpty()) {
                report.skipped(lead(one.sources()) + file + " has no " + one.type() + " effect.");
                continue;
            }
            Optional<String> value = one.value().of(current, effects, report);
            if (value.isEmpty()) {
                continue;
            }
            Object to = parsed(value.get());
            List<Object> held = effects.stream().map(effect -> (Object) effect.get(one.key())).toList();
            if (held.stream().allMatch(old -> same(old, to))) {
                continue;
            }
            YamlConfiguration check = DefinitionEdit.effect(text, one.type(), one.key(), value.get())
                .map(CeOptionImport::parse).orElse(null);
            if (check == null || !leaves(check).equals(expected(current, one.type(), one.key(), to))) {
                report.skipped(file + ": " + one.key() + " could not be set to " + value.get() + ". The file writes"
                    + " it in a form the import does not change. Set it by hand.");
                continue;
            }
            text = DefinitionEdit.effect(text, one.type(), one.key(), value.get()).orElseThrow();
            current = check;
            keys.add(one.key());
            lines.add(file + ": " + one.key() + change(held, value.get()));
        }
        if (lines.isEmpty()) {
            return null;
        }
        try {
            if (!dryRun && !store.write(id, before, text)) {
                report.skipped(file + " changed while the import ran, so nothing was written to it. Import again.");
                return null;
            }
        } catch (IOException failure) {
            report.skipped(lead(sources) + file + " could not be read or written: " + failure.getMessage());
            return null;
        }
        lines.forEach(report::imported);
        if ("false".equalsIgnoreCase(String.valueOf(current.get("enabled")).strip())) {
            report.warning(file + " has enabled: false, so what the import wrote to it takes effect once it is"
                + " switched on.");
        }
        return new Changed(current, keys);
    }

    /** The effects of the type {@code type} under the triggers of {@code definition}. */
    private static List<Map<?, ?>> effects(YamlConfiguration definition, String type) {
        List<Map<?, ?>> found = new ArrayList<>();
        for (Map<?, ?> trigger : definition.getMapList("triggers")) {
            if (trigger.get("effects") instanceof List<?> effects) {
                for (Object effect : effects) {
                    if (effect instanceof Map<?, ?> keys && type.equals(keys.get("type"))) {
                        found.add(keys);
                    }
                }
            }
        }
        return found;
    }

    /** The values of {@code current} once {@code key} of each effect of the type {@code type} is {@code to}. */
    private static Map<String, Object> expected(YamlConfiguration current, String type, String key, Object to) {
        Map<String, Object> leaves = leaves(current);
        Object triggers = copy(current.get("triggers"));
        if (triggers instanceof List<?> list) {
            for (Object trigger : list) {
                if (trigger instanceof Map<?, ?> keys && keys.get("effects") instanceof List<?> effects) {
                    for (Object effect : effects) {
                        if (effect instanceof Map<?, ?> options && type.equals(options.get("type"))) {
                            @SuppressWarnings("unchecked")
                            Map<Object, Object> changed = (Map<Object, Object>) options;
                            changed.put(key, to);
                        }
                    }
                }
            }
        }
        leaves.put("triggers", triggers);
        return leaves;
    }

    /** {@code value} with each map and list in it copied, so the copy can be changed. */
    private static @Nullable Object copy(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> copied = new LinkedHashMap<>();
            map.forEach((key, item) -> copied.put(key, copy(item)));
            return copied;
        }
        if (value instanceof List<?> list) {
            List<Object> copied = new ArrayList<>();
            list.forEach(item -> copied.add(copy(item)));
            return copied;
        }
        return value;
    }

    /** Every value of {@code yaml} that is not a section, by its path. */
    private static Map<String, Object> leaves(YamlConfiguration yaml) {
        Map<String, Object> leaves = new LinkedHashMap<>();
        yaml.getValues(true).forEach((path, value) -> {
            if (!(value instanceof ConfigurationSection)) {
                leaves.put(path, value);
            }
        });
        return leaves;
    }

    /** The value YAML reads from {@code value} as written on one line, with a map as a map. */
    private static @Nullable Object parsed(String value) {
        YamlConfiguration yaml = parse("v: " + value);
        return yaml == null ? null : raw(yaml.get("v"));
    }

    private static @Nullable Object raw(@Nullable Object value) {
        if (value instanceof ConfigurationSection section) {
            Map<String, Object> map = new LinkedHashMap<>();
            section.getValues(false).forEach((key, item) -> map.put(key, raw(item)));
            return map;
        }
        return value;
    }

    /**
     * Whether a definition that holds {@code held} holds {@code wanted}: names as a set without regard to letter
     * case, numbers by their value, maps key by key and other values as they are.
     */
    private static boolean same(@Nullable Object held, @Nullable Object wanted) {
        if (held == null || wanted == null) {
            return held == wanted;
        }
        if (held instanceof Number && wanted instanceof Number) {
            Optional<BigDecimal> one = decimal(held);
            Optional<BigDecimal> other = decimal(wanted);
            return one.isPresent() && other.isPresent() && one.get().compareTo(other.get()) == 0;
        }
        if (held instanceof List<?> one && wanted instanceof List<?> other) {
            return lower(one).equals(lower(other));
        }
        if (held instanceof Map<?, ?> one && wanted instanceof Map<?, ?> other) {
            return one.keySet().equals(other.keySet())
                && one.keySet().stream().allMatch(key -> same(one.get(key), other.get(key)));
        }
        return held.equals(wanted);
    }

    private static Set<String> lower(List<?> names) {
        return names.stream().map(name -> String.valueOf(name).toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
    }

    /**
     * How an imported line tells that a key whose effects held {@code held}, with {@code null} for an effect without
     * the key, is now {@code value}.
     */
    private static String change(List<?> held, String value) {
        List<?> written = held.stream().filter(Objects::nonNull).distinct().toList();
        if (written.isEmpty()) {
            return " added as " + value;
        }
        return " " + written.stream().map(CeOptionImport::shown).collect(Collectors.joining(" and ")) + " to " + value
            + (held.contains(null) ? ", and added as " + value + " where an effect lacked it" : "");
    }

    /** {@code value} as a report shows it, in the flow form of YAML. */
    private static String shown(@Nullable Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof List<?> list) {
            return list.stream().map(CeOptionImport::shown).collect(Collectors.joining(", ", "[", "]"));
        }
        if (value instanceof Map<?, ?> map) {
            return map.entrySet().stream().map(entry -> entry.getKey() + ": " + shown(entry.getValue()))
                .collect(Collectors.joining(", ", "{", "}"));
        }
        return String.valueOf(value);
    }

    /** {@code parts} with a comma between each two of them and {@code and} before the last. */
    private static String joined(List<String> parts) {
        if (parts.size() < 2) {
            return String.join("", parts);
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
    }

    private static @Nullable YamlConfiguration parse(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
            return yaml;
        } catch (InvalidConfigurationException failure) {
            return null;
        }
    }
}
