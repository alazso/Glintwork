package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import org.junit.jupiter.api.Test;

class BlacksmithSelectionTest {

    @Test
    void aClickSelectsAndASecondClickOnTheSameSlotUnselects() {
        BlacksmithSelection<String> one = BlacksmithSelection.<String>empty().click(4, "sword*1");

        assertThat(one.first()).isEqualTo(new BlacksmithSelection.Pick<>(4, "sword*1"));
        assertThat(one.second()).isNull();
        assertThat(one.full()).isFalse();
        assertThat(one.click(4, "sword*1")).isEqualTo(BlacksmithSelection.empty());
    }

    @Test
    void twoSlotsMakeAFullSelectionInTheOrderOfTheClicks() {
        BlacksmithSelection<String> two = BlacksmithSelection.<String>empty().click(4, "a*1").click(9, "b*1");

        assertThat(two.full()).isTrue();
        assertThat(two.first()).isEqualTo(new BlacksmithSelection.Pick<>(4, "a*1"));
        assertThat(two.second()).isEqualTo(new BlacksmithSelection.Pick<>(9, "b*1"));
        assertThat(two.click(4, "a*1").first()).isEqualTo(new BlacksmithSelection.Pick<>(9, "b*1"));
    }

    @Test
    void aThirdSlotTakesThePlaceOfTheSecond() {
        BlacksmithSelection<String> three = BlacksmithSelection.<String>empty().click(4, "a*1").click(9, "b*1")
            .click(2, "c*1");

        assertThat(three.picks()).containsExactly(new BlacksmithSelection.Pick<>(4, "a*1"),
            new BlacksmithSelection.Pick<>(2, "c*1"));
    }

    @Test
    void anEmptySlotIsNotSelectedButASelectedSlotThatEmptiedIsUnselected() {
        BlacksmithSelection<String> none = BlacksmithSelection.<String>empty().click(4, null);
        BlacksmithSelection<String> one = BlacksmithSelection.<String>empty().click(4, "a*1");

        assertThat(none.picks()).isEmpty();
        assertThat(none.first()).isNull();
        assertThat(one.click(4, null).picks()).isEmpty();
    }

    @Test
    void aStackOfEqualBooksClickedWhileNothingIsSelectedIsAPairOfBothItems() {
        BlacksmithSelection<String> pair = BlacksmithSelection.<String>empty().click(4, "book*3", true);

        assertThat(pair.pair()).isTrue();
        assertThat(pair.full()).isTrue();
        assertThat(pair.first()).isEqualTo(new BlacksmithSelection.Pick<>(4, "book*3"));
        assertThat(pair.second()).isEqualTo(pair.first());
        assertThat(pair.click(4, "book*3", true)).isEqualTo(BlacksmithSelection.empty());
        assertThat(pair.click(9, "sword*1", false)).isEqualTo(BlacksmithSelection.<String>empty().click(9, "sword*1"));
        assertThat(pair.click(9, "other*2", true)).isEqualTo(BlacksmithSelection.<String>empty()
            .click(9, "other*2", true));
        assertThat(pair.click(9, null, false).picks()).isEmpty();
    }

    @Test
    void aStackOfEqualBooksClickedAfterAnotherItemIsTheSecondItemAndNoPair() {
        BlacksmithSelection<String> two = BlacksmithSelection.<String>empty().click(4, "sword*1").click(9, "book*2",
            true);

        assertThat(two.pair()).isFalse();
        assertThat(two.second()).isEqualTo(new BlacksmithSelection.Pick<>(9, "book*2"));
        assertThat(BlacksmithSelection.<String>empty().click(4, "book*2", false).full()).isFalse();
    }

    @Test
    void aPairIsOneSlot() {
        assertThatIllegalArgumentException().isThrownBy(() -> new BlacksmithSelection<>(List.of(
            new BlacksmithSelection.Pick<>(1, "a"), new BlacksmithSelection.Pick<>(2, "b")), true));
        List<BlacksmithSelection.Pick<String>> none = List.of();
        assertThatIllegalArgumentException().isThrownBy(() -> new BlacksmithSelection<>(none, true));
    }

    @Test
    void aSelectionHoldsTwoDifferentSlotsAtMost() {
        assertThatIllegalArgumentException().isThrownBy(() -> new BlacksmithSelection<>(List.of(
            new BlacksmithSelection.Pick<>(1, "a"), new BlacksmithSelection.Pick<>(1, "b"))));
        assertThatIllegalArgumentException().isThrownBy(() -> new BlacksmithSelection<>(List.of(
            new BlacksmithSelection.Pick<>(1, "a"), new BlacksmithSelection.Pick<>(2, "b"),
            new BlacksmithSelection.Pick<>(3, "c"))));
    }
}
