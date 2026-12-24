package so.alaz.glintwork.ce;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitEnchant;
import so.alaz.glintwork.enchanter.KitItem;
import so.alaz.glintwork.enchanter.KitParser;
import so.alaz.glintwork.enchanter.KitServer;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.ImportReport;

/**
 * Imports the kits of the {@code GKitz.yml} of CrazyEnchantments as kit files of Glintwork. Each kit becomes the file
 * {@code kits/<id>.yml}, written once: a file that exists is never replaced, and a file whose name the record of
 * received kit files lists is never written again. The edited name and description of a kit whose file the run
 * creates, or finds holding the kit already, and the edited title of the kit menu go to the language file, a name or
 * description only where the language file lacks its key. A kit whose item strings or commands hold a character
 * outside ASCII in a {@code GKitz.yml} that was read as Latin-1 is not imported.
 *
 * <p>The run reads the files it is given, the tables of the plugin jar and the registries of the server, and no
 * enchantment the plugin has loaded, so that a preview and an apply give the same report. An item a claim gives that
 * holds an enchantment of Glintwork gets {@code bypass-policy}, since CrazyEnchantments gave such an item as its file
 * wrote it. With {@code UnSafe-Enchantments} false in the {@code config.yml} of CrazyEnchantments, the levels of those
 * items stop at the {@code MaxPower} of their enchantments.
 */
final class CeKitImport {

    /** The sentence of a {@code GKitz.yml} without a line. */
    static final String NOTHING = "Nothing to import: it holds no kit that differs from the kits folder.";

