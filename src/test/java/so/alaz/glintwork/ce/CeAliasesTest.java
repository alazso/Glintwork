package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Ids;

class CeAliasesTest {

    private final CeAliases aliases = CeAliases.load();

    @Test
    void mapsEveryCrazyEnchantmentsKeyToOneId() {
        assertThat(aliases.all()).hasSize(105);
        assertThat(aliases.all().values()).allMatch(Ids::valid);
        assertThat(new HashSet<>(aliases.all().values())).hasSize(105);
    }

    @Test
    void matchesAKeyWithoutRegardToLetterCase() {
        assertThat(aliases.id("LifeSteal")).contains("lifesteal");
        assertThat(aliases.id("lifesteal")).contains("lifesteal");
        assertThat(aliases.id("VIPER")).contains("viper");
        assertThat(aliases.id("Sticky-Shot")).isPresent();
        assertThat(aliases.id("NotAnEnchantment")).isEmpty();
    }
}
