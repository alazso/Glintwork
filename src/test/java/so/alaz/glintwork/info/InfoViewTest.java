package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class InfoViewTest {

    @Test
    void eachViewStartsOnItsFirstPageAndKeepsWhatItShowsAcrossPages() {
        assertThat(InfoView.groups()).isEqualTo(new InfoView(null, null, 0));
        assertThat(InfoView.groups().listsGroups()).isTrue();
        assertThat(InfoView.group("sword").listsGroups()).isFalse();
        assertThat(InfoView.search("vip").listsGroups()).isFalse();
        assertThat(InfoView.group("sword").atPage(2)).isEqualTo(new InfoView("sword", null, 2));
        assertThat(InfoView.search("vip").atPage(1)).isEqualTo(new InfoView(null, "vip", 1));
    }

    @Test
    void theHeldViewListsNoGroupAndKeepsItselfAndItsPartOnEveryPage() {
        InfoView held = InfoView.held();

        assertThat(held).isEqualTo(new InfoView(null, null, 0, true, null));
        assertThat(held.onHand()).isTrue();
        assertThat(held.only()).isNull();
        assertThat(held.listsGroups()).isFalse();
        assertThat(InfoView.groups().onHand()).isFalse();
        assertThat(InfoView.group("sword").only()).isNull();
        assertThat(held.atPage(3)).isEqualTo(new InfoView(null, null, 3, true, null));
        assertThat(held.toggled(HeldPart.FITS).atPage(1))
            .isEqualTo(new InfoView(null, null, 1, true, HeldPart.FITS));
    }

    @Test
    void aToggleShowsOnePartOnItsFirstPageAndTwiceShowsEveryPart() {
        InfoView fits = InfoView.held().atPage(2).toggled(HeldPart.FITS);

        assertThat(fits).isEqualTo(new InfoView(null, null, 0, true, HeldPart.FITS));
        assertThat(fits.atPage(1).toggled(HeldPart.FITS)).isEqualTo(InfoView.held());
        assertThat(fits.toggled(HeldPart.NO_FIT)).isEqualTo(new InfoView(null, null, 0, true, HeldPart.NO_FIT));
    }

    @Test
    void aHeldViewRefusesAGroupAQueryAndAPartWithoutOnHand() {
        assertThatThrownBy(() -> new InfoView("sword", null, 0, true, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new InfoView(null, "vip", 0, true, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new InfoView(null, null, 0, false, HeldPart.ON_ITEM))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> InfoView.groups().toggled(HeldPart.ON_ITEM))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
