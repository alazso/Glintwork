package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class FinalizeConfirmTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-22T10:00:00Z"));
    private final FinalizeConfirm confirm = new FinalizeConfirm(now::get, new Random(7));

    @Test
    void theCodeHasSixCharactersOfTheAlphabet() {
        for (int request = 0; request < 200; request++) {
            String code = confirm.request("console");

            assertThat(code).hasSize(FinalizeConfirm.LENGTH).hasSize(6);
            assertThat(code.chars()).allMatch(letter -> FinalizeConfirm.ALPHABET.indexOf(letter) >= 0);
        }
        assertThat(FinalizeConfirm.ALPHABET).hasSize(32).doesNotContain("I", "O", "0", "1");
    }

    @Test
    void theCodeOfTheSameSenderConfirms() {
        String code = confirm.request("console");
        String lower = confirm.request("steve").toLowerCase(Locale.ROOT);

        assertThat(confirm.confirm("console", code)).isEqualTo(FinalizeConfirm.Answer.CONFIRMED);
        assertThat(confirm.confirm("steve", lower)).isEqualTo(FinalizeConfirm.Answer.CONFIRMED);
    }

    @Test
    void aCodeOfAnotherSenderIsNoCode() {
        String code = confirm.request("steve");

        assertThat(confirm.confirm("alex", code)).isEqualTo(FinalizeConfirm.Answer.NONE);
        assertThat(confirm.confirm("steve", code)).isEqualTo(FinalizeConfirm.Answer.CONFIRMED);
    }

    @Test
    void aWrongCodeVoidsTheRequest() {
        String code = confirm.request("steve");

        assertThat(confirm.confirm("steve", code + "A")).isEqualTo(FinalizeConfirm.Answer.WRONG);
        assertThat(confirm.confirm("steve", code)).isEqualTo(FinalizeConfirm.Answer.NONE);
    }

    @Test
    void aCodeIsUsedOnce() {
        String code = confirm.request("steve");

        assertThat(confirm.confirm("steve", code)).isEqualTo(FinalizeConfirm.Answer.CONFIRMED);
        assertThat(confirm.confirm("steve", code)).isEqualTo(FinalizeConfirm.Answer.NONE);
    }

    @Test
    void aCodeExpiresAfterSixtySeconds() {
        String kept = confirm.request("steve");
        now.updateAndGet(time -> time.plus(Duration.ofSeconds(60)));
        assertThat(confirm.confirm("steve", kept)).isEqualTo(FinalizeConfirm.Answer.CONFIRMED);

        String late = confirm.request("steve");
        now.updateAndGet(time -> time.plus(Duration.ofSeconds(60)).plusMillis(1));

        assertThat(FinalizeConfirm.LIFE).isEqualTo(Duration.ofSeconds(60));
        assertThat(confirm.confirm("steve", late)).isEqualTo(FinalizeConfirm.Answer.EXPIRED);
        assertThat(confirm.confirm("steve", late)).isEqualTo(FinalizeConfirm.Answer.NONE);
    }

    @Test
    void aSecondRequestReplacesTheFirstCode() {
        String first = confirm.request("steve");
        String second = confirm.request("steve");

        assertThat(second).isNotEqualTo(first);
        assertThat(confirm.confirm("steve", first)).isEqualTo(FinalizeConfirm.Answer.WRONG);
        assertThat(confirm.confirm("steve", second)).isEqualTo(FinalizeConfirm.Answer.NONE);
    }

    @Test
    void confirmWithoutARequestIsNone() {
        assertThat(confirm.confirm("steve", "ABCDEF")).isEqualTo(FinalizeConfirm.Answer.NONE);
    }

    @Test
    void clearDropsEveryWaitingCode() {
        String code = confirm.request("steve");

        confirm.clear();

        assertThat(confirm.confirm("steve", code)).isEqualTo(FinalizeConfirm.Answer.NONE);
    }
}
