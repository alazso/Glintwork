package so.alaz.glintwork.hook;

import java.util.Optional;
import java.util.function.Supplier;
import so.alaz.glintwork.definition.Categories;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;

/** The currencies by the id a file names them by. The economy behind {@code money} is read at each call. */
public final class Currencies {

    /** The id of the experience levels of a player. */
    public static final String XP_LEVELS = Categories.XP_LEVELS;
    /** The id of the experience points of a player. */
    public static final String XP_POINTS = Categories.XP_POINTS;
    /** The id of the balance a player has with the economy plugin. */
    public static final String MONEY = Categories.MONEY;

    private final XpBars bars;
    private final Supplier<Detected<EconomyProvider>> money;

    /**
     * @param bars reads and writes the experience of a player
     * @param money the economy in effect now, with its state
     */
    public Currencies(XpBars bars, Supplier<Detected<EconomyProvider>> money) {
        this.bars = bars;
        this.money = money;
    }

    /** The currency of {@code id} as it is now, or empty when no currency has the id. */
    public Optional<Currency> resolve(String id) {
        return switch (id) {
            case XP_LEVELS -> Optional.of(new XpLevels(bars));
            case XP_POINTS -> Optional.of(new XpPoints(bars));
            case MONEY -> Optional.of(new MoneyCurrency(money.get()));
            default -> Optional.empty();
        };
    }
}
