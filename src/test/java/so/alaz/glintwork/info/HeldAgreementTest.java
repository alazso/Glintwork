package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.BlacksmithSettings;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookApply;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.Verdict;

/**
 * The list of the held item against what a book and the blacksmith do to the same item: for every enchantment of
 * the fixture on every item, under every setting, the mark the plan gives is what applying a book of it and
 * combining the item with a copy that holds it do.
 */
class HeldAgreementTest {

    /** The level of the book an entry is tried with. */
    private enum BookLevel {
        /** One above the level the item holds. */
        NEXT,
        /** The highest level of the enchantment. */
        HIGHEST,
        /** Level 1. */
        FIRST
    }

    /**
     * What a mark promises.
     *
     * @param level the level of the book that is tried
     * @param kind what applying that book does
     * @param message the message of that book, or {@code null} for an ordinary click
     * @param raised whether the blacksmith raises the enchantment by one level
     */
    private record Row(BookLevel level, BookApply.Kind kind, @Nullable String message, boolean raised) {
    }

    private static final Map<HeldMark, Row> TABLE = new EnumMap<>(HeldMark.class);

    static {
        TABLE.put(HeldMark.RAISE, new Row(BookLevel.NEXT, BookApply.Kind.UPGRADED, "book.upgraded", true));
        TABLE.put(HeldMark.STUCK_CONFLICT, new Row(BookLevel.NEXT, BookApply.Kind.REFUSED, "policy.conflict", false));
        TABLE.put(HeldMark.STUCK_PERMISSION, new Row(BookLevel.NEXT, BookApply.Kind.REFUSED, "policy.permission",
            false));
        TABLE.put(HeldMark.STUCK_ITEM, new Row(BookLevel.NEXT, BookApply.Kind.PASS, null, false));
        TABLE.put(HeldMark.DISABLED, new Row(BookLevel.NEXT, BookApply.Kind.PASS, null, false));
        TABLE.put(HeldMark.UNKNOWN, new Row(BookLevel.NEXT, BookApply.Kind.PASS, null, false));
        TABLE.put(HeldMark.NO_RAISE, new Row(BookLevel.NEXT, BookApply.Kind.REFUSED, "book.not-upgrade", false));
        TABLE.put(HeldMark.HIGHEST, new Row(BookLevel.HIGHEST, BookApply.Kind.REFUSED, "book.not-upgrade", false));
        TABLE.put(HeldMark.READY, new Row(BookLevel.FIRST, BookApply.Kind.ADDED, "book.added", false));
        TABLE.put(HeldMark.FULL, new Row(BookLevel.FIRST, BookApply.Kind.REFUSED, "policy.limit", false));
        TABLE.put(HeldMark.DENIED, new Row(BookLevel.FIRST, BookApply.Kind.REFUSED, "policy.permission", false));
        TABLE.put(HeldMark.CONFLICT, new Row(BookLevel.FIRST, BookApply.Kind.REFUSED, "policy.conflict", false));
        TABLE.put(HeldMark.NO_FIT, new Row(BookLevel.FIRST, BookApply.Kind.PASS, null, false));
    }

    /** The items, all swords, by what they show. */
    private static final Map<String, ItemState> ITEMS = new LinkedHashMap<>();

    static {
        ITEMS.put("an empty sword", ItemState.EMPTY);
        ITEMS.put("one below its highest", HeldPlanTest.state("viper", 1));
        ITEMS.put("one at its highest", HeldPlanTest.state("viper", 3));
        ITEMS.put("one above a lowered highest", HeldPlanTest.state("glow", 4));
        ITEMS.put("a full sword", HeldPlanTest.state("viper", 1).withSlots(-2));
        ITEMS.put("a conflicting pair", HeldPlanTest.state("viper", 1, "wither", 1));
        ITEMS.put("a switched-off one", HeldPlanTest.state("off", 1));
        ITEMS.put("an unknown id", HeldPlanTest.state("gone", 2));
        ITEMS.put("one outside its groups", HeldPlanTest.state("venom", 1));
    }

    /**
     * One enchantment of the list of one item under one setting, with what a book and the blacksmith did.
     *
     * @param book what applying the book of {@code level} did
     * @param smith what the blacksmith made of the item and a copy that holds the enchantment at its level, for an
     *     enchantment the item holds, else {@code null}
     */
    private record Case(String item, String setting, HeldEntry entry, int level, BookApply.Plan book,
                        @Nullable BlacksmithPlan smith) {

        @Override
        public String toString() {
            return entry.id() + " " + entry.mark() + " on " + item + ", " + setting + ", book level " + level;
        }
    }

    private static List<Case> cases;

