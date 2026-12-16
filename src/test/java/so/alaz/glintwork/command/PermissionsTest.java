package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class PermissionsTest {

    @Test
    void theTinkererPermissionIsAPlayerPermissionThatEveryoneHas() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(GlintworkCommand.TINKERER).isEqualTo("glintwork.player.tinkerer");
        assertThat(yaml.getBoolean("permissions/glintwork.player.*/children/" + GlintworkCommand.TINKERER)).isTrue();
        assertThat(yaml.getBoolean("permissions/" + GlintworkCommand.TINKERER + "/default")).isTrue();
        assertThat(yaml.contains("permissions/glintwork.tinkerer")).isFalse();
    }

    @Test
    void everyPlayerCommandHasAPlayerPermissionThatEveryoneHas() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(GlintworkCommand.PLAYER_COMMANDS).allSatisfy(name -> {
            String permission = "glintwork.player." + name;
            assertThat(yaml.getBoolean("permissions/glintwork.player.*/children/" + permission)).isTrue();
            assertThat(yaml.getBoolean("permissions/" + permission + "/default")).isTrue();
        });
        assertThat(GlintworkCommand.BLACKSMITH).isEqualTo("glintwork.player.blacksmith");
    }
}
