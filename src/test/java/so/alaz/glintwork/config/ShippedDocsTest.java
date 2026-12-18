package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ShippedDocsTest {

    private static String read(String file) throws IOException {
        return Files.readString(Path.of(file));
    }

    @Test
    void theReadmeRollsTheRatesOfABookInTheOrderOfCrazyEnchantments() throws IOException {
        assertThat(read("README.md")).contains("## Enchantment books").doesNotContain("shares of all uses");
    }

    @Test
    void theReadmeSaysTheScramblerButtonBuysAtOnce() throws IOException {
        assertThat(read("README.md")).contains("The scrambler button has no page")
            .doesNotContain("the scrambler on pages of their own");
    }

    @Test
    void theConfigSaysTheDestroyPercentCountsOnlyForAFail() throws IOException {
        assertThat(read("src/main/resources/config.yml")).contains("the chance that the fail destroys the item")
            .doesNotContain("up to success plus destroy");
    }

    @Test
    void aFailThatDoesNotDestroyIsNotDescribedAsCostingOnlyTheBook() throws IOException {
        assertThat(comments("src/main/resources/config.yml"))
            .contains("Any other fail uses up the book without destroying the item, and while books.fail-takes-slot"
                + " is on, it also takes one place of the item when the book is for a new enchantment.")
            .contains("destroys the item on 1 and fails without destroying it on 9")
            .contains("a book for a new enchantment that fails without destroying takes one when"
                + " books.fail-takes-slot is on")
            .doesNotContain("only uses up the book")
            .doesNotContain("a failed book takes one");
        assertThat(read("README.md")).doesNotContain("only uses up the book")
            .contains("a book for a new enchantment that fails without destroying also takes one place of the item");
        assertThat(read("CHANGELOG.md")).doesNotContain("only uses up the book");
    }

    /** The text of {@code file} with each comment line joined to the line before it by one space. */
    private static String comments(String file) throws IOException {
        return read(file).replaceAll("\\R[ \\t]*# ", " ");
    }
}
