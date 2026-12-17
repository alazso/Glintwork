package so.alaz.glintwork.config;

import java.util.List;

/**
 * The economy behind the currency {@code money}. Read when the server starts.
 *
 * @param provider which economy is asked: one of {@link #PROVIDERS}
 * @param currency the id of the ExcellentEconomy currency, read only for the provider {@code coinsengine}
 */
public record EconomySettings(String provider, String currency) {

    /** The value of {@code economy.provider} that names no economy. */
    public static final String NONE = "none";

    /** The values of {@code economy.provider}. */
    public static final List<String> PROVIDERS = List.of("vault", "playerpoints", "coinsengine", NONE);

    /** The settings of the shipped {@code config.yml}. */
    public static final EconomySettings DEFAULTS = new EconomySettings("vault", "");

    /** Whether the provider is {@code coinsengine} and the currency id is blank, so no economy can be asked. */
    public boolean unnamedCurrency() {
        return "coinsengine".equals(provider) && currency.isBlank();
    }
}
