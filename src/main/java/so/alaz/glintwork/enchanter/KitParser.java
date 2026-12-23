package so.alaz.glintwork.enchanter;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.ParsingException;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.Strict;
import so.alaz.glintwork.engine.Ids;
import so.alaz.glintwork.engine.OptionType;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.Verdict;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.config.ItemKeys;
import so.alaz.taffy.config.ItemSpec;
import so.alaz.taffy.config.YamlFolder;
import so.alaz.taffy.platform.Durations;

/**
 * Turns one kit file into a {@link Kit}, or into the errors of the file. A file with an error gives no kit: every
 * value that is not accepted, every key the format does not have and every name the server or the catalog does
 * not know is an error with the path of the key and a fix. The path of a key of an item is written as
 * {@code items[0].amount}, with the place of the item in its list counted from 0.
 *
 * <p>The Glintwork enchantments of each item of {@code items} are checked against the enchantment policy, each at
 * its highest level and in file order, as an applicant who holds every permission. An item with
 * {@code bypass-policy: true} is given past the policy, and what that sets aside is kept in {@link Kit#setAside()}.
 * An enchantment that is switched off is a warning of a kit that loads. The items of {@code preview-items} are
 * not checked against the policy.
 *
 * <p>Thread-safe when the lookups of the {@link KitServer} and the suppliers of the {@link Eligibility} are.
 */
public final class KitParser {

    /** The key that holds the layout version of a kit file. */
    public static final String VERSION_KEY = "config-version";

    /** The layout version this build reads. */
    public static final int VERSION = 1;

    /** The longest cooldown a kit file names. */
    public static final Duration LONGEST_COOLDOWN = Duration.ofDays(36500);

    private static final List<String> KEYS = List.of(VERSION_KEY, "enabled", "order", "cooldown", "auto-equip", "icon",
        "items", "preview-items", "commands");
    private static final List<String> ICON_KEYS = List.of("material", "glow", "item-model", "custom-model-data");
    private static final List<String> ITEM_KEYS = List.of("material", "item", "amount", "name", "lore",
        "enchantments", "flags", "trim", "item-model", "custom-model-data", "head", "unbreakable", "damage",
        "bypass-policy");
    private static final List<String> TRIM_KEYS = List.of("material", "pattern");
    private static final List<String> HEAD_KEYS = List.of("texture", "url");
    private static final List<String> LEVEL_KEYS = List.of("min", "max");
    private static final Pattern ITEM_PATH = Pattern.compile("(items|preview-items)\\[\\d+]");
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final String TAGS = "write colours as tags such as <red>, without the section sign of the old"
        + " colour codes";
    private static final ItemKeys ICON = ItemKeys.defaults().reference(null).name(null).lore(null).enchantments(null)
        .trim(null);
    private static final ItemKeys ITEM = ItemKeys.defaults().reference(null).glow(null).enchantments(null);
    private static final OptionType<Integer> ORDER = OptionTypes.integer(0, 10000);
    private static final OptionType<Integer> AMOUNT = OptionTypes.integer(1, KitItem.MOST);
    private static final OptionType<Integer> DAMAGE = OptionTypes.integer(0, Short.MAX_VALUE);
    private static final OptionType<Integer> LEVEL = OptionTypes.integer(0, KitEnchant.HIGHEST);
    private static final Pattern COOLDOWN = Pattern.compile("\\d+[smhdSMHD]");
    private static final String SERIALIZED = "serialized:";
    private static final String DEFAULT_ICON = "chest";
    private static final String PLAYER_HEAD = "player_head";
    private static final String AS_WRITTEN = "set bypass-policy: true on this item to give it as written";

    private final KitServer server;
    private final Eligibility eligibility;

    /**
     * @param server what only the server knows, asked at each parse
     * @param eligibility the enchantment policy the items are checked against, asked at each parse
     */
    public KitParser(KitServer server, Eligibility eligibility) {
        this.server = Objects.requireNonNull(server, "server");
        this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
    }

    /** A parser over the same server whose items are checked against {@code policy}. */
    public KitParser with(Eligibility policy) {
        return new KitParser(server, policy);
    }

