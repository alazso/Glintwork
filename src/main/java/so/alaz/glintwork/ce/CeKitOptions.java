package so.alaz.glintwork.ce;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Color;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.enchanter.KitEnchant;
import so.alaz.glintwork.enchanter.KitItem;
import so.alaz.glintwork.enchanter.KitServer;

/**
 * Reads one item string of a kit of the {@code GKitz.yml} of CrazyEnchantments into an item of a kit file, with a
 * report line for each option that is not carried over. An option is carried as far as CrazyEnchantments 2.8.1 or
 * 2.9.0 applied it to the item it gave.
 *
 * <p>The string is split on a comma and a space, and each part is an option: the text before its first colon is
 * the name, in any letter case, and the text after it is the value, both as written. An option
 * {@code Enchantments:} or {@code CustomEnchantments:} holds enchantments split on a comma, and each of them is read
 * as an option of its own. Of the options {@code Item}, {@code Name}, {@code Lore}, {@code Amount}, {@code Damage},
 * {@code Player} and {@code Item-Model} the last one counts, but an {@code Item} that names no item of the server
 * and a {@code Name} or {@code Player} without a value leave an earlier one in place. A number after the material of
 * {@code Item} is the damage unless the {@code Damage} option comes after it. Any other name is a vanilla
 * enchantment, an enchantment of CrazyEnchantments, an item flag or a banner pattern, in this order.
 *
 * <p>An enchantment of CrazyEnchantments is carried only while the {@code Enchantments.yml} of the server holds its
 * key, since CrazyEnchantments knows no other. A player head takes neither {@code Unbreakable-Item} nor an
 * enchantment of CrazyEnchantments without a level.
 */
final class CeKitOptions {

    private static final String MINECRAFT = "minecraft:";
    private static final String PLAYER_HEAD = "player_head";
    private static final String ITEM = "item";
    private static final String NAME = "name";
    private static final String LORE = "lore";
    private static final String AMOUNT = "amount";
    private static final String DAMAGE = "damage";
    private static final String PLAYER = "player";
    private static final String MODEL = "item-model";
    private static final String UNBREAKABLE = "unbreakable-item";
    private static final Set<String> LAST = Set.of(ITEM, NAME, LORE, AMOUNT, DAMAGE, PLAYER, MODEL);
    /** The options whose empty value leaves an earlier value in place. */
    private static final Set<String> KEPT = Set.of(NAME, PLAYER);
    private static final List<String> LISTS = List.of("customenchantments:", "enchantments:");
    /** The names of enchantments of the default {@code GKitz.yml} that match no enchantment and get no line. */
    private static final Set<String> SILENT = Set.of("anti-gravity");
    private static final int LONGEST_NAME = 16;
    private static final Set<String> WEB = Set.of("http", "https");
    private static final Pattern SPLIT = Pattern.compile(", ");
    private static final Pattern WHOLE = Pattern.compile("-?[0-9]{1,9}");
    private static final Pattern RANGE = Pattern.compile("([0-9]{1,9})-([0-9]{1,9})");
    private static final Pattern KEY = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern NOT_ID = Pattern.compile("[^a-z0-9_]");
    private static final Pattern SQUEEZED = Pattern.compile("[ _]");
    /** A PlaceholderAPI placeholder: an identifier without a space, an underscore and its parameters. */
    private static final Pattern PLACEHOLDER = Pattern.compile("%[^%\\s_]+_[^%]*%");
    private static final Set<String> POTIONS = Set.of("potion", "splash_potion");
    private static final Set<String> LEATHER = Set.of("leather_helmet", "leather_chestplate", "leather_leggings",
        "leather_boots", "leather_horse_armor");
    /** The potion type each effect word stands for on a potion. */
    private static final Map<String, String> EFFECTS = Map.ofEntries(
        Map.entry("FIRE_RESISTANCE", "fire_resistance"), Map.entry("INSTANT_DAMAGE", "harming"),
        Map.entry("INSTANT_HEALTH", "healing"), Map.entry("INVISIBILITY", "invisibility"),
        Map.entry("JUMP_BOOST", "leaping"), Map.entry("LUCK", "luck"), Map.entry("NIGHT_VISION", "night_vision"),
        Map.entry("POISON", "poison"), Map.entry("REGENERATION", "regeneration"), Map.entry("SLOWNESS", "slowness"),
        Map.entry("SPEED", "swiftness"), Map.entry("STRENGTH", "strength"),
        Map.entry("WATER_BREATHING", "water_breathing"), Map.entry("WEAKNESS", "weakness"));
    /** The colour each colour word stands for on a potion or on leather armor. */
    private static final Map<String, Color> COLOURS = Map.ofEntries(Map.entry("AQUA", Color.AQUA),
        Map.entry("BLACK", Color.BLACK), Map.entry("BLUE", Color.BLUE), Map.entry("FUCHSIA", Color.FUCHSIA),
        Map.entry("GRAY", Color.GRAY), Map.entry("GREEN", Color.GREEN), Map.entry("LIME", Color.LIME),
        Map.entry("MAROON", Color.MAROON), Map.entry("NAVY", Color.NAVY), Map.entry("OLIVE", Color.OLIVE),
        Map.entry("ORANGE", Color.ORANGE), Map.entry("PURPLE", Color.PURPLE), Map.entry("RED", Color.RED),
        Map.entry("SILVER", Color.SILVER), Map.entry("TEAL", Color.TEAL), Map.entry("WHITE", Color.WHITE),
        Map.entry("YELLOW", Color.YELLOW));

