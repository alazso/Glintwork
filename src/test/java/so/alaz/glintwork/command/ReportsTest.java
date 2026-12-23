package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.command.Reports.Standing;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.TraceLog;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ReviewEntry;
import so.alaz.glintwork.item.SlotLimit;
import so.alaz.glintwork.item.StoredEnchant;

class ReportsTest {

    private static StoredEnchant stored(boolean enabled, Slot... slots) {
        EnchantmentDefinition definition = new EnchantmentDefinition("viper", enabled, 3, Set.of("sword"),
            Set.of(slots), Set.of(), Set.of(), List.of(), List.of(), null);
        return new StoredEnchant("viper", 1, definition, enabled ? null : StoredEnchant.Inactive.DISABLED);
    }

    @Test
    void anEnchantmentStandsByItsFileItsSlotAndThePermission() {
        StoredEnchant unknown = new StoredEnchant("gone", 1, null, StoredEnchant.Inactive.MISSING);

        assertThat(Reports.standing(stored(true), Slot.MAIN_HAND, Slot.MAIN_HAND, false)).isEqualTo(Standing.ACTIVE);
        assertThat(Reports.standing(unknown, Slot.MAIN_HAND, Slot.MAIN_HAND, true)).isEqualTo(Standing.UNKNOWN);
        assertThat(Reports.standing(stored(false), Slot.MAIN_HAND, Slot.MAIN_HAND, true)).isEqualTo(Standing.DISABLED);
        assertThat(Reports.standing(stored(true), Slot.OFF_HAND, Slot.MAIN_HAND, true)).isEqualTo(Standing.WRONG_SLOT);
        assertThat(Reports.standing(stored(true), Slot.MAIN_HAND, null, false)).isEqualTo(Standing.WRONG_SLOT);
        assertThat(Reports.standing(stored(true, Slot.OFF_HAND), Slot.OFF_HAND, Slot.MAIN_HAND, false))
            .isEqualTo(Standing.ACTIVE);
        assertThat(Reports.standing(stored(true, Slot.OFF_HAND), Slot.MAIN_HAND, Slot.MAIN_HAND, false))
            .isEqualTo(Standing.WRONG_SLOT);
        assertThat(Reports.standing(stored(true), Slot.MAIN_HAND, Slot.MAIN_HAND, true)).isEqualTo(Standing.DENIED);
        assertThat(Standing.WRONG_SLOT.key()).isEqualTo("wrong_slot");
    }

    @Test
    void transactionLinesCarryEveryField() {
        ReviewEntry entry = new ReviewEntry("ABC234", Instant.parse("2026-03-04T12:00:00Z"),
            ExchangeOutcome.PAYMENT_UNKNOWN, new UUID(1, 2), "Steve", "shop", "money", "12.50", "give 1x book",
            "java.lang.IllegalStateException: lost");
        ZoneId berlin = ZoneId.of("Europe/Berlin");

        assertThat(Reports.transactions(List.of(), berlin)).isEmpty();
        assertThat(Reports.transactions(List.of(entry, entry), berlin)).hasSize(2).first().isEqualTo(Map.of(
            "reference", "ABC234", "time", "2026-03-04 13:00:00 +01:00", "outcome", "payment unknown",
            "player", "Steve", "kind", "shop", "currency", "money", "amount", "12.50", "items", "give 1x book",
            "error", "java.lang.IllegalStateException: lost"));
    }

    private static StoredEnchant triggered(Set<Slot> slots, String... triggers) {
        List<TriggerBinding> bindings = new ArrayList<>();
        for (String trigger : triggers) {
            bindings.add(new TriggerBinding(trigger, Scaled.constant(100), Duration.ZERO, false, false, Options.NONE,
                List.of(), List.of()));
        }
        return new StoredEnchant("venom", 1, new EnchantmentDefinition("venom", true, 3, Set.of("bow"), slots,
            Set.of(), Set.of(), bindings, List.of(), null), null);
    }

    @Test
    void anEnchantmentOfProjectileTriggersOnlyIsActiveInEitherHand() {
        StoredEnchant hit = triggered(Set.of(), "projectile_hit");
        StoredEnchant both = triggered(Set.of(Slot.MAIN_HAND), "projectile_launch", "projectile_hit");
        StoredEnchant mixed = triggered(Set.of(), "projectile_hit", "melee_hit");

        assertThat(Reports.standing(hit, Slot.OFF_HAND, Slot.MAIN_HAND, false)).isEqualTo(Standing.ACTIVE);
        assertThat(Reports.standing(hit, Slot.MAIN_HAND, Slot.MAIN_HAND, false)).isEqualTo(Standing.ACTIVE);
        assertThat(Reports.standing(both, Slot.OFF_HAND, Slot.MAIN_HAND, false)).isEqualTo(Standing.ACTIVE);
        assertThat(Reports.standing(hit, Slot.OFF_HAND, Slot.MAIN_HAND, true)).isEqualTo(Standing.DENIED);
        assertThat(Reports.standing(hit, Slot.HEAD, Slot.MAIN_HAND, false)).isEqualTo(Standing.WRONG_SLOT);
        assertThat(Reports.standing(mixed, Slot.OFF_HAND, Slot.MAIN_HAND, false)).isEqualTo(Standing.WRONG_SLOT);
    }

