package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.config.EnchantSettings;

class SlotLimitTest {

    private static final EnchantSettings SETTINGS = new EnchantSettings(3, 10, false, false, false);

    @Test
    void withoutALimitPermissionBothNumbersComeFromTheSettings() {
        SlotLimit slots = SlotLimit.of(SETTINGS, 0, List.of("glintwork.player.shop"));

        assertThat(slots).isEqualTo(new SlotLimit(3, "enchanting.base-limit", 0, 10, "enchanting.limit"));
        assertThat(slots.limit()).isEqualTo(3);
        assertThat(slots.baseFromPermission()).isFalse();
        assertThat(slots.maximumFromPermission()).isFalse();
        assertThat(slots.room()).isTrue();
    }

    @Test
    void theHighestNumberOfEachPermissionWinsWhenItIsAboveTheSetting() {
        SlotLimit slots = SlotLimit.of(SETTINGS, 0, List.of("glintwork.limit.15", "glintwork.limit.12",
            "glintwork.base-limit.1", "glintwork.base-limit.6", "glintwork.limit.4", "glintwork.base-limit.5"));

        assertThat(slots).isEqualTo(new SlotLimit(6, "glintwork.base-limit.6", 0, 15, "glintwork.limit.15"));
        assertThat(slots.baseFromPermission()).isTrue();
        assertThat(slots.maximumFromPermission()).isTrue();
        assertThat(slots.maximumFromBase()).isFalse();
        assertThat(slots.limit()).isEqualTo(6);
    }

    @Test
    void theFreePlacesNeverGoBelowZero() {
        SlotLimit slots = new SlotLimit(8, SlotLimit.BASE_KEY, -1, 10, SlotLimit.MAXIMUM_KEY);

        assertThat(slots.free(3)).isEqualTo(4);
        assertThat(slots.free(7)).isZero();
        assertThat(slots.free(9)).isZero();
        assertThat(new SlotLimit(8, SlotLimit.BASE_KEY, 5, 10, SlotLimit.MAXIMUM_KEY).free(0)).isEqualTo(10);
    }

    @Test
    void aPermissionAtOrBelowTheSettingChangesNothing() {
        SlotLimit slots = SlotLimit.of(SETTINGS, 0, List.of("glintwork.limit.5", "glintwork.limit.0",
            "glintwork.limit.10", "glintwork.base-limit.3", "glintwork.base-limit.1"));

        assertThat(slots).isEqualTo(new SlotLimit(3, "enchanting.base-limit", 0, 10, "enchanting.limit"));
        assertThat(slots.baseFromPermission()).isFalse();
        assertThat(slots.maximumFromPermission()).isFalse();
        assertThat(SlotLimit.of(SETTINGS, 0, List.of("glintwork.limit.0")).limit()).isEqualTo(3);
    }