    private final CeAliases aliases;
    private final Map<String, String> displays = new HashMap<>();
    private final Predicate<String> registered;
    private final Predicate<String> files;
    private final Predicate<String> patterns;
    private final KitServer server;

    /**
     * @param aliases the Glintwork id of each key of CrazyEnchantments
     * @param names the {@code Name} of each enchantment of the {@code Enchantments.yml} of the server, by its key of
     *     CrazyEnchantments
     * @param registered whether the {@code Enchantments.yml} of the server holds a key of CrazyEnchantments, in the
     *     letter case of {@link CeAliases#key}
     * @param files whether the enchantments folder of Glintwork holds the file of an id
     * @param patterns whether the server has a banner pattern with a key such as {@code minecraft:creeper}
     * @param server the items, enchantments and item flags of the server
     */
    CeKitOptions(CeAliases aliases, Map<String, String> names, Predicate<String> registered, Predicate<String> files,
                 Predicate<String> patterns, KitServer server) {
        this.aliases = Objects.requireNonNull(aliases, "aliases");
        this.registered = Objects.requireNonNull(registered, "registered");
        this.files = Objects.requireNonNull(files, "files");
        this.patterns = Objects.requireNonNull(patterns, "patterns");
        this.server = Objects.requireNonNull(server, "server");
        names.forEach((key, name) -> displays.putIfAbsent(squeeze(name), key));
    }

    /** The list of {@code GKitz.yml} an item string stands in. */
    enum Source {
        /** {@code Items}, which a claim gives. */
        ITEMS("Items"),
        /** {@code Fake-Items}, which the preview of a kit shows. */
        FAKE_ITEMS("Fake-Items");

        private final String label;

        Source(String label) {
            this.label = label;
        }

        /** The key of the list in {@code GKitz.yml}. */
        String label() {
            return label;
        }
    }

    /**
     * The item an item string gives.
     *
     * @param item the item, or {@code null} when the string names no item of the server
     * @param lines a report line for each option that is not carried over, in the order of the options; for a
     *     string without an item, the one line that says so
     */
    record Draft(@Nullable KitItem item, List<String> lines) {

        Draft {
            lines = List.copyOf(lines);
        }
    }

    /** One option of an item string, as written and split into its name and its value. */
    private record Option(String text, String name, @Nullable String value) {

        static Option of(String text) {
            int colon = text.indexOf(':');
            return colon < 0 ? new Option(text, text.toLowerCase(Locale.ROOT), null)
                : new Option(text, text.substring(0, colon).toLowerCase(Locale.ROOT), text.substring(colon + 1));
        }

        String valueOrEmpty() {
            return value == null ? "" : value;
        }
    }

