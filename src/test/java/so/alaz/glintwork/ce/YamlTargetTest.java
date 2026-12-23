package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.util.List;
import java.util.Optional;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.ImportReport;

class YamlTargetTest {

    private static final String TEXT = """
        tiers:
          common:
            cost: 20 # books
            range: {min: 1, max: 2}
          rare:
            cost: 20 # books
            range:
              min: 2
              max: 3
        """;

    private final ImportReport.Builder report = ImportReport.builder();
    private final MemoryFile file = new MemoryFile("tiers.yml", TEXT);

    /** Refuses a text whose common cost is above 100. */
    private static Optional<String> loader(YamlConfiguration yaml) {
        return yaml.getInt("tiers.common.cost") > 100 ? Optional.of("tiers.common.cost is above 100")
            : Optional.empty();
    }

    private YamlTarget open() throws IOException {
        return YamlTarget.open(file, YamlTargetTest::loader, "no tier", report);
    }

    private static YamlTarget.Change change(String path, String value) {
        return new YamlTarget.Change(path, value);
    }

    @Test
    void aChangeThatIsMadeChangesTheTextAndItsParse() throws IOException {
        YamlTarget target = open();

        assertThat(target.name()).isEqualTo("tiers.yml");
        assertThat(target.changed()).isFalse();
        assertThat(target.apply(List.of(change("tiers.rare.cost", "45")))).isEqualTo(new YamlTarget.Done());
        assertThat(target.apply(List.of(change("tiers.common.range", "{min: 1, max: 5}"))))
            .isEqualTo(new YamlTarget.Done());
        assertThat(target.apply(List.of(change("tiers.rare.range.min", "1"), change("tiers.rare.name", "Rare"))))
            .isEqualTo(new YamlTarget.Done());

        assertThat(target.changed()).isTrue();
        assertThat(target.yaml().getInt("tiers.rare.cost")).isEqualTo(45);
        assertThat(target.yaml().getInt("tiers.common.cost")).isEqualTo(20);
        assertThat(target.yaml().getInt("tiers.common.range.max")).isEqualTo(5);
        assertThat(target.yaml().getString("tiers.rare.name")).isEqualTo("Rare");
        assertThat(target.original().getInt("tiers.rare.cost")).isEqualTo(20);
        assertThat(target.write(false)).isTrue();
        assertThat(file.text).isEqualTo(TEXT.replace("rare:\n    cost: 20", "rare:\n    cost: 45")
            .replace("max: 2}", "max: 5}").replace("min: 2", "min: 1").replace("max: 3\n", "max: 3\n    name: Rare\n"));
        assertThat(report.build().skipped()).isEmpty();
    }

    @Test
    void aFormTheImportDoesNotChangeLeavesTheFileAsItWas() throws IOException {
        YamlTarget target = open();

        assertThat(target.apply(List.of(change("tiers.rare.range", "{min: 1, max: 5}"))))
            .isEqualTo(new YamlTarget.Form());
        assertThat(target.apply(List.of(change("tiers.common.range.min", "0")))).isEqualTo(new YamlTarget.Form());
        assertThat(target.apply(List.of(change("tiers.common.cost.more", "5")))).isEqualTo(new YamlTarget.Form());
        assertThat(target.apply(List.of(change("tiers.rare.cost", "{open")))).isEqualTo(new YamlTarget.Form());

        assertThat(target.changed()).isFalse();
        assertThat(target.yaml()).isSameAs(target.original());
        assertThat(target.write(false)).isTrue();
        assertThat(file.writes).isZero();
    }

    @Test
    void aTextTheLoaderRefusesIsRejectedWithItsProblem() throws IOException {
        YamlTarget target = open();

        assertThat(target.apply(List.of(change("tiers.common.cost", "500"))))
            .isEqualTo(new YamlTarget.Rejected("tiers.common.cost is above 100"));

        assertThat(target.changed()).isFalse();
        assertThat(target.yaml().getInt("tiers.common.cost")).isEqualTo(20);
    }

    @Test
    void aGroupOfChangesIsMadeWholeOrNotAtAll() throws IOException {
        YamlTarget target = open();

        assertThat(target.apply(List.of(change("tiers.rare.cost", "45"), change("tiers.rare.range", "5"))))
            .isEqualTo(new YamlTarget.Form());
        assertThat(target.apply(List.of(change("tiers.rare.cost", "45"), change("tiers.common.cost", "500"))))
            .isInstanceOf(YamlTarget.Rejected.class);

        assertThat(target.changed()).isFalse();
        assertThat(target.yaml().getInt("tiers.rare.cost")).isEqualTo(20);
    }