    /**
     * Parses one file, as {@link YamlFolder.ReportingParser} asks.
     *
     * @param id the file name without {@code .yml}, which is the id of the kit
     * @param fileName the name of the file
     * @param yaml the parsed file
     * @return the kit, with the warnings of the file
     * @throws ConfigLoadException when the file has an error, with every error as a {@link ConfigProblem}
     */
    public YamlFolder.Parsed<Kit> parse(String id, String fileName, YamlConfiguration yaml)
        throws ConfigLoadException {
        return new Run(id, fileName, yaml).parse();
    }

    /** One enchantment entry with the path of its key. */
    private record Entry(String path, KitEnchant enchant) {
    }

    private final class Run {

        private final String id;
        private final String fileName;
        private final MemoryConfiguration tree = new MemoryConfiguration();
        private final ConfigReader reader;
        private final List<ConfigProblem> warnings = new ArrayList<>();
        private final Map<String, Integer> setAside = new LinkedHashMap<>();

        Run(String id, String fileName, YamlConfiguration yaml) {
            this.id = id;
            this.fileName = fileName;
            copy(yaml, tree);
            this.reader = new ConfigReader(tree, fileName, line -> { });
        }

        YamlFolder.Parsed<Kit> parse() throws ConfigLoadException {
            reader.value(VERSION_KEY);
            if (!Ids.valid(id)) {
                reader.error("the file name without .yml is the id of the kit and must be " + Ids.EXPECTED
                    + ", such as starter.yml; rename the file.");
            }
            boolean enabled = or("enabled", OptionTypes.bool(), true);
            int order = or("order", ORDER, 0);
            Duration cooldown = cooldown();
            boolean autoEquip = or("auto-equip", OptionTypes.bool(), false);
            Kit.Icon icon = icon();
            List<KitItem> items = items("items", true);
            List<KitItem> previews = items("preview-items", false);
            List<String> commands = commands();
            if (items != null && items.isEmpty() && commands != null && commands.isEmpty()) {
                reader.error("items", "is empty and commands is empty, so the kit gives nothing",
                    "add an item or a command");
            }
            Strict.rejectUnreadKeys(reader, KitParser::keys);
            Kit kit = null;
            if (reader.problems().isEmpty()) {
                kit = new Kit(id, enabled, order, cooldown, autoEquip, icon, items, previews, commands,
                    setAside.entrySet().stream().map(entry -> entry.getKey() + " on " + entry.getValue()
                        + (entry.getValue() == 1 ? " item" : " items")).toList());
                if (kit.slots() > Kit.STORAGE) {
                    reader.error("items", "needs " + kit.slots() + " inventory slots and a player has " + Kit.STORAGE
                        + ", so the kit can never be claimed", "lower the amounts or take items out");
                }
            }
            Strict.requireClean(reader);
            return new YamlFolder.Parsed<>(Objects.requireNonNull(kit), warnings);
        }

        private <T> T or(String path, OptionType<T> type, T fallback) {
            if (reader.value(path) == null) {
                return fallback;
            }
            T read = type.read(reader, path);
            return read == null ? fallback : read;
        }

        private Duration cooldown() {
            Object value = reader.value("cooldown");
            if (value == null || "0".equals(String.valueOf(value).strip())) {
                return Duration.ZERO;
            }
            Duration read = value instanceof String text && COOLDOWN.matcher(text.strip()).matches()
                ? Durations.parseOrNull(text) : null;
            if (read == null || read.compareTo(Duration.ofSeconds(1)) < 0 || read.compareTo(LONGEST_COOLDOWN) > 0) {
                reader.error("cooldown", "is " + ConfigReader.describe(value) + ", which is not 0 or one whole"
                    + " number followed by s, m, h or d, from 1s to " + Durations.format(LONGEST_COOLDOWN),
                    "set it to one length of time such as 12h, or to 0 for no wait");
                return Duration.ZERO;
            }
            return read;
        }

        private Kit.Icon icon() {
            ItemSpec spec = reader.item("icon", ICON);
            String material = spec == null || spec.material() == null ? DEFAULT_ICON : id(spec);
            if (server.material().apply(material).isEmpty()) {
                reader.error("icon.material", "is \"" + material + "\", which is not an item of this server",
                    "name an item, such as " + DEFAULT_ICON);
            }
            return new Kit.Icon(material, spec != null && spec.glow(),
                spec == null || spec.itemModel() == null ? null : spec.itemModel().toString(),
                spec == null ? List.of() : spec.customModelData());
        }

