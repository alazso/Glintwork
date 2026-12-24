package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;

class KitNoticesTest {

    private static final Map<String, String> NAME = Map.of("kit", "kit.night_raid.name");

    private static ExchangeResult result(ExchangeOutcome outcome, @Nullable Refusal refusal,
                                         @Nullable String reference) {
        Map<String, String> tags = reference == null ? Map.of() : Map.of("reference", reference);
        return new ExchangeResult(outcome, refusal, "", reference, tags);
    }

    private static ShopNotice claim(ExchangeOutcome outcome, @Nullable Refusal refusal) {
        return KitNotices.of(result(outcome, refusal, null), "night_raid", true, 3);
    }

    @Test
    void aClaimThatWentThroughNamesTheKit() {
        assertThat(claim(ExchangeOutcome.SUCCESS, null)).isEqualTo(new ShopNotice(true, "kits.claimed",
            Map.of("kit", "Night Raid"), NAME));
    }

    @Test
    void aGiveThatWentThroughReadsAsReceived() {
        assertThat(KitNotices.of(result(ExchangeOutcome.SUCCESS, null, null), "night_raid", false, 3))
            .isEqualTo(new ShopNotice(true, "kits.received", Map.of("kit", "Night Raid"), NAME));
    }

    @Test
    void aFullInventoryHasTheMessageOfTheKits() {
        ShopNotice notice = claim(ExchangeOutcome.REFUSED, Refusal.of(Refusal.Reason.CAPACITY));

        assertThat(notice.bought()).isFalse();
        assertThat(notice.key()).isEqualTo("kits.refused.capacity");
        assertThat(notice.tags()).containsOnly(Map.entry("kit", "Night Raid"), Map.entry("reason", ""),
            Map.entry("slots", "3"));
        assertThat(notice.named()).isEqualTo(NAME);
    }

    @Test
    void aRefusalOfTheGateKeepsItsKeyAndItsTags() {
        Refusal waiting = Refusal.policy("kits.refused.cooldown.minutes", Map.of("minutes", "5"));

        assertThat(KitNotices.of(new ExchangeResult(ExchangeOutcome.REFUSED, waiting, "", null, waiting.tags()),
            "night_raid", true, 3)).isEqualTo(KitNotices.refused(waiting, "night_raid"));
        assertThat(KitNotices.refused(waiting, "night_raid")).isEqualTo(new ShopNotice(false,
            "kits.refused.cooldown.minutes", Map.of("kit", "Night Raid", "minutes", "5", "reason", ""), NAME));
    }

    @Test
    void theOtherRefusalsKeepTheMessageOfTheExchange() {
        assertThat(claim(ExchangeOutcome.REFUSED, Refusal.of(Refusal.Reason.OFFLINE)).key())
            .isEqualTo("exchange.refused.offline");
        assertThat(claim(ExchangeOutcome.REFUSED, Refusal.of(Refusal.Reason.STANDBY)).key())
            .isEqualTo("exchange.refused.standby");
        assertThat(claim(ExchangeOutcome.REFUSED, Refusal.of(Refusal.Reason.ERROR)).key())
            .isEqualTo("exchange.refused.error");
    }

    @Test
    void aRevertedClaimSaysThatNoWaitStarted() {
        assertThat(claim(ExchangeOutcome.REVERTED, null).key()).isEqualTo("kits.reverted");
        assertThat(claim(ExchangeOutcome.REVERTED, null).bought()).isFalse();
    }

    @Test
    void aClaimForAnAdminToLookAtNamesItsReference() {
        ShopNotice notice = KitNotices.of(result(ExchangeOutcome.NEEDS_REVIEW, null, "ABC234"), "night_raid", true, 3);

        assertThat(notice.key()).isEqualTo("exchange.needs-review");
        assertThat(notice.tags()).containsEntry("reference", "ABC234");
    }

    @Test
    void theNoticesWithoutAnExchange() {
        assertThat(KitNotices.disabled()).isEqualTo(new ShopNotice(false, "kits.disabled", Map.of(), Map.of()));
        assertThat(KitNotices.standby().key()).isEqualTo("exchange.refused.standby");
        assertThat(KitNotices.broken("night_raid")).isEqualTo(new ShopNotice(false, "kits.refused.broken",
            Map.of("kit", "Night Raid", "reason", ""), NAME));
        assertThat(KitNotices.refused(KitNotices.dead(), "night_raid").key()).isEqualTo("kits.refused.dead");
    }
}
