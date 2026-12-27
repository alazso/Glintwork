package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CatchBoxTest {

    @Test
    void aNewBoxAsksNothingAndKeepsTheCatchAsGiven() {
        CatchBox plain = new CatchBox("cod", 1, 64, true);
        CatchBox named = new CatchBox("salmon", 3, 64, false);

        assertThat(plain.asked()).isFalse();
        assertThat(plain.type()).isEqualTo("cod");
        assertThat(plain.amount()).isEqualTo(1);
        assertThat(plain.plain()).isTrue();
        assertThat(named.type()).isEqualTo("salmon");
        assertThat(named.amount()).isEqualTo(3);
        assertThat(named.plain()).isFalse();
    }

    @Test
    void askAsksOnceAndLeavesTheCatchAsItWas() {
        CatchBox box = new CatchBox("cod", 1, 64, true);

        box.ask();
        box.ask();

        assertThat(box.asked()).isTrue();
        assertThat(box.amount()).isEqualTo(1);
        assertThat(box.doubled()).isEqualTo(2);
    }

    @Test
    void aCatchDoublesUpToAFullStack() {
        assertThat(new CatchBox("cod", 1, 64, true).doubled()).isEqualTo(2);
        assertThat(new CatchBox("cod", 32, 64, true).doubled()).isEqualTo(64);
        assertThat(new CatchBox("cod", 40, 64, true).doubled()).isEqualTo(64);
        assertThat(new CatchBox("ender_pearl", 9, 16, true).doubled()).isEqualTo(16);
        assertThat(new CatchBox("cod", Integer.MAX_VALUE, Integer.MAX_VALUE, true).doubled())
            .isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void aStackIsFullAtTheMostOfItsType() {
        assertThat(new CatchBox("cod", 63, 64, true).full()).isFalse();
        assertThat(new CatchBox("cod", 64, 64, true).full()).isTrue();
        assertThat(new CatchBox("enchanted_book", 1, 1, true).full()).isTrue();
        assertThat(new CatchBox("cod", 70, 64, true).full()).isTrue();
    }
}
