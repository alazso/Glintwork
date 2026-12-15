package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class TransmogTest {

    private static final Component OWN = Component.translatable("item.minecraft.diamond_sword");
    private static final Component SOULBOUND = Component.text("Soulbound");
    private static final Component SIGNED = Component.text("Signed by Steve");
    private static final Component VIPER = Component.text("Viper III");
    private static final Component ADRENALINE = Component.text("Adrenaline I");
    private static final Component TWO = Component.text(" [2]");
    private static final Component THREE = Component.text(" [3]");
    private static final Component FOUR = Component.text(" [4]");
    private static final Pattern COUNT = Pattern.compile(Pattern.quote(" [") + "\\d+" + Pattern.quote("]"));
    private static final Pattern NO_COUNT = Pattern.compile("(?!)");

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    private static List<String> lines(Transmog.Shown shown) {
        return shown.lore().stream().map(TransmogTest::plain).toList();
    }

    /** A sword whose Glintwork lines sit between the lines of two other plugins, out of the order in effect. */
    private static Transmog.Shown unordered() {
        LoreBlock.Placed placed = LoreBlock.place(List.of(SOULBOUND), null, List.of(VIPER, ADRENALINE), false);
        List<Component> lore = new ArrayList<>(placed.lore());
        lore.add(SIGNED);
        return new Transmog.Shown(lore, placed.marker(), null, null);
    }

    /** A sword that shows Viper III as Glintwork wrote it, with {@code name} as its custom name and no suffix. */
    private static Transmog.Shown viper(Component name) {
        LoreBlock.Placed placed = LoreBlock.place(List.of(), null, List.of(VIPER), true);
        return new Transmog.Shown(placed.lore(), placed.marker(), name, null);
    }

    @Test
    void foreignLoreKeepsItsPlaceAndTheGlintworkLinesTakeTheOrderInEffect() {
        Transmog.Shown before = unordered();

        Transmog.Shown after = Transmog.arrange(before, List.of(ADRENALINE, VIPER), true, OWN, TWO, COUNT);

        assertThat(lines(before)).containsExactly("Soulbound", "Viper III", "Adrenaline I", "Signed by Steve");
        assertThat(lines(after)).containsExactly("Soulbound", "Adrenaline I", "Viper III", "Signed by Steve");
        assertThat(after.lore().getFirst()).isSameAs(SOULBOUND);
        assertThat(after.lore().getLast()).isSameAs(SIGNED);
        assertThat(after.marker()).isEqualTo(new LoreBlock.Marker(1, 2, LoreBlock.hash(List.of(ADRENALINE, VIPER))));
        assertThat(Transmog.same(before, after, OWN)).isFalse();
    }

    @Test
    void theSuffixFollowsTheOwnNameOfAnItemWithoutACustomName() {
        Transmog.Shown after = Transmog.arrange(unordered(), List.of(ADRENALINE, VIPER), true, OWN, TWO, COUNT);

        assertThat(after.name()).isEqualTo(Component.textOfChildren(OWN, TWO));
        assertThat(after.suffix()).isEqualTo(new Transmog.Suffix(" [2]", true));
        assertThat(Transmog.base(after.name(), after.suffix(), OWN, COUNT)).isNull();
    }

    @Test
    void aSecondTransmogChangesNothing() {
        Transmog.Shown once = Transmog.arrange(unordered(), List.of(ADRENALINE, VIPER), true, OWN, TWO, COUNT);

        Transmog.Shown twice = Transmog.arrange(once, List.of(ADRENALINE, VIPER), true, OWN, TWO, COUNT);

        assertThat(Transmog.same(once, twice, OWN)).isTrue();
        assertThat(twice).isEqualTo(once);
    }

    @Test
    void theSuffixFollowsACustomNameAndIsReplacedByTheNextCount() {
        Component name = Component.text("Excalibur");
        Transmog.Shown named = new Transmog.Shown(List.of(VIPER), null, name, null);

        Transmog.Shown once = Transmog.arrange(named, List.of(VIPER), true, OWN, TWO, COUNT);
        Transmog.Shown again = Transmog.arrange(once, List.of(VIPER), true, OWN, THREE, COUNT);

        assertThat(plain(once.name())).isEqualTo("Excalibur [2]");
        assertThat(once.suffix()).isEqualTo(new Transmog.Suffix(" [2]", false));
        assertThat(again.name()).isEqualTo(Component.textOfChildren(name, THREE));
        assertThat(Transmog.base(again.name(), again.suffix(), OWN, COUNT)).isEqualTo(name);
        assertThat(Transmog.same(once, again, OWN)).isFalse();
    }

    @Test
    void noSuffixGivesBackTheNameBeforeTheSuffix() {
        Transmog.Shown own = Transmog.arrange(unordered(), List.of(ADRENALINE, VIPER), true, OWN, TWO, COUNT);
        Transmog.Shown custom = Transmog.arrange(new Transmog.Shown(List.of(), null, Component.text("Excalibur"),
            null), List.of(), true, OWN, TWO, COUNT);

        Transmog.Shown ownCleared = Transmog.arrange(own, List.of(ADRENALINE, VIPER), true, OWN, null, COUNT);
        Transmog.Shown customCleared = Transmog.arrange(custom, List.of(), true, OWN, null, COUNT);

        assertThat(ownCleared.name()).isNull();
        assertThat(ownCleared.suffix()).isNull();
        assertThat(customCleared.name()).isEqualTo(Component.text("Excalibur"));
        assertThat(customCleared.suffix()).isNull();
    }

    @Test
    void aNameThatLostTheShapeOrTheTextOfTheSuffixIsAllBase() {
        Transmog.Suffix suffix = new Transmog.Suffix(" [2]", false);
        Component renamed = Component.text("Excalibur [2]");
        Component otherText = Component.textOfChildren(Component.text("Excalibur"), Component.text(" [9]"));
        Component styled = Component.text("x").append(Component.text("Excalibur")).append(TWO);
        Component three = Component.textOfChildren(Component.text("A"), Component.text("B"), TWO);

        assertThat(Transmog.base(renamed, suffix, OWN, NO_COUNT)).isSameAs(renamed);
        assertThat(Transmog.base(otherText, suffix, OWN, NO_COUNT)).isSameAs(otherText);
        assertThat(Transmog.base(styled, suffix, OWN, NO_COUNT)).isSameAs(styled);
        assertThat(Transmog.base(three, suffix, OWN, NO_COUNT)).isSameAs(three);
        assertThat(Transmog.base(OWN, suffix, OWN, NO_COUNT)).isSameAs(OWN);
        assertThat(Transmog.base(renamed, null, OWN, NO_COUNT)).isSameAs(renamed);
        assertThat(Transmog.base(null, suffix, OWN, NO_COUNT)).isNull();
    }

    @Test
    void aNameOfTheSuffixShapeWhoseFirstChildIsNotTheOwnNameKeepsItsFirstChild() {
        Component excalibur = Component.text("Excalibur", NamedTextColor.GOLD);
        Component renamed = Component.textOfChildren(excalibur, Component.text(" [3]", NamedTextColor.GRAY));
        Transmog.Shown shown = new Transmog.Shown(List.of(VIPER), null, renamed, new Transmog.Suffix(" [3]", true));

        Transmog.Shown after = Transmog.arrange(shown, List.of(VIPER), true, OWN, FOUR, COUNT);

        assertThat(plain(after.name())).isEqualTo("Excalibur [4]");
        assertThat(after.suffix()).isEqualTo(new Transmog.Suffix(" [4]", false));
        assertThat(Transmog.base(after.name(), after.suffix(), OWN, COUNT))
            .isEqualTo(Component.textOfChildren(excalibur));
        assertThat(Transmog.base(Component.textOfChildren(OWN, THREE), new Transmog.Suffix(" [3]", true), OWN, COUNT))
            .isNull();
    }

    @Test
    void aNameThatEndsWithACountAlreadyShowsTheCountOnce() {
        Transmog.Suffix kept = new Transmog.Suffix(" [3]", true);
        Transmog.Shown anvil = new Transmog.Shown(List.of(), null, Component.text("Blade [3]"), kept);
        Component ce = Component.text("Sword ").append(Component.text("[", NamedTextColor.GRAY))
            .append(Component.text("3", NamedTextColor.GOLD)).append(Component.text("]", NamedTextColor.GRAY));
        Transmog.Shown crazy = new Transmog.Shown(List.of(VIPER), null, ce, null);

        Transmog.Shown more = Transmog.arrange(anvil, List.of(VIPER), true, OWN, FOUR, COUNT);
        Transmog.Shown same = Transmog.arrange(anvil, List.of(), true, OWN, THREE, COUNT);
        Transmog.Shown converted = Transmog.arrange(crazy, List.of(VIPER), true, OWN, THREE, COUNT);

        assertThat(plain(more.name())).isEqualTo("Blade [4]");
        assertThat(more.suffix()).isEqualTo(new Transmog.Suffix(" [4]", false));
        assertThat(Transmog.base(more.name(), more.suffix(), OWN, COUNT)).isEqualTo(Component.text("Blade"));
        assertThat(plain(same.name())).isEqualTo("Blade [3]");
        assertThat(Transmog.same(anvil, same, OWN)).isTrue();
        assertThat(plain(converted.name())).isEqualTo("Sword [3]");
        assertThat(Transmog.base(converted.name(), converted.suffix(), OWN, COUNT)).isEqualTo(Component.text("Sword"));
    }

    @Test
    void onlyACountInTheFormatOfTheSuffixIsCutFromTheEndOfAName() {
        Component word = Component.text("Blade [three]");
        Component bare = Component.text(" [3]");
        Component inside = Component.text("Blade [3] of Steve");
        Component translated = Component.text("Blade ", NamedTextColor.RED).append(Component.translatable("x [3]"));

        assertThat(Transmog.base(word, null, OWN, COUNT)).isSameAs(word);
        assertThat(Transmog.base(bare, null, OWN, COUNT)).isSameAs(bare);
        assertThat(Transmog.base(inside, null, OWN, COUNT)).isSameAs(inside);
        assertThat(Transmog.base(Component.text("Blade [12]"), null, OWN, COUNT)).isEqualTo(Component.text("Blade"));
        assertThat(Transmog.base(translated, null, OWN, COUNT))
            .isEqualTo(Component.text("Blade x", NamedTextColor.RED));
    }

    @Test
    void theCountFollowsTheNumberOfEnchantmentsAndZeroGivesBackTheNameBefore() {
        Transmog.Shown own = new Transmog.Shown(List.of(VIPER), null, Component.textOfChildren(OWN, THREE),
            new Transmog.Suffix(" [3]", true));
        Component excalibur = Component.text("Excalibur");
        Transmog.Shown custom = new Transmog.Shown(List.of(VIPER), null, Component.textOfChildren(excalibur, THREE),
            new Transmog.Suffix(" [3]", false));
        Transmog.Shown crazy = new Transmog.Shown(List.of(VIPER), null, Component.text("Sword [3]"), null);

        Transmog.Shown fewer = Transmog.recount(own, OWN, TWO, COUNT);
        Transmog.Shown ownCleared = Transmog.recount(own, OWN, null, COUNT);
        Transmog.Shown customCleared = Transmog.recount(custom, OWN, null, COUNT);

        assertThat(fewer.name()).isEqualTo(Component.textOfChildren(OWN, TWO));
        assertThat(fewer.suffix()).isEqualTo(new Transmog.Suffix(" [2]", true));
        assertThat(fewer.lore()).isEqualTo(own.lore());
        assertThat(ownCleared.name()).isNull();
        assertThat(ownCleared.suffix()).isNull();
        assertThat(customCleared.name()).isEqualTo(excalibur);
        assertThat(customCleared.suffix()).isNull();
        assertThat(Transmog.recount(crazy, OWN, null, COUNT)).isSameAs(crazy);
    }

    @Test
    void linesAnotherPluginChangedAreNotArranged() {
        Transmog.Shown intact = unordered();
        List<Component> lore = new ArrayList<>(intact.lore());
        lore.add(2, Component.text("Socket: empty"));
        Transmog.Shown socketed = new Transmog.Shown(lore, intact.marker(), null, null);

        assertThat(Transmog.edited(intact)).isFalse();
        assertThat(Transmog.edited(new Transmog.Shown(lore, null, null, null))).isFalse();
        assertThat(Transmog.edited(socketed)).isTrue();
        assertThat(Transmog.arrange(socketed, List.of(ADRENALINE, VIPER), true, OWN, TWO, COUNT)).isNull();
    }

    @Test
    void anItemWithoutGlintworkLinesGetsThemAtTheConfiguredEnd() {
        Transmog.Shown plain = new Transmog.Shown(List.of(SOULBOUND), null, null, null);

        assertThat(lines(Transmog.arrange(plain, List.of(VIPER), true, OWN, null, COUNT)))
            .containsExactly("Viper III", "Soulbound");
        assertThat(lines(Transmog.arrange(plain, List.of(VIPER), false, OWN, null, COUNT)))
            .containsExactly("Soulbound", "Viper III");
        assertThat(Transmog.same(plain, Transmog.arrange(plain, List.of(), true, OWN, null, COUNT), OWN)).isTrue();
    }

    @Test
    void aWriteDropsTheSuffixOfANameThatNoLongerShowsItAndLeavesTheName() {
        Transmog.Suffix own = new Transmog.Suffix(" [3]", true);
        Component excalibur = Component.text("Excalibur");
        Transmog.Shown renamed = new Transmog.Shown(List.of(VIPER), null, excalibur, own);
        Transmog.Shown cleared = new Transmog.Shown(List.of(VIPER), null, null, own);
        Transmog.Shown clearedCustom = new Transmog.Shown(List.of(VIPER), null, null,
            new Transmog.Suffix(" [3]", false));
        Transmog.Shown kept = new Transmog.Shown(List.of(VIPER), null, Component.textOfChildren(OWN, THREE), own);
        Transmog.Shown typed = new Transmog.Shown(List.of(VIPER), null, Component.text("Blade [3]"), own);

        Transmog.Shown renamedAfter = Transmog.follow(renamed, OWN, FOUR, COUNT);
        Transmog.Shown clearedAfter = Transmog.follow(cleared, OWN, FOUR, COUNT);

        assertThat(renamedAfter.name()).isSameAs(excalibur);
        assertThat(renamedAfter.suffix()).isNull();
        assertThat(renamedAfter.lore()).isEqualTo(renamed.lore());
        assertThat(clearedAfter.name()).isNull();
        assertThat(clearedAfter.suffix()).isNull();
        assertThat(Transmog.follow(clearedCustom, OWN, FOUR, COUNT).suffix()).isNull();
        assertThat(Transmog.follow(renamed, OWN, null, COUNT).name()).isSameAs(excalibur);
        assertThat(Transmog.follow(kept, OWN, FOUR, COUNT)).isEqualTo(Transmog.recount(kept, OWN, FOUR, COUNT));
        assertThat(plain(Transmog.follow(typed, OWN, FOUR, COUNT).name())).isEqualTo("Blade [4]");
        assertThat(Transmog.follow(unordered(), OWN, FOUR, COUNT)).isEqualTo(unordered());
        assertThat(Transmog.recount(unordered(), OWN, FOUR, COUNT).suffix()).isNotNull();
        assertThat(Transmog.recount(renamed, OWN, FOUR, COUNT).suffix()).isNotNull();
    }

    @Test
    void aNameThatShowsTheRightCountWithoutAKeptSuffixIsNotArranged() {
        Transmog.Shown typed = viper(Component.text("Blade [3]"));
        Transmog.Shown other = viper(Component.textOfChildren(Component.text("Blade"), THREE));

        Transmog.Shown typedAfter = Transmog.arrange(typed, List.of(VIPER), true, OWN, THREE, COUNT);
        Transmog.Shown otherAfter = Transmog.arrange(other, List.of(VIPER), true, OWN, THREE, COUNT);

        assertThat(Transmog.same(typed, typedAfter, OWN)).isTrue();
        assertThat(Transmog.arranged(typed, typedAfter, OWN)).isFalse();
        assertThat(typedAfter.name()).isEqualTo(Component.textOfChildren(Component.text("Blade"), THREE));
        assertThat(typedAfter.suffix()).isEqualTo(new Transmog.Suffix(" [3]", false));
        assertThat(Transmog.arranged(other, otherAfter, OWN)).isFalse();
        assertThat(plain(otherAfter.name())).isEqualTo("Blade [3]");
        assertThat(otherAfter.suffix()).isEqualTo(new Transmog.Suffix(" [3]", false));
        assertThat(Transmog.arranged(typedAfter, Transmog.arrange(typedAfter, List.of(VIPER), true, OWN, THREE,
            COUNT), OWN)).isTrue();
        Transmog.Shown bare = new Transmog.Shown(List.of(), null, null, null);
        assertThat(Transmog.arranged(bare, Transmog.arrange(bare, List.of(), true, OWN, null, COUNT), OWN)).isTrue();
    }

    @Test
    void theCountACrazyEnchantmentsTransmogPutOnTheOwnNameIsShownOnce() {
        Component crazy = Component.text("Diamond Sword").append(Component.text(" "))
            .append(Component.text("[", NamedTextColor.GRAY))
            .append(Component.text("3", NamedTextColor.GOLD, TextDecoration.UNDERLINED))
            .append(Component.text("]", NamedTextColor.GRAY));
        Transmog.Shown shown = viper(null);

        Transmog.Shown after = Transmog.arrange(shown, List.of(VIPER), true, crazy, THREE, COUNT);
        Transmog.Shown more = Transmog.follow(after, crazy, FOUR, COUNT);
        Transmog.Shown none = Transmog.follow(after, crazy, null, COUNT);

        assertThat(plain(crazy)).isEqualTo("Diamond Sword [3]");
        assertThat(plain(after.name())).isEqualTo("Diamond Sword [3]");
        assertThat(after.name()).isEqualTo(Component.textOfChildren(Component.text("Diamond Sword"), THREE));
        assertThat(after.suffix()).isEqualTo(new Transmog.Suffix(" [3]", true));
        assertThat(Transmog.same(shown, after, crazy)).isTrue();
        assertThat(Transmog.arranged(shown, after, crazy)).isFalse();
        assertThat(plain(more.name())).isEqualTo("Diamond Sword [4]");
        assertThat(more.suffix()).isEqualTo(new Transmog.Suffix(" [4]", true));
        assertThat(none.name()).isEqualTo(Component.text("Diamond Sword"));
        assertThat(none.suffix()).isNull();
    }
}
