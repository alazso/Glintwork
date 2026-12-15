package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.hook.Currency.Move;
import so.alaz.glintwork.hook.XpBars.Bar;
import so.alaz.taffy.platform.ThreadTag;

class XpLevelsTest {

    private static final UUID PLAYER = new UUID(1, 2);
    private static final UUID OFFLINE = new UUID(3, 4);

    private final MemoryBars bars = new MemoryBars();
    private final XpLevels levels = new XpLevels(bars);

    private static BigDecimal amount(String text) {
        return new BigDecimal(text);
    }

    @Test
    void aWithdrawalAndItsDepositLeaveTheLevelAndTheBarAsTheyWere() {
        bars.bars.put(PLAYER, new Bar(30, 0.3333333f));

        assertThat(levels.withdraw(PLAYER, amount("20")).moved()).isTrue();
        assertThat(bars.bars.get(PLAYER).level()).isEqualTo(10);
        assertThat(levels.deposit(PLAYER, amount("20")).moved()).isTrue();

        Bar after = bars.bars.get(PLAYER);
        assertThat(after.level()).isEqualTo(30);
        assertThat(Float.floatToIntBits(after.progress())).isEqualTo(Float.floatToIntBits(0.3333333f));
    }

    @Test
    void fewerLevelsThanThePriceIsShort() {
        bars.bars.put(PLAYER, new Bar(19, 0.9f));

        assertThat(levels.withdraw(PLAYER, amount("20")).kind()).isEqualTo(Move.Kind.SHORT);
        assertThat(levels.withdraw(PLAYER, amount("19")).moved()).isTrue();
        assertThat(bars.writes).containsExactly(new Bar(0, 0.9f));
    }

    @Test
    void aDepositThatWouldOverflowIsDeclined() {
        bars.bars.put(PLAYER, new Bar(Integer.MAX_VALUE - 1, 0.5f));

        assertThat(levels.deposit(PLAYER, amount("2")).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThat(bars.writes).isEmpty();
        assertThat(levels.deposit(PLAYER, amount("1")).moved()).isTrue();
    }

    @Test
    void theBalanceIsTheLevel() {
        bars.bars.put(PLAYER, new Bar(42, 0.99f));

        assertThat(levels.balance(PLAYER)).isEqualByComparingTo("42");
        assertThat(levels.id()).isEqualTo("xp_levels");
        assertThat(levels.ready()).isTrue();
        assertThat(levels.detail()).isEmpty();
        assertThat(levels.thread(PLAYER)).isEqualTo(ThreadTag.entity(PLAYER));
    }

    @Test
    void anOfflinePlayerIsDeclined() {
        assertThat(levels.withdraw(OFFLINE, amount("1")).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThat(levels.deposit(OFFLINE, amount("1")).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThatIllegalStateException().isThrownBy(() -> levels.balance(OFFLINE));
    }

    @Test
    void onlyAWholeNumberAboveZeroIsAnAmount() {
        bars.bars.put(PLAYER, new Bar(30, 0f));

        assertThat(levels.invalid(amount("1"))).isEmpty();
        assertThat(levels.invalid(amount("3.00"))).isEmpty();
        assertThat(levels.invalid(amount("2147483647"))).isEmpty();
        assertThat(levels.invalid(amount("0"))).isPresent();
        assertThat(levels.invalid(amount("-2"))).isPresent();
        assertThat(levels.invalid(amount("1.5"))).isPresent();
        assertThat(levels.invalid(amount("2147483648"))).isPresent();
        assertThat(levels.withdraw(PLAYER, amount("1.5")).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThat(bars.writes).isEmpty();
    }
}