    @Test
    void anEnchantmentBoundOnlyToAFriendReachedIsActiveInEitherHand() {
        StoredEnchant friend = triggered(Set.of(), "projectile_friend");
        StoredEnchant shotAndFriend = triggered(Set.of(), "projectile_launch", "projectile_friend");
        StoredEnchant friendAndSneak = triggered(Set.of(), "projectile_friend", "sneak");

        assertThat(Reports.standing(friend, Slot.OFF_HAND, Slot.MAIN_HAND, false)).isEqualTo(Standing.ACTIVE);
        assertThat(Reports.standing(friend, Slot.MAIN_HAND, Slot.MAIN_HAND, false)).isEqualTo(Standing.ACTIVE);
        assertThat(Reports.standing(shotAndFriend, Slot.OFF_HAND, Slot.MAIN_HAND, false)).isEqualTo(Standing.ACTIVE);
        assertThat(Reports.standing(friend, Slot.OFF_HAND, Slot.MAIN_HAND, true)).isEqualTo(Standing.DENIED);
        assertThat(Reports.standing(friend, Slot.CHEST, Slot.MAIN_HAND, false)).isEqualTo(Standing.WRONG_SLOT);
        assertThat(Reports.standing(friendAndSneak, Slot.OFF_HAND, Slot.MAIN_HAND, false))
            .isEqualTo(Standing.WRONG_SLOT);
    }

    @Test
    void anEnchantmentThatRunsNothingNamesTheMessageThatSaysWhy() {
        assertThat(Reports.idle(null)).isEqualTo("policy.unknown");
        assertThat(Reports.idle(stored(false).definition())).isEqualTo("policy.disabled");
        assertThat(Reports.idle(stored(true).definition())).isNull();
    }

    @Test
    void explainShowsTheLatestAttemptsOfOneEnchantmentNewestFirst() {
        List<Attempt> attempts = new ArrayList<>();
        attempts.add(new Attempt(1_000, "melee_hit", "viper", 2, Attempt.Outcome.CONDITION, "health_below", List.of()));
        attempts.add(new Attempt(2_000, "melee_hit", "rekt", 1, Attempt.Outcome.FIRED, "", List.of()));
        attempts.add(new Attempt(61_000, "damage_taken", "viper", 2, Attempt.Outcome.GENERATED,
            "the event was caused by Glintwork", List.of("budget")));
        attempts.add(new Attempt(125_500, "melee_hit", "viper", 2, Attempt.Outcome.FIRED, "",
            List.of("the target budget ran out")));
        attempts.add(new Attempt(999_000, "melee_hit", "viper", 2, Attempt.Outcome.COOLDOWN, "", List.of()));

        List<Reports.Shown> shown = Reports.explain(attempts, "viper", 126_000);

        assertThat(shown).extracting(Reports.Shown::ago).containsExactly("0s", "0s", "1m 5s", "2m 5s");
        assertThat(shown).extracting(line -> line.attempt().outcome()).containsExactly(Attempt.Outcome.COOLDOWN,
            Attempt.Outcome.FIRED, Attempt.Outcome.GENERATED, Attempt.Outcome.CONDITION);
        assertThat(shown).extracting(Reports.Shown::detail).containsExactly("", "the target budget ran out",
            "the event was caused by Glintwork; budget", "health_below");
        assertThat(Reports.explain(attempts, "wither", 126_000)).isEmpty();
    }