    private static final String FILE = CeKeys.KITS;
    private static final String SECTION = "GKitz";
    private static final String SETTINGS = "Settings.";
    private static final String UNSAFE = "Settings.EnchantmentOptions.UnSafe-Enchantments";
    private static final String DISPLAY = "Display.";
    private static final List<String> KEYS = List.of("Display", "Time", "Cooldown", "Auto-Equip", "Items",
        "Fake-Items", "Commands");
    private static final List<String> LAYOUT = List.of("GUI-Size", "GUI-Customization");
    private static final String DEFAULT_ICON = "chest";
    /** The item group of the enchantments of the policy a written kit file is read against. */
    private static final String GROUP = "any";
    private static final int HIGHEST_ORDER = 10_000;
    private static final Duration LONGEST = Duration.ofDays(36_500);
    private static final Pattern COOLDOWN = Pattern.compile("(?:\\s*[0-9]+\\s*[dhms])+\\s*",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern PART = Pattern.compile("([0-9]+)\\s*([dhms])", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME = Pattern.compile("%(?:day|hour|minute|second)%", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAYER = Pattern.compile("%player%", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");

    private final CeSettingsDefaults defaults;
    private final CeAliases aliases;
    private final CeDefaults ceDefaults;
    private final KitServer server;
    private final Predicate<String> patterns;
    private final CeLangImport lang;

    /**
     * @param defaults the default values of the files of CrazyEnchantments
     * @param aliases the Glintwork id of each enchantment of CrazyEnchantments
     * @param ceDefaults the default values of the enchantments of CrazyEnchantments
     * @param server the items, enchantments and item flags of the server
     * @param patterns whether the server has a banner pattern with a key such as {@code minecraft:creeper}
     */
    CeKitImport(CeSettingsDefaults defaults, CeAliases aliases, CeDefaults ceDefaults, KitServer server,
                Predicate<String> patterns) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
        this.aliases = Objects.requireNonNull(aliases, "aliases");
        this.ceDefaults = Objects.requireNonNull(ceDefaults, "ceDefaults");
        this.server = Objects.requireNonNull(server, "server");
        this.patterns = Objects.requireNonNull(patterns, "patterns");
        this.lang = new CeLangImport(defaults);
    }

    /** The kits folder of Glintwork and the record of the kit files the server received. */
    interface Store {

        /**
         * The text of {@code kits/<id>.yml}, or {@code null} when there is no such file.
         *
         * @throws IOException when the file cannot be read
         */
        @Nullable String read(String id) throws IOException;

        /**
         * Creates {@code kits/<id>.yml} with {@code text}.
         *
         * @return {@code false} when the file exists, which is then left as it is
         * @throws IOException when the file cannot be written
         */
        boolean create(String id, String text) throws IOException;

        /**
         * The names of the kit files the record lists, such as {@code hero.yml}.
         *
         * @throws IOException when the record cannot be read
         */
        Set<String> received() throws IOException;

        /**
         * Adds the kit files {@code names} to the record.
         *
         * @throws IOException when the record cannot be read or written
         */
        void record(Collection<String> names) throws IOException;
    }

    /**
     * The files of CrazyEnchantments the import reads.
     *
     * @param kits the parsed {@code GKitz.yml}
     * @param latin1 whether {@code kits} was read as Latin-1, so that a letter outside ASCII may be wrong
     * @param config the parsed {@code config.yml}, or {@code null} when it is missing or cannot be read
     * @param enchantments the {@code Enchantments} section of the parsed {@code Enchantments.yml}, or {@code null}
     *     when it is missing or cannot be read, in which case every enchantment counts as held by it
     */
    record Source(YamlConfiguration kits, boolean latin1, @Nullable YamlConfiguration config,
                  @Nullable ConfigurationSection enchantments) {
    }

    /**
     * Where the import writes.
     *
     * @param store the kits folder and its record
     * @param files whether the enchantments folder of Glintwork holds the file of an id
     * @param lang where the texts go, or {@code null} when no text is imported
     * @param code the code of the language of {@code lang}, such as {@code en}
     */
    record Target(Store store, Predicate<String> files, CeLangImport.@Nullable Lang lang, String code) {
    }

    /** One kit as the import reads it, before its file is written. */
    private record Read(String name, String id, Kit kit, List<String> skipped, List<String> notes) {
    }

    /** What became of the file of a kit. */
    private enum Outcome {
        /** The file is created, or would be on a dry run, or holds the kit already. */
        HELD,
        /** The file exists and holds another kit, so it is left as it is. */
        DIFFERS,
        /** The kit has no file of its own: it was not written, or its file stays deleted. */
        NONE
    }

    /**
     * The kits of one run, as the import of their cooldowns needs them.
     *
     * @param ids the id of each kit name of {@code GKitz.yml} without a dot, in the order of the file
     * @param kept the names of {@code ids} whose kit file the run created, would create on a dry run, found holding
     *     the kit, or left as it is because it holds another kit
     */
    record Kits(Map<String, String> ids, Set<String> kept) {

        /** The kits of a run that read no kit. */
        static final Kits NONE = new Kits(Map.of(), Set.of());

        Kits {
            ids = Collections.unmodifiableMap(new LinkedHashMap<>(ids));
            kept = Set.copyOf(kept);
        }

        /**
         * The id of the kept kit {@code name} names: the kit of that exact name, or else the first kit in the order
         * of the file whose name equals it without regard to case.
         *
         * @return the id, or empty when that kit is not kept or no kit has the name
         */
        Optional<String> id(String name) {
            String match = ids.containsKey(name) ? name
                : ids.keySet().stream().filter(name::equalsIgnoreCase).findFirst().orElse(null);
            return match == null || !kept.contains(match) ? Optional.empty() : Optional.of(ids.get(match));
        }
    }

    /**
     * Imports the kits of {@code source} into {@code target}.
     *
     * @param dryRun whether nothing is written
     * @param report receives a line for each kit file written and for each value that is not carried over; the
     *     lines of the language file go to the report of the {@code lang} of {@code target}
     * @return the kits of the run, the same on a dry run and an apply of the same files
     */
    Kits run(Source source, Target target, boolean dryRun, ImportReport.Builder report) {
        YamlConfiguration yaml = source.kits();
        ConfigurationSection kits = yaml.getConfigurationSection(SECTION);
        List<String> names = new ArrayList<>();
        List<String> dotted = new ArrayList<>();
        if (kits != null) {
            for (String name : kits.getKeys(false)) {
                ConfigurationSection kit = kits.getConfigurationSection(name);
                if (kit != null && KEYS.stream().noneMatch(kit::contains) && hasSections(kit)) {
                    dotted(name, kit, dotted);
                } else {
                    names.add(name);
                }
            }
        }
        Map<String, String> ids = CeKitIds.assign(names);
        boolean none = names.isEmpty() && dotted.isEmpty();
        if (none) {
            report.warning(FILE + " of CrazyEnchantments holds no kits.");
        }
        Map<String, Outcome> outcomes = none ? Map.of()
            : kits(source, target, Objects.requireNonNull(kits), names, ids, dotted, dryRun, report);
        Set<String> held = names.stream().filter(name -> outcomes.get(name) == Outcome.HELD)
            .collect(Collectors.toSet());
        for (String key : LAYOUT) {
            String path = SETTINGS + key;
            if (CeKeys.rule(FILE, path).filter(rule -> defaults.edited(rule, FILE, path, yaml.get(path))).isPresent()) {
                report.skipped(CeKitLines.layout(key));
            }
        }
        List<CeLangImport.KitText> texts = new ArrayList<>();
        int time = kits == null ? 0 : texts(source, kits, names.stream().filter(held::contains).toList(), ids, target,
            texts, report);
        if (time > 0) {
            report.skipped(CeKitLines.timeLore(time, target.code()));
        }
        if (target.lang() != null) {
            lang.kits(yaml, source.latin1(), texts, target.lang(), dryRun, report);
        }
        return new Kits(ids, names.stream().filter(name -> outcomes.getOrDefault(name, Outcome.NONE) != Outcome.NONE)
            .collect(Collectors.toSet()));
    }

    /**
     * Writes the kit files.
     *
     * @param names the names of the kits, in the order of the file, without the names with a dot
     * @param ids the id of each of {@code names}
     * @param dotted the names with a dot, which are not imported
     * @return what became of the file of each of {@code names} that came to be written
     */
    private Map<String, Outcome> kits(Source source, Target target, ConfigurationSection kits, List<String> names,
                                      Map<String, String> ids, List<String> dotted, boolean dryRun,
                                      ImportReport.Builder report) {
        Set<String> received;
        try {
            received = target.store().received();
        } catch (IOException failure) {
            report.read(names.size() + dotted.size());
            report.skipped(CeKitLines.unreadRecord(message(failure)));
            return Map.of();
        }
        ConfigurationSection enchantments = source.enchantments();
        Map<String, String> displays = new LinkedHashMap<>();
        if (enchantments != null) {
            for (String key : enchantments.getKeys(false)) {
                ConfigurationSection node = enchantments.getConfigurationSection(key);
                if (node != null && node.get("Name") instanceof String display) {
                    displays.put(key, display);
                }
            }
        }
        Predicate<String> registered = enchantments == null ? key -> true : enchantments.getKeys(false)::contains;
        CeKitOptions options = new CeKitOptions(aliases, displays, registered, target.files(), patterns, server);
        boolean unsafe = source.config() == null || source.config().getBoolean(UNSAFE, true);
        List<String> record = new ArrayList<>();
        Map<String, Outcome> outcomes = new HashMap<>();
        for (String name : names) {
            report.read(1);
            String id = ids.get(name);
            String base = CeKitIds.id(name);
            if (!id.equals(base)) {
                String other = ids.entrySet().stream().filter(entry -> entry.getValue().equals(base))
                    .map(Map.Entry::getKey).findFirst().orElse(base);
                report.warning(CeKitLines.numbered(name, id, base, other));
            }
            ConfigurationSection kit = kits.getConfigurationSection(name);
            if (kit != null && source.latin1() && outsideAscii(kit)) {
                report.skipped(CeKitLines.latin1Kit(name));
                continue;
            }
            Read read = kit == null ? null : read(name, id, kit, options, unsafe, enchantments);
            if (read != null) {
                read.skipped().forEach(report::skipped);
                read.notes().forEach(report::warning);
            }
            if (read == null || read.kit().items().isEmpty() && read.kit().commands().isEmpty()) {
                report.skipped(CeKitLines.empty(name));
                continue;
            }
            outcomes.put(name, write(read, target.store(), received, dryRun, record, report));
        }
        for (String name : dotted) {
            report.read(1);
            report.skipped(CeKitLines.dotted(name));
        }
        if (!dryRun && !record.isEmpty()) {
            try {
                target.store().record(record);
            } catch (IOException failure) {
                report.skipped(CeKitLines.unwrittenRecord(message(failure)));
            }
        }
        return outcomes;
    }

    /** Whether a text of the {@code Items}, {@code Fake-Items} or {@code Commands} of {@code kit} is not ASCII. */
    private static boolean outsideAscii(ConfigurationSection kit) {
        return Stream.of("Items", "Fake-Items", "Commands").flatMap(key -> kit.getStringList(key).stream())
            .anyMatch(text -> text.chars().anyMatch(character -> character > 0x7E));
    }

    /** Whether {@code section} holds a section. */
    private static boolean hasSections(ConfigurationSection section) {
        return section.getKeys(false).stream().anyMatch(section::isConfigurationSection);
    }

    /**
     * Adds to {@code names} the dotted names of the kits beneath {@code section}, the part of a name with a dot
     * before its first dot: each section that holds a key of a kit or no section, joined to {@code name} by dots.
     */
    private static void dotted(String name, ConfigurationSection section, List<String> names) {
        for (String key : section.getKeys(false)) {
            ConfigurationSection child = section.getConfigurationSection(key);
            if (child == null) {
                continue;
            }
            if (KEYS.stream().anyMatch(child::contains) || !hasSections(child)) {
                names.add(name + "." + key);
            } else {
                dotted(name + "." + key, child, names);
            }
        }
    }

    /** The kit {@code name} of {@code GKitz.yml}, with the lines of the values that are not carried over. */
    private Read read(String name, String id, ConfigurationSection kit, CeKitOptions options, boolean unsafe,
                      @Nullable ConfigurationSection enchantments) {
        List<String> skipped = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        List<KitItem> items = items(kit, CeKitOptions.Source.ITEMS, name, id, options, skipped);
        List<KitItem> previews = items(kit, CeKitOptions.Source.FAKE_ITEMS, name, id, options, skipped);
        Kit.Icon icon = icon(kit, name, skipped);
        boolean enabled = true;
        Duration cooldown = Duration.ZERO;
        String time = text(kit.get("Time"));
        String written = text(kit.get("Cooldown"));
        String chosen = time != null && !time.isBlank() ? time : written;
        if (time != null && !time.isBlank() && written != null && !written.isBlank()
            && !time.strip().equals(written.strip())) {
            notes.add(CeKitLines.timeAndCooldown(name, time, written));
        }
        if (chosen == null || chosen.isBlank()) {
            notes.add(CeKitLines.noCooldown(name));
        } else {
            Optional<Duration> parsed = cooldown(chosen);
            if (parsed.isPresent()) {
                cooldown = parsed.get();
            } else {
                enabled = false;
                skipped.add(CeKitLines.cooldown(name, id, chosen));
            }
        }
        if (!unsafe) {
            int[] lowered = {0};
            items = items.stream().map(item -> capped(item, enchantments, lowered)).toList();
            if (lowered[0] > 0) {
                notes.add(CeKitLines.lowered(name, lowered[0]));
            }
        }
        Object slot = kit.get(DISPLAY + "Slot");
        int order = slot instanceof Number number ? Math.clamp(number.longValue(), 0, HIGHEST_ORDER) : 0;
        List<String> commands = new ArrayList<>();
        for (String command : kit.getStringList("Commands")) {
            String stripped = command.strip();
            if (stripped.startsWith("/")) {
                stripped = stripped.substring(1).strip();
            }
            if (!stripped.isEmpty()) {
                commands.add(PLAYER.matcher(stripped).replaceAll("<player>"));
            }
        }
        Kit read = new Kit(id, enabled, order, cooldown, kit.getBoolean("Auto-Equip", false), icon, items, previews,
            commands, List.of());
        return new Read(name, id, read, skipped, notes);
    }

    private static List<KitItem> items(ConfigurationSection kit, CeKitOptions.Source source, String name, String id,
                                       CeKitOptions options, List<String> skipped) {
        List<KitItem> items = new ArrayList<>();
        List<String> texts = kit.getStringList(source.label());
        for (int index = 0; index < texts.size(); index++) {
            CeKitOptions.Draft draft = options.read(source, name, id, index + 1, texts.get(index));
            skipped.addAll(draft.lines());
            if (draft.item() != null) {
                items.add(draft.item());
            }
        }
        return items;
    }

    /**
     * The icon of the kit: {@code Display.Item}, {@code Display.Glowing} and {@code Display.Model}. The material of
     * {@code Display.Item} is the text before its first {@code :}, as for an {@code Item} option; the damage, potion
     * type or colour after the {@code :} is left out, since an icon of a kit file holds none.
     */
    private Kit.Icon icon(ConfigurationSection kit, String name, List<String> skipped) {
        String material = DEFAULT_ICON;
        List<Float> model = List.of();
        String item = text(kit.get(DISPLAY + "Item"));
        if (item != null && !item.isBlank()) {
            CeKitOptions.Material named = CeKitOptions.material(item);
            Optional<KitServer.ItemType> type = named == null || named.id().isEmpty() ? Optional.empty()
                : server.material().apply(named.id());
            if (type.isPresent()) {
                material = type.get().id();
                model = named.model() == null ? List.of() : List.of(named.model());
            } else {
                skipped.add(CeKitLines.icon(name, item));
            }
        }
        String namespace = text(kit.get(DISPLAY + "Model.Namespace"));
        String key = text(kit.get(DISPLAY + "Model.Key"));
        String itemModel = namespace != null && key != null && NAMESPACE.matcher(namespace).matches()
            && PATH.matcher(key).matches() ? namespace + ":" + key : null;
        return new Kit.Icon(material, kit.getBoolean(DISPLAY + "Glowing", false), itemModel, model);
    }

    /** The text of a scalar, or {@code null} for no value, a section or a list. */
    private static @Nullable String text(@Nullable Object value) {
        return value instanceof String || value instanceof Number || value instanceof Boolean
            ? String.valueOf(value) : null;
    }

    /**
     * The cooldown {@code text} stands for: parts of a whole number and {@code d}, {@code h}, {@code m} or
     * {@code s}, summed, or the one number {@code 0}.
     *
     * @return empty when the text is written in another way, or the sum is above 36500 days
     */
    static Optional<Duration> cooldown(String text) {
        if (text.strip().equals("0")) {
            return Optional.of(Duration.ZERO);
        }
        if (!COOLDOWN.matcher(text).matches()) {
            return Optional.empty();
        }
        Matcher parts = PART.matcher(text);
        long seconds = 0;
        try {
            while (parts.find()) {
                long unit = switch (parts.group(2).toLowerCase(Locale.ROOT)) {
                    case "d" -> Duration.ofDays(1).toSeconds();
                    case "h" -> Duration.ofHours(1).toSeconds();
                    case "m" -> Duration.ofMinutes(1).toSeconds();
                    default -> 1;
                };
                seconds = Math.addExact(seconds, Math.multiplyExact(Long.parseLong(parts.group(1)), unit));
            }
        } catch (ArithmeticException | NumberFormatException tooLong) {
            return Optional.empty();
        }
        return seconds > LONGEST.toSeconds() ? Optional.empty() : Optional.of(Duration.ofSeconds(seconds));
    }

    /**
     * {@code item} with each range of an enchantment of Glintwork lowered to its {@code MaxPower}, counting each
     * range lowered in {@code lowered}.
     */
    private KitItem capped(KitItem item, @Nullable ConfigurationSection enchantments, int[] lowered) {
        List<KitEnchant> capped = new ArrayList<>();
        for (KitEnchant enchant : item.enchantments()) {
            int cap = enchant.vanilla() ? enchant.max() : maxPower(enchant.key(), enchantments);
            if (enchant.max() > cap) {
                lowered[0]++;
                capped.add(new KitEnchant(enchant.key(), false, Math.min(enchant.min(), cap), cap));
            } else {
                capped.add(enchant);
            }
        }
        return new KitItem(item.material(), item.item(), item.stackSize(), item.amount(), item.name(), item.lore(),
            capped, item.flags(), item.trim(), item.itemModel(), item.customModelData(), item.head(),
            item.unbreakable(), item.damage(), item.bypassPolicy());
    }

    /**
     * The {@code MaxPower} of the enchantment {@code id}, at least 1: the number of its node in the
     * {@code Enchantments.yml} of the server, 1 for a node without one, and the default value of CrazyEnchantments
     * when there is no {@code Enchantments.yml} or no node.
     */
    private int maxPower(String id, @Nullable ConfigurationSection enchantments) {
        String key = aliases.key(id).orElse(id);
        ConfigurationSection node = enchantments == null ? null : enchantments.getConfigurationSection(key);
        if (node != null) {
            return node.get("MaxPower") instanceof Number number ? Math.clamp(number.longValue(), 1, KitEnchant.HIGHEST)
                : 1;
        }
        return ceDefaults.of(key).map(entry -> Math.clamp(entry.maxPower(), 1, KitEnchant.HIGHEST))
            .orElse(KitEnchant.HIGHEST);
    }

    /**
     * Writes the kit file of {@code read} unless a file or a line of the record stands for it.
     *
     * @param record receives the names of the files to add to the record
     * @return what became of the kit file
     */
    private Outcome write(Read read, Store store, Set<String> received, boolean dryRun, List<String> record,
                          ImportReport.Builder report) {
        String text = CeKitWriter.write(read.name(), read.kit());
        String file = read.id() + ".yml";
        Kit parsed;
        try {
            parsed = parse(read.id(), text, read.kit());
        } catch (ConfigLoadException failure) {
            report.skipped(CeKitLines.unparsed(read.name(), problem(failure)));
            return Outcome.NONE;
        }
        String existing;
        try {
            existing = store.read(read.id());
        } catch (IOException failure) {
            report.skipped(CeKitLines.unread(read.id(), message(failure)));
            return Outcome.NONE;
        }
        if (existing != null) {
            if (!equal(read.id(), existing, parsed)) {
                report.warning(CeKitLines.differs(read.name(), read.id()));
                return Outcome.DIFFERS;
            }
            if (!received.contains(file)) {
                record.add(file);
            }
            return Outcome.HELD;
        }
        if (received.contains(file)) {
            report.warning(CeKitLines.deleted(read.name(), read.id()));
            return Outcome.NONE;
        }
        if (!dryRun) {
            try {
                if (!store.create(read.id(), text)) {
                    report.warning(CeKitLines.differs(read.name(), read.id()));
                    return Outcome.DIFFERS;
                }
            } catch (IOException failure) {
                report.skipped(CeKitLines.unwritten(read.id(), message(failure)));
                return Outcome.NONE;
            }
        }
        record.add(file);
        Kit kit = read.kit();
        report.imported(CeKitLines.imported(read.name(), read.id(), kit.items().size(), kit.previewItems().size(),
            kit.commands().size(), CeKitWriter.cooldown(kit.cooldown())));
        return Outcome.HELD;
    }

    /** Whether the kit file {@code existing} gives the kit {@code wanted}. */
    private boolean equal(String id, String existing, Kit wanted) {
        try {
            return parse(id, existing, wanted).equals(wanted);
        } catch (ConfigLoadException failure) {
            return false;
        }
    }

    /**
     * The kit of the kit file {@code text}, read against the registries of the server and a policy that knows each
     * enchantment of Glintwork {@code kit} holds, at every level on every item.
     */
    private Kit parse(String id, String text, Kit kit) throws ConfigLoadException {
        Set<String> ids = new HashSet<>();
        for (List<KitItem> items : List.of(kit.items(), kit.previewItems())) {
            items.forEach(item -> item.enchantments().stream().filter(enchant -> !enchant.vanilla())
                .forEach(enchant -> ids.add(enchant.key())));
        }
        EnchantmentRegistry registry = EnchantmentRegistry.of(ids.stream().sorted()
            .map(key -> new EnchantmentDefinition(key, true, KitEnchant.HIGHEST, Set.of(GROUP), Set.of(),
                Set.of("common"), Set.of(), List.of(), List.of(), null)).toList());
        Eligibility policy = new Eligibility(() -> registry, () -> ItemGroups.EMPTY, () -> EnchantSettings.DEFAULTS,
            line -> { });
        String name = id + ".yml";
        return new KitParser(server, policy).parse(id, name, StrictYaml.parse(text, name)).entry();
    }

    /** The first problem of {@code failure}, or its message when it holds none. */
    private static String problem(ConfigLoadException failure) {
        return failure.problems().isEmpty() ? message(failure) : failure.problems().getFirst().message();
    }

    private static String message(Exception failure) {
        return failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
    }

    /**
     * Adds to {@code texts} the edited name and description of each kit {@code names} names that the language file
     * can hold as plain text, with a skipped line for each that it cannot.
     *
     * @param names the names of the kits whose texts are imported, in the order of the file
     * @return the number of lines of edited descriptions that show the time left of a kit, which are left out
     */
    private int texts(Source source, ConfigurationSection kits, List<String> names, Map<String, String> ids,
                      Target target, List<CeLangImport.KitText> texts, ImportReport.Builder report) {
        int time = 0;
        for (String name : names) {
            ConfigurationSection kit = kits.getConfigurationSection(name);
            if (kit == null) {
                continue;
            }
            String id = ids.get(name);
            String namePath = SECTION + "." + name + "." + DISPLAY + "Name";
            String lorePath = SECTION + "." + name + "." + DISPLAY + "Lore";
            String shown = null;
            Object value = kit.get(DISPLAY + "Name");
            if (edited(namePath, value) && text(value) instanceof String raw) {
                shown = plain(raw, source.latin1(), name, "Name", "kit." + id + ".name", target.code(), report);
            }
            List<String> description = null;
            Object lore = kit.get(DISPLAY + "Lore");
            if (edited(lorePath, lore) && lore instanceof List<?> list) {
                List<String> lines = new ArrayList<>();
                boolean refused = false;
                for (Object line : list) {
                    String raw = String.valueOf(line);
                    if (TIME.matcher(raw).find()) {
                        time++;
                        continue;
                    }
                    String plain = CeText.plain(raw, true).text();
                    String escaped = plain.isEmpty() ? "" : plain(raw, source.latin1(), name, "Lore",
                        "kit." + id + ".description", target.code(), refused ? null : report);
                    refused |= escaped == null;
                    lines.add(escaped == null ? "" : escaped);
                }
                while (!lines.isEmpty() && lines.getLast().isEmpty()) {
                    lines.removeLast();
                }
                description = refused || lines.isEmpty() ? null : List.copyOf(lines);
            }
            if (shown != null || description != null) {
                texts.add(new CeLangImport.KitText(name, id, shown, description));
            }
        }
        return time;
    }

    private boolean edited(String path, @Nullable Object value) {
        return CeKeys.rule(FILE, path).filter(rule -> defaults.edited(rule, FILE, path, value, true)).isPresent();
    }

    /**
     * The MiniMessage text that shows {@code raw} as plain text without its colour codes.
     *
     * @param kit the name of the kit
     * @param leaf the key beneath {@code Display}, {@code Name} or {@code Lore}
     * @param key the key of the text in the language file
     * @param report receives a skipped line when the language file cannot hold the text, or {@code null} for none
     * @return {@code null} for a text without words, and for one the language file cannot hold
     */
    private static @Nullable String plain(String raw, boolean latin1, String kit, String leaf, String key,
                                          String code, ImportReport.@Nullable Builder report) {
        String plain = CeText.plain(raw, true).text();
        if (plain.isEmpty()) {
            return null;
        }
        if (latin1 && plain.chars().anyMatch(character -> character > 0x7E)) {
            if (report != null) {
                report.skipped(CeKitLines.latin1Text(kit, leaf));
            }
            return null;
        }
        Optional<String> escaped = plain.chars().anyMatch(Character::isISOControl) ? Optional.empty()
            : CeText.escaped(plain);
        if (escaped.isEmpty() && report != null) {
            report.skipped(CeKitLines.unplain(kit, leaf, key, code));
        }
        return escaped.orElse(null);
    }
}
