package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.Menus;

class KitsKindTest {

    @Test
    void theListOfKitsHasThePreviewToggleAndTheFooter() {
        MenuKind kind = KitsKind.kind();

        assertThat(kind.id()).isEqualTo("kits");
        assertThat(kind.paged()).isTrue();
        assertThat(kind.actions()).containsExactlyElementsOf(KitsKind.BUTTONS)
            .contains(KitsKind.PREVIEW, MenuKind.PREVIOUS_PAGE, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
        assertThat(kind.textBases(KitsKind.PREVIEW)).containsExactly("gui.kits.preview");
    }

    @Test
    void thePreviewOfAKitHasTheClaimButtonAndTheFooter() {
        MenuKind kind = KitPreviewKind.kind();

        assertThat(kind.id()).isEqualTo("kit-preview");
        assertThat(kind.paged()).isTrue();
        assertThat(kind.actions()).containsExactlyElementsOf(KitPreviewKind.BUTTONS)
            .contains(KitPreviewKind.CLAIM, MenuKind.BACK, MenuKind.PREVIOUS_PAGE, MenuKind.NEXT_PAGE,
                MenuKind.CLOSE);
        assertThat(kind.textBases(KitPreviewKind.CLAIM)).containsExactly("gui.kit-preview.claim");
    }

    @Test
    void theTextsOfBothMenusAreNamed() {
        assertThat(Menus.keys(List.of(KitsKind.kind(), KitPreviewKind.kind()))).contains("gui.kits.title",
            "gui.kits.preview.name", "gui.kit-preview.title", "gui.kit-preview.claim.name");
    }

    @Test
    void aViewTurnsToAPageAndKeepsWhatItShows() {
        assertThat(KitsView.first()).isEqualTo(new KitsView(0, false));
        assertThat(new KitsView(0, true).atPage(2)).isEqualTo(new KitsView(2, true));
        assertThat(new KitsView(3, false).toggled()).isEqualTo(new KitsView(3, true));
        assertThat(new KitPreviewView("scout", 0).atPage(1)).isEqualTo(new KitPreviewView("scout", 1));
    }
}
