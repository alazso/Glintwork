package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.ce.CeFinalize;
import so.alaz.glintwork.command.GlintworkCommand;
import so.alaz.glintwork.command.KitDesk;
import so.alaz.glintwork.command.Reports;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.enchanter.BlacksmithNotice;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.enchanter.DustNotice;
import so.alaz.glintwork.enchanter.KitGate;
import so.alaz.glintwork.enchanter.KitNotices;
import so.alaz.glintwork.enchanter.ProtectionCrystalNotice;
import so.alaz.glintwork.enchanter.ScramblerNotice;
import so.alaz.glintwork.enchanter.TinkererNotice;
import so.alaz.glintwork.enchanter.TinkererPayout;
import so.alaz.glintwork.enchanter.ScrollNotice;
import so.alaz.glintwork.enchanter.ShopButtonView;
import so.alaz.glintwork.enchanter.ShopNotices;
import so.alaz.glintwork.enchanter.ShopOffer;
import so.alaz.glintwork.enchanter.SlotCrystalNotice;
import so.alaz.glintwork.enchanter.TimeLeft;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.TraceLog;
import so.alaz.glintwork.gui.BlacksmithKind;
import so.alaz.glintwork.gui.DefinitionEditKind;
import so.alaz.glintwork.gui.DefinitionEditMenu;
import so.alaz.glintwork.gui.DefinitionFileKind;
import so.alaz.glintwork.gui.DefinitionsKind;
import so.alaz.glintwork.gui.InfoKind;
import so.alaz.glintwork.gui.KitButton;
import so.alaz.glintwork.gui.KitPreviewKind;
import so.alaz.glintwork.gui.KitsKind;
import so.alaz.glintwork.gui.ScramblerKind;
import so.alaz.glintwork.gui.ShopItemsKind;
import so.alaz.glintwork.gui.ShopKind;
import so.alaz.glintwork.gui.TinkererKind;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.info.HeldEntry;
import so.alaz.glintwork.info.HeldMark;
import so.alaz.glintwork.info.HeldPart;
import so.alaz.glintwork.info.HeldPlan;
import so.alaz.glintwork.info.HeldText;
import so.alaz.glintwork.info.InfoText;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.Scroll;
import so.alaz.glintwork.item.SlotLimit;
import so.alaz.glintwork.item.Verdict;
import so.alaz.glintwork.mechanic.Rage;
import so.alaz.glintwork.mechanic.RageView;
import so.alaz.glintwork.mechanic.bukkit.BukkitRageView;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.gui.Prompts;
import so.alaz.taffy.platform.Messages;

class LanguageFileTest {

    private static final Path LANG = Path.of("src/main/resources/lang");
    private static final Pattern KEY =
        Pattern.compile("\"((?:lore|category|policy|book|lost-book|dust|scroll|scrambler|slot-crystal"
            + "|protection-crystal|command|enchant|exchange|gui|shop|tinkerer|xp-bottle|info|group|combat|kit)"
            + "\\.[a-zA-Z0-9_.-]*)\"");
    private static final Pattern TAG = Pattern.compile("<([a-z_]+)>");
    private static final Set<String> STYLES = Set.of("black", "dark_blue", "dark_green", "dark_aqua", "dark_red",
        "dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white",
        "bold", "italic", "underlined", "strikethrough", "obfuscated", "reset", "newline", "b", "i", "u", "st", "obf",
        "br", "rainbow", "gradient");
    /** The most characters of an enchantment description, which the book lore shows as one line. */
    private static final int BOOK_LINE = 105;

    @TempDir
    Path folder;

