package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class TokenFeedListenerTest {

    @Test
    void aRefusedStackMovesBehindTheLastStackThatCanMove() {
        assertThat(TokenFeedListener.swap(List.of(true, false, false, false, false),
            List.of(false, false, false, true, true))).containsExactly(0, 2);
    }

    @Test
    void aRefusedStackWithNothingBehindItStays() {
        assertThat(TokenFeedListener.swap(List.of(false, false, true, false, false),
            List.of(false, false, false, true, true))).isEmpty();
    }

    @Test
    void aHopperWithoutARefusedStackIsLeftAlone() {
        assertThat(TokenFeedListener.swap(List.of(false, false, false, false, false),
            List.of(false, true, true, true, true))).isEmpty();
    }

    @Test
    void twoRefusedStacksEndUpBehindTheOthers() {
        assertThat(TokenFeedListener.swap(List.of(true, true, false, false, false),
            List.of(false, false, false, false, true))).containsExactly(0, 3);
        assertThat(TokenFeedListener.swap(List.of(false, true, false, true, false),
            List.of(false, false, false, false, true))).containsExactly(1, 2);
        assertThat(TokenFeedListener.swap(List.of(false, false, true, true, false),
            List.of(false, false, false, false, true))).isEmpty();
    }
}
