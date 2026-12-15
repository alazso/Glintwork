package so.alaz.glintwork.hook;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import so.alaz.taffy.platform.ThreadTag;

/**
 * The experience levels of a player. A withdrawal and a deposit change the level and leave the bar as it is, so
 * a deposit of what was withdrawn gives back the same level and bar.
 */
public final class XpLevels implements Currency {

    private static final BigDecimal MOST = BigDecimal.valueOf(Integer.MAX_VALUE);

    private final XpBars bars;

    /** @param bars reads and writes the experience of a player */
    public XpLevels(XpBars bars) {
        this.bars = bars;
    }

    @Override
    public String id() {
        return Currencies.XP_LEVELS;
    }

    @Override
    public boolean ready() {
        return true;
    }

    @Override
    public String detail() {
        return "";
    }

    @Override
    public ThreadTag thread(UUID player) {
        return ThreadTag.entity(player);
    }

    @Override
    public Optional<String> invalid(BigDecimal amount) {
        return whole(amount, MOST);
    }

    /** Why {@code amount} is not a whole number from 1 to {@code most}, or empty when it is. */
    static Optional<String> whole(BigDecimal amount, BigDecimal most) {
        if (amount.signum() <= 0) {
            return Optional.of("it is not above zero");
        }
        if (amount.stripTrailingZeros().scale() > 0) {
            return Optional.of("it is not a whole number");
        }
        return amount.compareTo(most) > 0 ? Optional.of("it is above " + most.toPlainString()) : Optional.empty();
    }

    @Override
    public BigDecimal balance(UUID player) {
        XpBars.Bar bar = bars.read(player);
        if (bar == null) {
            throw new IllegalStateException("the player " + player + " is offline");
        }
        return BigDecimal.valueOf(bar.level());
    }

    @Override
    public Move withdraw(UUID player, BigDecimal amount) {
        return move(player, amount, false);
    }

    @Override
    public Move deposit(UUID player, BigDecimal amount) {
        return move(player, amount, true);
    }

    private Move move(UUID player, BigDecimal amount, boolean deposit) {
        Optional<String> invalid = invalid(amount);
        if (invalid.isPresent()) {
            return Move.of(Move.Kind.DECLINED, invalid.get());
        }
        XpBars.Bar bar = bars.read(player);
        if (bar == null) {
            return Move.of(Move.Kind.DECLINED, "the player is offline");
        }
        int levels = amount.intValueExact();
        int level;
        if (!deposit) {
            if (bar.level() < levels) {
                return Move.of(Move.Kind.SHORT, "the player has " + bar.level() + " levels");
            }
            level = bar.level() - levels;
        } else if (bar.level() > Integer.MAX_VALUE - levels) {
            return Move.of(Move.Kind.DECLINED, "the player cannot hold more levels");
        } else {
            level = bar.level() + levels;
        }
        bars.write(player, new XpBars.Bar(level, bar.progress()));
        return Move.ok();
    }
}
