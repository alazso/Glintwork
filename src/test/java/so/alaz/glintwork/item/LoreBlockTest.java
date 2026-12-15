package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

class LoreBlockTest {

    private static List<Component> lines(String... texts) {
        List<Component> lines = new ArrayList<>();
        for (String text : texts) {
            lines.add(Component.text(text));
        }
        return lines;
    }

    private static List<String> text(List<Component> lore) {
        return lore.stream().map(line -> ((net.kyori.adventure.text.TextComponent) line).content()).toList();
    }

    @Test
    void newLinesGoToTheTopOrTheBottom() {
        LoreBlock.Placed top = LoreBlock.place(lines("Soulbound"), null, lines("Viper I"), true);
        LoreBlock.Placed bottom = LoreBlock.place(lines("Soulbound"), null, lines("Viper I"), false);

        assertThat(text(top.lore())).containsExactly("Viper I", "Soulbound");
        assertThat(top.marker()).isEqualTo(new LoreBlock.Marker(0, 1, LoreBlock.hash(lines("Viper I"))));
        assertThat(text(bottom.lore())).containsExactly("Soulbound", "Viper I");
        assertThat(bottom.marker().index()).isEqualTo(1);
    }

    @Test
    void foreignLoreAboveAndBelowSurvivesAddUpgradeAndRemove() {
        LoreBlock.Placed added = LoreBlock.place(lines("Above", "Below"), null, lines("Viper I"), false);
        List<Component> lore = new ArrayList<>(added.lore());
        lore.add(Component.text("Added later"));

        LoreBlock.Placed upgraded = LoreBlock.place(lore, added.marker(), lines("Viper II", "Cactus I"), true);
        assertThat(text(upgraded.lore())).containsExactly("Above", "Below", "Viper II", "Cactus I", "Added later");
        assertThat(upgraded.marker().index()).isEqualTo(2);
        assertThat(upgraded.marker().count()).isEqualTo(2);

        LoreBlock.Placed removedOne = LoreBlock.place(upgraded.lore(), upgraded.marker(), lines("Cactus I"), true);
        assertThat(text(removedOne.lore())).containsExactly("Above", "Below", "Cactus I", "Added later");

        LoreBlock.Placed removedAll = LoreBlock.place(removedOne.lore(), removedOne.marker(), List.of(), true);
        assertThat(text(removedAll.lore())).containsExactly("Above", "Below", "Added later");
        assertThat(removedAll.marker()).isNull();
    }

    @Test
    void theLinesAreFoundAfterAnotherPluginMovedThem() {
        LoreBlock.Placed first = LoreBlock.place(lines("Soulbound"), null, lines("Viper I", "Cactus I"), true);
        List<Component> moved = new ArrayList<>(lines("Inserted", "Also inserted"));
        moved.addAll(first.lore());

        LoreBlock.Placed next = LoreBlock.place(moved, first.marker(), lines("Viper II"), true);

        assertThat(text(next.lore())).containsExactly("Inserted", "Also inserted", "Viper II", "Soulbound");
        assertThat(next.marker().index()).isEqualTo(2);
    }

    @Test
    void theLinesAreFoundWhateverTheirStyle() {
        LoreBlock.Placed first = LoreBlock.place(List.of(), null, lines("Viper I"), true);
        List<Component> restyled = List.of(Component.text("Viper I", NamedTextColor.RED));

        LoreBlock.Placed next = LoreBlock.place(restyled, first.marker(), lines("Viper II"), true);

        assertThat(text(next.lore())).containsExactly("Viper II");
    }

    @Test
    void linesThatWereEditedAwayAreNotGuessedAt() {
        LoreBlock.Placed first = LoreBlock.place(lines("Soulbound"), null, lines("Viper I"), true);
        List<Component> edited = lines("Venomous blade", "Soulbound");

        LoreBlock.Placed next = LoreBlock.place(edited, first.marker(), lines("Viper II"), false);

        assertThat(text(next.lore())).containsExactly("Venomous blade", "Soulbound", "Viper II");
        assertThat(LoreBlock.place(lines("a"), new LoreBlock.Marker(0, 5, 1), List.of(), true).lore()).hasSize(1);
    }

    @Test
    void aMarkerIsStoredAsThreeNumbers() {
        LoreBlock.Marker marker = new LoreBlock.Marker(2, 3, -77);

        assertThat(LoreBlock.Marker.of(marker.toArray())).isEqualTo(marker);
        assertThat(LoreBlock.Marker.of(null)).isNull();
        assertThat(LoreBlock.Marker.of(new int[] {1, 2})).isNull();
        assertThat(LoreBlock.Marker.of(new int[] {-1, 2, 3})).isNull();
        assertThat(LoreBlock.Marker.of(new int[] {0, 0, 3})).isNull();
    }

    @Test
    void onlyTheLinesOutsideTheBlockOfGlintworkAreChanged() {
        LoreBlock.Placed placed = LoreBlock.place(lines("Protected", "Signed"), null, lines("Viper I", "Protected"),
            false);
        List<Component> lore = new ArrayList<>(placed.lore());
        lore.add(Component.text("Protected"));
        java.util.function.UnaryOperator<List<Component>> dropProtected =
            part -> part.stream().filter(line -> !text(List.of(line)).contains("Protected")).toList();

        assertThat(text(LoreBlock.outside(lore, placed.marker(), dropProtected)))
            .containsExactly("Signed", "Viper I", "Protected");
        assertThat(text(LoreBlock.outside(lore, null, dropProtected))).containsExactly("Signed", "Viper I");
        assertThat(text(LoreBlock.outside(lore, new LoreBlock.Marker(0, 2, 7), dropProtected)))
            .containsExactly("Signed", "Viper I");
    }
}
