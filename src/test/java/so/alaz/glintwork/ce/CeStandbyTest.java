package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CeStandbyTest {

    @Test
    void standbyStartsWhenCrazyEnchantmentsIsKnownAndThenStays() {
        CeStandby standby = new CeStandby();

        assertThat(standby.detect(name -> false)).isFalse();
        assertThat(standby.detect("Vault"::equals)).isFalse();
        assertThat(standby.active()).isFalse();

        assertThat(standby.detect(CeStandby.PLUGIN::equals)).isTrue();
        assertThat(standby.active()).isTrue();
        assertThat(standby.detect(CeStandby.PLUGIN::equals)).isFalse();
        assertThat(standby.detect(name -> false)).isFalse();
        assertThat(standby.active()).isTrue();
    }

    @Test
    void theWarningSaysWhyAndWhatEndsIt() {
        assertThat(CeStandby.warning()).hasSize(2).allSatisfy(line -> assertThat(line).doesNotContain("\n"));
        assertThat(String.join(" ", CeStandby.warning())).contains("CrazyEnchantments", "no enchantment runs",
            "no item is changed", "/glintwork inspect", "restart");
    }
}