    @Test
    void aChangeThatWouldReachAnotherKeyIsNotMade() throws IOException {
        YamlTarget target = open();

        assertThat(target.apply(List.of(change("tiers.rare.cost", "45\nextra: 1"))))
            .isEqualTo(new YamlTarget.Form());
        assertThat(target.apply(List.of(change("tiers.rare.cost", "45 # books\n  common: 1"))))
            .isEqualTo(new YamlTarget.Form());
        assertThat(target.apply(List.of(change("tiers.rare.cost", "45"))))
            .isEqualTo(new YamlTarget.Done());

        assertThat(target.yaml().getInt("tiers.common.cost")).isEqualTo(20);
        assertThat(target.yaml().getInt("tiers.rare.cost")).isEqualTo(45);
    }

    @Test
    void aFileThatIsMissingBrokenOrDoesNotLoadIsNotOpened() throws IOException {
        file.text = null;
        assertThat(open()).isNull();
        file.text = "tiers: [";
        assertThat(open()).isNull();
        file.text = TEXT.replace("cost: 20 # books\n    range: {", "cost: 500\n    range: {");
        assertThat(open()).isNull();
        file.failure = new MalformedInputException(1);
        assertThat(open()).isNull();

        String broken = "tiers.yml has errors or is not UTF-8, so no tier is imported. Fix it, then import again.";
        assertThat(report.build().skipped()).containsExactly("tiers.yml does not exist, so no tier is imported.",
            broken, broken, broken);
    }

    @Test
    void aFileThatChangedOnDiskIsNotWritten() throws IOException {
        YamlTarget target = open();
        target.apply(List.of(change("tiers.rare.cost", "45")));
        file.stale = true;

        assertThat(target.write(false)).isFalse();
        assertThat(file.text).isEqualTo(TEXT);
    }

    @Test
    void aDryRunWritesNothing() throws IOException {
        YamlTarget target = open();
        target.apply(List.of(change("tiers.rare.cost", "45")));

        assertThat(target.write(true)).isTrue();
        assertThat(file.writes).isZero();
        assertThat(file.text).isEqualTo(TEXT);
    }

    @Test
    void aRemovedKeyLeavesTheTextAndItsParse() throws IOException {
        YamlTarget target = open();

        assertThat(target.remove("tiers.rare.range")).isEqualTo(new YamlTarget.Done());
        assertThat(target.remove("tiers.common")).isEqualTo(new YamlTarget.Done());

        assertThat(target.changed()).isTrue();
        assertThat(target.yaml().contains("tiers.common")).isFalse();
        assertThat(target.yaml().getInt("tiers.rare.cost")).isEqualTo(20);
        assertThat(target.original().contains("tiers.common")).isTrue();
        assertThat(target.write(false)).isTrue();
        assertThat(file.text).isEqualTo("tiers:\n  rare:\n    cost: 20 # books\n");
    }

    @Test
    void aKeyTheFileLacksIsRemovedAlready() throws IOException {
        YamlTarget target = open();

        assertThat(target.remove("tiers.epic")).isEqualTo(new YamlTarget.Done());
        assertThat(target.remove("other")).isEqualTo(new YamlTarget.Done());

        assertThat(target.changed()).isFalse();
        assertThat(target.yaml()).isSameAs(target.original());
    }

    @Test
    void aRemovalTheLoaderRefusesOrTheFormKeepsIsNotMade() throws IOException {
        file.text = TEXT + "flow: {a: 1, b: 2}\nlist:\n- one\n- two\nkept: 1\n";
        YamlTarget target = YamlTarget.open(file, yaml -> yaml.contains("kept") ? Optional.empty()
            : Optional.of("kept is missing"), "no tier", report);

        assertThat(target.remove("kept")).isEqualTo(new YamlTarget.Rejected("kept is missing"));
        assertThat(target.remove("flow.a")).isEqualTo(new YamlTarget.Form());
        assertThat(target.remove("tiers.common.range.min")).isEqualTo(new YamlTarget.Form());

        assertThat(target.changed()).isFalse();
        assertThat(target.yaml().getInt("flow.a")).isEqualTo(1);
    }

    @Test
    void aRemovalThatWouldReachAnotherKeyIsNotMade() throws IOException {
        file.text = "tiers:\n  common: [1,\n  2]\n  rare: 3\n";
        YamlTarget target = open();

        assertThat(target.remove("tiers.common")).isEqualTo(new YamlTarget.Form());
        assertThat(target.yaml().getInt("tiers.rare")).isEqualTo(3);
    }
}
