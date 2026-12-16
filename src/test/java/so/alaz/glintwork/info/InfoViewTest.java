package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;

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
}
