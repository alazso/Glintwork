package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.hook.Currency.Move;
import so.alaz.glintwork.hook.XpBars.Bar;
import so.alaz.glintwork.hook.XpMath.Split;
import so.alaz.taffy.platform.ThreadTag;

class XpPointsTest {

    private static final UUID PLAYER = new UUID(1, 2);
    private static final UUID OFFLINE = new UUID(3, 4);

    private final MemoryBars bars = new MemoryBars();
    private final XpPoints points = new XpPoints(bars);

    private static BigDecimal amount(long value) {
        return BigDecimal.valueOf(value);
    }

    private void hold(int level, int into) {
        bars.bars.put(PLAYER, new Bar(level, new Split(level, into).progress()));
    }

    @ParameterizedTest
    @CsvSource({"17,3,10", "16,41,300", "32,5,20", "31,120,1000", "1000,0,1", "21863,0,1"})
    void aWithdrawalAndItsDepositGiveBackTheSameTotal(int level, int into, long moved) {
        hold(level, into);
        long before = XpMath.total(level) + into;

        assertThat(points.balance(PLAYER)).isEqualByComparingTo(amount(before));
        assertThat(points.withdraw(PLAYER, amount(moved)).moved()).isTrue();
        assertThat(points.balance(PLAYER)).isEqualByComparingTo(amount(before - moved));
        assertThat(points.deposit(PLAYER, amount(moved)).moved()).isTrue();

        assertThat(points.balance(PLAYER)).isEqualByComparingTo(amount(before));
        assertThat(bars.bars.get(PLAYER)).isEqualTo(new Bar(level, new Split(level, into).progress()));
        assertThat(bars.writes).hasSize(2).allSatisfy(bar -> assertThat(bar.progress()).isLessThan(1.0f));
    }

    @Test
    void aWithdrawalAcrossALevelWritesTheLevelBelow() {
        hold(30, 5);

        assertThat(points.withdraw(PLAYER, amount(10)).moved()).isTrue();

        assertThat(bars.bars.get(PLAYER)).isEqualTo(new Bar(29, new Split(29, 102).progress()));
        assertThat(points.deposit(PLAYER, amount(10)).moved()).isTrue();
        assertThat(bars.bars.get(PLAYER)).isEqualTo(new Bar(30, new Split(30, 5).progress()));
    }

    @Test
    void fewerPointsThanThePriceIsShortAndWritesNothing() {
        hold(1, 2);

        assertThat(points.withdraw(PLAYER, amount(10)).kind()).isEqualTo(Move.Kind.SHORT);
        assertThat(bars.writes).isEmpty();
        assertThat(points.withdraw(PLAYER, amount(9)).moved()).isTrue();
        assertThat(bars.bars.get(PLAYER)).isEqualTo(new Bar(0, 0f));
    }

    @Test
    void aDepositPastTheMostPointsIsDeclined() {
        hold(XpMath.MAX_LEVEL, XpMath.need(XpMath.MAX_LEVEL) - 1);

        assertThat(points.balance(PLAYER)).isEqualByComparingTo(amount(XpMath.MAX_POINTS));
        assertThat(points.deposit(PLAYER, amount(1)).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThat(bars.writes).isEmpty();
    }

    @Test
    void aPlayerAboveTheHighestLevelIsDeclined() {
        bars.bars.put(PLAYER, new Bar(XpMath.MAX_LEVEL + 1, 0f));

        assertThat(points.withdraw(PLAYER, amount(1)).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThat(points.deposit(PLAYER, amount(1)).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThat(points.balance(PLAYER)).isGreaterThan(amount(XpMath.MAX_POINTS));
        bars.bars.put(PLAYER, new Bar(Integer.MAX_VALUE, 0.5f));
        assertThat(points.balance(PLAYER)).isGreaterThan(amount(XpMath.MAX_POINTS));
        assertThat(bars.writes).isEmpty();
    }

    @Test
    void aFullBarIsReadAsEveryPointOfTheLevel() {
        bars.bars.put(PLAYER, new Bar(274, 1.0f));

        assertThat(points.balance(PLAYER)).isEqualByComparingTo("297845");
        assertThat(points.withdraw(PLAYER, amount(1)).moved()).isTrue();
        assertThat(bars.bars.get(PLAYER)).isEqualTo(new Bar(274, new Split(274, XpMath.need(274) - 1).progress()));
    }

    @Test
    void anOfflinePlayerIsDeclined() {
        assertThat(points.withdraw(OFFLINE, amount(1)).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThat(points.deposit(OFFLINE, amount(1)).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThatIllegalStateException().isThrownBy(() -> points.balance(OFFLINE));
    }

    @Test
    void onlyAWholeNumberAboveZeroIsAnAmount() {
        hold(30, 0);

        assertThat(points.invalid(amount(1))).isEmpty();
        assertThat(points.invalid(amount(XpMath.MAX_POINTS))).isEmpty();
        assertThat(points.invalid(amount(0))).isPresent();
        assertThat(points.invalid(new BigDecimal("0.5"))).isPresent();
        assertThat(points.invalid(amount(XpMath.MAX_POINTS + 1))).isPresent();
        assertThat(points.deposit(PLAYER, new BigDecimal("0.5")).kind()).isEqualTo(Move.Kind.DECLINED);
        assertThat(bars.writes).isEmpty();
        assertThat(points.id()).isEqualTo("xp_points");
        assertThat(points.ready()).isTrue();
        assertThat(points.detail()).isEmpty();
        assertThat(points.thread(PLAYER)).isEqualTo(ThreadTag.entity(PLAYER));
    }
}
