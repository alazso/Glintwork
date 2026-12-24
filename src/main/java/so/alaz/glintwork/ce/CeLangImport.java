package so.alaz.glintwork.ce;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries the texts a server edited in the {@code config.yml} and the {@code Tinker.yml} of CrazyEnchantments over
 * to a language file of Glintwork. Each text is written as plain text behind the style tags its line of the
 * language file starts with, and a placeholder of CrazyEnchantments becomes the placeholder of Glintwork that
 * stands for the same value. A text with any other placeholder, and a text the language file cannot hold as it is,
 * gets a skipped line that names the key to set by hand. A text the language file already holds is not written
 * again.
 */
final class CeLangImport {

    private static final String SHIPPED = "/lang/en.yml";
    private static final String CATEGORIES = "Categories";
    private static final String CURRENCY = "Settings.Currency";
    private static final String POINTS_CURRENCY = "XP_Total";
    private static final String POINTS = "points";
    private static final List<String> ITEMS = List.of("book.", "lost-book.", "scrambler.", "slot-crystal.",
        "protection-crystal.", "dust.", "scroll.", "xp-bottle.");
    private static final String CATEGORY_NAME = "category.";
    private static final Map<String, String> NONE = Map.of();
    private static final Map<String, String> CATEGORY = spellings("%category%", "%Category%", "category");
    private static final Map<String, String> PERCENT = spellings("%percent%", "%Percent%", "percent");
    private static final Map<String, String> AMOUNT = spellings("%amount%", "%Amount%", "count");
    private static final Map<String, String> COST = spellings("%cost%", "%Cost%", "amount");
    private static final Map<String, String> TOTAL = spellings("%total%", "%Total%", POINTS);
    private static final Map<String, String> BOOK = book();
    private static final List<Entry> ENTRIES = table();

    private final CeSettingsDefaults defaults;