        /**
         * The items of the list at {@code key}, or {@code null} after an error in the form of the list or of an
         * entry.
         *
         * @param given whether a claim gives the items, so that the enchantment policy is asked
         */
        private @Nullable List<KitItem> items(String key, boolean given) {
            Object value = reader.value(key);
            if (value == null) {
                return List.of();
            }
            if (!(value instanceof List<?> list)) {
                reader.error(key, "is " + ConfigReader.describe(value) + ", which is not a list of items",
                    "write each item as a list entry with its keys");
                return null;
            }
            List<KitItem> items = new ArrayList<>();
            boolean failed = false;
            for (int index = 0; index < list.size(); index++) {
                String path = key + "[" + index + "]";
                if (tree.contains(path)) {
                    reader.error(path, "is not a key this file has", "remove it");
                    failed = true;
                } else if (list.get(index) instanceof Map<?, ?> map) {
                    fill(tree.createSection(path), map);
                    KitItem item = item(path, given);
                    if (item == null) {
                        failed = true;
                    } else {
                        items.add(item);
                    }
                } else {
                    Object entry = list.get(index);
                    reader.error(path, "is " + (entry == null ? "an empty entry" : ConfigReader.describe(entry))
                        + ", which is not a group of keys", "write the keys of the item beneath it");
                    failed = true;
                }
            }
            return failed ? null : items;
        }

        /** The item at {@code path}, or {@code null} after an error. */
        private @Nullable KitItem item(String path, boolean given) {
            int before = reader.problems().size();
            ItemSpec spec = reader.item(path, ITEM);
            KitServer.ItemType type = type(path, spec);
            String text = type == null || !present(path + ".item") ? null
                : String.valueOf(reader.value(path + ".item")).strip();
            int amount = or(path + ".amount", AMOUNT, 1);
            List<String> flags = flags(path + ".flags");
            KitItem.Trim trim = spec == null || spec.trim() == null ? null : trim(path + ".trim", spec.trim(), type);
            KitItem.Head head = head(path + ".head", type);
            boolean unbreakable = or(path + ".unbreakable", OptionTypes.bool(), false);
            int damage = damage(path + ".damage", type);
            boolean bypass = or(path + ".bypass-policy", OptionTypes.bool(), false);
            List<Entry> entries = enchantments(path + ".enchantments");
            if (type != null) {
                entries = given ? policy(entries, type.id(), bypass) : known(entries);
            }
            if (spec != null) {
                if (spec.name() != null) {
                    miniMessage(path + ".name", spec.name());
                }
                for (int line = 0; line < spec.lore().size(); line++) {
                    miniMessage(path + ".lore[" + line + "]", spec.lore().get(line));
                }
            }
            if (reader.problems().size() > before || type == null || spec == null || flags == null) {
                return null;
            }
            return new KitItem(type.id(), text, type.stackSize(), amount, spec.name(), spec.lore(),
                entries.stream().map(Entry::enchant).toList(), flags, trim,
                spec.itemModel() == null ? null : spec.itemModel().toString(), spec.customModelData(), head,
                unbreakable, damage, given && bypass);
        }

        /** Reports an error when {@code text} is one MiniMessage does not read, such as one with a legacy code. */
        private void miniMessage(String path, String text) {
            try {
                MINI.deserialize(text);
            } catch (ParsingException refused) {
                reader.error(path, "is not text MiniMessage reads", TAGS);
            }
        }

