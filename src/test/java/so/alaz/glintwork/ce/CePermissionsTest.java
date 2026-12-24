package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.GlintworkPlugin;
import so.alaz.glintwork.command.GlintworkCommand;
import so.alaz.glintwork.enchanter.KitGate;
import so.alaz.glintwork.item.SlotLimit;

class CePermissionsTest {

    /** The environment variable that names a folder with the sources of CrazyEnchantments 2.9.0. */
    private static final String SOURCE = "GLINTWORK_CE_SOURCE";
    private static final Pattern LITERAL = Pattern.compile("\"(crazyenchantments\\.[^\"]*)\"");
    private static final Pattern HELPER = Pattern.compile("hasPermission\\(\\s*\\w+\\s*,\\s*\"([^\"]+)\"");

    private final CePermissions table = CePermissions.load();
    private final CeAliases aliases = CeAliases.load();

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        yaml.loadFromString(text);
        return yaml;
    }

    private List<String> nodes(String key) {
        assertThat(table.match(key, aliases)).as(key).isInstanceOf(CePermissions.Nodes.class);
        return ((CePermissions.Nodes) table.match(key, aliases)).nodes();
    }

    @Test
    void everyGlintworkNodeOfTheTableIsInThePluginFile() throws Exception {
        YamlConfiguration plugin;
        try (InputStream stream = getClass().getResourceAsStream("/paper-plugin.yml")) {
            plugin = yaml(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
        Set<String> declared = plugin.getConfigurationSection("permissions").getKeys(false);

        assertThat(table.rows()).isNotEmpty().allSatisfy(row -> assertThat(row.nodes()).allSatisfy(node -> {
            if (node.contains("<")) {
                assertThat(Stream.of(SlotLimit.MAXIMUM_PERMISSION + "<n>", SlotLimit.BASE_PERMISSION + "<n>",
                    GlintworkPlugin.DENY + "<enchantment>", KitGate.PERMISSION + "<kit>")).as(row.source())
                    .contains(node);
            } else {
                assertThat(declared).as(row.source()).contains(node);
            }
        }));
    }

    @Test
    void theTableHoldsEveryPermissionCrazyEnchantmentsReads() {
        assertThat(table.rows()).extracting(CePermissions.Row::source).containsExactly(
            "crazyenchantments.gui", "crazyenchantments.help", "crazyenchantments.info", "crazyenchantments.limit",
            "crazyenchantments.tinker", "crazyenchantments.tinker.others", "crazyenchantments.blacksmith",
            "crazyenchantments.blacksmith.others", "crazyenchantments.add", "crazyenchantments.remove",
            "crazyenchantments.book", "crazyenchantments.lostbook", "crazyenchantments.dust",
            "crazyenchantments.scroll", "crazyenchantments.scrambler", "crazyenchantments.slotcrystal",
            "crazyenchantments.crystal", "crazyenchantments.bottle", "crazyenchantments.reload",
            "crazyenchantments.check", "crazyenchantments.spawn", "crazyenchantments.debug",
            "crazyenchantments.migrate", "crazyenchantments.bypass.aura", "crazyenchantments.bypass.wings",
            "crazyenchantments.bypass.limit", "crazyenchantments.bypass.protectioncrystal",
            "crazyenchantments.bypass.gkitz", "crazyenchantments.limit.<n>", "crazyenchantments.base-limit.<n>",
            "crazyenchantments.<enchantment>.deny", "crazyenchantments.admin", "crazyenchantments.player.*",
            "crazyenchantments.admin.*", "crazyenchantments.gkitz", "crazyenchantments.gkitz.<kit>",
            "crazyenchantments.gkitz.reset", "crazyenchantments.gkitz.use", "crazyenchantments.gkitz.give",
            "crazyenchantments.reset", "crazyenchantments.access");
        assertThat(table.rows()).hasSize(41).allSatisfy(row ->
            assertThat(row.source()).startsWith(CePermissions.PREFIX));
    }

    @Test
    void theTableHoldsEveryPermissionInTheSourcesOfCrazyEnchantments() throws Exception {
        String source = System.getenv(SOURCE);
        assumeTrue(source != null && !source.isBlank(), SOURCE + " names no folder");
        Set<String> read = new TreeSet<>();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(Path.of(source))) {
            files = walk.filter(Files::isRegularFile).toList();
        }
        for (Path file : files) {
            String name = file.getFileName().toString();
            if (name.endsWith(".java")) {
                String text = Files.readString(file);
                Matcher literal = LITERAL.matcher(text);
                while (literal.find()) {
                    read.add(literal.group(1));
                }
                Matcher helper = HELPER.matcher(text);
                while (helper.find()) {
                    read.add(CePermissions.PREFIX + helper.group(1));
                }
            } else if (name.equals("plugin.yml")) {
                ConfigurationSection permissions = yaml(Files.readString(file)).getConfigurationSection("permissions");
                for (String permission : permissions.getKeys(false)) {
                    read.add(permission);
                    ConfigurationSection children = permissions.getConfigurationSection(permission + "/children");
                    if (children != null) {
                        read.addAll(children.getKeys(false));
                    }
                }
            }
        }
        Map<String, String> varying = Map.of("crazyenchantments.%s.deny", "crazyenchantments.<enchantment>.deny",
            "crazyenchantments.limit.", "crazyenchantments.limit.<n>",
            "crazyenchantments.base-limit.", "crazyenchantments.base-limit.<n>",
            "crazyenchantments.gkitz.", "crazyenchantments.gkitz.<kit>");
        read.remove(CePermissions.PREFIX);

        assertThat(read).hasSizeGreaterThan(30);
        assertThat(table.rows()).extracting(CePermissions.Row::source)
            .containsAll(read.stream().map(key -> varying.getOrDefault(key, key)).toList());
    }

    @Test
    void aPermissionOfTheTableGivesItsGlintworkPermissions() {
        assertThat(nodes("crazyenchantments.book")).containsExactly("glintwork.admin.book");
        assertThat(nodes("CrazyEnchantments.Book")).containsExactly("glintwork.admin.book");
        assertThat(nodes("crazyenchantments.player.*")).containsExactly("glintwork.player.tinkerer",
            "glintwork.player.blacksmith", "glintwork.player.shop", "glintwork.player.limit",
            "glintwork.player.info", "glintwork.player.kits");
        assertThat(nodes("crazyenchantments.admin")).containsExactly("glintwork.bypass.aura");
    }

    @Test
    void aPermissionWithoutAGlintworkOneGivesNone() {
        assertThat(List.of("crazyenchantments.spawn", "crazyenchantments.bypass.limit", "crazyenchantments.gkitz.give",
            "crazyenchantments.access"))
            .allSatisfy(key -> assertThat(table.match(key, aliases)).as(key).isEqualTo(new CePermissions.None()));
    }

    @Test
    void aLimitCarriesItsNumberAndANumberGlintworkDoesNotReadIsNamed() {
        assertThat(nodes("crazyenchantments.limit.5")).containsExactly("glintwork.limit.5");
        assertThat(nodes("crazyenchantments.limit.007")).containsExactly("glintwork.limit.7");
        assertThat(nodes("crazyenchantments.base-limit.3")).containsExactly("glintwork.base-limit.3");
        assertThat(nodes("crazyenchantments.limit.1000")).containsExactly("glintwork.limit.1000");
        assertThat(table.match("crazyenchantments.limit.2000", aliases)).isEqualTo(new CePermissions.Number());
        assertThat(table.match("crazyenchantments.base-limit.many", aliases)).isEqualTo(new CePermissions.Number());
    }

    @Test
    void aDeniedEnchantmentCarriesItsGlintworkIdAndAnUnknownOneIsNamed() {
        assertThat(nodes("crazyenchantments.gears.deny")).containsExactly("glintwork.deny.gears");
        assertThat(nodes("crazyenchantments.Sticky-Shot.deny")).containsExactly("glintwork.deny.sticky_shot");
        assertThat(table.match("crazyenchantments.nothing.deny", aliases))
            .isEqualTo(new CePermissions.Enchantment("nothing"));
    }

    @Test
    void aWildcardInPlaceOfANumberOrAnEnchantmentIsAWildcard() {
        assertThat(List.of("crazyenchantments.limit.*", "crazyenchantments.base-limit.*", "crazyenchantments.*.deny",
            "CrazyEnchantments.Limit.*"))
            .allSatisfy(key -> assertThat(table.match(key, aliases)).as(key).isEqualTo(new CePermissions.Wildcard()));
        assertThat(nodes("crazyenchantments.gkitz.*")).containsExactly("glintwork.kit.*");
    }

    @Test
    void aKitPermissionCarriesTheIdOfItsKitAndAnExactRowComesFirst() {
        assertThat(nodes("crazyenchantments.gkitz")).containsExactly("glintwork.player.kits");
        assertThat(nodes("crazyenchantments.gkitz.PeaceKeeper")).containsExactly("glintwork.kit.peacekeeper");
        assertThat(nodes("crazyenchantments.gkitz.night-raid")).containsExactly("glintwork.kit.night_raid");
        assertThat(nodes("crazyenchantments.gkitz.1st")).containsExactly("glintwork.kit.kit_1st");
        assertThat(nodes("crazyenchantments.gkitz.reset")).containsExactly("glintwork.admin.kits.reset");
        assertThat(nodes("crazyenchantments.gkitz.use")).containsExactly("glintwork.admin.kits.claim");
        assertThat(table.match("crazyenchantments.gkitz.give", aliases)).isEqualTo(new CePermissions.None());
        assertThat(nodes("crazyenchantments.bypass.gkitz")).containsExactly("glintwork.bypass.kit-cooldown",
            "glintwork.kit.*");
        assertThat(nodes("crazyenchantments.admin.*")).contains("glintwork.bypass.kit-cooldown", "glintwork.kit.*");
    }

    @Test
    void aWildcardAndAPermissionCrazyEnchantmentsDoesNotReadAreToldApart() {
        assertThat(table.match("crazyenchantments.*", aliases)).isEqualTo(new CePermissions.Wildcard());
        assertThat(table.match("crazyenchantments.bypass.*", aliases)).isEqualTo(new CePermissions.Wildcard());
        assertThat(table.match("crazyenchantments.typo", aliases)).isEqualTo(new CePermissions.Unread());
        assertThat(table.match("crazyenchantments.a.b.deny", aliases)).isEqualTo(new CePermissions.Unread());
        assertThat(table.match("crazyenchantments.limit.5.deny", aliases)).isEqualTo(new CePermissions.Unread());
        assertThat(table.match("typo", aliases)).isEqualTo(new CePermissions.Unread());
    }

    @Test
    void noCommandOfCrazyEnchantmentsMapsToAPermissionItsAliasDoesNotAskFor() {
        Map<String, String> commands = Map.ofEntries(
            Map.entry("crazyenchantments.gui", GlintworkCommand.SHOP),
            Map.entry("crazyenchantments.help", GlintworkCommand.HELP),
            Map.entry("crazyenchantments.info", GlintworkCommand.INFO),
            Map.entry("crazyenchantments.limit", GlintworkCommand.LIMIT),
            Map.entry("crazyenchantments.tinker", GlintworkCommand.TINKERER),
            Map.entry("crazyenchantments.tinker.others", GlintworkCommand.TINKERER_OTHERS),
            Map.entry("crazyenchantments.blacksmith", GlintworkCommand.BLACKSMITH),
            Map.entry("crazyenchantments.blacksmith.others", GlintworkCommand.BLACKSMITH_OTHERS),
            Map.entry("crazyenchantments.add", GlintworkCommand.ADMIN + "add"),
            Map.entry("crazyenchantments.remove", GlintworkCommand.ADMIN + "remove"),
            Map.entry("crazyenchantments.book", GlintworkCommand.ADMIN + "book"),
            Map.entry("crazyenchantments.lostbook", GlintworkCommand.ADMIN + "lostbook"),
            Map.entry("crazyenchantments.dust", GlintworkCommand.ADMIN + "dust"),
            Map.entry("crazyenchantments.scroll", GlintworkCommand.ADMIN + "scroll"),
            Map.entry("crazyenchantments.scrambler", GlintworkCommand.ADMIN + "scrambler"),
            Map.entry("crazyenchantments.slotcrystal", GlintworkCommand.ADMIN + "slotcrystal"),
            Map.entry("crazyenchantments.crystal", GlintworkCommand.ADMIN + "protectioncrystal"),
            Map.entry("crazyenchantments.bottle", GlintworkCommand.ADMIN + "xpbottle"),
            Map.entry("crazyenchantments.reload", GlintworkCommand.ADMIN + "reload"),
            Map.entry("crazyenchantments.check", GlintworkCommand.ADMIN + "inspect"),
            Map.entry("crazyenchantments.gkitz", "glintwork.player.kits"),
            Map.entry("crazyenchantments.gkitz.use", GlintworkCommand.KITS + "claim"),
            Map.entry("crazyenchantments.gkitz.reset", GlintworkCommand.KITS + "reset"));

        commands.forEach((permission, node) -> assertThat(nodes(permission)).as(permission).containsExactly(node));
        assertThat(GlintworkCommand.ADMIN_COMMANDS).contains("add", "remove", "book", "lostbook", "dust", "scroll",
            "scrambler", "slotcrystal", "protectioncrystal", "xpbottle", "reload", "inspect");
    }

    @Test
    void theShownTableKeepsTheOrderOfTheFileAndNamesWhatHasNoPermission() {
        assertThat(table.table()).hasSize(41).startsWith("crazyenchantments.gui: glintwork.player.shop")
            .contains("crazyenchantments.spawn: none", "crazyenchantments.admin.*: glintwork.admin.blacksmith,"
                + " glintwork.bypass.aura, glintwork.bypass.wings, glintwork.bypass.kit-cooldown, glintwork.kit.*",
                "crazyenchantments.gkitz.give: none")
            .endsWith("crazyenchantments.access: none");
    }

    @Test
    void aTableSkipsCommentsAndBlankLinesAndRefusesALineWithoutAValue() {
        CePermissions small = CePermissions.of(List.of("# a comment", "", " a.b = x.y , x.z ", "a.c=none"));

        assertThat(small.rows()).containsExactly(new CePermissions.Row("a.b", List.of("x.y", "x.z")),
            new CePermissions.Row("a.c", List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> CePermissions.of(List.of("a.b")));
    }
}
