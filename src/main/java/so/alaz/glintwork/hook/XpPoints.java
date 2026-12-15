package so.alaz.glintwork.hook;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import so.alaz.taffy.platform.ThreadTag;

/**
 * The experience points of a player: the points of the level and of the bar, counted as the game counts them. A
 * withdrawal and a deposit write the level and the bar of the new number of points. A player above level
 * {@link XpMath#MAX_LEVEL} is declined, and the balance of such a player is one point more than any amount.
 */
public final class XpPoints implements Currency {

    private static final BigDecimal MOST = BigDecimal.valueOf(XpMath.MAX_POINTS);

    private final XpBars bars;

    /** @param bars reads and writes the experience of a player */
    public XpPoints(XpBars bars) {
        this.bars = bars;
    }

    @Override
    public String id() {
        return Currencies.XP_POINTS;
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
        return XpLevels.whole(amount, MOST);
    }

    @Override
    public BigDecimal balance(UUID player) {
        XpBars.Bar bar = bars.read(player);
        if (bar == null) {
            throw new IllegalStateException("the player " + player + " is offline");
        }
        if (bar.level() > XpMath.MAX_LEVEL) {
            return MOST.add(BigDecimal.ONE);
        }
        return BigDecimal.valueOf(XpMath.points(bar.level(), bar.progress()));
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
        if (bar.level() < 0 || bar.level() > XpMath.MAX_LEVEL) {
            return Move.of(Move.Kind.DECLINED, "the player is above level " + XpMath.MAX_LEVEL);
        }
        long held = XpMath.points(bar.level(), bar.progress());
        long points = amount.longValueExact();
        if (!deposit && held < points) {
            return Move.of(Move.Kind.SHORT, "the player has " + held + " points");
        }
        long target = deposit ? held + points : held - points;
        if (target > XpMath.MAX_POINTS) {
            return Move.of(Move.Kind.DECLINED, "the player cannot hold more points");
        }
        XpMath.Split split = XpMath.split(target);
        bars.write(player, new XpBars.Bar(split.level(), split.progress()));
        return Move.ok();
    }
}