        /** The type of the item at {@code path}, from its material or its item text, or {@code null} after an error. */
        private KitServer.@Nullable ItemType type(String path, @Nullable ItemSpec spec) {
            boolean material = present(path + ".material");
            boolean item = present(path + ".item");
            if (material && item) {
                reader.error(path + ".item", "is set beside material", "keep one of the two");
                return null;
            }
            if (!material && !item) {
                reader.error(path + ".material", "is missing",
                    "add material, or item with an item as the give command writes it");
                return null;
            }
            if (material) {
                if (spec == null || spec.material() == null) {
                    return null;
                }
                KitServer.ItemType type = server.material().apply(id(spec)).orElse(null);
                if (type == null) {
                    reader.error(path + ".material", "is \"" + id(spec) + "\", which is not an item of this server",
                        "name an item, such as iron_sword");
                }
                return type;
            }
            String text = reader.strictText(path + ".item", null, "an item as the give command writes it");
            if (text == null) {
                return null;
            }
            text = text.strip();
            if (text.regionMatches(true, 0, SERIALIZED, 0, SERIALIZED.length())) {
                reader.error(path + ".item", "is in the serialized form, which a kit file does not take",
                    "write the item as the give command does, such as minecraft:potion");
                return null;
            }
            KitServer.ItemText found = server.item().apply(text);
            if (found.type() == null) {
                reader.error(path + ".item", "is " + ConfigReader.describe(text) + ", which " + found.problem(), null);
                return null;
            }
            if (found.glintwork()) {
                reader.error(path + ".item", "gives an item that holds Glintwork enchantments",
                    "take them out of the text and name them under enchantments");
                return null;
            }
            return found.type();
        }

        private boolean present(String path) {
            Object value = reader.value(path);
            return value != null && !(value instanceof String text && text.isBlank());
        }

        private @Nullable List<String> flags(String path) {
            boolean isList = reader.value(path) instanceof List<?>;
            List<String> flags = OptionTypes.list(reader, path, "a list of item flags");
            if (flags == null) {
                return null;
            }
            boolean failed = false;
            for (int index = 0; index < flags.size(); index++) {
                if (!server.flags().contains(flags.get(index))) {
                    reader.error(isList ? path + "[" + index + "]" : path, "is \"" + flags.get(index)
                        + "\", which is not an item flag", Suggest.fix(flags.get(index), server.flags()));
                    failed = true;
                }
            }
            return failed ? null : flags;
        }

        private KitItem.Trim trim(String path, ItemSpec.Trim trim, KitServer.@Nullable ItemType type) {
            if (type != null && KitItem.Armor.of(type.id()).isEmpty()) {
                reader.error(path, "is set on " + type.id() + ", which is not a helmet, a chestplate, leggings or"
                    + " boots", "remove it");
            }
            if (!server.trimMaterial().test(trim.material())) {
                reader.error(path + ".material", "is \"" + trim.material()
                    + "\", which is not a trim material of this server",
                    "use the key of a trim material, such as copper");
            }
            if (!server.trimPattern().test(trim.pattern())) {
                reader.error(path + ".pattern", "is \"" + trim.pattern()
                    + "\", which is not a trim pattern of this server", "use the key of a trim pattern, such as coast");
            }
            return new KitItem.Trim(trim.material(), trim.pattern());
        }

        private KitItem.@Nullable Head head(String path, KitServer.@Nullable ItemType type) {
            if (reader.value(path) == null) {
                return null;
            }
            if (!reader.isSection(path)) {
                reader.error(path, "is " + ConfigReader.describe(reader.value(path)) + ", which is not a group of keys",
                    "put texture or url beneath it");
                return null;
            }
            String texture = present(path + ".texture")
                ? reader.strictText(path + ".texture", null, "the texture value of a skin") : null;
            String url = present(path + ".url")
                ? reader.strictText(path + ".url", null, "the address of a skin") : null;
            if ((texture == null) == (url == null)) {
                reader.error(path, "needs exactly one of texture and url", null);
            }
            if (type != null && !PLAYER_HEAD.equals(type.id())) {
                reader.error(path, "is set on " + type.id() + ", and only a " + PLAYER_HEAD + " takes a head",
                    "remove it, or name a " + PLAYER_HEAD);
            }
            return new KitItem.Head(texture, url);
        }

        private int damage(String path, KitServer.@Nullable ItemType type) {
            if (reader.value(path) == null) {
                return 0;
            }
            Integer damage = DAMAGE.read(reader, path);
            if (damage == null || type == null) {
                return 0;
            }
            if (type.durability() == 0) {
                reader.error(path, "is set on " + type.id() + ", which has no durability", "remove it");
            } else if (damage >= type.durability()) {
                reader.error(path, "is " + damage + ", above the highest damage " + (type.durability() - 1) + " of "
                    + type.id(), "lower it");
            }
            return damage;
        }