    @Test
    void explainShowsTheChecksBlockOfThatEnchantment() {
        Attempt fired = new Attempt(60_000, "interval", "nursery", 2, Attempt.Outcome.FIRED, "", List.of());
        Attempt latest = new Attempt(125_000, "interval", "nursery", 2, Attempt.Outcome.CONDITION, "moving",
            List.of());
        Attempt second = new Attempt(125_500, "interval", "nursery", 2, Attempt.Outcome.FIRED, "",
            List.of("the target budget ran out"));
        Attempt other = new Attempt(125_000, "interval", "implants", 1, Attempt.Outcome.CHANCE, "chance 10",
            List.of());
        List<TraceLog.Check> checks = List.of(new TraceLog.Check("nursery#1#interval", second, second),
            new TraceLog.Check("implants#0#interval", other, null),
            new TraceLog.Check("nursery#0#interval", latest, fired));

        assertThat(Reports.checks(checks, "nursery", "Steve", 126_000)).containsExactly(
            new Reports.Message("command.explain.checks", Map.of("enchantment", "nursery", "player", "Steve")),
            new Reports.Message("command.explain.check", Map.of("ago", "1s", "level", "2", "outcome", "condition",
                "detail", "moving")),
            new Reports.Message("command.explain.check", Map.of("ago", "1m 6s", "level", "2", "outcome", "fired",
                "detail", "")),
            new Reports.Message("command.explain.check", Map.of("ago", "0s", "level", "2", "outcome", "fired",
                "detail", "the target budget ran out")));
        assertThat(Reports.checks(checks, "implants", "Steve", 126_000)).extracting(Reports.Message::key)
            .containsExactly("command.explain.checks", "command.explain.check");
        assertThat(Reports.checks(checks, "wither", "Steve", 126_000)).isEmpty();
        assertThat(Reports.checks(List.of(), "nursery", "Steve", 126_000)).isEmpty();
    }

    @Test
    void explainStopsAtTenAttempts() {
        List<Attempt> attempts = new ArrayList<>();
        for (int index = 0; index < 30; index++) {
            attempts.add(new Attempt(index * 1000L, "melee_hit", "viper", 1, Attempt.Outcome.CHANCE, "chance 10",
                List.of()));
        }

        List<Reports.Shown> shown = Reports.explain(attempts, "viper", 59_000);

        assertThat(shown).hasSize(Reports.SHOWN);
        assertThat(shown.getFirst().ago()).isEqualTo("30s");
        assertThat(shown.getLast().ago()).isEqualTo("39s");
    }

    @Test
    void theLimitShowsEachNumberWithWhereItCameFrom() {
        List<Reports.Message> config = Reports.limit("Steve", "diamond_sword",
            new SlotLimit(8, SlotLimit.BASE_KEY, 1, 10, SlotLimit.MAXIMUM_KEY), 7);

        assertThat(config).containsExactly(
            new Reports.Message("command.limit.header", Map.of("player", "Steve", "item", "diamond_sword")),
            new Reports.Message("command.limit.base.config", Map.of("base", "8", "key", "enchanting.base-limit")),
            new Reports.Message("command.limit.item", Map.of("slots", "+1")),
            new Reports.Message("command.limit.max.config", Map.of("max", "10", "key", "enchanting.limit")),
            new Reports.Message("command.limit.result", Map.of("limit", "9", "used", "7", "free", "2")));

        List<Reports.Message> permissions = Reports.limit("Alex", "bow",
            new SlotLimit(5, "glintwork.base-limit.5", -2, 4, "glintwork.limit.4"), 6);

        assertThat(permissions).extracting(Reports.Message::key).containsExactly("command.limit.header",
            "command.limit.base.permission", "command.limit.item", "command.limit.max.permission",
            "command.limit.result");
        assertThat(permissions.get(1).tags()).containsEntry("permission", "glintwork.base-limit.5");
        assertThat(permissions.get(2).tags()).containsEntry("slots", "-2");
        assertThat(permissions.get(3).tags()).containsEntry("permission", "glintwork.limit.4");
        assertThat(permissions.get(4).tags()).containsEntry("limit", "3").containsEntry("free", "0");
        assertThat(Reports.limit("Kai", "bow", new SlotLimit(0, "a", 0, 0, "b"), 0).get(2).tags())
            .containsEntry("slots", "0");
    }

    @Test
    void theLimitSaysWhenTheBaseLiftedTheMaximum() {
        List<Reports.Message> lifted = Reports.limit("Kai", "bow",
            SlotLimit.of(EnchantSettings.DEFAULTS, 0, List.of("glintwork.base-limit.12")), 3);

        assertThat(lifted).extracting(Reports.Message::key).containsExactly("command.limit.header",
            "command.limit.base.permission", "command.limit.item", "command.limit.max.base", "command.limit.result");
        assertThat(lifted.get(3).tags()).isEqualTo(Map.of("max", "12"));
        assertThat(lifted.get(4).tags()).containsEntry("limit", "12").containsEntry("free", "9");
        assertThat(Reports.limit("Kai", "bow", SlotLimit.of(new EnchantSettings(12, 10, false, false, false), 0,
            List.of()), 0).get(3).key()).isEqualTo("command.limit.max.base");
    }
}
