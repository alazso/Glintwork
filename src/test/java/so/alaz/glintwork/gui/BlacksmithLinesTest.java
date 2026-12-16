package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.book;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.rules;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.state;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.sword;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.enchanter.BlacksmithNotice;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.ItemState;

class BlacksmithLinesTest {

    @Test
    void twoBooksShowTheRaiseTheRatesAndThePrice() {
        BlacksmithPlan plan =
            BlacksmithPlan.of(book(new Book("viper", 1, 80, 10)), book(new Book("viper", 1, 60, 20)), rules(10));

        List<BlacksmithLines.Line> lines = BlacksmithLines.of(plan);

        assertThat(lines).extracting(BlacksmithLines.Line::key).containsExactly(BlacksmithKind.RAISE_LINE,
            BlacksmithKind.RATES_LINE, BlacksmithKind.TOTAL_LINE);
        assertThat(lines.get(0).tags()).containsEntry("from", "I").containsEntry("to", "II")
            .containsEntry("cost", "3").containsEntry("enchantment", "viper");
        assertThat(lines.get(0).named()).containsEntry("enchantment", "enchant.viper.name")
            .containsEntry("currency", "exchange.currency.money");
        assertThat(lines.get(1).tags()).containsEntry("success", "60").containsEntry("destroy", "20");
        assertThat(lines.get(2).tags()).containsEntry("amount", "3");
        assertThat(lines.get(2).reason()).isNull();
    }

    @Test
    void twoItemsShowEachChangeAndEachEnchantmentLeftOutWithItsReason() {
        BlacksmithPlan plan = BlacksmithPlan.of(sword(state("wither", 1)), sword(state("viper", 2, "rekt", 1)),
            rules(10));

        List<BlacksmithLines.Line> lines = BlacksmithLines.of(plan);

        assertThat(lines).extracting(BlacksmithLines.Line::key).containsExactly(BlacksmithKind.ADD_LINE,
            BlacksmithKind.REFUSED_LINE, BlacksmithKind.TOTAL_LINE);
        assertThat(lines.get(0).tags()).containsEntry("level", "I").containsEntry("cost", "10");
        assertThat(lines.get(1).tags()).containsEntry("enchantment", "viper").containsEntry("level", "II");
        assertThat(lines.get(1).reason()).satisfies(reason -> {
            assertThat(reason.key()).isEqualTo("policy.conflict");
            assertThat(reason.named()).containsEntry("enchantment", "enchant.viper.name")
                .containsEntry("other", "enchant.wither.name");
        });
    }

    @Test
    void aRefusedPlanShowsItsReasonFirstAndNoPrice() {
        BlacksmithPlan plan = BlacksmithPlan.of(sword(state("viper", 1)), sword(state("wither", 1)), rules(10));

        List<BlacksmithLines.Line> lines = BlacksmithLines.of(plan);

        assertThat(lines).extracting(BlacksmithLines.Line::key).containsExactly(BlacksmithPlan.NOTHING,
            BlacksmithKind.REFUSED_LINE);
        assertThat(lines.get(0).named()).isEmpty();
    }

    @Test
    void whatTheSecondItemTakesWithItIsOneLineBeforeTheTotal() {
        BlacksmithPlan.Piece decorated = new BlacksmithPlan.Piece(null, false, true,
            new ItemState(Map.of("rekt", 1), -1, true, true), "iron_sword", 2, 1, true);
        BlacksmithPlan plan = BlacksmithPlan.of(sword(state("viper", 1)), decorated, rules(10));

        List<BlacksmithLines.Line> lines = BlacksmithLines.of(plan);

        assertThat(lines).extracting(BlacksmithLines.Line::key).containsExactly(BlacksmithKind.ADD_LINE,
            BlacksmithKind.LOST_LINE, BlacksmithKind.TOTAL_LINE);
        assertThat(lines.get(1).parts()).extracting(BlacksmithLines.Line::key).containsExactly(
            BlacksmithKind.LOST_VANILLA, BlacksmithKind.LOST_WHITE_SCROLL, BlacksmithKind.LOST_PROTECTION,
            BlacksmithKind.LOST_SLOTS, BlacksmithKind.LOST_NAME);
        assertThat(lines.get(1).parts().get(0).tags()).containsEntry("count", "2");
        assertThat(lines.get(1).parts().get(3).tags()).containsEntry("slots", "-1");
        BlacksmithPlan.Piece added = new BlacksmithPlan.Piece(null, false, true,
            new ItemState(Map.of("rekt", 1), 2, false, false), "iron_sword", 0, 1, false);
        assertThat(BlacksmithLines.of(BlacksmithPlan.of(sword(state("viper", 1)), added, rules(10))).get(1).parts())
            .singleElement().satisfies(part -> assertThat(part.tags()).containsEntry("slots", "+2"));
        assertThat(BlacksmithLines.of(BlacksmithPlan.of(sword(state("viper", 1)), sword(state("rekt", 1)),
            rules(10)))).extracting(BlacksmithLines.Line::key)
            .containsExactly(BlacksmithKind.ADD_LINE, BlacksmithKind.TOTAL_LINE);
    }