    private static Map<String, Object> entries(Path file) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(file));
        Map<String, Object> entries = new TreeMap<>();
        for (String key : yaml.getKeys(true)) {
            if (!yaml.isConfigurationSection(key)) {
                entries.put(key, yaml.get(key));
            }
        }
        return entries;
    }

    private static Set<String> placeholders(Object value) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = TAG.matcher(String.valueOf(value));
        while (matcher.find()) {
            if (!STYLES.contains(matcher.group(1))) {
                found.add(matcher.group(1));
            }
        }
        return found;
    }

    private static List<String> lines(String resource) throws Exception {
        try (InputStream in = LanguageFileTest.class.getResourceAsStream(resource)) {
            return Arrays.stream(new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R"))
                .map(String::strip).filter(line -> !line.isEmpty()).toList();
        }
    }

    @Test
    void everyKeyTheCodeNamesIsInTheEnglishFile() throws Exception {
        Set<String> english = entries(LANG.resolve("en.yml")).keySet();
        List<String> missing = new ArrayList<>();
        int found = 0;
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            for (Path source : sources.filter(path -> path.toString().endsWith(".java")
                && !path.getParent().endsWith("config")).toList()) {
                Matcher matcher = KEY.matcher(Files.readString(source));
                while (matcher.find()) {
                    String key = matcher.group(1);
                    found++;
                    boolean known = key.endsWith(".") ? english.stream().anyMatch(entry -> entry.startsWith(key))
                        : english.contains(key);
                    if (!known) {
                        missing.add(source.getFileName() + ": " + key);
                    }
                }
            }
        }

        assertThat(missing).isEmpty();
        assertThat(found).isGreaterThan(40);
    }

    @Test
    void everyKeyTheCodeBuildsFromAValueIsInTheEnglishFile() throws Exception {
        Set<String> english = entries(LANG.resolve("en.yml")).keySet();
        List<String> wanted = new ArrayList<>();
        for (Verdict.Reason reason : Verdict.Reason.values()) {
            if (reason != Verdict.Reason.NONE) {
                wanted.add(new Verdict(reason, false, Map.of()).messageKey());
            }
        }
        for (Reports.Standing standing : Reports.Standing.values()) {
            wanted.add("command.inspect.status." + standing.key());
        }
        for (Refusal.Reason reason : Refusal.Reason.values()) {
            if (reason != Refusal.Reason.POLICY) {
                wanted.add(Refusal.of(reason).messageKey());
            }
        }
        for (ExchangeOutcome outcome : ExchangeOutcome.values()) {
            if (outcome != ExchangeOutcome.SUCCESS && outcome != ExchangeOutcome.REFUSED) {
                wanted.add(new ExchangeResult(outcome, null, "", null, Map.of()).messageKey());
            }
        }
        Categories.CURRENCIES.forEach(id -> wanted.add("exchange.currency." + id));
        GlintworkCommand.ADMIN_COMMANDS.forEach(name -> wanted.add("command.describe." + name));
        GlintworkCommand.PLAYER_COMMANDS.forEach(name -> wanted.add("command.describe." + name));
        wanted.add("command.describe.help");
        for (CeFinalize.Result result : CeFinalize.Result.values()) {
            wanted.add("command.import.finalize." + result.name().toLowerCase(Locale.ROOT).replace('_', '-'));
        }
        wanted.remove("command.import.finalize.asked");
        wanted.addAll(List.of("command.import.finalize.warning-1", "command.import.finalize.warning-2",
            "command.import.finalize.warning-3", "command.import.finalize.confirm",
            "command.import.finalize.sender"));
        for (String file : lines("/enchantments/index.txt")) {
            String id = file.substring(0, file.length() - ".yml".length());
            wanted.add("enchant." + id + ".name");
            wanted.add("enchant." + id + ".description");
        }
        for (Dust.Kind kind : Dust.Kind.values()) {
            wanted.add("dust." + kind.id() + ".name");
            wanted.add("dust." + kind.id() + ".lore");
        }
        for (Dust.Kind kind : List.of(Dust.Kind.SUCCESS, Dust.Kind.DESTROY)) {
            wanted.add(DustNotice.APPLIED + kind.id());
            wanted.add(DustNotice.OPENED + kind.id());
        }
        wanted.add(DustNotice.OPENED + Dust.Kind.FAILED.id());
        wanted.add(DustNotice.NO_ROOM);
        for (Scroll scroll : Scroll.values()) {
            wanted.add("scroll." + scroll.id() + ".name");
            wanted.add("scroll." + scroll.id() + ".lore");
            wanted.add(ScrollNotice.APPLIED + scroll.id());
        }
        wanted.add(ScrollNotice.NO_ROOM);
        wanted.add(ScrollNotice.UNCHANGED);
        wanted.add(ScrollNotice.BUSY);
        wanted.add(ScrollNotice.TRANSMOG_CLEARED);
        wanted.add("scrambler.name");
        wanted.add("scrambler.lore");
        wanted.add(ScramblerNotice.APPLIED);
        wanted.add(ScramblerNotice.BUSY);
        wanted.add("slot-crystal.name");
        wanted.add("slot-crystal.lore");
        wanted.add(SlotCrystalNotice.ADDED);
        wanted.add(SlotCrystalNotice.RESTORED);
        wanted.add(SlotCrystalNotice.STILL_NONE);
        wanted.add(SlotCrystalNotice.UNCHANGED);
        wanted.add(SlotCrystalNotice.BUSY);
        wanted.addAll(Menus.keys(List.of(ScramblerKind.kind())));
        wanted.add("protection-crystal.name");
        wanted.add("protection-crystal.lore");
        wanted.add("lore.protection-crystal");
        wanted.add(ProtectionCrystalNotice.APPLIED);
        wanted.add(ProtectionCrystalNotice.FAILED);
        wanted.add(ProtectionCrystalNotice.BUSY);
        wanted.add(ProtectionCrystalNotice.UNCHANGED);
        wanted.addAll(Menus.keys(List.of(TinkererKind.kind())));
        wanted.addAll(List.of(TinkererPayout.TOKEN, TinkererPayout.NEWER, TinkererPayout.NOT_ENCHANTED,
            TinkererPayout.WORTHLESS, TinkererPayout.TOO_MUCH, TinkererNotice.SOLD, TinkererNotice.EMPTY,
            TinkererNotice.CHANGED, TinkererNotice.BUSY, TinkererNotice.REDEEMED, TinkererNotice.PAYOUT_FAILED,
            TinkererNotice.PAYOUT_UNKNOWN, "xp-bottle.name", "xp-bottle.lore", "command.describe.tinkerer",
            ShopKind.TINKERER_TEXT + ".name", ShopKind.TINKERER_TEXT + ".lore"));
        for (TinkererFile.Reward reward : TinkererFile.Reward.values()) {
            wanted.add(TinkererPayout.PAID + reward.id());
        }
        for (String text : List.of("pick.lore", "total.name", "total.empty", "total.lore", "confirm.name",
            "confirm.lore", "confirm.empty", "cancel.name", "cancel.lore")) {
            wanted.add(TinkererKind.TEXT + text);
        }
        wanted.addAll(Menus.keys(List.of(InfoKind.kind())));
        wanted.addAll(Prompts.KEYS);
        wanted.addAll(List.of(InfoKind.GROUP_TEXT + ".name", InfoKind.GROUP_TEXT + ".lore", InfoKind.GROUP_TITLE,
            InfoKind.SEARCH_TITLE, InfoKind.QUESTION, InfoKind.BLANK, "gui.info.search.lore", "gui.info.empty.name",
            "gui.info.empty.lore", ShopKind.INFO_TEXT + ".name", ShopKind.INFO_TEXT + ".lore"));
        wanted.addAll(HeldText.KEYS);
        wanted.addAll(InfoKind.TEXTS);
        for (HeldMark mark : HeldMark.values()) {
            wanted.add(mark.key());
        }
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        types.triggers().ids().forEach(id -> wanted.add("info.trigger." + id));
        YamlConfiguration groups = new YamlConfiguration();
        groups.loadFromString(String.join("\n", Files.readAllLines(Path.of("src/main/resources/groups.yml"))));
        groups.getConfigurationSection("groups").getKeys(false).forEach(id -> wanted.add("group." + id + ".name"));
        wanted.addAll(Menus.keys(List.of(BlacksmithKind.kind())));
        wanted.addAll(BlacksmithKind.TEXTS);
        wanted.addAll(List.of(BlacksmithNotice.BOOK, BlacksmithNotice.ITEM,
            BlacksmithNotice.BOOK + BlacksmithNotice.FREE, BlacksmithNotice.ITEM + BlacksmithNotice.FREE,
            BlacksmithNotice.MOVED, BlacksmithNotice.CHANGED,
            BlacksmithNotice.SELECT, BlacksmithNotice.BUSY, BlacksmithNotice.DENIED, BlacksmithNotice.CANCELLED,
            BlacksmithPlan.NOT_UPGRADE, BlacksmithPlan.STACKED, BlacksmithPlan.TOKEN,
            BlacksmithPlan.NOT_A_PAIR, BlacksmithPlan.DIFFERENT_BOOKS, BlacksmithPlan.UNKNOWN, BlacksmithPlan.HIGHEST,
            BlacksmithPlan.UNREADABLE, BlacksmithPlan.NOTHING, "gui.shop.blacksmith.name", "gui.shop.blacksmith.lore",
            "command.describe.blacksmith"));
        YamlConfiguration categories = new YamlConfiguration();
        categories.loadFromString(String.join("\n", Files.readAllLines(Path.of("src/main/resources/categories.yml"))));
        categories.getConfigurationSection("categories").getKeys(false)
            .forEach(id -> wanted.add("category." + id + ".name"));
        for (TimeLeft.Unit unit : TimeLeft.Unit.values()) {
            wanted.add(KitGate.COOLDOWN + unit.key());
        }
        wanted.addAll(List.of(KitGate.GONE, KitGate.CHANGED, KitGate.NO_PERMISSION, KitGate.UNAVAILABLE,
            KitNotices.CLAIMED, KitNotices.RECEIVED, KitNotices.DISABLED, KitNotices.REVERTED, KitNotices.CAPACITY,
            KitNotices.BROKEN, KitNotices.DEAD));
        wanted.addAll(KitDesk.KEYS);
        wanted.add("command.describe.kits");
        wanted.add(GlintworkCommand.KITS_PLAYERS_ONLY);
        wanted.addAll(Menus.keys(List.of(KitsKind.kind(), KitPreviewKind.kind())));
        wanted.addAll(KitsKind.TEXTS);
        wanted.addAll(KitButton.keys());
        wanted.addAll(KitPreviewKind.TEXTS);
        wanted.add("gui.kit-preview.claim.lore");
        wanted.addAll(Menus.keys(List.of(DefinitionsKind.kind(), DefinitionFileKind.kind(),
            DefinitionEditKind.kind())));
        wanted.addAll(DefinitionsKind.texts());
        wanted.addAll(DefinitionFileKind.texts());
        wanted.addAll(DefinitionEditKind.texts());
        wanted.addAll(DefinitionEditMenu.texts());
        wanted.add(GlintworkCommand.DEFINITIONS_PLAYERS_ONLY);

        assertThat(wanted).hasSizeGreaterThan(130).allSatisfy(key -> assertThat(english).contains(key));
    }

    @Test
    void theTwelveFinalizeMessagesExistAndTheConfirmLineNamesTheCodeAndTheSeconds() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        List<String> keys = List.of("warning-1", "warning-2", "warning-3", "confirm", "done", "already", "standby",
            "no-code", "wrong-code", "expired", "sender", "failed");

        assertThat(keys).hasSize(12).allSatisfy(key ->
            assertThat(english.get("command.import.finalize." + key)).as(key).asString().isNotBlank());
        assertThat(english.keySet().stream().filter(key -> key.startsWith("command.import.finalize.")))
            .hasSize(12);
        assertThat(english.get("command.import.finalize.confirm")).asString()
            .contains("/glintwork import finalize <code>", "<seconds>");
        assertThat(english.get("command.import.finalize.warning-3")).asString().contains("cannot be undone");
        assertThat(english.get("command.describe.import")).asString().contains("finalize");
    }

    @Test
    void everyShopButtonTakesItsTextFromTheLangFile() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        Categories categories = Categories.read(StrictYaml.parse(
            Files.readString(Path.of("src/main/resources/categories.yml")), "categories.yml"), "categories.yml");
        List<String> texts = List.of(ShopKind.CATEGORY_TEXT + ".name", ShopKind.CATEGORY_TEXT + ".lore",
            ShopKind.CATEGORY_FAIL_SLOT_LORE, ShopKind.UNAVAILABLE_TEXT + ".name", ShopKind.UNAVAILABLE_TEXT + ".lore");

        assertThat(Menus.keys(List.of(ShopKind.kind(categories.ids()))))
            .containsExactly("gui.error", "gui.shop.title", ShopKind.CATEGORY_TEXT + ".name")
            .allSatisfy(key -> assertThat(english).containsKey(key));
        assertThat(english).containsKeys(texts.toArray(String[]::new))
            .containsKeys(ShopNotices.BOUGHT, ShopNotices.EMPTY, ShopNotices.CHANGED);
        assertThat(categories.all()).hasSize(5).allSatisfy(category -> {
            ShopButtonView view = ShopButtonView.of(category, 1);
            Set<String> offered = new TreeSet<>(view.tags().keySet());
            offered.addAll(view.named().keySet());
            assertThat(texts).allSatisfy(key ->
                assertThat(offered).as(key).containsAll(placeholders(english.get(key))));
            assertThat(view.named().values()).allSatisfy(key -> assertThat(english).containsKey(key));
        });
        assertThat(placeholders(english.get(ShopKind.CATEGORY_TEXT + ".lore")))
            .contains("cost", "currency", "success_min", "success_max", "destroy_min", "destroy_max", "level_min",
                "level_max");
    }

    @Test
    void everyItemOfTheShopTakesItsTextFromTheLangFile() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));

        assertThat(Menus.keys(List.of(ShopItemsKind.kind()))).contains("gui.shop-items.title")
            .allSatisfy(key -> assertThat(english).containsKey(key));
        for (String page : ShopKind.PAGES) {
            assertThat(english).containsKeys("gui.shop." + page + ".name", "gui.shop." + page + ".lore",
                ShopItemsKind.title(page));
        }
        assertThat(english).containsKeys(ShopNotices.ITEM_CHANGED, ShopNotices.ITEM_UNAVAILABLE,
            ShopNotices.LOST_BOOK_EMPTY);
        for (ShopItem item : ShopItem.values()) {
            ShopOffer offer = new ShopOffer(item, item == ShopItem.LOST_BOOK ? "rare" : "", item.percent(),
                new Price(true, 5, "xp_levels"));
            ShopButtonView view = ShopButtonView.of(offer, true);
            Set<String> offered = new TreeSet<>(view.tags().keySet());
            offered.addAll(view.named().keySet());
            List<String> texts = new ArrayList<>(List.of(ShopItemsKind.PRICE));
            if (item == ShopItem.LOST_BOOK) {
                texts.addAll(List.of(ShopItemsKind.UNAVAILABLE + ".name", ShopItemsKind.UNAVAILABLE + ".lore"));
            }
            if (item == ShopItem.SCRAMBLER) {
                texts.addAll(List.of(ShopKind.SCRAMBLER_TEXT + ".name", ShopKind.SCRAMBLER_TEXT + ".lore"));
            }
            assertThat(texts).allSatisfy(key -> {
                assertThat(english).containsKey(key);
                assertThat(offered).as(key).containsAll(placeholders(english.get(key)));
            });
            assertThat(english).containsKey(ShopNotices.BOUGHT_ITEM + item.id());
        }
        assertThat(placeholders(english.get(ShopItemsKind.PRICE))).contains("cost", "currency");
    }

    @Test
    void everyShopButtonSaysWhetherAClickBuysOrOpens() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        Map<String, String> lastLines = new TreeMap<>();
        lastLines.put(ShopKind.CATEGORY_TEXT + ".lore", "<green>Click to buy one book.");
        lastLines.put(ShopKind.CATEGORY_FAIL_SLOT_LORE, "<green>Click to buy one book.");
        lastLines.put(ShopKind.CATEGORY_NO_CHANCES_LORE, "<green>Click to buy one book.");
        lastLines.put(ShopKind.SCRAMBLER_TEXT + ".lore", "<green>Click to buy one scrambler.");
        lastLines.put(ShopItemsKind.PRICE, "<green>Click to buy one.");
        Stream.concat(ShopKind.PAGES.stream(), Stream.of("blacksmith", ShopKind.TINKERER, ShopKind.INFO))
            .forEach(button -> lastLines.put("gui.shop." + button + ".lore", "<yellow>Click to open."));

        assertThat(english.keySet()).filteredOn(key -> key.startsWith("gui.shop.") && key.contains(".lore")
            && !key.startsWith(ShopKind.UNAVAILABLE_TEXT + ".")).containsExactlyInAnyOrderElementsOf(
                lastLines.keySet().stream().filter(key -> !key.equals(ShopItemsKind.PRICE)).toList());
        assertThat(lastLines).allSatisfy((key, last) -> {
            assertThat(english.get(key)).as(key).isInstanceOf(List.class);
            assertThat(String.valueOf(((List<?>) english.get(key)).getLast())).as(key).isEqualTo(last);
        });
    }

    @Test
    void everyLanguageKeepsTheKeysAndPlaceholdersOfEnglish() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        assertThat(english).isNotEmpty().allSatisfy((key, value) ->
            assertThat(value).as(key).isNotNull().isNotEqualTo(""));
        try (Stream<Path> files = Files.list(LANG)) {
            for (Path file : files.filter(path -> !path.getFileName().toString().equals("en.yml")).toList()) {
                entries(file).forEach((key, value) -> {
                    assertThat(english).as(file.getFileName() + " " + key).containsKey(key);
                    assertThat(placeholders(value)).as(file.getFileName() + " " + key)
                        .isEqualTo(placeholders(english.get(key)));
                });
            }
        }
        assertThat(placeholders("<red><!italic><enchantment> <level></red> <#ff0000><bold>"))
            .containsExactly("enchantment", "level");
    }

    @Test
    void everyEnchantmentDescriptionFitsOneLineOfTheBookLore() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        List<String> descriptions = english.keySet().stream()
            .filter(key -> key.startsWith("enchant.") && key.endsWith(".description")).toList();

        assertThat(((List<?>) english.get("book.lore")).stream().map(String::valueOf).toList())
            .contains("<!italic><gray><description>");
        assertThat(descriptions).hasSizeGreaterThan(60).allSatisfy(key ->
            assertThat(String.valueOf(english.get(key)).replaceAll("<[^>]*>", "")).as(key)
                .hasSizeLessThanOrEqualTo(BOOK_LINE));
    }

    @Test
    void theLimitMessagesNameTheNumbersTheirCodeGives() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));

        assertThat(placeholders(english.get("policy.limit")))
            .containsExactlyInAnyOrder("limit", "base_limit", "item_slots", "max_limit");
        assertThat(placeholders(english.get(SlotCrystalNotice.STILL_NONE))).containsExactlyInAnyOrder("needed");
        assertThat(placeholders(english.get("command.limit.max.base"))).containsExactlyInAnyOrder("max");
        assertThat(placeholders(english.get("command.limit.newer"))).containsExactlyInAnyOrder("item", "player");
        assertThat(placeholders(english.get("book.failed-slot"))).containsExactlyInAnyOrder("free");
    }

    @Test
    void theKitMessagesNameTheKitAndTheTimeLeftTheirCodeGives() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));

        assertThat(placeholders(english.get(KitGate.COOLDOWN + "days"))).containsExactlyInAnyOrder("kit", "days",
            "hours");
        assertThat(placeholders(english.get(KitGate.COOLDOWN + "hours"))).containsExactlyInAnyOrder("kit", "hours",
            "minutes");
        assertThat(placeholders(english.get(KitGate.COOLDOWN + "minutes"))).containsExactlyInAnyOrder("kit",
            "minutes");
        assertThat(placeholders(english.get(KitGate.COOLDOWN + "seconds"))).containsExactlyInAnyOrder("kit",
            "seconds");
        assertThat(placeholders(english.get(KitNotices.CAPACITY))).containsExactlyInAnyOrder("kit", "slots");
        for (String key : List.of(KitNotices.CLAIMED, KitNotices.RECEIVED, KitNotices.REVERTED, KitNotices.BROKEN,
            KitNotices.DEAD, KitGate.NO_PERMISSION, KitGate.CHANGED)) {
            assertThat(placeholders(english.get(key))).as(key).containsExactly("kit");
        }
        for (String key : List.of(KitNotices.DISABLED, KitGate.GONE, KitGate.UNAVAILABLE)) {
            assertThat(placeholders(english.get(key))).as(key).isEmpty();
        }
    }

    @Test
    void theSectionOfTheKitNamesHoldsNoMessage() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));

        assertThat(english.keySet().stream().filter(key -> key.startsWith("kit.")))
            .isNotEmpty()
            .allSatisfy(key -> assertThat(key).matches("kit\\.[a-z][a-z0-9_]{0,63}\\.(name|description)"));
        assertThat(List.of(KitGate.GONE, KitGate.CHANGED, KitGate.NO_PERMISSION, KitGate.UNAVAILABLE,
            KitGate.COOLDOWN, KitNotices.CLAIMED, KitNotices.RECEIVED, KitNotices.DISABLED, KitNotices.REVERTED,
            KitNotices.CAPACITY, KitNotices.BROKEN, KitNotices.DEAD))
            .allSatisfy(key -> assertThat(key).startsWith("kits."));
    }

    @Test
    void theChecksOfExplainNameTheValuesTheirCodeGives() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        Attempt fired = new Attempt(0, BuiltInTriggers.INTERVAL, "nursery", 1, Attempt.Outcome.FIRED, "", List.of());
        List<Reports.Message> lines = Reports.checks(List.of(new TraceLog.Check("nursery#0#interval", fired, fired)),
            "nursery", "Steve", 0);

        assertThat(lines).extracting(Reports.Message::key)
            .containsExactly("command.explain.checks", "command.explain.check");
        assertThat(lines).allSatisfy(line ->
            assertThat(placeholders(english.get(line.key()))).as(line.key()).isEqualTo(line.tags().keySet()));
    }

    @Test
    void theRageLinesNameTheNumbersTheirCodeGives() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));

        assertThat(placeholders(english.get(BukkitRageView.BAR)))
            .isEqualTo(new RageView.Shown(Rage.ACTION_BAR, 1.2, 1, 5).tags().keySet())
            .containsExactlyInAnyOrder("multiplier", "hits", "most");
        assertThat(english).containsKey(BukkitRageView.LOST);
        assertThat(placeholders(english.get(BukkitRageView.LOST))).isEmpty();
    }

    @Test
    void everyLineThatNamesTheRatesOfABookSaysDestroyIfItFails() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));

        assertThat(List.of("book.lore", "lost-book.opened", "scroll.applied.black", "scrambler.applied",
            "blacksmith.done.book", "blacksmith.done.book-free", ShopNotices.BOUGHT, BlacksmithKind.RATES_LINE,
            ShopKind.CATEGORY_TEXT + ".lore", ShopKind.CATEGORY_FAIL_SLOT_LORE)).allSatisfy(key ->
                assertThat(String.valueOf(english.get(key))).as(key).contains("if it fails"));
    }

    @Test
    void theFailSlotLoreOfACategoryIsItsLoreWithTheWarning() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        assertThat(english).containsKeys(ShopKind.CATEGORY_TEXT + ".lore", ShopKind.CATEGORY_FAIL_SLOT_LORE);
        List<String> lore = ((List<?>) english.get(ShopKind.CATEGORY_TEXT + ".lore")).stream()
            .map(String::valueOf).toList();
        List<String> warned = ((List<?>) english.get(ShopKind.CATEGORY_FAIL_SLOT_LORE)).stream()
            .map(String::valueOf).toList();

        assertThat(warned).containsSubsequence(lore).hasSize(lore.size() + 4)
            .anySatisfy(line -> assertThat(line).contains("unless it raises a level"));
    }

    @Test
    void theWhiteScrollTextsNameTheEnchantmentOfARaise() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        String lore = String.join(" ", ((List<?>) english.get("scroll.white.lore")).stream()
            .map(line -> String.valueOf(line).replaceAll("<[^>]*>", "")).toList());

        assertThat(lore).contains("take an enchantment off it");
        assertThat(String.valueOf(english.get(ScrollNotice.APPLIED + "white"))).contains("take an enchantment off it");
        assertThat(placeholders(english.get("book.protected-enchant"))).containsExactly("enchantment");
    }

    private Messages messages(String fallback, boolean perPlayer) {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        return Messages.load(folder, () -> LanguageFileTest.class.getResourceAsStream("/lang/en.yml"), logger,
            fallback, perPlayer);
    }

    @Test
    void aLanguageFileWithAMissingKeyFallsBackToEnglish() throws Exception {
        Files.createDirectories(folder.resolve("lang"));
        Files.writeString(folder.resolve("lang/de.yml"), "book:\n  failed: \"<red>Das Buch ist verbraucht.\"\n");
        Messages messages = messages("en", true);
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

        assertThat(plain.serialize(messages.render(Locale.GERMAN, "book.failed")))
            .isEqualTo("Das Buch ist verbraucht.");
        assertThat(plain.serialize(messages.render(Locale.GERMAN, "book.destroyed")))
            .isEqualTo("The book destroyed the item.");
        assertThat(plain.serialize(messages.render(Locale.FRENCH, "book.failed")))
            .isEqualTo("The book failed and is used up.");
        assertThat(plain.serialize(messages.render((Locale) null, "book.failed")))
            .isEqualTo("The book failed and is used up.");
    }

    @Test
    void theDefaultLanguageAndThePerPlayerSwitchAreFollowed() throws Exception {
        Files.createDirectories(folder.resolve("lang"));
        Files.writeString(folder.resolve("lang/de.yml"), "book:\n  failed: \"Verbraucht.\"\n");
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

        Messages german = messages("de", false);

        assertThat(plain.serialize(german.render((Locale) null, "book.failed"))).isEqualTo("Verbraucht.");
        assertThat(plain.serialize(german.render(Locale.ENGLISH, "book.failed"))).isEqualTo("Verbraucht.");
        assertThat(plain.serialize(german.render((Locale) null, "book.destroyed")))
            .isEqualTo("The book destroyed the item.");
    }

    @Test
    void anEnglishFileFromAnOlderVersionGainsTheNewKeysAndKeepsItsOwnText() throws Exception {
        Files.createDirectories(folder.resolve("lang"));
        Files.writeString(folder.resolve("lang/en.yml"), "book:\n  failed: \"<red>Mine.\"\n");
        Messages messages = messages("en", true);

        List<String> added = messages.addMissingKeys();

        assertThat(added).contains("book.destroyed", "policy.conflict").doesNotContain("book.failed");
        Map<String, Object> written = entries(folder.resolve("lang/en.yml"));
        assertThat(written).containsEntry("book.failed", "<red>Mine.")
            .containsKeys("book.destroyed", "enchant.viper.description");
        assertThat(messages.addMissingKeys()).isEmpty();
    }

    @Test
    void aNameThatHoldsATagIsShownAsText() {
        Messages messages = messages("en", true);
        String name = "<click:run_command:'/op me'><red>Steve</click>";

        Component rendered = messages.render((Locale) null, "command.no-item", Placeholder.unparsed("player", name));

        assertThat(PlainTextComponentSerializer.plainText().serialize(rendered)).isEqualTo(name + " holds no item.");
        assertThat(clicks(rendered)).isEmpty();
    }

    private static List<ClickEvent> clicks(Component component) {
        List<ClickEvent> clicks = new ArrayList<>();
        if (component.clickEvent() != null) {
            clicks.add(component.clickEvent());
        }
        component.children().forEach(child -> clicks.addAll(clicks(child)));
        return clicks;
    }

    @Test
    void noPlaceholderInTheCodeIsParsedAsMarkup() throws Exception {
        List<String> parsed = new ArrayList<>();
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            for (Path source : sources.filter(path -> path.toString().endsWith(".java")).toList()) {
                if (Files.readString(source).contains("Placeholder.parsed(")) {
                    parsed.add(source.getFileName().toString());
                }
            }
        }

        assertThat(parsed).isEmpty();
    }

    @Test
    void everyAnswerOfTheKitCommandsNamesOnlyWhatItIsGiven() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        Set<String> always = Set.of("kit", "player");

        assertThat(KitDesk.KEYS).hasSizeGreaterThan(15).allSatisfy(key -> {
            Set<String> allowed = new TreeSet<>(always);
            if (key.equals("command.kits.capacity")) {
                allowed.add("slots");
            } else if (key.equals("command.kits.needs-review")) {
                allowed.add("reference");
            } else if (key.startsWith("command.kits.claim.cooldown.")) {
                allowed.addAll(TimeLeft.of(1).tags().keySet());
            }
            assertThat(english).containsKey(key);
            assertThat(allowed).as(key).containsAll(placeholders(english.get(key)));
        });
        assertThat(english.keySet().stream().filter(key -> key.startsWith("command.kits.")))
            .containsExactlyInAnyOrderElementsOf(Stream.concat(KitDesk.KEYS.stream(),
                Stream.of(GlintworkCommand.KITS_PLAYERS_ONLY, GlintworkCommand.KITS_MENU_DENIED)).toList());
        assertThat(placeholders(english.get("command.kits.capacity"))).contains("slots", "player", "kit");
        assertThat(placeholders(english.get("command.kits.claim.cooldown.days"))).contains("days", "hours");
        assertThat(placeholders(english.get("command.kits.needs-review"))).contains("reference");
        assertThat(english.get("command.describe.kits")).asString().contains("give", "claim", "reset");
    }

    @Test
    void theLinesOfTheKitMenuNameOnlyWhatTheMenuGivesThem() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        Set<String> time = TimeLeft.of(1).tags().keySet();

        assertThat(KitButton.keys()).hasSize(8).allSatisfy(key -> {
            assertThat(english).containsKey(key);
            assertThat(time).as(key).containsAll(placeholders(english.get(key)));
        });
        assertThat(placeholders(english.get("gui.kits.kit.cooldown.days"))).containsExactlyInAnyOrder("days",
            "hours");
        assertThat(placeholders(english.get("gui.kits.kit.name"))).containsExactly("kit");
        assertThat(placeholders(english.get("gui.kits.kit.description"))).containsExactly("line");
        assertThat(placeholders(english.get(KitPreviewKind.TITLE))).containsExactly("kit");
        assertThat(placeholders(english.get(KitPreviewKind.ENCHANTMENT)))
            .containsExactlyInAnyOrder("enchantment", "level");
        assertThat(placeholders(english.get(KitPreviewKind.ENCHANTMENT_RANGE)))
            .containsExactlyInAnyOrder("enchantment", "min", "max");
        assertThat(placeholders(english.get(KitPreviewKind.ENCHANTMENT_MAYBE)))
            .containsExactlyInAnyOrder("enchantment", "max");
        assertThat(placeholders(english.get(KitPreviewKind.AMOUNT))).containsExactly("amount");
        assertThat(placeholders(english.get("gui.kit-preview.claim.name"))).containsExactly("kit");
        assertThat(english.get("command.describe.kits")).asString().startsWith("Opens the kit menu.");
    }

    /**
     * Renders every text of the held item from a language file in which each of its keys reads as the key followed
     * by every placeholder any of them names, and gives for each key the placeholders that were filled in. A line
     * that holds text but no key of {@code keys} comes from a key that is not listed, and is given as its own text
     * with no placeholder.
     */
    private Map<String, Set<String>> heldPlaceholders(Map<String, Object> english, List<String> keys)
        throws Exception {
        Set<String> candidates = new TreeSet<>();
        keys.forEach(key -> candidates.addAll(placeholders(english.get(key))));
        YamlConfiguration probe = new YamlConfiguration();
        probe.loadFromString(Files.readString(LANG.resolve("en.yml")));
        for (String key : keys) {
            StringBuilder text = new StringBuilder(key);
            candidates.forEach(tag -> text.append('~').append(tag).append("=<").append(tag).append('>'));
            probe.set(key, text.toString());
        }
        byte[] file = probe.saveToString().getBytes(StandardCharsets.UTF_8);
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        Files.createDirectories(folder.resolve("probe"));
        Messages messages = Messages.load(folder.resolve("probe"), () -> new ByteArrayInputStream(file), logger, "en",
            true);
        HeldText text = new HeldText(messages, new InfoText(messages));
        EnchantmentDefinition viper = new EnchantmentDefinition("viper", true, 3, Set.of("sword"), Set.of(),
            Set.of(), Set.of(), List.of(), List.of(), null);
        List<HeldEntry> entries = new ArrayList<>();
        for (HeldMark mark : HeldMark.values()) {
            boolean held = mark.part() == HeldPart.ON_ITEM;
            String other = mark == HeldMark.STUCK_CONFLICT || mark == HeldMark.CONFLICT ? "wither" : null;
            entries.add(new HeldEntry(mark == HeldMark.UNKNOWN ? "gone" : "viper",
                mark == HeldMark.UNKNOWN ? null : viper, mark, held ? 2 : 0, other));
        }
        HeldPlan full = new HeldPlan(HeldPlan.Status.READY,
            new SlotLimit(8, SlotLimit.BASE_KEY, 2, 10, SlotLimit.MAXIMUM_KEY), 10, 1, entries);
        List<Component> rendered = new ArrayList<>(List.of(text.title(null, full)));
        for (HeldPlan.Status status : HeldPlan.Status.values()) {
            HeldPlan plan = status == HeldPlan.Status.READY ? full : new HeldPlan(status, null, 0, 0, List.of());
            rendered.add(text.title(null, plan));
            rendered.addAll(text.held(null, plan, true, true, false));
            rendered.addAll(text.held(null, plan, true, true, true));
        }
        for (HeldPart part : HeldPart.values()) {
            rendered.addAll(text.part(null, full, part, null));
            rendered.addAll(text.part(null, full, part, part));
        }
        for (HeldEntry entry : entries) {
            rendered.add(text.name(null, entry, null));
            rendered.addAll(text.lore(null, entry, null));
            rendered.addAll(text.chat(null, entry, null));
        }
        Map<String, Set<String>> given = new TreeMap<>();
        for (Component line : rendered) {
            String plain = PlainTextComponentSerializer.plainText().serialize(line);
            String[] parts = plain.split("~");
            if (parts.length < 2) {
                if (!plain.isBlank()) {
                    given.computeIfAbsent(plain, key -> new TreeSet<>());
                }
                continue;
            }
            Set<String> filled = given.computeIfAbsent(parts[0], key -> new TreeSet<>());
            for (int index = 1; index < parts.length; index++) {
                String tag = parts[index].substring(0, parts[index].indexOf('='));
                if (!parts[index].endsWith("=<" + tag + ">")) {
                    filled.add(tag);
                }
            }
        }
        return given;
    }

    @Test
    void theLinesOfTheHeldItemNameOnlyWhatTheirCodeGives() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        List<String> keys = new ArrayList<>(HeldText.KEYS);
        for (HeldMark mark : HeldMark.values()) {
            keys.add(mark.key());
        }

        Map<String, Set<String>> given = heldPlaceholders(english, keys);

        assertThat(given.keySet()).containsExactlyInAnyOrderElementsOf(keys);
        assertThat(keys).hasSizeGreaterThan(30).allSatisfy(key ->
            assertThat(given.get(key)).as(key).isEqualTo(placeholders(english.get(key))));
        assertThat(placeholders(english.get("gui.info.held-title"))).containsExactlyInAnyOrder("used", "limit");
        assertThat(placeholders(english.get("gui.info.held.places"))).containsExactlyInAnyOrder("used", "limit",
            "free");
        assertThat(placeholders(english.get("gui.info.held.numbers"))).containsExactlyInAnyOrder("base", "slots",
            "max");
        assertThat(placeholders(english.get(HeldMark.STUCK_CONFLICT.key()))).containsExactlyInAnyOrder("level",
            "max", "other");
        assertThat(placeholders(english.get(HeldMark.CONFLICT.key()))).containsExactly("other");
        assertThat(placeholders(english.get("gui.info.held.entry.on-item"))).containsExactlyInAnyOrder("name",
            "level");
        assertThat(english.get("book.creative")).asString().contains("creative mode");
    }

    @Test
    void theButtonsOfTheHeldItemNameOnlyTheCountsTheMenuGivesThem() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));
        Set<String> counts = Set.of("count", "raise", "ready");
        List<String> keys = new ArrayList<>(InfoKind.TEXTS);
        for (HeldPart part : HeldPart.values()) {
            keys.add("gui.info." + part.id() + ".name");
        }

        assertThat(Menus.keys(List.of(InfoKind.kind()))).contains("gui.info.held.name", "gui.info.on-item.name",
            "gui.info.fits.name", "gui.info.conflicts.name", "gui.info.no-fit.name");
        assertThat(keys).hasSize(8).allSatisfy(key -> {
            assertThat(english).containsKey(key);
            assertThat(counts).as(key).containsAll(placeholders(english.get(key)));
        });
        for (HeldPart part : HeldPart.values()) {
            assertThat(placeholders(english.get("gui.info." + part.id() + ".name"))).containsExactly("count");
        }
        assertThat(placeholders(english.get("gui.info.on-item.lore"))).containsExactly("raise");
        assertThat(placeholders(english.get("gui.info.fits.lore"))).containsExactly("ready");
        assertThat(placeholders(english.get("gui.info.held.name"))).isEmpty();
        assertThat(english).doesNotContainKey("gui.info.held.lore");
    }

    @Test
    void theInfoCommandAndTheShopButtonNameTheItemInTheHand() throws Exception {
        Map<String, Object> english = entries(LANG.resolve("en.yml"));

        assertThat(english.get("command.describe.info")).isEqualTo("Opens the enchantment info, on the item in your "
            + "hand when it has a list, or shows one enchantment in chat.");
        assertThat(english.get("gui.shop.info.lore")).isEqualTo(List.of("What goes on the item in your",
            "hand, and every enchantment with", "its levels and chances.", "", "<yellow>Click to open."));
    }
}
