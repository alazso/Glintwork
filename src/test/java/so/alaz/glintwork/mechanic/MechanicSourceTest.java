package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class MechanicSourceTest {

    private static final List<String> FORBIDDEN = List.of("breakNaturally(", "getDrops(", "dropItem(",
        "dropItemNaturally(", "setType(", ".damage(", "setExpToDrop(", "loadChunk(", "isChunkGenerated(",
        "getHighestBlock", "Bukkit.getScheduler");
    /**
     * The one use of drops allowed: emptying the drops of a recorded web a piston or a fluid destroys, and the drops
     * of an ally that dies.
     */
    private static final String CLEARED_DROPS = "event.getDrops().clear()";
    /** The files that hold {@link #CLEARED_DROPS}, exactly once each. */
    private static final Set<String> CLEARING = Set.of("BukkitWebs.java", "BukkitAllyListener.java");
    /** A chunk asked for in any form but {@code getChunkAt(x, z, false)}, which neither loads nor generates it. */
    private static final Pattern LOADING_CHUNK = Pattern.compile("getChunkAt\\((?!\\w+, \\w+, false\\))");

    /** The source files of the mechanics. */
    private static List<Path> sources() throws IOException {
        Path root = Path.of("src/main/java/so/alaz/glintwork/mechanic");
        assertThat(root).isDirectory();
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(path -> path.toString().endsWith(".java")).toList();
        }
    }

    @Test
    void theMiningCodeLeavesDropsXpWearAndChunksToTheServer() throws Exception {
        List<Path> files = sources();

        assertThat(files).hasSizeGreaterThan(20);
        for (Path file : files) {
            String text = Files.readString(file);
            if (CLEARING.contains(file.getFileName().toString())) {
                text = text.replace(CLEARED_DROPS, "");
            }
            assertThat(FORBIDDEN).as(file.toString()).noneMatch(text::contains);
            assertThat(LOADING_CHUNK.matcher(text).find()).as(file.toString()).isFalse();
        }
        assertThat(LOADING_CHUNK.matcher("world.getChunkAt(cx, cz)").find()).isTrue();
        assertThat(LOADING_CHUNK.matcher("world.getChunkAt(block)").find()).isTrue();
        assertThat(LOADING_CHUNK.matcher("world.getChunkAt(cx, cz, true)").find()).isTrue();
        assertThat(LOADING_CHUNK.matcher("world.getChunkAt(cx, cz, false)").find()).isFalse();
        assertThat("event.getDrops().add(stack); event.getDrops().clear()".replace(CLEARED_DROPS, ""))
            .contains("getDrops(");
    }

    @Test
    void onlyWebsAndAlliesClearDrops() throws Exception {
        Set<String> clearing = new TreeSet<>();
        for (Path file : sources()) {
            String text = Files.readString(file);
            if (text.contains("getDrops(")) {
                clearing.add(file.getFileName().toString());
                assertThat(text.split(Pattern.quote(CLEARED_DROPS), -1)).as(file.toString()).hasSize(2);
                assertThat(text.split(Pattern.quote("getDrops("), -1)).as(file.toString()).hasSize(2);
            }
        }

        assertThat(clearing).containsExactlyInAnyOrderElementsOf(CLEARING);
    }
}
