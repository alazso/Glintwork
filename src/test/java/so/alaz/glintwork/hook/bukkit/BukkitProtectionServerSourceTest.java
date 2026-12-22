package so.alaz.glintwork.hook.bukkit;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class BukkitProtectionServerSourceTest {

    /** The one spawn allowed: the overload whose third argument turns the random traits of a mob off. */
    private static final String PLAIN_SPAWN = "world.spawn(place, type, false, setup)";
    /** A spawn asked of a world in any form. */
    private static final Pattern SPAWN = Pattern.compile("\\.spawn(Entity)?\\(");

    @Test
    void theOnlySpawnAsksForAMobWithoutRandomTraits() throws Exception {
        Path file = Path.of("src/main/java/so/alaz/glintwork/hook/bukkit/BukkitProtectionServer.java");
        assertThat(file).isRegularFile();
        String text = Files.readString(file);

        assertThat(text.split(Pattern.quote(PLAIN_SPAWN), -1)).hasSize(2);
        assertThat(SPAWN.matcher(text.replace(PLAIN_SPAWN, "")).find()).isFalse();
        assertThat(text).doesNotContain("SpawnReason");
        assertThat(SPAWN.matcher("world.spawn(place, type, CreatureSpawnEvent.SpawnReason.CUSTOM, setup)").find())
            .isTrue();
        assertThat(SPAWN.matcher("world.spawn(place, type, true, setup)").find()).isTrue();
        assertThat(SPAWN.matcher("world.spawnEntity(place, EntityType.ZOMBIE)").find()).isTrue();
    }
}