    @Test
    void aFreePlanSaysSo() {
        BlacksmithPlan plan = new BlacksmithPlan(BlacksmithPlan.Kind.ITEMS, null, Map.of(), List.of(), List.of(),
            null, state(), 0, "xp_levels", BlacksmithPlan.Lost.NONE);

        assertThat(BlacksmithLines.total(plan).key()).isEqualTo(BlacksmithKind.FREE_LINE);
        assertThat(BlacksmithLines.of(plan)).extracting(BlacksmithLines.Line::key)
            .containsExactly(BlacksmithKind.FREE_LINE);
    }

    @Test
    void theKindOfTheMenuHasItsSixActionsWithoutText() {
        assertThat(BlacksmithKind.kind().actions()).containsExactlyInAnyOrderElementsOf(BlacksmithKind.ACTIONS);
        assertThat(BlacksmithKind.ACTIONS).allSatisfy(action ->
            assertThat(BlacksmithKind.kind().textBases(action)).isEmpty());
        assertThat(BlacksmithKind.SLOTS).hasSameSizeAs(BlacksmithKind.ACTIONS).doesNotHaveDuplicates()
            .allSatisfy(slot -> assertThat(slot).isBetween(0, BlacksmithKind.ROWS * 9 - 1));
    }

    @Test
    void everyPlaceholderOfTheEnglishTextsIsGivenAValue() throws Exception {
        YamlConfiguration english = new YamlConfiguration();
        english.loadFromString(Files.readString(Path.of("src/main/resources/lang/en.yml")));
        BlacksmithPlan books =
            BlacksmithPlan.of(book(new Book("viper", 1, 80, 10)), book(new Book("viper", 1, 60, 20)), rules(10));
        BlacksmithPlan items = BlacksmithPlan.of(sword(state("wither", 1)), sword(state("viper", 2, "rekt", 1,
            "wither", 1)), rules(10));
        BlacksmithPlan highest =
            BlacksmithPlan.of(book(new Book("viper", 3, 80, 10)), book(new Book("viper", 3, 60, 20)), rules(10));
        BlacksmithPlan free = new BlacksmithPlan(BlacksmithPlan.Kind.ITEMS, null, Map.of(), items.changes(),
            List.of(), null, items.state(), 0, "money", BlacksmithPlan.Lost.NONE);
        BlacksmithPlan lost = BlacksmithPlan.of(sword(state("viper", 1)), new BlacksmithPlan.Piece(null, false, true,
            new ItemState(Map.of("rekt", 1), 1, true, true), "iron_sword", 1, 1, true), rules(10));
        BlacksmithPlan.Rules noUpgrade = new BlacksmithPlan.Rules(rules(10).eligibility(), rules(10).enchantments(),
            rules(10).prices(), rules(10).applicant(), false);
        BlacksmithPlan held = BlacksmithPlan.of(sword(state("viper", 1)), sword(state("viper", 1, "rekt", 1)),
            noUpgrade);
        ExchangeResult success = new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());
        List<BlacksmithLines.Line> lines = new ArrayList<>();
        for (BlacksmithPlan plan : List.of(books, items, highest, free, lost, held)) {
            for (BlacksmithLines.Line line : BlacksmithLines.of(plan)) {
                lines.add(line);
                lines.addAll(line.parts());
                if (line.reason() != null) {
                    lines.add(line.reason());
                }
            }
        }
        for (BlacksmithNotice notice : List.of(BlacksmithNotice.of(success, books), BlacksmithNotice.of(success,
            items), BlacksmithNotice.of(success, free), BlacksmithNotice.refused(highest),
            BlacksmithNotice.denied())) {
            lines.add(new BlacksmithLines.Line(notice.key(), notice.tags(), notice.named(), null));
        }

        assertThat(lines).hasSizeGreaterThan(10).allSatisfy(line -> {
            assertThat(english.isString(line.key())).as(line.key()).isTrue();
            Set<String> offered = new HashSet<>(line.tags().keySet());
            offered.addAll(line.named().keySet());
            if (line.reason() != null) {
                offered.add("reason");
            }
            if (!line.parts().isEmpty()) {
                offered.add("parts");
            }
            assertThat(offered).as(line.key()).containsAll(placeholders(english.getString(line.key())));
        });
    }

    private static Set<String> placeholders(String text) {
        Set<String> found = new HashSet<>();
        Matcher matcher = Pattern.compile("<([a-z_]+)>").matcher(text);
        Set<String> styles = Set.of("red", "green", "gray", "white", "yellow");
        while (matcher.find()) {
            if (!styles.contains(matcher.group(1))) {
                found.add(matcher.group(1));
            }
        }
        return found;
    }
}
