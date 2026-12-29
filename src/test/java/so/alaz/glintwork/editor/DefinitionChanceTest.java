package so.alaz.glintwork.editor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DefinitionChanceTest {

    @Test
    void aChanceIsFromZeroToItsMaxAtEachLevel() {
        DefinitionChance rising = new DefinitionChance(15, 5, null);
        DefinitionChance capped = new DefinitionChance(5, 10, 25.0);
        DefinitionChance falling = new DefinitionChance(10, -4, null);

        assertThat(rising.at(1)).isEqualTo(15);
        assertThat(rising.at(3)).isEqualTo(25);
        assertThat(rising.at(30)).isEqualTo(100);
        assertThat(capped.at(2)).isEqualTo(15);
        assertThat(capped.at(3)).isEqualTo(25);
        assertThat(capped.highest()).isEqualTo(25);
        assertThat(falling.at(3)).isEqualTo(2);
        assertThat(falling.at(4)).isZero();
        assertThat(DefinitionChance.ALWAYS.at(1)).isEqualTo(100);
    }

    @Test
    void aMoveStepsInDecimalsAndKeepsTheChanceInItsRange() {
        assertThat(new DefinitionChance(2.5, 0, null).baseMoved(1).base()).isEqualTo(3.5);
        assertThat(new DefinitionChance(0.1, 0, null).baseMoved(1).base()).isEqualTo(1.1);
        assertThat(new DefinitionChance(95, 0, null).baseMoved(10).base()).isEqualTo(100);
        assertThat(new DefinitionChance(5, 0, null).baseMoved(-10).base()).isZero();
        assertThat(new DefinitionChance(20, 0, 25.0).baseMoved(10).base()).isEqualTo(25);
        assertThat(new DefinitionChance(20, 95, null).perLevelMoved(10).perLevel()).isEqualTo(100);
        assertThat(new DefinitionChance(20, -95, null).perLevelMoved(-10).perLevel()).isEqualTo(-100);
        assertThat(new DefinitionChance(20, 1, null).perLevelMoved(-1)).isEqualTo(new DefinitionChance(20, 0, null));
        assertThat(new DefinitionChance(20, 3, 25.0).perLevelMoved(1).max()).isEqualTo(25.0);
    }

    @Test
    void aChanceIsWrittenOnOneLineWithItsNumbersAsTheyAre() {
        assertThat(new DefinitionChance(5, 0, null).written(true)).isEqualTo("5");
        assertThat(new DefinitionChance(5, 0, null).written(false)).isEqualTo("{base: 5, per-level: 0}");
        assertThat(new DefinitionChance(5, 2.5, null).written(true)).isEqualTo("{base: 5, per-level: 2.5}");
        assertThat(new DefinitionChance(5, -1, 40.0).written(true)).isEqualTo("{base: 5, per-level: -1, max: 40}");
        assertThat(new DefinitionChance(100.0, 0, null).written(true)).isEqualTo("100");
        assertThat(DefinitionChance.number(0.0000001)).isEqualTo("0.0000001");
        assertThat(DefinitionChance.number(-0.0)).isEqualTo("0");
        assertThat(DefinitionChance.number(1e20)).isEqualTo("100000000000000000000");
        assertThat(new DefinitionChance(-0.0, -0.0, null)).isEqualTo(new DefinitionChance(0, 0, null));
    }

    @Test
    void aChanceALoadWouldNotReadCannotBeMade() {
        assertThatThrownBy(() -> new DefinitionChance(101, 0, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DefinitionChance(-1, 0, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DefinitionChance(Double.NaN, 0, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DefinitionChance(5, Double.POSITIVE_INFINITY, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DefinitionChance(30, 0, 20.0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DefinitionChance(30, 0, 101.0)).isInstanceOf(IllegalArgumentException.class);
    }
}