        /** The enchantments at {@code path} whose levels read, each with the path of its key. */
        private List<Entry> enchantments(String path) {
            List<Entry> entries = new ArrayList<>();
            for (String key : reader.children(path)) {
                String at = path + "." + key;
                Object value = reader.value(at);
                Integer min;
                Integer max;
                if (value instanceof ConfigurationSection) {
                    min = level(at + ".min");
                    max = level(at + ".max");
                    if (min != null && max != null && min > max) {
                        reader.error(at + ".min", "is " + min + ", above max " + max, "swap the two");
                        continue;
                    }
                    if (max != null && max == 0) {
                        reader.error(at + ".max", "is 0, so the enchantment is never added",
                            "raise it, or remove the enchantment");
                        continue;
                    }
                } else if (value instanceof Integer level && level >= 1 && level <= KitEnchant.HIGHEST) {
                    min = level;
                    max = level;
                } else if (value instanceof Integer level && level == 0) {
                    reader.error(at, "is 0, which adds nothing",
                        "remove it, or write min and max for a level that is drawn at each claim");
                    continue;
                } else {
                    reader.error(at, "is " + ConfigReader.describe(value) + ", which is not a level",
                        "write a whole number from 1 to " + KitEnchant.HIGHEST + ", or min and max");
                    continue;
                }
                if (min != null && max != null) {
                    entries.add(new Entry(at, new KitEnchant(key, key.indexOf(':') >= 0, min, max)));
                }
            }
            return entries;
        }

        private @Nullable Integer level(String path) {
            if (reader.value(path) == null) {
                reader.error(path, "is missing", "add " + LEVEL.expected());
                return null;
            }
            return LEVEL.read(reader, path);
        }

        /** Whether the server has the vanilla enchantment of {@code entry}; reports an error when it has not. */
        private boolean vanillaKnown(Entry entry) {
            if (server.enchantment().test(entry.enchant().key())) {
                return true;
            }
            reader.error(entry.path(), "is not an enchantment of this server",
                "use the key of one, such as minecraft:protection");
            return false;
        }

        private void unknown(Entry entry) {
            String vanilla = "minecraft:" + entry.enchant().key();
            if (server.enchantment().test(vanilla)) {
                reader.error(entry.path(), "is a vanilla enchantment and no Glintwork id", "write " + vanilla);
            } else {
                reader.error(entry.path(), "is not an enchantment of Glintwork",
                    "use the id of an enchantment file, or the key of a vanilla one, such as minecraft:protection");
            }
        }

        /** The entries of a preview item, each checked to name an enchantment. */
        private List<Entry> known(List<Entry> entries) {
            for (Entry entry : entries) {
                if (entry.enchant().vanilla()) {
                    vanillaKnown(entry);
                } else if (verdict(entry, ItemState.EMPTY, "", 0).reason() == Verdict.Reason.UNKNOWN) {
                    unknown(entry);
                }
            }
            return entries;
        }

        private Verdict verdict(Entry entry, ItemState state, String material, int vanilla) {
            return eligibility.check(new Eligibility.Request(entry.enchant().key(), entry.enchant().max(), state,
                material, vanilla, Applicant.of("kit " + id, permission -> true)));
        }

        /**
         * Checks the entries of an item a claim gives against the policy, folding the Glintwork enchantments over an
         * empty item in file order, each at its highest level.
         */
        private List<Entry> policy(List<Entry> entries, String material, boolean bypass) {
            int vanilla = (int) entries.stream().filter(entry -> entry.enchant().vanilla()).count();
            ItemState state = ItemState.EMPTY;
            List<String> phrases = new ArrayList<>();
            for (Entry entry : entries) {
                String key = entry.enchant().key();
                if (entry.enchant().vanilla()) {
                    vanillaKnown(entry);
                    continue;
                }
                Verdict verdict = verdict(entry, state, material, vanilla);
                Map<String, String> details = verdict.details();
                switch (verdict.reason()) {
                    case NONE -> { }
                    case UNKNOWN -> {
                        unknown(entry);
                        continue;
                    }
                    case DISABLED -> {
                        warnings.add(new ConfigProblem(fileName, entry.path(), ConfigProblem.Severity.WARNING,
                            entry.path() + " is switched off, so claims leave it out.", null));
                        continue;
                    }
                    default -> {
                        if (bypass) {
                            String phrase = aside(verdict.reason(), key, details);
                            if (!phrases.contains(phrase)) {
                                phrases.add(phrase);
                            }
                        } else {
                            refuse(entry, verdict.reason(), material, details);
                        }
                    }
                }
                state = state.with(key, entry.enchant().max());
            }
            phrases.forEach(phrase -> setAside.merge(phrase, 1, Integer::sum));
            return entries;
        }

