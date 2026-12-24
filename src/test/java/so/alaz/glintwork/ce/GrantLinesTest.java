package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GrantLinesTest {

    private final CePermissions table = CePermissions.load();
    private final CeAliases aliases = CeAliases.load();

    private static GrantLines.Held group(String name, String key) {
        return new GrantLines.Held(true, name, key, true, false, Map.of());
    }

    private static GrantLines.Held user(String name, String key) {
        return new GrantLines.Held(false, name, key, true, false, Map.of());
    }

    private List<String> lines(GrantLines.Held... held) {
        return GrantLines.of(List.of(held), table, aliases);
    }

    @Test
    void aGroupAndAPlayerWhoHoldAPermissionGetACommandEach() {
        assertThat(lines(user("Steve", "crazyenchantments.book"), group("vip", "crazyenchantments.tinker")))
            .containsExactly("lp group vip permission set glintwork.player.tinkerer true",
                "lp user Steve permission set glintwork.admin.book true");
    }

    @Test
    void aNegatedPermissionIsCarriedAsFalse() {
        assertThat(lines(new GrantLines.Held(true, "default", "crazyenchantments.gui", false, false, Map.of())))
            .containsExactly("lp group default permission set glintwork.player.shop false");
    }

    @Test
    void theContextsOfAPermissionFollowItsCommandInOrder() {
        assertThat(lines(new GrantLines.Held(true, "vip", "crazyenchantments.blacksmith", true, false,
            Map.of("world", Set.of("nether", "end"), "server", Set.of("survival")))))
            .containsExactly("lp group vip permission set glintwork.player.blacksmith true server=survival world=end"
                + " world=nether");
    }

    @Test
    void aContextWithASpaceIsPutInQuotes() {
        assertThat(lines(new GrantLines.Held(false, "Steve", "crazyenchantments.info", true, false,
            Map.of("world", Set.of("the end")))))
            .containsExactly("lp user Steve permission set glintwork.player.info true \"world=the end\"");
    }

    @Test
    void twoPermissionsThatStandForTheSameOneGiveOneCommand() {
        assertThat(lines(group("staff", "crazyenchantments.admin.*"), group("staff", "crazyenchantments.bypass.aura"),
            group("staff", "crazyenchantments.admin")))
            .containsExactly("lp group staff permission set glintwork.bypass.aura true",
                "lp group staff permission set glintwork.admin.blacksmith true",
                "lp group staff permission set glintwork.bypass.wings true",
                "lp group staff permission set glintwork.bypass.kit-cooldown true",
                "lp group staff permission set glintwork.kit.* true");
    }

    @Test
    void aLimitAndADeniedEnchantmentCarryTheirNumberAndId() {
        assertThat(lines(group("vip", "crazyenchantments.limit.7"), group("vip", "crazyenchantments.base-limit.4"),
            group("new", "crazyenchantments.sticky-shot.deny")))
            .containsExactly("lp group new permission set glintwork.deny.sticky_shot true",
                "lp group vip permission set glintwork.base-limit.4 true",
                "lp group vip permission set glintwork.limit.7 true");
    }

    @Test
    void whatGetsNoCommandGetsALineThatSaysWhy() {
        assertThat(lines(new GrantLines.Held(true, "vip", "crazyenchantments.book", true, true, Map.of()),
            group("vip", "crazyenchantments.*"), group("vip", "crazyenchantments.gkitz.give"),
            group("vip", "crazyenchantments.limit.5000"), group("vip", "crazyenchantments.nothing.deny"),
            user("Steve", "crazyenchantments.typo")))
            .containsExactly(
                "group vip holds crazyenchantments.*: a wildcard has no line. Give the Glintwork permissions it"
                    + " should stand for by hand.",
                "group vip holds crazyenchantments.book for a limited time: no line is written for it.",
                "group vip holds crazyenchantments.gkitz.give: no Glintwork permission stands for it.",
                "group vip holds crazyenchantments.limit.5000: Glintwork reads a number from 0 to 1000. Give"
                    + " glintwork.limit.<n> or glintwork.base-limit.<n> by hand.",
                "group vip holds crazyenchantments.nothing.deny: nothing is not an enchantment of CrazyEnchantments"
                    + " 2.9.0.",
                "user Steve holds crazyenchantments.typo: CrazyEnchantments 2.9.0 does not read it.");
    }

    @Test
    void commandsComeBeforeTheOtherLinesAndGroupsBeforePlayers() {
        assertThat(lines(user("Alex", "crazyenchantments.gkitz.give"), user("Alex", "crazyenchantments.add"),
            group("b", "crazyenchantments.spawn"), group("b", "crazyenchantments.dust"),
            group("a", "crazyenchantments.scroll")))
            .containsExactly("lp group a permission set glintwork.admin.scroll true",
                "lp group b permission set glintwork.admin.dust true",
                "lp user Alex permission set glintwork.admin.add true",
                "group b holds crazyenchantments.spawn: no Glintwork permission stands for it.",
                "user Alex holds crazyenchantments.gkitz.give: no Glintwork permission stands for it.");
    }

    @Test
    void nothingHeldGivesNoLine() {
        assertThat(GrantLines.of(List.of(), table, aliases)).isEmpty();
    }
}
