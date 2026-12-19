package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DamageBoxTest {

    @Test
    void aSettledBoxReadsTheDamageTheHitLandedWith() {
        DamageBox damage = new DamageBox(10);
        damage.multiply(2);
        assertThat(damage.result()).isEqualTo(20);
        assertThat(damage.settled()).isFalse();

        damage.settle(8);

        assertThat(damage.result()).isEqualTo(8);
        assertThat(damage.settled()).isTrue();
        assertThat(damage.original()).isEqualTo(10);
        assertThat(damage.changed()).isTrue();
    }

    @Test
    void aSettledBoxRefusesChanges() {
        DamageBox damage = new DamageBox(10);
        damage.settle(10);

        assertThatThrownBy(() -> damage.multiply(2)).isInstanceOf(IllegalStateException.class)
            .hasMessage("the hit is settled");
        assertThatThrownBy(() -> damage.add(1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> damage.reduce(0.5)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(damage::cancel).isInstanceOf(IllegalStateException.class);
        assertThat(damage.result()).isEqualTo(10);
        assertThat(damage.cancelled()).isFalse();
        assertThat(damage.changed()).isFalse();
    }

    @Test
    void aNegativeSettledDamageReadsZero() {
        DamageBox damage = new DamageBox(10);
        damage.settle(-3);

        assertThat(damage.result()).isZero();
    }
}