    /** @param defaults the default values of CrazyEnchantments */
    CeLangImport(CeSettingsDefaults defaults) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
    }

    /**
     * Where the texts of one import go.
     *
     * @param file the language file of the default locale
     * @param others whether the folder of {@code file} holds another language file
     * @param report receives the imported lines, and the warnings that hold once {@code file} is written
     */
    record Lang(ImportFile file, boolean others, ImportReport.Builder report) {
    }

    /**
     * The texts of one imported kit, each as MiniMessage text without a style, which the language file takes only
     * where it lacks their key.
     *
     * @param kit the name of the kit in {@code GKitz.yml}
     * @param id the id of the kit file
     * @param name the name of the kit, or {@code null}
     * @param description the lines of its description, at least one, or {@code null}
     */
    record KitText(String kit, String id, @Nullable String name, @Nullable List<String> description) {

        KitText {
            description = description == null ? null : List.copyOf(description);
        }
    }

    /** How a text is written. */
    enum Form {
        /** One text on one line. */
        LINE,
        /** A list of lines. */
        LINES,
        /** One text on one line that keeps its spaces. */
        SUFFIX
    }

    /**
     * One text the import carries over.
     *
     * @param file the file of CrazyEnchantments that holds it
     * @param pattern the dotted path of its key, where {@code *} stands for the name of a category
     * @param key its key in the language file, where {@link CeKeys#ID} stands for the id of the category
     * @param form how it is written
     * @param hex whether {@code #} and six hex digits is a colour code in it without a lead as well
     * @param placeholders the name of the placeholder of Glintwork for each spelling of a placeholder of
     *     CrazyEnchantments it may hold, the lower case spelling of a placeholder first
     */
    record Entry(String file, String pattern, String key, Form form, boolean hex, Map<String, String> placeholders) {

        /** The names of the placeholders of Glintwork the text may hold. */
        Set<String> names() {
            return new LinkedHashSet<>(placeholders.values());
        }
    }

    /**
     * One edited text of a file of CrazyEnchantments that the language file can hold.
     *
     * @param hand the end of a skipped line of the text: the key to set by hand and what its placeholders stand for
     */
    private record Text(Entry entry, String path, String key, List<CeLangText.Line> lines, String hand) {

        boolean coloured() {
            return lines.stream().anyMatch(CeLangText.Line::coloured);
        }
    }

    private static Map<String, String> spellings(String lower, String upper, String name) {
        Map<String, String> spellings = new LinkedHashMap<>();
        spellings.put(lower, name);
        spellings.put(upper, name);
        return Collections.unmodifiableMap(spellings);
    }

    private static Map<String, String> book() {
        Map<String, String> spellings = new LinkedHashMap<>();
        spellings.putAll(spellings("%success_rate%", "%Success_Rate%", "success"));
        spellings.putAll(spellings("%destroy_rate%", "%Destroy_Rate%", "destroy"));
        spellings.putAll(spellings("%description%", "%Description%", "description"));
        return Collections.unmodifiableMap(spellings);
    }

    private static List<Entry> table() {
        List<Entry> entries = new ArrayList<>();
        String config = CeKeys.CONFIG;
        String settings = "Settings.";
        entries.add(new Entry(config, CATEGORIES + ".*.Name", CATEGORY_NAME + CeKeys.ID + ".name", Form.LINE, false,
            NONE));
        entries.add(new Entry(config, settings + "InvName", "gui.shop.title", Form.LINE, true, NONE));
        entries.add(new Entry(config, settings + "EnchantmentBookLore", "book.lore", Form.LINES, true, BOOK));
        item(entries, "LostBook", "Lore", "lost-book.name", "lost-book.lore", CATEGORY, CATEGORY);
        item(entries, "Scrambler", "Lore", "scrambler.name", "scrambler.lore", NONE, NONE);
        entries.add(new Entry(config, settings + "Scrambler.GUI.Name", "gui.scrambler.title", Form.LINE, true, NONE));
        item(entries, "Slot_Crystal", "Lore", "slot-crystal.name", "slot-crystal.lore", NONE, NONE);
        item(entries, "ProtectionCrystal", "Lore", "protection-crystal.name", "protection-crystal.lore", NONE, NONE);
        entries.add(new Entry(config, settings + "ProtectionCrystal.Protected", "lore.protection-crystal", Form.LINE,
            false, NONE));
        item(entries, "Dust.SuccessDust", "Lore", "dust.success.name", "dust.success.lore", NONE, PERCENT);
        item(entries, "Dust.DestroyDust", "Lore", "dust.destroy.name", "dust.destroy.lore", NONE, PERCENT);
        item(entries, "Dust.MysteryDust", "Lore", "dust.mystery.name", "dust.mystery.lore", NONE, PERCENT);
        item(entries, "Dust.FailedDust", "Lore", "dust.failed.name", "dust.failed.lore", NONE, NONE);
        item(entries, "BlackScroll", "Item-Lore", "scroll.black.name", "scroll.black.lore", NONE, NONE);
        item(entries, "WhiteScroll", "Item-Lore", "scroll.white.name", "scroll.white.lore", NONE, NONE);
        item(entries, "TransmogScroll", "Item-Lore", "scroll.transmog.name", "scroll.transmog.lore", NONE, NONE);
        entries.add(new Entry(config, settings + "WhiteScroll.ProtectedName", "lore.white-scroll", Form.LINE, true,
            NONE));
        entries.add(new Entry(config, settings + "TransmogScroll.Amount-of-Enchantments", "lore.count", Form.SUFFIX,
            false, AMOUNT));
        item(entries, "BlackSmith", "Lore", "gui.shop.blacksmith.name", "gui.shop.blacksmith.lore", NONE, NONE);
        item(entries, "Tinker", "Lore", "gui.shop.tinkerer.name", "gui.shop.tinkerer.lore", NONE, NONE);
        item(entries, "Info", "Lore", "gui.shop.info.name", "gui.shop.info.lore", NONE, NONE);
        entries.add(new Entry(config, settings + "BlackSmith.GUIName", "gui.blacksmith.title", Form.LINE, true,
            NONE));
        entries.add(new Entry(config, settings + "BlackSmith.Results.Found", "gui.blacksmith.line.total", Form.LINE,
            false, COST));
        String tinker = CeKeys.TINKER;
        entries.add(new Entry(tinker, settings + "GUIName", "gui.tinkerer.title", Form.LINE, false, NONE));
        entries.add(new Entry(tinker, settings + "TradeButton", "gui.tinkerer.confirm.name", Form.LINE, false,
            NONE));
        entries.add(new Entry(tinker, settings + "TradeButton-Lore", "gui.tinkerer.confirm.lore", Form.LINES, false,
            NONE));
        entries.add(new Entry(tinker, settings + "BottleOptions.Name", "xp-bottle.name", Form.LINE, false, NONE));
        entries.add(new Entry(tinker, settings + "BottleOptions.Lore", "xp-bottle.lore", Form.LINES, false, TOTAL));
        entries.add(new Entry(CeKeys.KITS, settings + "Inventory-Name", "gui.kits.title", Form.LINE, true, NONE));
        return List.copyOf(entries);
    }

    /**
     * Adds the name and the lore of the item {@code item} of {@code config.yml}.
     *
     * @param lore the key of the lore beneath the item
     * @param nameKey the key of the name in the language file
     * @param loreKey the key of the lore in the language file
     */
    private static void item(List<Entry> entries, String item, String lore, String nameKey, String loreKey,
                             Map<String, String> name, Map<String, String> lines) {
        String path = "Settings." + item + ".";
        entries.add(new Entry(CeKeys.CONFIG, path + "Name", nameKey, Form.LINE, false, name));
        entries.add(new Entry(CeKeys.CONFIG, path + lore, loreKey, Form.LINES, false, lines));
    }

    /** The texts the import carries over from the file {@code file} of CrazyEnchantments, in the order of a report. */
    static List<Entry> entries(String file) {
        return ENTRIES.stream().filter(entry -> entry.file().equals(file)).toList();
    }

    /**
     * Imports the edited texts of the parsed {@code config.yml} {@code source}.
     *
     * @param whole the names of the categories whose name is not imported
     * @param latin1 whether the file was read as Latin-1, so that a letter outside ASCII may be wrong
     * @param lang where the texts go
     * @param dryRun whether nothing is written
     * @param report receives a skipped line for each text that is not carried over
     */
    void config(YamlConfiguration source, Set<String> whole, boolean latin1, Lang lang, boolean dryRun,
                ImportReport.Builder report) {
        List<Text> texts = new ArrayList<>();
        ConfigurationSection categories = source.getConfigurationSection(CATEGORIES);
        for (Entry entry : entries(CeKeys.CONFIG)) {
            if (!entry.pattern().contains("*")) {
                collect(source, entry, entry.pattern(), entry.key(), latin1, lang, null, texts, report);
            } else if (categories != null) {
                for (String name : categories.getKeys(false)) {
                    if (!whole.contains(name)) {
                        collect(source, entry, entry.pattern().replace("*", name),
                            entry.key().replace(CeKeys.ID, name.toLowerCase(Locale.ROOT)), latin1, lang, null,
                            texts, report);
                    }
                }
            }
        }
        write(CeKeys.CONFIG, texts, List.of(), lang, dryRun, report);
    }

    /**
     * Imports the edited texts of the parsed {@code Tinker.yml} {@code source}. {@code %total%} becomes the
     * points of a bottle only while {@code Settings.Currency} of the file is {@code XP_Total}.
     *
     * @param latin1 whether the file was read as Latin-1, so that a letter outside ASCII may be wrong
     * @param lang where the texts go
     * @param dryRun whether nothing is written
     * @param report receives a skipped line for each text that is not carried over
     */
    void tinker(YamlConfiguration source, boolean latin1, Lang lang, boolean dryRun, ImportReport.Builder report) {
        Object currency = source.get(CURRENCY);
        boolean points = currency instanceof String text && text.equalsIgnoreCase(POINTS_CURRENCY);
        String other = points ? null : currency == null || currency instanceof ConfigurationSection ? "not set"
            : String.valueOf(currency);
        List<Text> texts = new ArrayList<>();
        for (Entry entry : entries(CeKeys.TINKER)) {
            collect(source, entry, entry.pattern(), entry.key(), latin1, lang,
                entry.names().contains(POINTS) ? other : null, texts, report);
        }
        write(CeKeys.TINKER, texts, List.of(), lang, dryRun, report);
    }

    /**
     * Imports the edited title of the kit menu of the parsed {@code GKitz.yml} {@code source}, and the texts
     * {@code kits} of the imported kits.
     *
     * @param latin1 whether the file was read as Latin-1, so that a letter outside ASCII may be wrong
     * @param lang where the texts go
     * @param dryRun whether nothing is written
     * @param report receives a skipped line for each text that is not carried over
     */
    void kits(YamlConfiguration source, boolean latin1, List<KitText> kits, Lang lang, boolean dryRun,
              ImportReport.Builder report) {
        List<Text> texts = new ArrayList<>();
        for (Entry entry : entries(CeKeys.KITS)) {
            collect(source, entry, entry.pattern(), entry.key(), latin1, lang, null, texts, report);
        }
        write(CeKeys.KITS, texts, kits, lang, dryRun, report);
    }

    private static String start(String file) {
        return file + " of CrazyEnchantments: ";
    }

    /**
     * Adds the text of the key {@code path} to {@code texts} when a server edited it and the language file can
     * hold it, and reports it otherwise.
     *
     * @param key the key of the text in the language file
     * @param currency the currency of {@code Tinker.yml} when it keeps the placeholders of {@code entry} from
     *     standing for the same value, or {@code null}
     */
    private void collect(YamlConfiguration source, Entry entry, String path, String key, boolean latin1, Lang lang,
                         @Nullable String currency, List<Text> texts, ImportReport.Builder report) {
        Object value = source.get(path);
        CeKeys.Rule rule = CeKeys.rule(entry.file(), path).orElse(null);
        if (rule == null || !defaults.edited(rule, entry.file(), path, value, entry.hex())) {
            return;
        }
        String shown = start(entry.file()) + path;
        StringBuilder hand = new StringBuilder(" Set " + key + " in " + lang.file().name() + " by hand.");
        if (currency == null) {
            for (String name : entry.names()) {
                String spelling = entry.placeholders().entrySet().stream()
                    .filter(placeholder -> placeholder.getValue().equals(name)).findFirst().orElseThrow().getKey();
                hand.append(" <").append(name).append("> stands for ").append(spelling).append('.');
            }
        }
        List<String> raw;
        if (entry.form() != Form.LINES) {
            if (!(value instanceof String text)) {
                report.skipped(shown + " is not one line of text, so it is not imported." + hand);
                return;
            }
            raw = List.of(text);
        } else if (value instanceof List<?> list && !list.isEmpty()
            && list.stream().allMatch(String.class::isInstance)) {
            raw = list.stream().map(String::valueOf).toList();
        } else {
            report.skipped(shown + " is not a list of lines, so it is not imported." + hand);
            return;
        }
        List<CeLangText.Line> lines = new ArrayList<>();
        for (String one : raw) {
            CeLangText.Line line = CeLangText.line(one, entry.hex(), entry.form() == Form.SUFFIX,
                entry.placeholders(), latin1);
            if (line.refusal() != null) {
                report.skipped(shown + refused(line, entry.file(), key) + (line.refusal()
                    == CeLangText.Refusal.ENCODING ? "" : hand));
                return;
            }
            if (currency != null && !line.placeholders().isEmpty()) {
                report.skipped(shown + " holds " + entry.placeholders().keySet().iterator().next() + ", which is no"
                    + " number of experience points while " + CURRENCY + " is " + currency + ", so it is not"
                    + " imported." + hand);
                return;
            }
            lines.add(line);
        }
        if (entry.form() != Form.LINES && lines.getFirst().blank()) {
            report.skipped(shown + " has no text once its colour codes are removed, so it is not imported." + hand);
            return;
        }
        texts.add(new Text(entry, path, key, lines, hand.toString()));
    }

    /** How the skipped line of the refused line {@code line} goes on behind the path of its key. */
    private static String refused(CeLangText.Line line, String file, String key) {
        return switch (Objects.requireNonNull(line.refusal())) {
            case PLACEHOLDER -> " holds " + line.detail() + ", which " + key + " has no placeholder for, so it is"
                + " not imported.";
            case BRACES -> " holds " + line.detail() + ", which Glintwork would read as a placeholder, so it is not"
                + " imported.";
            case ENCODING -> " holds letters outside English and " + file + " is not UTF-8, so it is not imported."
                + " Save " + file + " as UTF-8, then import again.";
            case PLAIN -> " could not be written as plain text, so it is not imported.";
            case ALONE -> " has no text beside " + line.detail() + ", so it is not imported. Glintwork finds the"
                + " count on an item by the text around it.";
        };
    }

    /**
     * Sets {@code texts}, the edited texts of the file {@code source} of CrazyEnchantments, in the language file,
     * and each text of {@code kits} whose key the file lacks. Without a text, the language file is not read.
     */
    private void write(String source, List<Text> texts, List<KitText> kits, Lang lang, boolean dryRun,
                       ImportReport.Builder report) {
        if (texts.isEmpty() && kits.isEmpty()) {
            return;
        }
        String name = lang.file().name();
        String none = ", so no text of " + source + " is imported.";
        String broken = name + " has errors or is not UTF-8" + none + " Fix it, then import again.";
        String failed = name + " could not be read or written: ";
        String before;
        try {
            before = lang.file().read();
        } catch (CeTextImport.TwoFiles failure) {
            report.skipped("lang has two files for the language " + failure.getMessage() + none
                + " Remove one, then import again.");
            return;
        } catch (CharacterCodingException failure) {
            report.skipped(broken);
            return;
        } catch (IOException failure) {
            report.skipped(failed + failure.getMessage());
            return;
        }
        if (before == null) {
            report.skipped(name + " does not exist" + none + " Create it, or set locale.default to a language that"
                + " has a file in lang, then import again.");
            return;
        }
        YamlConfiguration current = parse(before);
        if (current == null) {
            report.skipped(broken);
            return;
        }
        YamlConfiguration shipped = shipped();
        String text = before;
        List<Text> accepted = new ArrayList<>();
        List<String> imported = new ArrayList<>();
        for (Text edit : texts) {
            Set<String> names = edit.entry().names();
            Object held = current.get(edit.key());
            Object standard = held != null ? held : shipped.get(edit.key());
            Object wanted;
            String line;
            if (edit.entry().form() == Form.LINES) {
                List<String> lines = CeLangText.styled(edit.lines(), lines(standard), names);
                wanted = lines;
                line = name + ": " + edit.key() + " to " + String.join(" | ", lines);
            } else {
                String written = CeLangText.style(standard instanceof String old ? old : "")
                    + edit.lines().getFirst().words();
                wanted = written;
                line = name + ": " + edit.key() + " " + (scalar(held) ? held : "none") + " to " + written;
            }
            if (!shows(wanted, edit.lines(), names)) {
                report.skipped(start(source) + edit.path() + " could not be written as plain text, so it is not"
                    + " imported." + edit.hand());
                continue;
            }
            if (wanted.equals(held)) {
                continue;
            }
            String changed = set(text, current, edit.key(), wanted);
            if (changed == null) {
                report.skipped(unset(name, edit.key()));
                continue;
            }
            text = changed;
            current = Objects.requireNonNull(parse(changed));
            accepted.add(edit);
            imported.add(line);
        }
        int kitTexts = 0;
        for (KitText kit : kits) {
            boolean named = false;
            boolean described = false;
            String nameKey = "kit." + kit.id() + ".name";
            if (kit.name() != null && !current.contains(nameKey)) {
                String changed = set(text, current, nameKey, kit.name());
                if (changed == null) {
                    report.skipped(unset(name, nameKey));
                } else {
                    text = changed;
                    current = Objects.requireNonNull(parse(changed));
                    named = true;
                }
            }
            String descriptionKey = "kit." + kit.id() + ".description";
            if (kit.description() != null && !current.contains(descriptionKey)) {
                String changed = set(text, current, descriptionKey, kit.description());
                if (changed == null) {
                    report.skipped(unset(name, descriptionKey));
                } else {
                    text = changed;
                    current = Objects.requireNonNull(parse(changed));
                    described = true;
                }
            }
            if (named || described) {
                imported.add(CeKitLines.texts(kit.kit(), code(name), named, described));
                kitTexts++;
            }
        }
        if (accepted.isEmpty() && kitTexts == 0) {
            return;
        }
        try {
            if (!dryRun && !lang.file().write(before, text)) {
                report.skipped(name + " changed while the import ran, so no text of " + source + " was written."
                    + " Import again.");
                return;
            }
        } catch (IOException failure) {
            report.skipped(failed + failure.getMessage());
            return;
        }
        imported.forEach(lang.report()::imported);
        warn(source, accepted, lang);
    }

    /**
     * {@code text}, the language file that parses to {@code current}, with the key {@code key} set to
     * {@code wanted}, a text or a list of texts.
     *
     * @return {@code null} when the file writes the key in a form the import does not change
     */
    private static @Nullable String set(String text, YamlConfiguration current, String key, Object wanted) {
        Map<String, Object> expected = leaves(current);
        expected.put(key, wanted);
        Optional<String> changed = wanted instanceof String written ? LangEdit.set(text, key, written)
            : LangEdit.setLines(text, key, lines(wanted));
        YamlConfiguration check = changed.map(CeLangImport::parse).orElse(null);
        return check == null || !expected.equals(leaves(check)) ? null : changed.get();
    }

    private static String unset(String name, String key) {
        return name + ": " + key + " could not be set. The file writes it in a form the import does not change. Set"
            + " it by hand.";
    }

    /** The code of the language of the language file {@code name}, such as {@code en} for {@code lang/en.yml}. */
    private static String code(String name) {
        String file = name.substring(name.lastIndexOf('/') + 1);
        return file.endsWith(".yml") ? file.substring(0, file.length() - ".yml".length()) : file;
    }

    /** Reports the warnings that hold once the texts {@code accepted} of the file {@code source} are written. */
    private static void warn(String source, List<Text> accepted, Lang lang) {
        ImportReport.Builder report = lang.report();
        String name = lang.file().name();
        if (accepted.stream().anyMatch(Text::coloured)) {
            report.warning("The colours of the texts of " + source + " are not imported. Each text keeps the style"
                + " its line has in " + name + ".");
        }
        if (lang.others()) {
            report.warning("The texts of " + source + " are written to " + name + ". The other files in lang keep"
                + " their own texts.");
        }
        if (accepted.stream().anyMatch(text -> ITEMS.stream().anyMatch(text.key()::startsWith))) {
            report.warning("Items made before the import keep the name and lore they have, and do not stack with"
                + " new ones.");
        }
        for (Text text : accepted) {
            if (text.lines().stream().anyMatch(CeLangText.Line::extra)) {
                report.warning(start(source) + text.path() + ": CrazyEnchantments showed only the description on"
                    + " the line of %description%. The other words of that line are not imported.");
            }
        }
        if (accepted.stream().anyMatch(text -> text.key().startsWith(CATEGORY_NAME))) {
            report.warning("A category name takes the color of its category in categories.yml.");
        }
    }

    /** Whether each line of {@code wanted}, a text or a list of texts, shows what its line of {@code lines} does. */
    private static boolean shows(Object wanted, List<CeLangText.Line> lines, Set<String> names) {
        List<String> written = lines(wanted);
        for (int index = 0; index < written.size(); index++) {
            if (!CeLangText.shows(written.get(index), lines.get(index), names)) {
                return false;
            }
        }
        return true;
    }

    /** The lines of {@code value}: the texts of a list, the one text of a scalar, and none of anything else. */
    private static List<String> lines(@Nullable Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return scalar(value) ? List.of(String.valueOf(value)) : List.of();
    }

    private static boolean scalar(@Nullable Object value) {
        return value instanceof String || value instanceof Number || value instanceof Boolean;
    }

    private static YamlConfiguration shipped() {
        try (InputStream stream = CeLangImport.class.getResourceAsStream(SHIPPED)) {
            if (stream == null) {
                throw new IllegalStateException("the jar holds no " + SHIPPED);
            }
            YamlConfiguration yaml = parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            if (yaml == null) {
                throw new IllegalStateException(SHIPPED + " is not YAML");
            }
            return yaml;
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /** Every value of {@code yaml} that is not a section, by its path. */
    private static Map<String, Object> leaves(YamlConfiguration yaml) {
        Map<String, Object> leaves = new HashMap<>();
        yaml.getValues(true).forEach((path, value) -> {
            if (!(value instanceof ConfigurationSection)) {
                leaves.put(path, value);
            }
        });
        return leaves;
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
