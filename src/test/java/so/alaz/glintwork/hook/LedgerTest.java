package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LedgerTest {

    private static Ledger.Snapshot snapshot(Map<String, String> places, String money) {
        return new Ledger.Snapshot(places, Map.of(Currencies.MONEY, new BigDecimal(money)));
    }

    @Test
    void itemsThatOnlyMoveAreConserved() {
        Ledger.Snapshot before = snapshot(Map.of("steve:0", "dirt*5", "steve:cursor", "dirt*3"), "10");
        Ledger.Snapshot after = snapshot(Map.of("steve:1", "dirt*8"), "10.00");

        Ledger.assertConserved(before, after, Ledger.Outcome.none());
    }

    @Test
    void aDupeIsNamedWithItsAmountAndThePlacesThatChanged() {
        Ledger.Snapshot before = snapshot(Map.of("steve:0", "dirt*5"), "10");
        Ledger.Snapshot after = snapshot(Map.of("steve:0", "dirt*5", "alex:cursor", "dirt*2"), "10");

        assertThatThrownBy(() -> Ledger.assertConserved(before, after, Ledger.Outcome.none()))
            .hasMessageContaining("dirt: 5 before, 5 expected, 7 after (dupe of 2)")
            .hasMessageContaining("alex:cursor: empty -> dirt*2");
    }

    @Test
    void aLossAndAWrongBalanceAreNamed() {
        Ledger.Snapshot before = snapshot(Map.of("steve:0", "book_viper_3_40_25*1"), "100");
        Ledger.Snapshot after = snapshot(Map.of(), "60");

        assertThatThrownBy(() -> Ledger.assertConserved(before, after,
            Ledger.Outcome.none().pays(Currencies.MONEY, "40").gives("book_viper_3_70_25*1")))
            .hasMessageContaining("book_viper_3_40_25: 1 before, 1 expected, 0 after (loss of 1)")
            .hasMessageContaining("book_viper_3_70_25: 0 before, 1 expected, 0 after (loss of 1)");
    }

    @Test
    void aStatedOutcomeIsAddedToWhatWasBefore() {
        Ledger.Snapshot before = snapshot(Map.of("steve:0", "book_viper_3_40_25*1", "steve:cursor", "dust_x*2"),
            "100");
        Ledger.Snapshot after = snapshot(Map.of("steve:0", "book_viper_3_65_25*1", "steve:cursor", "dust_x*1"),
            "100");

        Ledger.assertConserved(before, after, Ledger.Outcome.none().takes("dust_x*1")
            .changes("book_viper_3_40_25*1", "book_viper_3_65_25*1"));
    }

    @Test
    void allOrNothingAnswersWhichHappenedAndRefusesAHalf() {
        Ledger.Snapshot before = snapshot(Map.of("steve:0", "lost_rare*2"), "0");
        Ledger.Outcome open = Ledger.Outcome.none().changes("lost_rare*1", "book_glow_1_90_10*1");

        assertThat(Ledger.assertAllOrNothing(before,
            snapshot(Map.of("steve:0", "lost_rare*1", "steve:1", "book_glow_1_90_10*1"), "0"), open)).isTrue();
        assertThat(Ledger.assertAllOrNothing(before, snapshot(Map.of("steve:3", "lost_rare*2"), "0"), open))
            .isFalse();
        assertThatThrownBy(() -> Ledger.assertAllOrNothing(before, snapshot(Map.of("steve:0", "lost_rare*1"), "0"),
            open)).hasMessageContaining("neither all nor nothing");
    }

    @Test
    void unchangedRefusesAMoveThatConservesItems() {
        Ledger.Snapshot before = snapshot(Map.of("steve:0", "dirt*5"), "10");

        Ledger.assertUnchanged(before, snapshot(Map.of("steve:0", "dirt*5"), "10.0"));
        assertThatThrownBy(() -> Ledger.assertUnchanged(before, snapshot(Map.of("steve:1", "dirt*5"), "10")))
            .hasMessageContaining("steve:0: dirt*5 -> empty").hasMessageContaining("steve:1: empty -> dirt*5");
    }

    @Test
    void ownedRefusesAnItemThatConservesTotalsWithTheWrongOwner() {
        Ledger.Snapshot before = snapshot(Map.of("alex:cursor", "book_a*1", "steve:11", "sword*1"), "0");
        Ledger.Snapshot right = snapshot(Map.of("steve:11", "sword+a:1*1"), "0");
        Ledger.Snapshot wrong = snapshot(Map.of("alex:11", "sword+a:1*1"), "0");
        Map<String, Ledger.Outcome> outcomes = Map.of("alex", Ledger.Outcome.none().takes("book_a*1"),
            "steve", Ledger.Outcome.none().changes("sword*1", "sword+a:1*1"));

        Ledger.assertOwned(before, right, outcomes);
        Ledger.assertConserved(before, wrong, Ledger.Outcome.none().takes("book_a*1")
            .changes("sword*1", "sword+a:1*1"));
        assertThatThrownBy(() -> Ledger.assertOwned(before, wrong, outcomes))
            .hasMessageContaining("alex sword+a:1: 0 before, 0 expected, 1 after")
            .hasMessageContaining("steve sword+a:1: 0 before, 1 expected, 0 after");
    }

    @Test
    void keptRefusesAStackThatMovedWithinItsOwner() {
        Ledger.Snapshot before = snapshot(Map.of("steve:4", "dirt*64", "steve:11", "sword*1", "alex:0", "dirt*1"),
            "0");
        Ledger.Snapshot after = snapshot(Map.of("steve:5", "dirt*64", "steve:11", "sword+a:1*1", "steve:0",
            "book*1"), "0");

        Ledger.assertKept(before, snapshot(Map.of("steve:4", "dirt*64", "steve:0", "book*1"), "0"), "steve",
            java.util.Set.of("steve:11"));
        assertThatThrownBy(() -> Ledger.assertKept(before, after, "steve", java.util.Set.of("steve:11")))
            .hasMessageContaining("steve:4: dirt*64 -> empty").hasMessageNotContaining("steve:11")
            .hasMessageNotContaining("alex");
    }

    @Test
    void bothAddsTwoOutcomes() {
        Ledger.Snapshot before = snapshot(Map.of(), "100");
        Ledger.Snapshot after = snapshot(Map.of("steve:0", "stone*64", "steve:1", "book_a*1"), "30");

        Ledger.assertConserved(before, after, Ledger.Outcome.both(
            Ledger.Outcome.none().gives("stone*64").pays(Currencies.MONEY, "30"),
            Ledger.Outcome.none().gives("book_a*1").pays(Currencies.MONEY, "40")));
    }

    @Test
    void anOutcomeChargesOnlyTheCurrenciesItPays() {
        Ledger.Outcome outcome = Ledger.Outcome.none().pays(Currencies.MONEY, "40").gives("book_a*1");

        assertThat(outcome.charges(Currencies.MONEY)).isTrue();
        assertThat(outcome.charges(Currencies.XP_LEVELS)).isFalse();
        assertThat(Ledger.Outcome.none().gives("book_a*1").charges(Currencies.MONEY)).isFalse();
    }
}
