package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.item.SlotLimit;
import so.alaz.taffy.platform.Messages;

class HeldTextTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final EnchantmentDefinition VIPER =
        InfoFixtures.definition("viper", true, 3, Set.of("sword"), Set.of("common"), Set.of(), List.of());
    private static final EnchantmentDefinition VENOM =
        InfoFixtures.definition("venom", true, 5, Set.of("bow"), Set.of(), Set.of(), List.of());
    private static final EnchantmentDefinition OFF =
        InfoFixtures.definition("off", false, 3, Set.of("sword"), Set.of(), Set.of(), List.of());
    /** Base 8, slot value 2 and maximum 10: a limit of ten places. */
    private static final SlotLimit SLOTS = new SlotLimit(8, SlotLimit.BASE_KEY, 2, 10, SlotLimit.MAXIMUM_KEY);

    @TempDir
    Path folder;

    private HeldText held;
    private InfoText info;

    @BeforeEach
    void setUp() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        Messages messages = Messages.load(folder, () -> HeldTextTest.class.getResourceAsStream("/lang/en.yml"),
            logger, "en", true);
        info = new InfoText(messages);
        held = new HeldText(messages, info);
    }

    private static List<String> plain(List<Component> lines) {
        return lines.stream().map(PLAIN::serialize).toList();
    }

    private static String joined(List<Component> lines) {
        return String.join(" ", plain(lines));
    }

    /** The color the first part of {@code line} that starts with {@code content} shows in, from it or its parents. */
    private static TextColor color(Component line, String content) {
        return colored(line, content, null);
    }

    /** The colors the parts of {@code line} that hold text show in, from themselves or their parents. */
    private static List<TextColor> colors(Component line) {
        List<TextColor> colors = new ArrayList<>();
        collect(line, null, colors);
        return colors;
    }

    private static void collect(Component line, TextColor inherited, List<TextColor> colors) {
        TextColor own = line.color() == null ? inherited : line.color();
        if (line instanceof TextComponent text && !text.content().isEmpty()) {
            colors.add(own);
        }
        line.children().forEach(child -> collect(child, own, colors));
    }

    private static TextColor colored(Component line, String content, TextColor inherited) {
        TextColor own = line.color() == null ? inherited : line.color();
        if (line instanceof TextComponent text && text.content().startsWith(content)) {
            return own;
        }
        for (Component child : line.children()) {
            TextColor found = colored(child, content, own);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static InfoDetail detail(String id, int maxLevel) throws Exception {
        return new InfoDetail(id, maxLevel, List.of("sword"), List.copyOf(InfoFixtures.categories().all()),
            List.of("wither"), List.of(new InfoDetail.Chance("melee_hit", List.of(10.0, 12.5, 15.0))), false);
    }

    private static HeldPlan plan(int used, int vanilla, SlotLimit slots, List<HeldEntry> entries) {
        return new HeldPlan(HeldPlan.Status.READY, slots, used, vanilla, entries);
    }

    /**
     * An item that uses three places of {@link #SLOTS}, one of them by a vanilla enchantment, and holds viper to
     * raise, with two enchantments to go on and one in conflict.
     */
    private static HeldPlan ready() {
        return plan(3, 1, SLOTS, List.of(new HeldEntry("viper", VIPER, HeldMark.RAISE, 1, null),
            new HeldEntry("glow", null, HeldMark.READY, 0, null), new HeldEntry("rekt", null, HeldMark.READY, 0, null),
            new HeldEntry("wither", null, HeldMark.CONFLICT, 0, "viper")));
    }

    @Test
    void eachMarkHasItsLineInEnglishCutAtTheWidthOfTheDetails() {
        Map<HeldMark, HeldEntry> entries = new EnumMap<>(HeldMark.class);
        entries.put(HeldMark.RAISE, new HeldEntry("viper", VIPER, HeldMark.RAISE, 1, null));
        entries.put(HeldMark.STUCK_CONFLICT, new HeldEntry("viper", VIPER, HeldMark.STUCK_CONFLICT, 1, "wither"));
        entries.put(HeldMark.STUCK_ITEM, new HeldEntry("venom", VENOM, HeldMark.STUCK_ITEM, 1, null));
        entries.put(HeldMark.STUCK_PERMISSION, new HeldEntry("viper", VIPER, HeldMark.STUCK_PERMISSION, 2, null));
        entries.put(HeldMark.NO_RAISE, new HeldEntry("viper", VIPER, HeldMark.NO_RAISE, 1, null));
        entries.put(HeldMark.HIGHEST, new HeldEntry("viper", VIPER, HeldMark.HIGHEST, 3, null));
        entries.put(HeldMark.DISABLED, new HeldEntry("off", OFF, HeldMark.DISABLED, 1, null));
        entries.put(HeldMark.UNKNOWN, new HeldEntry("gone", null, HeldMark.UNKNOWN, 2, null));
        entries.put(HeldMark.READY, new HeldEntry("viper", VIPER, HeldMark.READY, 0, null));
        entries.put(HeldMark.FULL, new HeldEntry("viper", VIPER, HeldMark.FULL, 0, null));
        entries.put(HeldMark.DENIED, new HeldEntry("viper", VIPER, HeldMark.DENIED, 0, null));
        entries.put(HeldMark.CONFLICT, new HeldEntry("viper", VIPER, HeldMark.CONFLICT, 0, "wither"));
        entries.put(HeldMark.NO_FIT, new HeldEntry("venom", VENOM, HeldMark.NO_FIT, 0, null));
        Map<HeldMark, String> english = new EnumMap<>(HeldMark.class);
        english.put(HeldMark.RAISE, "Level 1 of 3. A higher book or the blacksmith raises it.");
        english.put(HeldMark.STUCK_CONFLICT, "Level 1 of 3. It cannot rise while Wither is on the item.");
        english.put(HeldMark.STUCK_ITEM, "Level 1. It does not fit this item, so it cannot rise.");
        english.put(HeldMark.STUCK_PERMISSION, "Level 2 of 3. You may not raise it.");
        english.put(HeldMark.NO_RAISE, "Level 1 of 3. Levels are not raised on this server.");
        english.put(HeldMark.HIGHEST, "Level 3. It goes no higher.");
        english.put(HeldMark.DISABLED, "Level 1, switched off. It does nothing and takes a place.");
        english.put(HeldMark.UNKNOWN, "Level 2. No file has it, so it does nothing, and it takes a place.");
        english.put(HeldMark.READY, "Can go on this item.");
        english.put(HeldMark.FULL, "Fits, but the item has no free place.");
        english.put(HeldMark.DENIED, "Fits, but you may not put it on.");
        english.put(HeldMark.CONFLICT, "Cannot share this item with Wither.");
        english.put(HeldMark.NO_FIT, "Does not go on this item.");
        Map<HeldMark, TextColor> colors = new EnumMap<>(HeldMark.class);
        for (HeldMark mark : List.of(HeldMark.RAISE, HeldMark.READY)) {
            colors.put(mark, NamedTextColor.GREEN);
        }
        for (HeldMark mark : List.of(HeldMark.STUCK_CONFLICT, HeldMark.STUCK_ITEM, HeldMark.STUCK_PERMISSION,
            HeldMark.DENIED, HeldMark.CONFLICT)) {
            colors.put(mark, NamedTextColor.RED);
        }
        for (HeldMark mark : List.of(HeldMark.NO_RAISE, HeldMark.HIGHEST, HeldMark.DISABLED, HeldMark.UNKNOWN,
            HeldMark.NO_FIT)) {
            colors.put(mark, NamedTextColor.GRAY);
        }
        colors.put(HeldMark.FULL, NamedTextColor.YELLOW);

        assertThat(entries).hasSize(HeldMark.values().length);
        entries.forEach((mark, entry) -> {
            List<Component> lore = held.lore(Locale.ENGLISH, entry, null);
            List<Component> line = lore.subList(0, lore.size() - 2);

            assertThat(joined(line)).as(mark.name()).isEqualTo(english.get(mark));
            assertThat(plain(line)).as(mark.name())
                .allSatisfy(part -> assertThat(part.length()).isLessThanOrEqualTo(InfoText.WIDTH));
            assertThat(color(line.getFirst(), PLAIN.serialize(line.getFirst()).substring(0, 3))).as(mark.name())
                .isEqualTo(colors.get(mark));
        });
        assertThat(plain(held.lore(Locale.ENGLISH, entries.get(HeldMark.RAISE), null)))
            .startsWith("Level 1 of 3. A higher book or the", "blacksmith raises it.");
        assertThat(color(held.lore(Locale.ENGLISH, entries.get(HeldMark.CONFLICT), null).get(1), "Wither"))
            .isEqualTo(NamedTextColor.RED);
    }

    @Test
    void anOnItemNameCarriesTheRomanLevelAndTheRarityColor() throws Exception {
        HeldEntry viper = new HeldEntry("viper", VIPER, HeldMark.RAISE, 2, null);

        Component name = held.name(Locale.ENGLISH, viper, detail("viper", 3));

        assertThat(PLAIN.serialize(name)).isEqualTo("Viper II");
        assertThat(color(name, "Viper")).isEqualTo(NamedTextColor.AQUA);
        assertThat(colors(name)).as("the name and its level").isNotEmpty().containsOnly(NamedTextColor.AQUA);
        assertThat(name.decoration(TextDecoration.ITALIC)).isEqualTo(TextDecoration.State.FALSE);
        assertThat(PLAIN.serialize(held.name(Locale.ENGLISH, new HeldEntry("viper", VIPER, HeldMark.HIGHEST, 14,
            null), detail("viper", 3)))).isEqualTo("Viper XIV");
        assertThat(PLAIN.serialize(held.name(Locale.ENGLISH, viper, null))).isEqualTo("Viper II");
        Component fits = held.name(Locale.ENGLISH, new HeldEntry("viper", VIPER, HeldMark.FULL, 0, null),
            detail("viper", 3));
        assertThat(PLAIN.serialize(fits)).isEqualTo("Viper");
        assertThat(color(fits, "Viper")).isEqualTo(NamedTextColor.AQUA);
        assertThat(fits.decoration(TextDecoration.ITALIC)).isEqualTo(TextDecoration.State.FALSE);
        assertThat(PLAIN.serialize(held.name(Locale.ENGLISH, new HeldEntry("viper", VIPER, HeldMark.READY, 0, null),
            null))).isEqualTo("Viper");
    }

    @Test
    void anOwnerTextAroundTheNameShowsInTheRarityColorUnlessItSetsItsOwn() throws Exception {
        String english;
        try (var in = HeldTextTest.class.getResourceAsStream("/lang/en.yml")) {
            english = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        byte[] owner = english.replace("on-item: \"<name> <level>\"", "on-item: \"<level> <name> <gray>held\"")
            .replace("fits: \"<name>\"", "fits: \"<name> fits\"").getBytes(StandardCharsets.UTF_8);
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        Path files = Files.createDirectories(folder.resolve("owner"));
        Messages messages = Messages.load(files, () -> new ByteArrayInputStream(owner), logger, "en", true);
        HeldText text = new HeldText(messages, new InfoText(messages));

        Component fits = text.name(Locale.ENGLISH, new HeldEntry("viper", VIPER, HeldMark.READY, 0, null),
            detail("viper", 3));
        Component onItem = text.name(Locale.ENGLISH, new HeldEntry("viper", VIPER, HeldMark.RAISE, 2, null),
            detail("viper", 3));

        assertThat(PLAIN.serialize(fits)).isEqualTo("Viper fits");
        assertThat(colors(fits)).isNotEmpty().containsOnly(NamedTextColor.AQUA);
        assertThat(PLAIN.serialize(onItem)).isEqualTo("II Viper held");
        assertThat(color(onItem, "II")).isEqualTo(NamedTextColor.AQUA);
        assertThat(color(onItem, "Viper")).isEqualTo(NamedTextColor.AQUA);
        assertThat(color(onItem, "held")).isEqualTo(NamedTextColor.GRAY);
    }

    @Test
    void anInactiveOneIsGray() throws Exception {
        Component off = held.name(Locale.ENGLISH, new HeldEntry("off", OFF, HeldMark.DISABLED, 1, null),
            detail("off", 3));
        Component conflict = held.name(Locale.ENGLISH, new HeldEntry("wither", null, HeldMark.CONFLICT, 0, "viper"),
            detail("wither", 3));
        Component misfit = held.name(Locale.ENGLISH, new HeldEntry("venom", VENOM, HeldMark.NO_FIT, 0, null),
            detail("venom", 5));

        assertThat(PLAIN.serialize(off)).isEqualTo("Off I");
        assertThat(color(off, "Off")).isEqualTo(NamedTextColor.GRAY);
        assertThat(off.decoration(TextDecoration.ITALIC)).isEqualTo(TextDecoration.State.FALSE);
        assertThat(PLAIN.serialize(conflict)).isEqualTo("Wither");
        assertThat(color(conflict, "Wither")).isEqualTo(NamedTextColor.RED);
        assertThat(conflict.decoration(TextDecoration.ITALIC)).isEqualTo(TextDecoration.State.FALSE);
        assertThat(PLAIN.serialize(misfit)).isEqualTo("Venom");
        assertThat(color(misfit, "Venom")).isEqualTo(NamedTextColor.GRAY);
        assertThat(misfit.decoration(TextDecoration.ITALIC)).isEqualTo(TextDecoration.State.FALSE);
    }

    @Test
    void anUnknownIdIsNamedInTitleCase() {
        Component name = held.name(Locale.ENGLISH, new HeldEntry("frost_bite", null, HeldMark.UNKNOWN, 2, null),
            null);

        assertThat(PLAIN.serialize(name)).isEqualTo("Frost Bite II");
        assertThat(color(name, "Frost")).isEqualTo(NamedTextColor.GRAY);
        assertThat(name.decoration(TextDecoration.ITALIC)).isEqualTo(TextDecoration.State.FALSE);
    }

    @Test
    void otherIsTheNameOfTheEnchantmentInTheWay() {
        List<Component> stuck = held.lore(Locale.ENGLISH, new HeldEntry("viper", VIPER, HeldMark.STUCK_CONFLICT, 1,
            "lifesteal"), null);
        List<Component> conflict = held.lore(Locale.ENGLISH, new HeldEntry("wither", null, HeldMark.CONFLICT, 0,
            "frost_bite"), null);

        assertThat(joined(stuck.subList(0, stuck.size() - 2)))
            .isEqualTo("Level 1 of 3. It cannot rise while LifeSteal is on the item.");
        assertThat(joined(conflict.subList(0, conflict.size() - 2)))
            .isEqualTo("Cannot share this item with Frost Bite.");
    }

    @Test
    void theLoreIsTheLineTheDetailsAndTheHint() throws Exception {
        InfoDetail detail = detail("viper", 3);

        List<Component> lore = held.lore(Locale.ENGLISH, new HeldEntry("viper", VIPER, HeldMark.RAISE, 1, null),
            detail);

        List<String> expected = new ArrayList<>(List.of("Level 1 of 3. A higher book or the", "blacksmith raises it.",
            ""));
        expected.addAll(plain(info.lines(Locale.ENGLISH, detail, InfoText.WIDTH)));
        expected.addAll(List.of("", "Click for this in chat."));
        assertThat(plain(lore)).isEqualTo(expected);
        assertThat(plain(lore)).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(InfoText.WIDTH));
        assertThat(color(lore.getLast(), "Click")).isEqualTo(NamedTextColor.YELLOW);
    }

    @Test
    void anUnknownIdHasNoDetails() {
        List<Component> lore = held.lore(Locale.ENGLISH, new HeldEntry("gone", null, HeldMark.UNKNOWN, 2, null), null);

        assertThat(plain(lore)).containsExactly("Level 2. No file has it, so it", "does nothing, and it takes a",
            "place.", "", "Click for this in chat.");
    }

    @Test
    void theHeldLinesNameThePlacesTheNumbersAndTheCounts() {
        assertThat(plain(held.held(Locale.ENGLISH, ready(), false, true, false))).containsExactly(
            "Places: 3 of 10 used, 7 free", "Base 8, item 2, at most 10", "Vanilla enchantments use 1 of", "them.",
            "Can go on now: 2", "Can rise: 1", "Click to see what goes on it.");
        HeldPlan negative = plan(2, 0, new SlotLimit(8, SlotLimit.BASE_KEY, -3, 12, "glintwork.limit.12"),
            List.of());
        assertThat(plain(held.held(null, negative, false, true, false))).containsExactly(
            "Places: 2 of 5 used, 3 free", "Base 8, item -3, at most 12", "Can go on now: 0", "Can rise: 0",
            "Click to see what goes on it.");
    }

    @Test
    void withoutNumbersTheBaseLineIsLeftOut() {
        assertThat(plain(held.held(Locale.ENGLISH, ready(), false, false, false))).containsExactly(
            "Places: 3 of 10 used, 7 free", "Vanilla enchantments use 1 of", "them.", "Can go on now: 2",
            "Can rise: 1", "Click to see what goes on it.");
        assertThat(plain(held.held(Locale.ENGLISH, new HeldPlan(HeldPlan.Status.READY, null, 0, 0, List.of()),
            false, true, false))).containsExactly("Places: 0 of 0 used, 0 free", "Can go on now: 0", "Can rise: 0",
            "Click to see what goes on it.");
    }

    @Test
    void theVanillaAndCreativeLinesShowOnlyWhenTheyApply() {
        HeldPlan noVanilla = plan(2, 0, SLOTS, List.of());

        assertThat(plain(held.held(Locale.ENGLISH, noVanilla, false, false, false))).containsExactly(
            "Places: 2 of 10 used, 8 free", "Can go on now: 0", "Can rise: 0", "Click to see what goes on it.");
        assertThat(plain(held.held(Locale.ENGLISH, noVanilla, true, false, false))).containsExactly(
            "Places: 2 of 10 used, 8 free", "Can go on now: 0", "Can rise: 0", "Books cannot be applied in",
            "creative mode.", "Click to see what goes on it.");
        assertThat(color(held.held(Locale.ENGLISH, noVanilla, true, false, false).get(3), "Books"))
            .isEqualTo(NamedTextColor.RED);
    }

    @Test
    void onTheListTheClickHintReadsAgain() {
        assertThat(plain(held.held(Locale.ENGLISH, ready(), false, false, true))).endsWith("Can rise: 1",
            "Click to read your item again.");
    }

    @Test
    void eachStatusWithoutAListHasItsReason() {
        Map<HeldPlan.Status, String> reasons = new EnumMap<>(HeldPlan.Status.class);
        reasons.put(HeldPlan.Status.EMPTY, "Hold an item in your main hand to see what goes on it.");
        reasons.put(HeldPlan.Status.TOKEN, "This is not an item to enchant. Hold the item you want to enchant.");
        reasons.put(HeldPlan.Status.NEWER, "A newer Glintwork wrote this item, so it cannot be read.");
        reasons.put(HeldPlan.Status.STACK, "This is a stack. Hold one item to see what goes on it.");
        reasons.put(HeldPlan.Status.NOTHING, "No enchantment goes on this item.");

        assertThat(reasons).hasSize(HeldPlan.Status.values().length - 1);
        reasons.forEach((status, reason) -> {
            List<Component> lines = held.held(Locale.ENGLISH, new HeldPlan(status, null, 0, 0, List.of()), true,
                true, true);

            assertThat(joined(lines)).as(status.name()).isEqualTo(reason);
            assertThat(plain(lines)).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(InfoText.WIDTH));
        });
        assertThat(color(held.held(Locale.ENGLISH, new HeldPlan(HeldPlan.Status.NEWER, null, 0, 0, List.of()), false,
            false, false).getFirst(), "newer")).isEqualTo(NamedTextColor.RED);
    }

    @Test
    void thePartLinesSayOnlyShownAndFull() {
        HeldPlan plan = ready();
        HeldPlan full = plan(10, 0, SLOTS, plan.entries());

        assertThat(plain(held.part(Locale.ENGLISH, plan, HeldPart.FITS, null)))
            .containsExactly("Click to show only these.");
        assertThat(plain(held.part(Locale.ENGLISH, plan, HeldPart.FITS, HeldPart.ON_ITEM)))
            .containsExactly("Click to show only these.");
        assertThat(plain(held.part(Locale.ENGLISH, plan, HeldPart.FITS, HeldPart.FITS)))
            .containsExactly("Shown alone. Click to show every", "part.");
        assertThat(held.part(Locale.ENGLISH, plan, HeldPart.NO_FIT, null)).isEmpty();
        assertThat(plain(held.part(Locale.ENGLISH, plan, HeldPart.NO_FIT, HeldPart.NO_FIT)))
            .containsExactly("Shown alone. Click to show every", "part.");
        assertThat(plain(held.part(Locale.ENGLISH, full, HeldPart.FITS, null)))
            .containsExactly("The item has no free place.", "Click to show only these.");
        assertThat(plain(held.part(Locale.ENGLISH, full, HeldPart.ON_ITEM, null)))
            .containsExactly("Click to show only these.");
        assertThat(held.part(Locale.ENGLISH, plan(10, 0, SLOTS, List.of()), HeldPart.FITS, null)).isEmpty();
        assertThat(plain(held.part(Locale.ENGLISH, plan(10, 0, SLOTS, List.of()), HeldPart.FITS, HeldPart.FITS)))
            .containsExactly("The item has no free place.", "Shown alone. Click to show every", "part.");
        assertThat(held.part(Locale.ENGLISH, new HeldPlan(HeldPlan.Status.NOTHING, null, 0, 0, List.of()),
            HeldPart.FITS, null)).isEmpty();
        assertThat(plain(held.part(Locale.ENGLISH, new HeldPlan(HeldPlan.Status.NOTHING, null, 0, 0, List.of()),
            HeldPart.FITS, HeldPart.FITS))).containsExactly("Shown alone. Click to show every", "part.");
        assertThat(color(held.part(Locale.ENGLISH, full, HeldPart.FITS, null).getFirst(), "The"))
            .isEqualTo(NamedTextColor.RED);
    }

    @Test
    void theTitleNamesThePlacesOrIsTheTitleWithoutAList() {
        assertThat(PLAIN.serialize(held.title(Locale.ENGLISH, ready()))).isEqualTo("Your item: 3/10 places");
        for (HeldPlan.Status status : HeldPlan.Status.values()) {
            if (status != HeldPlan.Status.READY) {
                assertThat(PLAIN.serialize(held.title(null, new HeldPlan(status, null, 0, 0, List.of()))))
                    .as(status.name()).isEqualTo("Your item");
            }
        }
    }

    @Test
    void theChatLinesAreTheHeaderTheLineAndTheDetails() throws Exception {
        InfoDetail detail = detail("viper", 3);

        List<Component> chat = held.chat(Locale.ENGLISH, new HeldEntry("viper", VIPER, HeldMark.RAISE, 1, null),
            detail);

        List<String> expected = new ArrayList<>(List.of("Viper (viper)",
            "Level 1 of 3. A higher book or the blacksmith raises it."));
        expected.addAll(plain(info.lines(Locale.ENGLISH, detail, 0)));
        assertThat(plain(chat)).isEqualTo(expected);
        assertThat(PLAIN.serialize(chat.getFirst())).isEqualTo(PLAIN.serialize(info.header(Locale.ENGLISH, detail)));
        assertThat(plain(held.chat(Locale.ENGLISH, new HeldEntry("frost_bite", null, HeldMark.UNKNOWN, 2, null),
            null))).containsExactly("Frost Bite (frost_bite)",
                "Level 2. No file has it, so it does nothing, and it takes a place.");
    }

}
