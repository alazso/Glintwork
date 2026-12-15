package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.UUID;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.config.EconomySettings;
import so.alaz.glintwork.hook.Currency.Move;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.platform.ErrorReports;

class EconomyHookTest {

    private static final Plugin PLUGIN = (Plugin) Proxy.newProxyInstance(EconomyHookTest.class.getClassLoader(),
        new Class<?>[] {Plugin.class}, (proxy, method, arguments) -> {
            throw new AssertionError("the plugin was asked for " + method.getName());
        });

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void coinsEngineWithoutACurrencyIsNotReady(String currency) {
        try (EconomyHook hook = EconomyHook.start(PLUGIN, new ErrorReports(), null,
            new EconomySettings("coinsengine", currency))) {
            assertThat(hook.current().provider()).isNull();
            assertThat(hook.status().state()).isEqualTo(HookState.SWITCHED_OFF);
            assertThat(hook.status().line()).contains("ExcellentEconomy", "economy.currency names no currency.");

            MoneyCurrency money = new MoneyCurrency(hook.current());
            assertThat(money.ready()).isFalse();
            assertThat(money.detail()).startsWith("ExcellentEconomy");
            assertThat(money.withdraw(new UUID(1, 2), BigDecimal.TEN).kind()).isEqualTo(Move.Kind.DECLINED);
        }
    }

    @Test
    void onlyCoinsEngineNeedsACurrency() {
        assertThat(new EconomySettings("coinsengine", "gems").unnamedCurrency()).isFalse();
        assertThat(EconomySettings.DEFAULTS.unnamedCurrency()).isFalse();
        assertThat(new EconomySettings("none", "").unnamedCurrency()).isFalse();
    }
}
