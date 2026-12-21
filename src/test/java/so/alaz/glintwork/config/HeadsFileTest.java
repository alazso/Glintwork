package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.drop.HeadTable;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

class HeadsFileTest {

    private static final Set<String> ENTITIES = Set.of("player", "zombie", "husk", "drowned", "zombie_villager",
        "skeleton", "stray", "bogged", "parched", "wither_skeleton", "creeper", "piglin", "piglin_brute",
        "ender_dragon", "zombified_piglin", "armor_stand", "mannequin", "cow");

    private static HeadsFile read(String text) throws ConfigLoadException {
        return HeadsFile.read(StrictYaml.parse(text, HeadsFile.NAME), HeadsFile.NAME, ENTITIES);
    }

    private static ConfigLoadException failure(String text) {
        return catchThrowableOfType(ConfigLoadException.class, () -> read(text));
    }

    private static String shipped() throws Exception {
        try (InputStream stream = HeadsFileTest.class.getResourceAsStream("/" + HeadsFile.NAME)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void theShippedFileReadsWithoutProblems() throws Exception {
        HeadsFile file = read(shipped());

        assertThat(file.warnings()).isEmpty();
        assertThat(file.table().heads()).hasSize(14);
        assertThat(file.table().heads().values().stream().map(HeadTable.Head::head).collect(Collectors.toSet()))
            .containsExactlyInAnyOrderElementsOf(HeadTable.HEADS);
        assertThat(file.table().find("zombie")).isEqualTo(new HeadTable.Head("zombie_head", 100));
        assertThat(file.table().find("player")).isEqualTo(new HeadTable.Head("player_head", 100));
        assertThat(file.table().find("parched")).isEqualTo(new HeadTable.Head("skeleton_skull", 100));
        assertThat(file.table().find("wither_skeleton")).isEqualTo(new HeadTable.Head("wither_skeleton_skull", 25));
        assertThat(file.table().find("ender_dragon")).isEqualTo(new HeadTable.Head("dragon_head", 100));
        assertThat(file.table().find("cow")).isNull();
    }

    @Test
    void anUnknownHeadIsAnError() {
        ConfigLoadException failure = failure("config-version: 1\nheads:\n  zombie: {head: zombie_heads}\n");

        assertThat(failure.getMessage()).startsWith(HeadsFile.NAME);
        assertThat(failure.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.path()).isEqualTo("heads.zombie.head");
            assertThat(problem.message()).contains("which is not a head");
            assertThat(problem.fix()).isEqualTo("use zombie_head");
        });
        assertThat(failure("config-version: 1\nheads:\n  zombie: {odds: 50}\n").problems())
            .extracting(ConfigProblem::path).containsExactly("heads.zombie.head");
    }

    @Test
    void anUnknownEntityIsWarnedAndSkipped() throws Exception {
        HeadsFile file = read("config-version: 1\nheads:\n  zombi: {head: zombie_head}\n  giant_squid: {head:"
            + " zombie_head}\n  skeleton: {head: skeleton_skull}\n");

        assertThat(file.warnings()).containsExactly(
            "heads.zombi names no entity type of the server, so it is left out; did you mean zombie?",
            "heads.giant_squid names no entity type of the server, so it is left out.");
        assertThat(file.table().heads()).containsOnlyKeys("skeleton");
        assertThat(failure("config-version: 1\nheads:\n  zombi: {head: zombie_skull}\n").problems())
            .extracting(ConfigProblem::path).containsExactly("heads.zombi.head");
    }

    @Test
    void oddsAboveHundredIsAnError() {
        assertThat(failure("config-version: 1\nheads:\n  zombie: {head: zombie_head, odds: 101}\n  husk: {head:"
            + " zombie_head, odds: -1}\n  drowned: {head: zombie_head, odds: many}\n").problems())
            .extracting(ConfigProblem::path)
            .containsExactly("heads.zombie.odds", "heads.husk.odds", "heads.drowned.odds");
    }

    @Test
    void missingOddsMeansHundred() throws Exception {
        HeadsFile file = read("config-version: 1\nheads:\n  zombie: {head: zombie_head}\n  husk: {head: zombie_head,"
            + " odds: 0}\n  stray: {head: skeleton_skull, odds: 12.5}\n");

        assertThat(file.table().find("zombie")).isEqualTo(new HeadTable.Head("zombie_head", HeadTable.ALWAYS));
        assertThat(file.table().find("husk")).isEqualTo(new HeadTable.Head("zombie_head", 0));
        assertThat(file.table().find("stray")).isEqualTo(new HeadTable.Head("skeleton_skull", 12.5));
    }

    @Test
    void aStatueEntryIsWarnedAndIgnored() throws Exception {
        HeadsFile file = read("config-version: 1\nheads:\n  armor_stand: {head: player_head}\n  mannequin: {head:"
            + " player_head}\n  zombie: {head: zombie_head}\n");

        assertThat(file.warnings()).containsExactly(
            "heads.armor_stand is ignored, because armor stands and mannequins never drop heads.",
            "heads.mannequin is ignored, because armor stands and mannequins never drop heads.");
        assertThat(file.table().heads()).containsOnlyKeys("zombie");
    }

    @Test
    void zombifiedPiglinIsNotShipped() throws Exception {
        assertThat(read(shipped()).table().find("zombified_piglin")).isNull();
        assertThat(shipped()).doesNotContain("zombified_piglin");
    }

    @Test
    void aMissingOrMisshapedGroupOrAnUnknownKeyIsAnError() {
        assertThat(failure("config-version: 1\n").problems()).extracting(ConfigProblem::path)
            .containsExactly("heads");
        assertThat(failure("config-version: 1\nheads: 5\n").problems()).extracting(ConfigProblem::path)
            .containsExactly("heads");
        assertThat(failure("config-version: 1\nheads:\n  zombie: zombie_head\n").problems())
            .singleElement().satisfies(problem -> {
                assertThat(problem.path()).isEqualTo("heads.zombie");
                assertThat(problem.fix()).contains("zombie: {head: zombie_head}");
            });
        assertThat(failure("config-version: 1\nheads:\n  zombie: {head: zombie_head, odd: 5}\n").problems())
            .singleElement().satisfies(problem -> {
                assertThat(problem.path()).isEqualTo("heads.zombie.odd");
                assertThat(problem.fix()).isEqualTo("rename it to odds, or remove it");
            });
    }

    @Test
    void anEmptyGroupDropsNoHead() throws Exception {
        assertThat(read("config-version: 1\nheads: {}\n").table().heads()).isEmpty();
    }

    @Test
    void aHeadOutsideTheListOrOddsOutOfRangeIsRefusedByTheTable() {
        assertThatThrownBy(() -> new HeadTable.Head("cow_head", 50)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new HeadTable.Head("zombie_head", 100.5))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new HeadTable.Head("zombie_head", Double.NaN))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
