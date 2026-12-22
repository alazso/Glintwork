package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class CeValuesTest {

    @Test
    void aWholeNumberIsANumberOrATextOfDigits() {
        assertThat(CeValues.whole(20)).hasValue(20);
        assertThat(CeValues.whole(20L)).hasValue(20);
        assertThat(CeValues.whole("20")).hasValue(20);
        assertThat(CeValues.whole(" -5 ")).hasValue(-5);
        assertThat(CeValues.whole(Integer.MIN_VALUE)).hasValue(Integer.MIN_VALUE);
    }

    @Test
    void aDecimalATextAndANumberOutsideAnIntAreNoWholeNumber() {
        assertThat(CeValues.whole(2.5)).isEmpty();
        assertThat(CeValues.whole("2.5")).isEmpty();
        assertThat(CeValues.whole("twenty")).isEmpty();
        assertThat(CeValues.whole("")).isEmpty();
        assertThat(CeValues.whole("+5")).isEmpty();
        assertThat(CeValues.whole(3_000_000_000L)).isEmpty();
        assertThat(CeValues.whole("3000000000")).isEmpty();
        assertThat(CeValues.whole("-3000000000")).isEmpty();
        assertThat(CeValues.whole(true)).isEmpty();
        assertThat(CeValues.whole(null)).isEmpty();
    }

    @Test
    void aSwitchIsABooleanOrItsText() {
        assertThat(CeValues.bool(true)).contains(true);
        assertThat(CeValues.bool(false)).contains(false);
        assertThat(CeValues.bool("TRUE")).contains(true);
        assertThat(CeValues.bool(" False ")).contains(false);
        assertThat(CeValues.bool("yes")).isEmpty();
        assertThat(CeValues.bool(1)).isEmpty();
        assertThat(CeValues.bool(null)).isEmpty();
    }

    @Test
    void theThreeCurrenciesAreReadWithoutRegardToCase() {
        assertThat(CeValues.currency("Vault")).contains("money");
        assertThat(CeValues.currency("VAULT")).contains("money");
        assertThat(CeValues.currency("XP_Level")).contains("xp_levels");
        assertThat(CeValues.currency("xp_level")).contains("xp_levels");
        assertThat(CeValues.currency(" XP_TOTAL ")).contains("xp_points");
        assertThat(CeValues.currency("Gems")).isEmpty();
        assertThat(CeValues.currency("")).isEmpty();
        assertThat(CeValues.currency(5)).isEmpty();
        assertThat(CeValues.currency(List.of("Vault"))).isEmpty();
        assertThat(CeValues.currency(null)).isEmpty();
    }
}
