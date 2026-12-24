package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.enchanter.BlacksmithNotice;
import so.alaz.glintwork.enchanter.DustApply;
import so.alaz.glintwork.enchanter.LostBookNotice;
import so.alaz.glintwork.enchanter.MysteryDustOpen;
import so.alaz.glintwork.enchanter.ScramblerApply;
import so.alaz.glintwork.enchanter.ScrollNotice;
import so.alaz.glintwork.enchanter.ShopNotices;
import so.alaz.glintwork.enchanter.TinkererPayout;
import so.alaz.glintwork.gui.ShopKind;

/** The texts of the English language file that are shown while {@code books.chances} is off. */
class BookChancesLangTest {

    private static final Pattern TAG = Pattern.compile("<([a-z_]+)>");
    private static final Set<String> STYLES = Set.of("gray", "dark_gray", "green", "red", "white", "yellow");
    private static final Map<String, String> VARIANTS = Map.of(
        "book.lore-no-chances", "book.lore",
        LostBookNotice.OPENED_NO_CHANCES, LostBookNotice.OPENED,
        ScrollNotice.BLACK_NO_CHANCES, ScrollNotice.APPLIED + "black",
        BlacksmithNotice.BOOK + BlacksmithNotice.NO_CHANCES, BlacksmithNotice.BOOK,
        BlacksmithNotice.BOOK + BlacksmithNotice.FREE + BlacksmithNotice.NO_CHANCES,
        BlacksmithNotice.BOOK + BlacksmithNotice.FREE,
        ShopNotices.BOUGHT_NO_CHANCES, ShopNotices.BOUGHT,
        ShopKind.CATEGORY_NO_CHANCES_LORE, ShopKind.CATEGORY_TEXT + ".lore");
    private static final List<String> REFUSALS = List.of(DustApply.NO_CHANCES, MysteryDustOpen.NO_CHANCES,
        ScramblerApply.NO_CHANCES, TinkererPayout.NO_DUST);

    private static Map<String, Object> english() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(Path.of("src/main/resources/lang/en.yml")));
        Map<String, Object> entries = new TreeMap<>();
        for (String key : yaml.getKeys(true)) {
            if (!yaml.isConfigurationSection(key)) {
                entries.put(key, yaml.get(key));
            }
        }
        return entries;
    }

    private static Set<String> tags(Object value) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = TAG.matcher(String.valueOf(value));
        while (matcher.find()) {
            if (!STYLES.contains(matcher.group(1))) {
                found.add(matcher.group(1));
            }
        }
        return found;
    }

    @Test
    void eachTextWithoutChancesIsItsTextWithChancesLessThePercents() throws Exception {
        Map<String, Object> english = english();

        assertThat(VARIANTS).hasSize(7).allSatisfy((plain, full) -> {
            assertThat(english).as(plain).containsKeys(plain, full);
            String text = String.valueOf(english.get(plain));
            assertThat(text).as(plain).doesNotContain("%").doesNotContainIgnoringCase("success")
                .doesNotContainIgnoringCase("destroy").doesNotContain("fails");
            Set<String> wanted = new TreeSet<>(tags(english.get(full)));
            wanted.removeAll(Set.of("success", "destroy", "success_min", "success_max", "destroy_min",
                "destroy_max"));
            assertThat(tags(text)).as(plain).isEqualTo(wanted);
            assertThat(english.get(plain).getClass()).as(plain).isEqualTo(english.get(full).getClass());
        });
    }

    @Test
    void theBookLoreWithoutChancesKeepsTheDescriptionAndTheHint() throws Exception {
        Map<String, Object> english = english();

        assertThat(((List<?>) english.get("book.lore-no-chances")).stream().map(String::valueOf).toList())
            .containsExactly("<!italic><gray><description>",
                "<!italic><dark_gray>Pick it up and click it on an item.");
        assertThat(((List<?>) english.get(ShopKind.CATEGORY_NO_CHANCES_LORE)).stream().map(String::valueOf)
            .toList()).last().isEqualTo("<green>Click to buy one book.");
    }

    @Test
    void eachRefusalSaysThatNothingWasTakenAndNamesNoPercent() throws Exception {
        Map<String, Object> english = english();

        assertThat(REFUSALS).allSatisfy(key -> {
            assertThat(english).containsKey(key);
            String text = String.valueOf(english.get(key));
            assertThat(text).as(key).startsWith("<red>").doesNotContain("%");
            assertThat(tags(text)).as(key).isEmpty();
        });
        assertThat(REFUSALS.subList(0, 3)).allSatisfy(key ->
            assertThat(String.valueOf(english.get(key))).as(key).endsWith("Nothing was taken.")
                .startsWith("<red>Books have no success or destroy percent on this server, so ")
                .doesNotContain("always"));
        assertThat(String.valueOf(english.get(TinkererPayout.NO_DUST))).endsWith(", so it buys no book.");
    }

    @Test
    void theCommentOfTheBookTextsSaysToKeepThePercentsOutOfTheName() throws Exception {
        String comments = Files.readString(Path.of("src/main/resources/lang/en.yml")).lines()
            .map(String::strip).filter(line -> line.startsWith("#")).map(line -> line.substring(1).strip())
            .collect(java.util.stream.Collectors.joining(" "));

        assertThat(comments).contains("Keep both out of name if you ever change books.chances: the name of a book"
            + " is written once, when the book is made.");
    }

    @Test
    void theTextsWithChancesAreTheOnesOfTheLastRelease() throws Exception {
        Map<String, Object> english = english();

        assertThat(english.get("book.lore")).isEqualTo(List.of("<!italic><green><success>% success",
            "<!italic><red><destroy>% destroy if it fails", "<!italic><gray><description>",
            "<!italic><dark_gray>Pick it up and click it on an item."));
        assertThat(english.get("shop.bought")).isEqualTo("<green>You bought <enchantment> <level> for <amount>"
            + " <currency>. <gray>Success <success>%, destroy <destroy>% if it fails.");
        assertThat(english.get("scroll.applied.black")).isEqualTo("<green>Took <enchantment> <level> off the item"
            + " as a book. <gray>Success <success>%, destroy <destroy>% if it fails.");
    }
}
