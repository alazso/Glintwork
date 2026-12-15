package so.alaz.glintwork.hook;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.platform.ThreadTag;

/**
 * The balance a player has with one economy, as it was found at one moment. An economy that was not found is not
 * ready: it declines every withdrawal and deposit. What the economy throws is passed on.
 */
public final class MoneyCurrency implements Currency {

    private static final String ABSENT = "no economy is in use";

    private final Detected<EconomyProvider> detected;

    /** @param detected the economy and the state it was found in */
    public MoneyCurrency(Detected<EconomyProvider> detected) {
        this.detected = detected;
    }

    @Override
    public String id() {
        return Currencies.MONEY;
    }

    @Override
    public boolean ready() {
        return detected.provider() != null;
    }

    @Override
    public String detail() {
        return detected.status().describe();
    }

    @Override
    public ThreadTag thread(UUID player) {
        EconomyProvider provider = detected.provider();
        return provider == null ? ThreadTag.GLOBAL : provider.thread(player);
    }

    @Override
    public Optional<String> invalid(BigDecimal amount) {
        if (amount.signum() <= 0) {
            return Optional.of("it is not above zero");
        }
        EconomyProvider provider = detected.provider();
        if (provider != null && amount.stripTrailingZeros().scale() > provider.scale()) {
            return Optional.of("it has more than " + provider.scale() + " decimals");
        }
        return Optional.empty();
    }

    @Override
    public BigDecimal balance(UUID player) {
        EconomyProvider provider = detected.provider();
        if (provider == null) {
            throw new IllegalStateException(ABSENT);
        }
        return provider.balance(player);
    }

    @Override
    public Move withdraw(UUID player, BigDecimal amount) {
        EconomyProvider provider = detected.provider();
        return provider == null ? Move.of(Move.Kind.DECLINED, ABSENT) : Move.of(provider.withdraw(player, amount));
    }

    @Override
    public Move deposit(UUID player, BigDecimal amount) {
        EconomyProvider provider = detected.provider();
        return provider == null ? Move.of(Move.Kind.DECLINED, ABSENT) : Move.of(provider.deposit(player, amount));
    }
}