    @BeforeAll
    static void apply() throws Exception {
        ItemGroups groups = HeldPlanTest.groups();
        EnchantmentRegistry registry = HeldPlanTest.registry();
        List<EnchantmentDefinition> enabled = InfoIndex.of(groups, registry).enabled();
        cases = new ArrayList<>();
        for (boolean upgrade : List.of(true, false)) {
            for (boolean permission : List.of(false, true)) {
                String setting = "books.upgrade " + upgrade + ", require-permission " + permission;
                EnchantSettings rules = new EnchantSettings(3, 10, false, permission, false);
                Eligibility eligibility = new Eligibility(() -> registry, () -> groups, () -> rules, line -> { });
                BookSettings books = new BookSettings(upgrade, true, true, false, true);
                BlacksmithPlan.Rules smith = new BlacksmithPlan.Rules(eligibility, registry,
                    BlacksmithSettings.DEFAULTS, HeldPlanTest.KAI, upgrade);
                ITEMS.forEach((item, state) -> {
                    BlacksmithPlan.Piece piece = HeldPlanTest.piece(HeldPlanTest.SWORD, state);
                    HeldPlan plan = HeldPlan.of(piece, enabled, registry, eligibility, HeldPlanTest.KAI, upgrade);
                    assertThat(plan.status()).as(item).isEqualTo(HeldPlan.Status.READY);
                    for (HeldEntry entry : plan.entries()) {
                        Row row = TABLE.get(entry.mark());
                        int level = row == null ? entry.level() + 1 : switch (row.level()) {
                            case NEXT -> entry.level() + 1;
                            case HIGHEST -> registry.find(entry.id()).orElseThrow().maxLevel();
                            case FIRST -> 1;
                        };
                        Verdict verdict = eligibility.check(new Eligibility.Request(entry.id(), level, state,
                            piece.material(), piece.vanilla(), HeldPlanTest.KAI));
                        BookApply.Plan book = BookApply.plan(new Book(entry.id(), level, 50, 10), 1, state, 1,
                            verdict, false, books, () -> 0, after -> 0);
                        BlacksmithPlan combined = entry.level() == 0 ? null : BlacksmithPlan.of(piece,
                            HeldPlanTest.piece(HeldPlanTest.SWORD, ItemState.EMPTY.with(entry.id(), entry.level())),
                            smith);
                        cases.add(new Case(item, setting, entry, level, book, combined));
                    }
                });
            }
        }
    }

    /**
     * Asserts every case of {@code marks}: that the fixture yields each of them, that its book has the level, the
     * kind and the message of its row, and that the blacksmith raises the enchantment by one level exactly when its
     * row says so.
     */
    private static void agree(Set<HeldMark> marks) {
        assertThat(cases).allSatisfy(each ->
            assertThat(TABLE).as("a row for " + each).containsKey(each.entry().mark()));
        List<Case> group = cases.stream().filter(each -> marks.contains(each.entry().mark())).toList();

        assertThat(group.stream().map(each -> each.entry().mark()).collect(Collectors.toSet()))
            .as("the marks the fixture yields").containsExactlyInAnyOrderElementsOf(marks);
        assertThat(group).allSatisfy(each -> {
            Row row = TABLE.get(each.entry().mark());
            HeldEntry entry = each.entry();
            assertThat(each.book().kind()).as(each.toString()).isEqualTo(row.kind());
            assertThat(each.book().message()).as(each.toString()).isEqualTo(row.message());
            assertThat(entry.level() > 0).as(each.toString()).isEqualTo(row.level() != BookLevel.FIRST);
            if (row.kind() == BookApply.Kind.UPGRADED || row.kind() == BookApply.Kind.ADDED) {
                assertThat(each.book().next().level(entry.id())).as(each.toString()).isEqualTo(each.level());
            } else {
                assertThat(each.book().next()).as(each.toString()).isNotNull();
                assertThat(each.book().consumesBook()).as(each.toString()).isFalse();
            }
            if (entry.level() > 0) {
                List<BlacksmithPlan.Change> changes = each.smith().changes().stream()
                    .filter(change -> change.enchantment().equals(entry.id())).toList();
                assertThat(changes).as("the blacksmith for " + each).hasSize(row.raised() ? 1 : 0);
                assertThat(changes).as("the blacksmith for " + each).allSatisfy(change -> {
                    assertThat(change.from()).isEqualTo(entry.level());
                    assertThat(change.to()).isEqualTo(entry.level() + 1);
                });
            } else {
                assertThat(each.smith()).as(each.toString()).isNull();
            }
        });
    }

    @Test
    void everyRaisableEnchantmentIsRaisedByABookAndByTheBlacksmith() {
        agree(EnumSet.of(HeldMark.RAISE));
    }

    @Test
    void everyStuckEnchantmentIsRefusedOrPassedAsTheBookDoes() {
        agree(EnumSet.of(HeldMark.STUCK_CONFLICT, HeldMark.STUCK_PERMISSION, HeldMark.STUCK_ITEM, HeldMark.DISABLED,
            HeldMark.UNKNOWN));
    }

    @Test
    void everyEnchantmentThatGoesNoHigherIsNotUpgradedByABook() {
        agree(EnumSet.of(HeldMark.NO_RAISE, HeldMark.HIGHEST));
    }

    @Test
    void everyFittingEnchantmentGetsTheBookPlanOfItsMark() {
        agree(EnumSet.of(HeldMark.READY, HeldMark.FULL, HeldMark.DENIED, HeldMark.CONFLICT));
    }

    @Test
    void everyEnchantmentThatDoesNotFitIsAnOrdinaryClickForABook() {
        agree(EnumSet.of(HeldMark.NO_FIT));
    }

    @Test
    void theTableHasARowForEveryMarkAndTheGroupsTakeEachOnce() {
        Set<HeldMark> grouped = EnumSet.noneOf(HeldMark.class);
        for (Set<HeldMark> group : List.of(EnumSet.of(HeldMark.RAISE), EnumSet.of(HeldMark.STUCK_CONFLICT,
            HeldMark.STUCK_PERMISSION, HeldMark.STUCK_ITEM, HeldMark.DISABLED, HeldMark.UNKNOWN),
            EnumSet.of(HeldMark.NO_RAISE, HeldMark.HIGHEST), EnumSet.of(HeldMark.READY, HeldMark.FULL,
                HeldMark.DENIED, HeldMark.CONFLICT), EnumSet.of(HeldMark.NO_FIT))) {
            group.forEach(mark -> assertThat(grouped.add(mark)).as(mark.name()).isTrue());
        }

        assertThat(TABLE.keySet()).containsExactlyInAnyOrder(HeldMark.values());
        assertThat(grouped).containsExactlyInAnyOrder(HeldMark.values());
        assertThat(cases).hasSizeGreaterThan(100);
    }
}