    /**
     * The value of an {@code Item} option or of {@code Display.Item}, split into its material, its word or number and
     * its custom model data.
     *
     * @param id the material in lower case, with each run of spaces as one underscore and without the characters an
     *     id cannot hold
     * @param meta the text after the first {@code :} up to the next {@code :}, without a {@code #} and the whole
     *     number after it, stripped; empty without a {@code :}
     * @param model the whole number after {@code #}, or {@code null}
     */
    record Material(String id, String meta, @Nullable Float model) {
    }

    /**
     * Reads the item string {@code text}.
     *
     * @param source the list the string stands in; only an item of {@link Source#ITEMS} with a Glintwork enchantment
     *     gets {@code bypass-policy}, since a claim gives it as CrazyEnchantments did, past every check
     * @param kit the name of the kit in {@code GKitz.yml}
     * @param id the id of the kit file
     * @param line the line of the string in its list, counted from 1
     * @param text the item string
     * @return the item, with the lines of the options that are not carried over
     */
    Draft read(Source source, String kit, String id, int line, String text) {
        CeKitLines.Entry entry = new CeKitLines.Entry(kit, id, source.label(), line);
        List<Option> options = options(text);
        Map<String, Option> last = new HashMap<>();
        Option unknown = null;
        Material material = null;
        KitServer.ItemType type = null;
        for (Option option : options) {
            String name = option.name();
            if (name.equals(ITEM)) {
                Material named = material(option.valueOrEmpty());
                Optional<KitServer.ItemType> found = named == null ? Optional.empty()
                    : server.material().apply(named.id());
                if (found.isPresent()) {
                    last.put(ITEM, option);
                    material = named;
                    type = found.get();
                } else if (named != null) {
                    unknown = option;
                }
            } else if (LAST.contains(name)
                && !(KEPT.contains(name) && option.valueOrEmpty().isEmpty() && last.containsKey(name))) {
                last.put(name, option);
            }
        }
        if (type == null) {
            return new Draft(null, List.of(unknown == null ? CeKitLines.noItem(entry)
                : CeKitLines.unknownItem(entry, unknown.text())));
        }
        return new Run(entry, source, type, material, last).read(options);
    }

    /** The options of {@code text}, with the lists of enchantments split into options of their own. */
    private static List<Option> options(String text) {
        List<Option> options = new ArrayList<>();
        for (String part : SPLIT.split(text)) {
            String option = part.strip();
            String list = LISTS.stream().filter(prefix -> option.regionMatches(true, 0, prefix, 0, prefix.length()))
                .findFirst().orElse(null);
            if (list == null) {
                options.add(Option.of(option));
                continue;
            }
            for (String enchantment : option.substring(list.length()).split(",")) {
                options.add(Option.of(enchantment.strip()));
            }
        }
        options.removeIf(option -> option.text().isEmpty());
        return options;
    }

    /**
     * The material of an {@code Item} value or of a {@code Display.Item}: the text before the first {@code :}, or
     * before the first {@code #} when it has no {@code :}.
     *
     * @return {@code null} when the value names no material
     */
    static @Nullable Material material(String value) {
        String name = value;
        String meta = "";
        Float model = null;
        int colon = value.indexOf(':');
        if (colon >= 0) {
            name = value.substring(0, colon);
            meta = value.substring(colon + 1).split(":", -1)[0];
            int hash = meta.indexOf('#');
            OptionalInt number = hash < 0 ? OptionalInt.empty() : whole(meta.substring(hash + 1));
            if (number.isPresent()) {
                model = (float) number.getAsInt();
                meta = meta.substring(0, hash);
            }
        } else {
            int hash = value.indexOf('#');
            if (hash >= 0) {
                name = value.substring(0, hash);
                OptionalInt number = whole(value.substring(hash + 1));
                model = number.isPresent() ? (float) number.getAsInt() : null;
            }
        }
        String id = NOT_ID.matcher(SPACES.matcher(name.strip().toLowerCase(Locale.ROOT)).replaceAll("_"))
            .replaceAll("");
        return name.isBlank() ? null : new Material(id, meta.strip(), model);
    }

