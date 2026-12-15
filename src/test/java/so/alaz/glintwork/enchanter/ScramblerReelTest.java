package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.item.Book;

class ScramblerReelTest {

    private static final Category LEGENDARY = ShopFixtures.shipped().find("legendary").orElseThrow();
    private static final Book RESULT = new Book("viper", 3, 30, 22);

    @Test
    void aReelHasOneDrawnFrameForEachPeriodAndLandsOnTheResult() {
        ScramblerReel reel = ScramblerReel.of(RESULT, LEGENDARY, 6, ShopFixtures.scripted(0, 0, 25, 20, 1, 2));

        assertThat(ScramblerReel.PERIOD_TICKS).isEqualTo(2);
        assertThat(reel.frames()).containsExactly(new Book("viper", 3, 25, 15), new Book("viper", 3, 50, 35),
            new Book("viper", 3, 26, 17), RESULT);
        assertThat(reel.shown()).isZero();
        assertThat(reel.result()).isEqualTo(RESULT);
    }

    @Test
    void theFramesAdvanceToTheResultAndStayThere() {
        ScramblerReel reel = ScramblerReel.of(RESULT, LEGENDARY, 30, ShopFixtures.highest());
        List<Book> shown = new ArrayList<>();

        while (!reel.last()) {
            shown.add(reel.current());
            reel = reel.next();
        }

        assertThat(shown).hasSize(15).allSatisfy(book -> {
            assertThat(book.enchantment()).isEqualTo("viper");
            assertThat(book.level()).isEqualTo(3);
            assertThat(LEGENDARY.success().contains(book.success())).isTrue();
            assertThat(LEGENDARY.destroy().contains(book.destroy())).isTrue();
        });
        assertThat(reel.current()).isEqualTo(RESULT);
        assertThat(reel.next()).isSameAs(reel);
    }

    @Test
    void anAnimationShorterThanOnePeriodShowsTheResultAlone() {
        assertThat(ScramblerReel.of(RESULT, LEGENDARY, 1, ShopFixtures.scripted()).frames()).containsExactly(RESULT);
        assertThat(ScramblerReel.of(RESULT, LEGENDARY, -4, ShopFixtures.scripted()).last()).isTrue();
    }

    @Test
    void aReelShowsOneOfItsFramesAndHasOneAtLeast() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ScramblerReel(List.of(), 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new ScramblerReel(List.of(RESULT), 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new ScramblerReel(List.of(RESULT), -1));
    }
}
