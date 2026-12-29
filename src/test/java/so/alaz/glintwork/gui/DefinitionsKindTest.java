package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.DefinitionFile;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.gui.MenuKind;

class DefinitionsKindTest {

    @Test
    void theBrowserIsAListWithTheSummaryTheFilterAndTheFooter() {
        MenuKind kind = DefinitionsKind.kind();

        assertThat(kind.id()).isEqualTo("definitions");
        assertThat(kind.paged()).isTrue();
        assertThat(kind.actions())
            .containsExactly("summary", "back", "previous-page", "filter", "next-page", "close");
        assertThat(kind.textBases("filter")).containsExactly("gui.definitions.filter");
        assertThat(kind.textBases("close")).containsExactly("gui.definitions.close", "gui.footer.close");
        assertThat(DefinitionsKind.SLOTS).hasSameSizeAs(DefinitionsKind.BUTTONS).doesNotHaveDuplicates()
            .doesNotContainAnyElementsOf(DefinitionsKind.LIST);
        assertThat(DefinitionsKind.LIST).hasSize(28).doesNotHaveDuplicates().contains(DefinitionsKind.EMPTY_SLOT)
            .allSatisfy(slot -> assertThat(slot).isBetween(9, 44));
    }

    @Test
    void thePageOfAFileIsAListWithTheFileItsDefinitionTheEditButtonAndTheFooter() {
        MenuKind kind = DefinitionFileKind.kind();

        assertThat(kind.id()).isEqualTo("definition-file");
        assertThat(kind.paged()).isTrue();
        assertThat(kind.actions())
            .containsExactly("file", "definition", "back", "previous-page", "edit", "next-page", "close");
        assertThat(DefinitionFileKind.SLOTS).hasSameSizeAs(DefinitionFileKind.BUTTONS).doesNotHaveDuplicates()
            .doesNotContainAnyElementsOf(DefinitionFileKind.LIST);
        assertThat(DefinitionFileKind.LIST).hasSize(21).doesNotHaveDuplicates()
            .contains(DefinitionFileKind.EMPTY_SLOT).allSatisfy(slot -> assertThat(slot).isBetween(18, 44));
    }

    @Test
    void theEditorIsAListOfOneKeyUnderTheFileTheMaxLevelAndThreeTabs() {
        MenuKind kind = DefinitionEditKind.kind();

        assertThat(kind.id()).isEqualTo("definition-edit");
        assertThat(kind.paged()).isTrue();
        assertThat(kind.actions()).containsExactly("file", "max-level", "groups", "categories", "chance", "back",
            "previous-page", "save", "next-page", "close");
        assertThat(DefinitionEditKind.SLOTS).hasSameSizeAs(DefinitionEditKind.BUTTONS).doesNotHaveDuplicates()
            .doesNotContainAnyElementsOf(DefinitionEditKind.LIST).contains(49);
        assertThat(DefinitionEditKind.LIST).contains(DefinitionEditKind.EMPTY_SLOT);
        assertThat(DefinitionEditKind.texts()).doesNotHaveDuplicates().allSatisfy(key -> assertThat(key)
            .startsWith("gui.definition-edit."));
    }

    @Test
    void eachStateAndFilterHasItsOwnTexts() {
        assertThat(List.of(DefinitionFile.State.values())).extracting(DefinitionsKind::id)
            .containsExactly("active", "switched-off", "kept", "left-out", "removed");
        assertThat(DefinitionsKind.texts()).contains("gui.definitions.file.left-out",
            "gui.definitions.state.switched-off", "gui.definitions.filter.problems", "gui.definitions.empty.name")
            .doesNotHaveDuplicates();
        assertThat(DefinitionFileKind.texts()).contains("gui.definition-file.explain.kept",
            "gui.definition-file.error.name", "gui.definition-file.gone.lore").doesNotHaveDuplicates();
    }

    @Test
    void theFilterGoesFromEveryFileToThoseWithProblemsToThoseSwitchedOffAndBack() {
        DefinitionsView view = new DefinitionsView(DefinitionsView.Filter.ALL, 3);
        List<DefinitionsView.Filter> seen = new ArrayList<>();
        for (int step = 0; step < 4; step++) {
            seen.add(view.filter());
            view = view.filtered();
            assertThat(view.page()).isZero();
        }

        assertThat(seen).containsExactly(DefinitionsView.Filter.ALL, DefinitionsView.Filter.PROBLEMS,
            DefinitionsView.Filter.SWITCHED_OFF, DefinitionsView.Filter.ALL);
        assertThat(new DefinitionFileView("viper.yml", 0).atPage(2)).isEqualTo(new DefinitionFileView("viper.yml", 2));
    }

    @Test
    void aFileWithAWarningHasProblemsAndASwitchedOffFileWithoutOneHasNone() {
        DefinitionFile warned = new DefinitionFile("lonely.yml", DefinitionFile.State.ACTIVE,
            so.alaz.glintwork.enchanter.ShopFixtures.enchantment("lonely", true, 1), List.of(
                new DefinitionFile.Problem(ConfigProblem.Severity.WARNING, "conflicts lists nowhere.")));
        DefinitionFile off = new DefinitionFile("quiet.yml", DefinitionFile.State.SWITCHED_OFF,
            so.alaz.glintwork.enchanter.ShopFixtures.enchantment("quiet", false, 1), List.of());

        assertThat(DefinitionsView.Filter.PROBLEMS.shows(warned)).isTrue();
        assertThat(DefinitionsView.Filter.PROBLEMS.shows(off)).isFalse();
        assertThat(DefinitionsView.Filter.SWITCHED_OFF.shows(off)).isTrue();
        assertThat(warned.count(ConfigProblem.Severity.WARNING)).isOne();
        assertThat(warned.count(ConfigProblem.Severity.ERROR)).isZero();
    }
}
