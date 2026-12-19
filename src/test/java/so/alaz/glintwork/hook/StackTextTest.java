package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StackTextTest {

    @Test
    void aPlainStackIsItsAmountAndMaterial() {
        assertThat(StackText.of(3, "dirt", null, Map.of(), List.of())).isEqualTo("3x dirt");
        assertThat(StackText.of(1, "dirt", "", Map.of(), List.of())).isEqualTo("1x dirt");
    }

    @Test
    void aStackNamesItsCustomNameEnchantmentsAndDataInOrder() {
        Map<String, Integer> enchantments = new LinkedHashMap<>();
        enchantments.put("minecraft:sharpness", 5);
        enchantments.put("viper", 3);

        assertThat(StackText.of(1, "netherite_sword", "Blade", enchantments, List.of()))
            .isEqualTo("1x netherite_sword \"Blade\" [minecraft:sharpness 5, viper 3]");
        assertThat(StackText.of(2, "enchanted_book", null, Map.of("viper", 3), List.of("success 80%, destroy 10%")))
            .isEqualTo("2x enchanted_book [viper 3] (success 80%, destroy 10%)");
        assertThat(StackText.of(1, "experience_bottle", null, Map.of(), List.of("5000 points")))
            .isEqualTo("1x experience_bottle (5000 points)");
    }

    @Test
    void theRatesOfABookSayDestroyIfItFails() {
        assertThat(StackText.rates(80, 10)).isEqualTo("success 80%, destroy 10% if it fails");
    }

    @Test
    void aLineBreakOrOtherControlCharacterInANameStaysOnOneLine() {
        assertThat(StackText.of(1, "stick", "one\ntwo\r\tthree", Map.of(), List.of()))
            .isEqualTo("1x stick \"one two  three\"").doesNotContain("\n");
    }
}
