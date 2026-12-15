package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Categories;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

class CurrenciesTest {

    private final List<Detected<EconomyProvider>> found = new ArrayList<>();
    private final Currencies currencies = new Currencies(new MemoryBars(), found::removeFirst);

    @Test
    void theIdsAreTheOnesACategoryCanName() {
        assertThat(List.of(Currencies.XP_LEVELS, Currencies.XP_POINTS, Currencies.MONEY))
            .isEqualTo(Categories.CURRENCIES);
    }

    @Test
    void eachIdGivesItsCurrencyAndAnotherGivesNone() {
        found.add(new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), new ScriptedEconomy()));

        assertThat(currencies.resolve("xp_levels")).get().isInstanceOf(XpLevels.class);
        assertThat(currencies.resolve("xp_points")).get().isInstanceOf(XpPoints.class);
        assertThat(currencies.resolve("money")).get().isInstanceOf(MoneyCurrency.class);
        assertThat(currencies.resolve("gems")).isEmpty();
        assertThat(currencies.resolve("Money")).isEmpty();
        for (String id : Categories.CURRENCIES) {
            found.add(new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), new ScriptedEconomy()));
            assertThat(currencies.resolve(id)).get().extracting(Currency::id).isEqualTo(id);
        }
    }

    @Test
    void theEconomyIsReadAgainForEachExchange() {
        found.add(new Detected<>(new HookStatus("Vault", HookState.NOT_INSTALLED, null, null), null));
        found.add(new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), new ScriptedEconomy()));

        assertThat(currencies.resolve("money").orElseThrow().ready()).isFalse();
        assertThat(currencies.resolve("money").orElseThrow().ready()).isTrue();
        assertThat(found).isEmpty();
    }
}
