package so.alaz.glintwork.drop;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class DropSourceTest {

    private static final Path ROOT = Path.of("src/main/java/so/alaz/glintwork/drop");
    private static final List<String> FORBIDDEN = List.of("dropItem(", "dropItemNaturally(", "breakNaturally(",
        "getDrops(", "setType(", "Bukkit.getScheduler");
    private static final List<String> SERVER = List.of("Enchantment.", "Bukkit.");

    private static List<Path> files(Stream<Path> walk) {
        return walk.filter(path -> path.toString().endsWith(".java")).toList();
    }

    @Test
    void theDropCodeSpawnsNothingAtOnceAndLeavesBlocksToTheServer() throws Exception {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(ROOT)) {
            files = files(walk);
        }

        assertThat(files).hasSizeGreaterThan(10);
        for (Path file : files) {
            String text = Files.readString(file);
            assertThat(FORBIDDEN).as(file.toString()).noneMatch(text::contains);
        }
    }

    @Test
    void theClassesOutsideTheBukkitPackageReachTheServerOnlyThroughPorts() throws Exception {
        List<Path> files;
        try (Stream<Path> list = Files.list(ROOT)) {
            files = files(list);
        }

        assertThat(files).hasSizeGreaterThan(5);
        for (Path file : files) {
            String text = Files.readString(file);
            assertThat(SERVER).as(file.toString()).noneMatch(text::contains);
        }
    }
}
