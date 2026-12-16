package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.hook.Currency.Move;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.EconomyResult;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.platform.ThreadTag;

class MoneyCurrencyTest {

    private static final UUID PLAYER = new UUID(1, 2);
    private static final BigDecimal TEN = BigDecimal.TEN;

    private final ScriptedEconomy economy = new ScriptedEconomy();
    private final MoneyCurrency money =
        new MoneyCurrency(new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), economy));
    private final MoneyCurrency absent = new MoneyCurrency(
        new Detected<EconomyProvider>(new HookStatus("Vault", HookState.NOT_REGISTERED, "1.7.3", "Install one."),
            null));

    @ParameterizedTest
    @CsvSource({"OK,MOVED,ok", "OVERDRAWN,MOVED,overdrawn", "INSUFFICIENT,SHORT,insufficient",
        "UNSUPPORTED,DECLINED,unsupported", "NOT_STARTED,DECLINED,not started"})
    void eachAnswerOfTheEconomyIsMovedShortOrDeclined(EconomyResult.Status status, Move.Kind kind, String detail) {
        economy.withdraws.add(EconomyResult.of(status));
        economy.deposits.add(EconomyResult.of(status));

        assertThat(money.withdraw(PLAYER, TEN)).isEqualTo(Move.of(kind, detail));
        assertThat(money.deposit(PLAYER, TEN)).isEqualTo(Move.of(kind, detail));
        assertThat(money.withdraw(PLAYER, TEN).moved()).isTrue();
    }

    @Test
    void aRefusalOfTheEconomyIsDeclinedWithItsWords() {
        economy.withdraws.add(EconomyResult.failed("the bank is closed"));

        assertThat(money.withdraw(PLAYER, TEN)).isEqualTo(Move.of(Move.Kind.DECLINED, "the bank is closed"));
        assertThat(Move.ok().moved()).isTrue();
    }

    @Test
    void theEconomyNamesTheThreadAndHoldsTheBalance() {
        economy.tag = ThreadTag.ASYNC;
        economy.balances.put(PLAYER, new BigDecimal("12.50"));

        assertThat(money.thread(PLAYER)).isEqualTo(ThreadTag.ASYNC);
        assertThat(money.balance(PLAYER)).isEqualByComparingTo("12.50");
        assertThat(money.id()).isEqualTo("money");
        assertThat(money.ready()).isTrue();
        assertThat(money.detail()).startsWith("Vault");
    }

    @Test
    void whatTheEconomyThrowsIsPassedOn() {
        IllegalStateException lost = new IllegalStateException("connection lost");
        economy.withdraws.add(lost);
        economy.deposits.add(lost);
        economy.balanceFailure = lost;

        assertThatThrownBy(() -> money.withdraw(PLAYER, TEN)).isSameAs(lost);
        assertThatThrownBy(() -> money.deposit(PLAYER, TEN)).isSameAs(lost);
        assertThatThrownBy(() -> money.balance(PLAYER)).isSameAs(lost);
    }

    @ParameterizedTest
    @CsvSource({"0,1,true", "0,1.00,true", "0,1.5,false", "2,1.25,true", "2,1.250,true", "2,1.255,false",
        "4,0.0001,true", "4,0.00001,false", "2,0,false", "2,-1,false"})
    void anAmountIsValidUpToTheDecimalsOfTheEconomy(int scale, BigDecimal amount, boolean valid) {
        economy.scale = scale;

        assertThat(money.invalid(amount).isEmpty()).isEqualTo(valid);
    }

    @Test
    void anEconomyThatWasNotFoundIsNotReadyAndDeclines() {
        assertThat(absent.ready()).isFalse();
        assertThat(absent.detail()).isNotEmpty();
        assertThat(absent.thread(PLAYER)).isEqualTo(ThreadTag.GLOBAL);
        assertThat(absent.withdraw(PLAYER, TEN).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThat(absent.deposit(PLAYER, TEN).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThat(absent.invalid(TEN)).isEmpty();
        assertThat(absent.invalid(BigDecimal.ZERO)).isPresent();
        assertThatIllegalStateException().isThrownBy(() -> absent.balance(PLAYER));
    }
}
