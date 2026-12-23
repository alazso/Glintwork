package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CeFinalizeTest {

    @TempDir
    Path plugins;

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-22T10:00:00Z"));
    private final AtomicBoolean standby = new AtomicBoolean();
    private final AtomicInteger finished = new AtomicInteger();
    private final List<IOException> failures = new ArrayList<>();
    private CeMirror mirror;
    private CeFinalize finalize;

    @BeforeEach
    void start() throws IOException {
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        mirror = CeMirror.detect(plugins.resolve("Glintwork"), plugins.resolve("CrazyEnchantments"), failures::add);
        finalize = new CeFinalize(mirror, standby::get, new FinalizeConfirm(now::get, new Random(7)),
            finished::incrementAndGet, failures::add);
    }

    private Path state() {
        return plugins.resolve("Glintwork").resolve(CeMirror.FILE);
    }

    @Test
    void askingAloneNeverFinalizes() {
        for (int request = 0; request < 10; request++) {
            CeFinalize.Asked asked = finalize.ask("console");

            assertThat(asked.result()).isEqualTo(CeFinalize.Result.ASKED);
            assertThat(asked.code()).hasSize(FinalizeConfirm.LENGTH);
        }

        assertThat(mirror.active()).isTrue();
        assertThat(mirror.finalized()).isFalse();
        assertThat(state()).hasContent("mirror\n");
        assertThat(finished).hasValue(0);
    }

    @Test
    void theCodeFinalizesAndRunsTheFollowUpOnce() {
        String code = finalize.ask("console").code();

        assertThat(finalize.confirm("console", code)).isEqualTo(CeFinalize.Result.DONE);

        assertThat(mirror.finalized()).isTrue();
        assertThat(mirror.active()).isFalse();
        assertThat(state()).hasContent("finalized\n");
        assertThat(finished).hasValue(1);
        assertThat(finalize.confirm("console", code)).isEqualTo(CeFinalize.Result.ALREADY);
        assertThat(finished).hasValue(1);
        assertThat(failures).isEmpty();
    }

    @Test
    void aWrongALateAndAMissingCodeChangeNothing() {
        assertThat(finalize.confirm("console", "ABCDEF")).isEqualTo(CeFinalize.Result.NO_CODE);
        String wrong = finalize.ask("console").code();
        assertThat(finalize.confirm("console", wrong + "A")).isEqualTo(CeFinalize.Result.WRONG_CODE);
        assertThat(finalize.confirm("console", wrong)).isEqualTo(CeFinalize.Result.NO_CODE);
        String late = finalize.ask("console").code();
        now.updateAndGet(time -> time.plus(Duration.ofSeconds(61)));
        assertThat(finalize.confirm("console", late)).isEqualTo(CeFinalize.Result.EXPIRED);

        assertThat(mirror.active()).isTrue();
        assertThat(mirror.finalized()).isFalse();
        assertThat(state()).hasContent("mirror\n");
        assertThat(finished).hasValue(0);
    }

    @Test
    void finalizingEndsTheCodesOfEveryoneElse() {
        String other = finalize.ask("steve").code();
        String code = finalize.ask("console").code();

        assertThat(finalize.confirm("console", code)).isEqualTo(CeFinalize.Result.DONE);

        assertThat(finalize.confirm("steve", other)).isEqualTo(CeFinalize.Result.ALREADY);
        assertThat(finished).hasValue(1);
    }

    @Test
    void standbyRefusesBothSteps() {
        standby.set(true);

        assertThat(finalize.ask("console")).isEqualTo(new CeFinalize.Asked(CeFinalize.Result.STANDBY, ""));
        assertThat(finalize.confirm("console", "ABCDEF")).isEqualTo(CeFinalize.Result.STANDBY);

        assertThat(mirror.finalized()).isFalse();
        assertThat(state()).hasContent("mirror\n");
    }

    @Test
    void aFinalizedServerAnswersAlready() {
        finalize.confirm("console", finalize.ask("console").code());

        assertThat(finalize.ask("console")).isEqualTo(new CeFinalize.Asked(CeFinalize.Result.ALREADY, ""));
        assertThat(finalize.confirm("console", "ABCDEF")).isEqualTo(CeFinalize.Result.ALREADY);
        assertThat(finished).hasValue(1);
    }

    @Test
    void aServerThatNeverMirroredCanFinalize() throws IOException {
        Files.delete(state());
        Files.delete(plugins.resolve("CrazyEnchantments"));
        CeMirror plain = CeMirror.detect(plugins.resolve("Glintwork"), plugins.resolve("CrazyEnchantments"),
            failures::add);
        CeFinalize never = new CeFinalize(plain, standby::get, new FinalizeConfirm(now::get, new Random(7)),
            finished::incrementAndGet, failures::add);
        assertThat(plain.active()).isFalse();

        assertThat(never.confirm("console", never.ask("console").code())).isEqualTo(CeFinalize.Result.DONE);

        assertThat(plain.finalized()).isTrue();
        assertThat(state()).hasContent("finalized\n");
    }

    @Test
    void aFailedWriteLeavesMirroringOnAndAnswersFailed() throws IOException {
        Files.delete(state());
        Files.createDirectories(state());
        Files.writeString(state().resolve("kept.txt"), "kept");
        String code = finalize.ask("console").code();

        assertThat(finalize.confirm("console", code)).isEqualTo(CeFinalize.Result.FAILED);

        assertThat(mirror.active()).isTrue();
        assertThat(mirror.finalized()).isFalse();
        assertThat(finished).hasValue(0);
        assertThat(failures).hasSize(1);
        assertThat(finalize.confirm("console", code)).isEqualTo(CeFinalize.Result.NO_CODE);
    }

    @Test
    void aCodeAskedBeforeStandbyStartedDoesNotFinalize() {
        String code = finalize.ask("console").code();
        standby.set(true);

        assertThat(finalize.confirm("console", code)).isEqualTo(CeFinalize.Result.STANDBY);

        standby.set(false);
        assertThat(finalize.confirm("console", code)).isEqualTo(CeFinalize.Result.NO_CODE);
        assertThat(mirror.finalized()).isFalse();
        assertThat(finished).hasValue(0);
    }
}
