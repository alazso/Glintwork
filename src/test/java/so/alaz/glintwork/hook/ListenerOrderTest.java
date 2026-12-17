package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class ListenerOrderTest {

    @Test
    void theFirstHandlerOfEachPluginDecides() {
        assertThat(ListenerOrder.line(List.of("WorldGuard", "Essentials", "Glintwork", "WorldGuard"), "Glintwork",
            "WorldGuard")).isEqualTo("WorldGuard before Glintwork");
        assertThat(ListenerOrder.line(List.of("Glintwork", "Essentials", "WorldGuard"), "Glintwork", "WorldGuard"))
            .isEqualTo("Glintwork before WorldGuard");
    }

    @Test
    void aPluginWithoutAHandlerIsNamed() {
        assertThat(ListenerOrder.line(List.of("Glintwork", "Essentials"), "Glintwork", "WorldGuard"))
            .isEqualTo("WorldGuard has none");
        assertThat(ListenerOrder.line(List.of("WorldGuard"), "Glintwork", "WorldGuard"))
            .isEqualTo("Glintwork has none");
        assertThat(ListenerOrder.line(List.of(), "Glintwork", "WorldGuard")).isEqualTo("WorldGuard has none");
    }
}
