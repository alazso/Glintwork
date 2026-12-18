package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class MechanicSourceTest {

    private static final List<String> FORBIDDEN = List.of("breakNaturally(", "getDrops(", "dropItem(",
        "dropItemNaturally(", "setType(", ".damage(", "setExpToDrop(", "loadChunk(", "isChunkGenerated(",
        "getHighestBlock", "Bukkit.getScheduler");
    /** A chunk asked for in any form but {@code getChunkAt(x, z, false)}, which neither loads nor generates it. */
    private static final Pattern LOADING_CHUNK = Pattern.compile("getChunkAt\\((?!\\w+, \\w+, false\\))");

    @Test
    void theMiningCodeLeavesDropsXpWearAndChunksToTheServer() throws Exception {
        Path root = Path.of("src/main/java/so/alaz/glintwork/mechanic");
        assertThat(root).isDirectory();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(path -> path.toString().endsWith(".java")).toList();
        }

        assertThat(files).hasSizeGreaterThan(20);
        for (Path file : files) {
            String text = Files.readString(file);
            assertThat(FORBIDDEN).as(file.toString()).noneMatch(text::contains);
            assertThat(LOADING_CHUNK.matcher(text).find()).as(file.toString()).isFalse();
        }
        assertThat(LOADING_CHUNK.matcher("world.getChunkAt(cx, cz)").find()).isTrue();
        assertThat(LOADING_CHUNK.matcher("world.getChunkAt(block)").find()).isTrue();
        assertThat(LOADING_CHUNK.matcher("world.getChunkAt(cx, cz, true)").find()).isTrue();
        assertThat(LOADING_CHUNK.matcher("world.getChunkAt(cx, cz, false)").find()).isFalse();
    }
}
