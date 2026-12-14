package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RomanTest {

    @Test
    void writesLevelsAsNumerals() {
        assertThat(Roman.of(1)).isEqualTo("I");
        assertThat(Roman.of(4)).isEqualTo("IV");
        assertThat(Roman.of(9)).isEqualTo("IX");
        assertThat(Roman.of(14)).isEqualTo("XIV");
        assertThat(Roman.of(40)).isEqualTo("XL");
        assertThat(Roman.of(1994)).isEqualTo("MCMXCIV");
        assertThat(Roman.of(3999)).isEqualTo("MMMCMXCIX");
    }

    @Test
    void writesNumbersOutsideTheNumeralsAsDigits() {
        assertThat(Roman.of(0)).isEqualTo("0");
        assertThat(Roman.of(-2)).isEqualTo("-2");
        assertThat(Roman.of(4000)).isEqualTo("4000");
    }
}