        private void refuse(Entry entry, Verdict.Reason reason, String material, Map<String, String> details) {
            String key = entry.enchant().key();
            switch (reason) {
                case ITEM -> reader.error(entry.path(), "cannot go on " + material + ": " + key
                    + " takes the item groups " + details.get("groups"), "take it off this item, or " + AS_WRITTEN);
                case CONFLICT -> reader.error(entry.path(), "conflicts with " + details.get("other")
                    + " on the same item", "remove one of the two, or " + AS_WRITTEN);
                case LEVEL -> reader.error(entry.path(), "gives up to level " + entry.enchant().max()
                    + ", above the highest level " + details.get("max") + " of " + key, "lower it, or " + AS_WRITTEN);
                case LIMIT -> reader.error(entry.path(), "is one enchantment more than the " + details.get("limit")
                    + " an item may hold", "remove an enchantment, or " + AS_WRITTEN);
                default -> reader.error(entry.path(), "breaks the rule " + reason.name().toLowerCase(Locale.ROOT)
                    + " of the enchantment policy", AS_WRITTEN);
            }
        }

        private static String aside(Verdict.Reason reason, String key, Map<String, String> details) {
            return switch (reason) {
                case ITEM -> "the item groups of " + key;
                case CONFLICT -> "the conflict of " + key + " with " + details.get("other");
                case LEVEL -> "the highest level of " + key;
                case LIMIT -> "the enchantment limit";
                default -> "the rule " + reason.name().toLowerCase(Locale.ROOT);
            };
        }

        private @Nullable List<String> commands() {
            boolean isList = reader.value("commands") instanceof List<?>;
            List<String> written = OptionTypes.list(reader, "commands", "a list of commands");
            if (written == null) {
                return null;
            }
            List<String> commands = new ArrayList<>();
            for (int index = 0; index < written.size(); index++) {
                String command = written.get(index).strip();
                command = command.startsWith("/") ? command.substring(1).strip() : command;
                if (command.isEmpty()) {
                    reader.error(isList ? "commands[" + index + "]" : "commands", "is only a slash",
                        "write the command after it");
                } else {
                    commands.add(command);
                }
            }
            return commands;
        }

        private static String id(ItemSpec spec) {
            return Objects.requireNonNull(spec.material()).name().toLowerCase(Locale.ROOT);
        }
    }

    /** The keys the group of keys at {@code group} has, where an empty path is the top of the file. */
    private static List<String> keys(String group) {
        if (group.isEmpty()) {
            return KEYS;
        }
        if (group.equals("icon")) {
            return ICON_KEYS;
        }
        if (ITEM_PATH.matcher(group).matches()) {
            return ITEM_KEYS;
        }
        if (group.endsWith(".trim")) {
            return TRIM_KEYS;
        }
        if (group.endsWith(".head")) {
            return HEAD_KEYS;
        }
        return group.contains(".enchantments.") ? LEVEL_KEYS : List.of();
    }

    /** Copies the keys of {@code from} into {@code to}, groups of keys included. */
    private static void copy(ConfigurationSection from, ConfigurationSection to) {
        for (Map.Entry<String, Object> entry : from.getValues(false).entrySet()) {
            if (entry.getValue() instanceof ConfigurationSection section) {
                copy(section, to.createSection(entry.getKey()));
            } else {
                to.set(entry.getKey(), entry.getValue());
            }
        }
    }

    /** Puts the keys of a list entry in {@code section}. A key written {@code ""} cannot be stored and is left out. */
    private static void fill(ConfigurationSection section, Map<?, ?> map) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = String.valueOf(entry.getKey());
            if (key.isEmpty()) {
                continue;
            }
            if (entry.getValue() instanceof Map<?, ?> nested) {
                fill(section.createSection(key), nested);
            } else {
                section.set(key, entry.getValue());
            }
        }
    }
}