    private static OptionalInt whole(String text) {
        return WHOLE.matcher(text).matches() ? OptionalInt.of(Integer.parseInt(text)) : OptionalInt.empty();
    }

    /** {@code text} without its colour codes, bare hex colours included, spaces and underscores, in lower case. */
    private static String squeeze(String text) {
        return SQUEEZED.matcher(CeText.bare(text, true).text()).replaceAll("").toLowerCase(Locale.ROOT);
    }

    /** Whether {@code value} is an absolute web address with a host. */
    private static boolean address(String value) {
        try {
            URI uri = new URI(value);
            return uri.isAbsolute() && uri.getHost() != null && WEB.contains(uri.getScheme());
        } catch (URISyntaxException refused) {
            return false;
        }
    }

    /**
     * What the value of an {@code Unbreakable-Item} option says.
     *
     * @return true for an empty value or {@code true}, false for {@code false}, in any letter case, else
     *     {@code null}
     */
    private static @Nullable Boolean truth(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "", "true" -> Boolean.TRUE;
            case "false" -> Boolean.FALSE;
            default -> null;
        };
    }

    /** The place of {@code option} itself in {@code options}, or -1 when it is not there. */
    private static int at(List<Option> options, @Nullable Option option) {
        for (int index = 0; index < options.size(); index++) {
            if (options.get(index) == option) {
                return index;
            }
        }
        return -1;
    }

    /** The Glintwork id of an enchantment of CrazyEnchantments by its key or its display name. */
    private Optional<String> glintwork(String name) {
        Optional<String> byKey = aliases.id(name);
        if (byKey.isPresent()) {
            return byKey;
        }
        String squeezed = squeeze(name);
        return aliases.id(squeezed).or(() -> Optional.ofNullable(displays.get(squeezed)).flatMap(aliases::id));
    }

    /** The reading of one item string that names a material of the server. */
    private final class Run {

        private final CeKitLines.Entry entry;
        private final Source source;
        private final Map<String, Option> last;
        private final List<String> lines = new ArrayList<>();
        private final Map<String, KitEnchant> enchantments = new LinkedHashMap<>();
        private final Set<String> flags = new LinkedHashSet<>();
        private final Material material;
        private final boolean playerHead;
        private KitServer.ItemType type;
        private @Nullable String text;
        private @Nullable String name;
        private List<String> lore = List.of();
        private int amount = 1;
        private int damage;
        private KitItem.@Nullable Head head;
        private @Nullable String model;
        private boolean unbreakable;
        /** Whether the number after the material is the damage, since no {@code Damage} option comes after it. */
        private boolean numberIsDamage;

        Run(CeKitLines.Entry entry, Source source, KitServer.ItemType type, Material material,
            Map<String, Option> last) {
            this.entry = entry;
            this.source = source;
            this.type = type;
            this.material = material;
            this.last = last;
            this.playerHead = PLAYER_HEAD.equals(type.id());
        }

        Draft read(List<Option> options) {
            numberIsDamage = whole(material.meta()).isPresent()
                && at(options, last.get(ITEM)) > at(options, last.get(DAMAGE));
            unbreakable = !playerHead && options.stream().anyMatch(option -> option.name().equals(UNBREAKABLE)
                && Boolean.TRUE.equals(truth(option.valueOrEmpty())));
            for (Option option : options) {
                if (!LAST.contains(option.name()) || last.get(option.name()) == option) {
                    read(option);
                }
            }
            boolean bypass = source == Source.ITEMS
                && enchantments.values().stream().anyMatch(enchant -> !enchant.vanilla());
            KitItem item = new KitItem(type.id(), text, type.stackSize(), amount, name, lore,
                List.copyOf(enchantments.values()), List.copyOf(flags), null, model,
                material.model() == null ? List.of() : List.of(material.model()), head, unbreakable, damage, bypass);
            return new Draft(item, lines);
        }

        private void read(Option option) {
            switch (option.name()) {
                case ITEM -> item(option);
                case NAME -> name(option);
                case LORE -> lore(option);
                case AMOUNT -> amount(option);
                case DAMAGE -> {
                    if (!numberIsDamage) {
                        damage(option, option.valueOrEmpty());
                    }
                }
                case PLAYER -> player(option);
                case MODEL -> model(option);
                case UNBREAKABLE -> unbreakable(option);
                case "trim-pattern", "trim-material" -> lines.add(CeKitLines.trim(entry, option.text()));
                case "slot" -> { }
                default -> other(option);
            }
        }

        private void item(Option option) {
            String meta = material.meta();
            if (meta.isEmpty()) {
                return;
            }
            if (whole(meta).isPresent()) {
                if (numberIsDamage) {
                    damage(option, meta);
                }
                return;
            }
            String word = meta.toUpperCase(Locale.ROOT);
            String id = type.id();
            String component = null;
            if (POTIONS.contains(id) && EFFECTS.containsKey(word)) {
                component = "potion_contents={potion:\"" + MINECRAFT + EFFECTS.get(word) + "\"}";
            } else if (POTIONS.contains(id) && COLOURS.containsKey(word)) {
                component = "potion_contents={custom_color:" + COLOURS.get(word).asRGB() + "}";
            } else if (LEATHER.contains(id) && COLOURS.containsKey(word)) {
                component = "dyed_color=" + COLOURS.get(word).asRGB();
            }
            KitServer.ItemText found = component == null ? null
                : server.item().apply(MINECRAFT + id + "[" + component + "]");
            if (found == null || found.type() == null || found.glintwork()) {
                lines.add(CeKitLines.noVariant(entry, option.text()));
                return;
            }
            text = MINECRAFT + id + "[" + component + "]";
            type = found.type();
        }

        private void name(Option option) {
            String value = option.valueOrEmpty();
            name = value.isEmpty() ? null : tags(option, List.of(value)).getFirst();
        }

        private void lore(Option option) {
            List<String> written = new ArrayList<>(List.of(option.valueOrEmpty().split(",")));
            while (!written.isEmpty() && written.getLast().isEmpty()) {
                written.removeLast();
            }
            lore = tags(option, written);
        }

        /**
         * The MiniMessage text of each of {@code texts}, with one line for the option when one has no tags, and on
         * an item that is given one line when one holds a placeholder.
         */
        private List<String> tags(Option option, List<String> texts) {
            List<String> tags = new ArrayList<>();
            boolean plain = false;
            boolean placeholder = false;
            for (String written : texts) {
                Optional<String> converted = CeKitText.tags(written);
                plain |= converted.isEmpty();
                placeholder |= PLACEHOLDER.matcher(written).find();
                tags.add(converted.orElseGet(() -> CeKitText.plain(written)));
            }
            if (plain) {
                lines.add(CeKitLines.colours(entry, option.text()));
            }
            if (placeholder && source == Source.ITEMS) {
                lines.add(CeKitLines.placeholder(entry, option.text()));
            }
            return tags;
        }

        private void amount(Option option) {
            OptionalInt number = whole(option.valueOrEmpty());
            if (number.isPresent() && number.getAsInt() >= 1 && number.getAsInt() <= KitItem.MOST) {
                amount = number.getAsInt();
            } else {
                amount = 1;
                lines.add(CeKitLines.amount(entry, option.text()));
            }
        }

        private void damage(Option option, String value) {
            OptionalInt number = whole(value);
            if (number.isPresent() && number.getAsInt() == 0) {
                damage = 0;
            } else if (number.isPresent() && number.getAsInt() > 0 && number.getAsInt() < type.durability()) {
                damage = number.getAsInt();
            } else {
                damage = 0;
                lines.add(CeKitLines.damage(entry, option.text()));
            }
        }

        private void player(Option option) {
            String value = option.valueOrEmpty();
            if (value.isEmpty() || !playerHead) {
                return;
            }
            if (value.length() <= LONGEST_NAME) {
                lines.add(CeKitLines.playerName(entry, option.text()));
            } else if (value.startsWith("http") && address(value)) {
                head = new KitItem.Head(null, value);
            } else {
                lines.add(CeKitLines.texture(entry, option.text()));
            }
        }

        private void model(Option option) {
            String[] parts = option.valueOrEmpty().split("!", -1);
            if (parts.length == 2 && KEY.matcher(parts[0]).matches() && PATH.matcher(parts[1]).matches()) {
                model = parts[0] + ":" + parts[1];
            } else {
                model = null;
                lines.add(CeKitLines.model(entry, option.text()));
            }
        }

        /**
         * A line for a value that is neither true nor false, unless another option makes the item unbreakable or
         * the item is a player head.
         */
        private void unbreakable(Option option) {
            if (!playerHead && !unbreakable && truth(option.valueOrEmpty()) == null) {
                lines.add(CeKitLines.unbreakable(entry, option.text()));
            }
        }

        /** An option that is no option of an item: an enchantment, an item flag or a banner pattern. */
        private void other(Option option) {
            String key = option.name();
            if (KEY.matcher(key).matches() && server.enchantment().test(MINECRAFT + key)) {
                level(option, MINECRAFT + key, true).ifPresent(enchant -> enchantments.put(enchant.key(), enchant));
                return;
            }
            String written = option.text().substring(0, option.value() == null ? option.text().length()
                : option.text().indexOf(':')).strip();
            Optional<String> id = glintwork(written);
            if (id.isPresent() && !registered.test(aliases.key(id.get()).orElse(id.get()))) {
                lines.add(CeKitLines.unregistered(entry, option.text(), id.get()));
                return;
            }
            if (id.isPresent() && playerHead && option.valueOrEmpty().isEmpty()) {
                lines.add(CeKitLines.level(entry, option.text()));
                return;
            }
            if (id.isPresent()) {
                Optional<KitEnchant> enchant = level(option, id.get(), false);
                if (enchant.isPresent() && files.test(id.get())) {
                    enchantments.put(id.get(), enchant.get());
                } else if (enchant.isPresent()) {
                    lines.add(CeKitLines.noFile(entry, option.text(), id.get()));
                }
                return;
            }
            if (server.flags().contains(key)) {
                flags.add(key);
            } else if (patterned() && KEY.matcher(key).matches() && patterns.test(MINECRAFT + key)) {
                lines.add(CeKitLines.banner(entry, option.text()));
            } else if (CeVanillaNames.old(key).isPresent()) {
                lines.add(CeKitLines.oldName(entry, option.text(), MINECRAFT + CeVanillaNames.path(key)));
            } else if (SILENT.contains(key)) {
                return;
            } else if (written.contains("-") && glintwork(written.replace("-", "")).isPresent()) {
                lines.add(CeKitLines.hyphenated(entry, option.text(), glintwork(written.replace("-", "")).get()));
            } else {
                lines.add(CeKitLines.unknownOption(entry, option.text()));
            }
        }

        /** Whether the item takes a banner pattern: a banner or a shield. */
        private boolean patterned() {
            return type.id().endsWith("_banner") || type.id().equals("shield");
        }

        /**
         * The enchantment {@code key} at the level of {@code option}: level 1 without a value, else a whole number or
         * a range of two joined by a hyphen.
         *
         * @return empty for the level 0 and the range 0-0, and with a line for any other level a kit file does not
         *     take
         */
        private Optional<KitEnchant> level(Option option, String key, boolean vanilla) {
            String value = option.valueOrEmpty();
            int min;
            int max;
            Matcher range = RANGE.matcher(value);
            OptionalInt fixed = whole(value);
            if (value.isEmpty()) {
                min = 1;
                max = 1;
            } else if (range.matches()) {
                min = Integer.parseInt(range.group(1));
                max = Integer.parseInt(range.group(2));
            } else if (fixed.isPresent() && fixed.getAsInt() >= 0) {
                min = fixed.getAsInt();
                max = min;
            } else {
                lines.add(CeKitLines.level(entry, option.text()));
                return Optional.empty();
            }
            if (min > max || max > KitEnchant.HIGHEST) {
                lines.add(CeKitLines.level(entry, option.text()));
                return Optional.empty();
            }
            return max == 0 ? Optional.empty() : Optional.of(new KitEnchant(key, vanilla, min, max));
        }
    }
}