    @Test
    void aBaseAboveTheMaximumLiftsTheMaximumToTheBase() {
        SlotLimit lifted = SlotLimit.of(SETTINGS, 0, List.of("glintwork.base-limit.12"));

        assertThat(lifted).isEqualTo(new SlotLimit(12, "glintwork.base-limit.12", 0, 12, "glintwork.base-limit.12"));
        assertThat(lifted.limit()).isEqualTo(12);
        assertThat(lifted.room()).isFalse();
        assertThat(lifted.maximumFromBase()).isTrue();
        assertThat(lifted.maximumFromPermission()).isFalse();
        assertThat(SlotLimit.of(SETTINGS, -3, List.of("glintwork.base-limit.12")).limit()).isEqualTo(9);
        assertThat(SlotLimit.of(SETTINGS, -3, List.of("glintwork.base-limit.12")).room()).isTrue();

        SlotLimit raised = SlotLimit.of(SETTINGS, 5, List.of("glintwork.base-limit.12", "glintwork.limit.14"));
        assertThat(raised).isEqualTo(new SlotLimit(12, "glintwork.base-limit.12", 5, 14, "glintwork.limit.14"));
        assertThat(raised.limit()).isEqualTo(14);
        assertThat(raised.maximumFromBase()).isFalse();

        SlotLimit config = SlotLimit.of(new EnchantSettings(12, 10, false, false, false), 0, List.of());
        assertThat(config).isEqualTo(new SlotLimit(12, "enchanting.base-limit", 0, 12, "enchanting.base-limit"));
        assertThat(config.maximumFromBase()).isTrue();
        assertThat(config.maximumFromPermission()).isFalse();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"glintwork.limit.", "glintwork.limit.five", "glintwork.limit.-1", "glintwork.limit.+5",
        "glintwork.limit.1001", "glintwork.limit.5.5", "glintwork.limit.5 ", "glintwork.limit.check",
        "glintwork.limit.00005", "glintwork.limit.*", "glintwork.limits.5", "other.limit.5", "glintwork.limit.٥"})
    void aMalformedLimitPermissionIsNotRead(String permission) {
        assertThat(SlotLimit.number(SlotLimit.MAXIMUM_PERMISSION, permission)).isEmpty();
        assertThat(SlotLimit.of(SETTINGS, 0, List.of(permission)).maximumSource()).isEqualTo("enchanting.limit");
    }

    @Test
    void aWellFormedNumberIsReadWithoutRegardToCaseAndWithinTheRange() {
        assertThat(SlotLimit.number(SlotLimit.MAXIMUM_PERMISSION, "GLINTWORK.LIMIT.6")).isEqualTo(OptionalInt.of(6));
        assertThat(SlotLimit.number(SlotLimit.MAXIMUM_PERMISSION, "glintwork.limit.0007")).isEqualTo(OptionalInt.of(7));
        assertThat(SlotLimit.number(SlotLimit.MAXIMUM_PERMISSION, "glintwork.limit.1000"))
            .isEqualTo(OptionalInt.of(SlotLimit.HIGHEST));
        assertThat(SlotLimit.number(SlotLimit.BASE_PERMISSION, "glintwork.limit.5")).isEmpty();
        assertThat(SlotLimit.number(SlotLimit.MAXIMUM_PERMISSION, "glintwork.base-limit.5")).isEmpty();
    }

    @Test
    void theLimitIsTheLowerOfTheAdjustedBaseAndTheMaximumAndNeverBelowZero() {
        assertThat(new SlotLimit(8, "a", 2, 10, "b").limit()).isEqualTo(10);
        assertThat(new SlotLimit(8, "a", 2, 10, "b").room()).isFalse();
        assertThat(new SlotLimit(8, "a", 1, 10, "b").limit()).isEqualTo(9);
        assertThat(new SlotLimit(8, "a", 1, 10, "b").room()).isTrue();
        assertThat(new SlotLimit(8, "a", 5, 10, "b").limit()).isEqualTo(10);
        assertThat(new SlotLimit(8, "a", -3, 10, "b").limit()).isEqualTo(5);
        assertThat(new SlotLimit(2, "a", -5, 10, "b").limit()).isZero();
        assertThat(new SlotLimit(2, "a", -5, 10, "b").room()).isTrue();
        assertThat(new SlotLimit(1000, "a", Integer.MAX_VALUE, 1000, "b").limit()).isEqualTo(1000);
        assertThat(new SlotLimit(1000, "a", Integer.MAX_VALUE, 1000, "b").room()).isFalse();
        assertThat(new SlotLimit(0, "a", Integer.MIN_VALUE, 1000, "b").limit()).isZero();
        assertThat(new SlotLimit(12, "a", 0, 10, "b").limit()).isEqualTo(10);
        assertThatNullPointerException().isThrownBy(() -> new SlotLimit(1, null, 0, 1, "b"));
        assertThatNullPointerException().isThrownBy(() -> new SlotLimit(1, "a", 0, 1, null));
    }

    private static CommandSender sender(String name, Map<String, Boolean> held) {
        return (CommandSender) Proxy.newProxyInstance(SlotLimitTest.class.getClassLoader(),
            new Class<?>[] {CommandSender.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "getName" -> name;
                case "isPermissionSet" -> held.containsKey((String) arguments[0]);
                case "hasPermission" -> held.getOrDefault((String) arguments[0], false);
                case "getEffectivePermissions" -> held.entrySet().stream().map(entry ->
                    new PermissionAttachmentInfo((CommandSender) proxy, entry.getKey(), null, entry.getValue()))
                    .collect(java.util.stream.Collectors.toSet());
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }

    @Test
    void anApplicantListsOnlyThePermissionsItHoldsWithTheValueTrue() {
        Map<String, Boolean> held = Map.of("glintwork.limit.15", false, "glintwork.limit.13", true,
            "glintwork.base-limit.4", true);
        CommandSender sender = sender("Kai", held);

        Applicant applicant = Applicant.of(sender);

        assertThat(applicant.name()).isEqualTo("Kai");
        assertThat(applicant.has("glintwork.limit.13")).isTrue();
        assertThat(applicant.has("glintwork.limit.15")).isFalse();
        assertThat(Set.copyOf(applicant.granted())).containsExactlyInAnyOrder("glintwork.limit.13",
            "glintwork.base-limit.4");
        assertThat(SlotLimit.of(SETTINGS, 0, applicant.granted()))
            .isEqualTo(new SlotLimit(4, "glintwork.base-limit.4", 0, 13, "glintwork.limit.13"));
        assertThat(Applicant.of("Alex", permission -> true).granted()).isEmpty();
        assertThat(Applicant.SYSTEM.granted()).isEmpty();
    }

    @Test
    void anApplicantOnAnItemAnotherPlayerHoldsHasTheLimitNumbersOfTheHolder() {
        CommandSender moderator = sender("Mod", Map.of(Eligibility.BYPASS, true, "glintwork.limit.20", true));
        CommandSender steve = sender("Steve", Map.of("glintwork.base-limit.15", true, "glintwork.limit.15", true,
            Eligibility.BYPASS, false));

        Applicant applicant = Applicant.of(moderator, steve);

        assertThat(applicant.name()).isEqualTo("Mod");
        assertThat(applicant.has(Eligibility.BYPASS)).isTrue();
        assertThat(Set.copyOf(applicant.granted())).containsExactlyInAnyOrder("glintwork.base-limit.15",
            "glintwork.limit.15");
        assertThat(SlotLimit.of(EnchantSettings.DEFAULTS, 0, applicant.granted()).limit()).isEqualTo(15);
        assertThat(Applicant.of(steve, moderator).has(Eligibility.BYPASS)).isFalse();
        assertThat(SlotLimit.of(EnchantSettings.DEFAULTS, 0, Applicant.of(steve, moderator).granted()).maximum())
            .isEqualTo(20);
    }

    @Test
    void aMaximumOfZeroLeavesNoRoomWhateverTheSlotValue() {
        SlotLimit none = SlotLimit.of(new EnchantSettings(0, 0, false, false, false), -2, List.of());

        assertThat(none.limit()).isZero();
        assertThat(none.room()).isFalse();
    }
}
