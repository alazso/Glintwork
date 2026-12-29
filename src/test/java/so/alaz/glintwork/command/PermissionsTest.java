package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.ce.CeFinalize;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.glintwork.enchanter.KitGate;
import so.alaz.glintwork.gui.DefinitionEditMenu;
import so.alaz.glintwork.gui.DefinitionsMenu;
import so.alaz.glintwork.gui.ShopKind;
import so.alaz.glintwork.mechanic.Aura;
import so.alaz.glintwork.mechanic.Flight;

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

    @Test
    void everyAdminCommandHasAnOperatorPermissionUnderTheAdminWildcard() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(GlintworkCommand.ADMIN_COMMANDS).contains("definitions").allSatisfy(name -> {
            String permission = GlintworkCommand.ADMIN + name;
            assertThat(yaml.getBoolean("permissions/glintwork.admin.*/children/" + permission)).isTrue();
            assertThat(yaml.getString("permissions/" + permission + "/default")).isEqualTo("op");
            assertThat(yaml.getString("permissions/" + permission + "/description")).contains("/glintwork " + name);
            assertThat(yaml.contains("permissions/glintwork.player.*/children/" + permission)).isFalse();
        });
        assertThat(DefinitionsMenu.PERMISSION).isEqualTo(GlintworkCommand.ADMIN + "definitions");
    }

    @Test
    void editingTheEnchantmentFilesIsAnOperatorPermissionUnderTheAdminWildcard() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
        String permission = DefinitionEditMenu.PERMISSION;

        assertThat(permission).isEqualTo(DefinitionsMenu.PERMISSION + ".edit");
        assertThat(yaml.getBoolean("permissions/glintwork.admin.*/children/" + permission)).isTrue();
        assertThat(yaml.getString("permissions/" + permission + "/default")).isEqualTo("op");
        assertThat(yaml.contains("permissions/glintwork.player.*/children/" + permission)).isFalse();
        assertThat(DefinitionEditMenu.RELOAD).isEqualTo(GlintworkCommand.ADMIN + "reload");
    }

    @Test
    void theKitMenuIsAPlayerPermissionThatEveryoneHas() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(GlintworkCommand.PLAYER_COMMANDS).contains("kits");
        assertThat(yaml.getBoolean("permissions/glintwork.player.*/children/glintwork.player.kits")).isTrue();
        assertThat(yaml.getBoolean("permissions/glintwork.player.kits/default")).isTrue();
        assertThat(yaml.getString("permissions/glintwork.player.kits/description")).contains("/glintwork kits",
            "glintwork.kit.<id>");
        assertThat(yaml.contains("permissions/glintwork.admin.*/children/glintwork.player.kits")).isFalse();
    }

    @Test
    void openingAMenuForAnotherPlayerIsAnAdminPermissionOfOperators() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(GlintworkCommand.TINKERER_OTHERS).isEqualTo("glintwork.admin.tinkerer");
        assertThat(GlintworkCommand.BLACKSMITH_OTHERS).isEqualTo("glintwork.admin.blacksmith");
        for (String permission : List.of(GlintworkCommand.TINKERER_OTHERS, GlintworkCommand.BLACKSMITH_OTHERS)) {
            assertThat(yaml.getBoolean("permissions/glintwork.admin.*/children/" + permission)).isTrue();
            assertThat(yaml.getString("permissions/" + permission + "/default")).isEqualTo("op");
            assertThat(yaml.getString("permissions/" + permission + "/description")).contains("for another player");
            assertThat(yaml.contains("permissions/glintwork.player.*/children/" + permission)).isFalse();
        }
    }

    @Test
    void luckPermsIsASoftDependency() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(yaml.getString("dependencies/server/LuckPerms/load")).isEqualTo("BEFORE");
        assertThat(yaml.getBoolean("dependencies/server/LuckPerms/required", true)).isFalse();
    }

    @Test
    void everyButtonOfAnItemOfTheShopHasAPlayerPermissionThatEveryoneHas() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        for (String button : List.of(ShopKind.LOST_BOOKS, ShopKind.DUST, ShopKind.SCROLLS, ShopKind.CRYSTALS,
            ShopKind.SCRAMBLER)) {
            String permission = ShopKind.permission(button);
            assertThat(permission).isEqualTo("glintwork.player.shop." + button);
            assertThat(yaml.getBoolean("permissions/glintwork.player.*/children/" + permission)).isTrue();
            assertThat(yaml.getBoolean("permissions/" + permission + "/default")).isTrue();
            assertThat(yaml.getString("permissions/" + permission + "/description")).isNotBlank();
        }
    }

    @Test
    void bypassAuraDefaultsToFalseAndIsNotUnderAdmin() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(Aura.BYPASS).isEqualTo("glintwork.bypass.aura");
        assertThat(yaml.getString("permissions/" + Aura.BYPASS + "/default")).isEqualTo("false");
        assertThat(yaml.getString("permissions/" + Aura.BYPASS + "/description")).contains("aura_potion", "aura_fire",
            "Operators do not have it");
        assertThat(yaml.getConfigurationSection("permissions").getKeys(false)).allSatisfy(permission ->
            assertThat(yaml.contains("permissions/" + permission + "/children/" + Aura.BYPASS)).as(permission)
                .isFalse());
    }

    @Test
    void bypassWingsDefaultsToFalseAndIsNotUnderAdmin() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(Flight.BYPASS).isEqualTo("glintwork.bypass.wings");
        assertThat(yaml.getString("permissions/" + Flight.BYPASS + "/default")).isEqualTo("false");
        assertThat(yaml.getString("permissions/" + Flight.BYPASS + "/description")).contains("flight",
            "Operators do not have it");
        assertThat(yaml.getConfigurationSection("permissions").getKeys(false)).allSatisfy(permission ->
            assertThat(yaml.contains("permissions/" + permission + "/children/" + Flight.BYPASS)).as(permission)
                .isFalse());
    }

    @Test
    void theFinalizePermissionIsOpOnlyAndAChildOfAdmin() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(GlintworkCommand.FINALIZE).isEqualTo("glintwork.admin.import.finalize");
        assertThat(yaml.getString("permissions/" + GlintworkCommand.FINALIZE + "/default")).isEqualTo("op");
        assertThat(yaml.getString("permissions/" + GlintworkCommand.FINALIZE + "/description"))
            .contains("glintwork.admin.import ", "CrazyEnchantments");
        assertThat(yaml.getBoolean("permissions/glintwork.admin.*/children/" + GlintworkCommand.FINALIZE)).isTrue();
        assertThat(yaml.contains("permissions/glintwork.player.*/children/" + GlintworkCommand.FINALIZE)).isFalse();
        assertThat(yaml.contains("permissions/glintwork.admin.import/children")).isFalse();
    }

    @Test
    void everyResultOfTheFinalizeHasItsOwnMessage() {
        assertThat(java.util.Arrays.stream(CeFinalize.Result.values()).map(GlintworkCommand::finalizeKey))
            .doesNotHaveDuplicates().allMatch(key -> key.startsWith("command.import.finalize."))
            .contains("command.import.finalize.done", "command.import.finalize.wrong-code");
    }

    @Test
    void theKitCommandsAreAdminPermissionsOfOperators() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(GlintworkCommand.KIT_COMMANDS).containsExactly("give", "claim", "reset");
        assertThat(GlintworkCommand.KITS).isEqualTo("glintwork.admin.kits.");
        for (String name : GlintworkCommand.KIT_COMMANDS) {
            String permission = GlintworkCommand.KITS + name;
            assertThat(yaml.getBoolean("permissions/glintwork.admin.*/children/" + permission)).as(name).isTrue();
            assertThat(yaml.getString("permissions/" + permission + "/default")).as(name).isEqualTo("op");
            assertThat(yaml.getString("permissions/" + permission + "/description")).as(name)
                .contains("/glintwork kits " + name);
            assertThat(yaml.contains("permissions/glintwork.player.*/children/" + permission)).as(name).isFalse();
        }
    }

    @Test
    void theKitPermissionDefaultsToOperatorsAndTheCooldownBypassToNobody() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(KitGate.ALL).isEqualTo("glintwork.kit.*");
        assertThat(yaml.getString("permissions/" + KitGate.ALL + "/default")).isEqualTo("op");
        assertThat(yaml.getString("permissions/" + KitGate.ALL + "/description")).contains("glintwork.kit.<id>");
        assertThat(KitGate.BYPASS).isEqualTo("glintwork.bypass.kit-cooldown");
        assertThat(yaml.getString("permissions/" + KitGate.BYPASS + "/default")).isEqualTo("false");
        assertThat(yaml.getString("permissions/" + KitGate.BYPASS + "/description"))
            .contains("Operators do not have it");
        assertThat(yaml.getConfigurationSection("permissions").getKeys(false)).allSatisfy(permission -> {
            assertThat(yaml.contains("permissions/" + permission + "/children/" + KitGate.BYPASS)).as(permission)
                .isFalse();
            assertThat(yaml.contains("permissions/" + permission + "/children/" + KitGate.ALL)).as(permission)
                .isFalse();
        });
    }

    @Test
    void everyAcquisitionSourceHasAPlayerPermissionThatEveryoneHas() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }

        assertThat(AcquisitionSource.values()).isNotEmpty().allSatisfy(source -> {
            String permission = source.permission();
            assertThat(permission).isEqualTo("glintwork.player.acquisition." + source.id());
            assertThat(yaml.contains("permissions/" + permission)).as(permission).isTrue();
            assertThat(yaml.getBoolean("permissions/" + permission + "/default")).as(permission).isTrue();
            assertThat(yaml.getBoolean("permissions/glintwork.player.*/children/" + permission)).as(permission)
                .isTrue();
            assertThat(yaml.getString("permissions/" + permission + "/description")).as(permission)
                .contains("acquisition." + source.id());
        });
    }
}
