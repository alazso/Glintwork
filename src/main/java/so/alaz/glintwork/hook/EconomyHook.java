package so.alaz.glintwork.hook;

import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.EconomySettings;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.hooks.VaultOptions;
import so.alaz.taffy.hooks.VaultWatch;
import so.alaz.taffy.platform.ErrorReports;
import so.alaz.taffy.platform.Scheduler;

/**
 * The economy behind the currency {@code money}, chosen by the settings when the plugin is enabled. An economy of
 * the Vault API that registers or leaves later is followed.
 */
public final class EconomyHook implements AutoCloseable {

    private final @Nullable VaultWatch watch;
    private final @Nullable Detected<EconomyProvider> held;

    private EconomyHook(@Nullable VaultWatch watch, @Nullable Detected<EconomyProvider> held) {
        this.watch = watch;
        this.held = held;
    }

    /**
     * Looks for the economy {@code settings} name. Call it while {@code plugin} is enabled. The provider
     * {@code coinsengine} without a currency id is not looked for and is not ready.
     */
    public static EconomyHook start(Plugin plugin, ErrorReports errors, Scheduler scheduler, EconomySettings settings) {
        if (settings.unnamedCurrency()) {
            return new EconomyHook(null, new Detected<>(new HookStatus("ExcellentEconomy", HookState.SWITCHED_OFF,
                null, "economy.currency names no currency."), null));
        }
        VaultOptions options = VaultOptions.of(plugin, errors, scheduler.mode() == Scheduler.Mode.FOLIA);
        return switch (settings.provider()) {
            case "vault" -> new EconomyHook(EconomyProvider.watchVault(options, scheduler), null);
            case "playerpoints" -> new EconomyHook(null, EconomyProvider.playerPoints(plugin, errors, true));
            case "coinsengine" ->
                new EconomyHook(null, EconomyProvider.coinsEngine(plugin, errors, true, settings.currency()));
            default -> new EconomyHook(EconomyProvider.watchVault(options.switchedOn(false), scheduler), null);
        };
    }

    /** The economy as it is now, with its state. */
    public Detected<EconomyProvider> current() {
        return watch != null ? watch.current() : held;
    }

    /** The state of the economy now. */
    public HookStatus status() {
        return current().status();
    }

    /** Stops following the economy. */
    @Override
    public void close() {
        if (watch != null) {
            watch.close();
        }
    }
}
