package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.ScramblerSettings;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.enchanter.ScramblerApply;
import so.alaz.glintwork.enchanter.ScramblerNotice;
import so.alaz.glintwork.enchanter.ScramblerReel;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.item.Book;
import so.alaz.taffy.test.FakeItems;

class ScramblerShowTest {

    private static final Category LEGENDARY = ShopFixtures.shipped().find("legendary").orElseThrow();
    private static final Book BEFORE = new Book("viper", 3, 40, 25);
    private static final Book NEXT = new Book("viper", 3, 30, 22);
    private static final ScramblerNotice APPLIED = new ScramblerNotice(true, ScramblerNotice.APPLIED, Map.of(),
        Map.of(), new ScramblerApply.Plan(ScramblerApply.Outcome.APPLIED, BEFORE, NEXT, LEGENDARY, null));

    private final List<String> calls = new ArrayList<>();
    private final List<ScramblerReel> opened = new ArrayList<>();
    private ScramblerSettings settings = ScramblerSettings.DEFAULTS;
    private boolean own = true;
    private ItemStack cursor = FakeItems.item("air", 0);

    private final ScramblerShow show = new ScramblerShow(() -> settings, ShopFixtures.highest(),
        online -> calls.add("sound"), online -> own, (online, reel) -> {
            calls.add("open");
            opened.add(reel);
        });

    private Player player() {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[] {Player.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "getItemOnCursor" -> cursor;
                case "closeInventory" -> {
                    calls.add("close");
                    yield null;
                }
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }

    @Test
    void aStackOnTheCursorGoesBackToTheInventoryBeforeTheAnimationOpens() {
        cursor = FakeItems.item("dirt", 3);

        show.show(player(), APPLIED);

        assertThat(calls).containsExactly("sound", "close", "open");
        assertThat(opened).singleElement().satisfies(reel -> {
            assertThat(reel.result()).isEqualTo(NEXT);
            assertThat(reel.frames()).hasSize(ScramblerSettings.DEFAULTS.animationTicks() / ScramblerReel.PERIOD_TICKS
                + 1);
        });
    }

    @Test
    void anEmptyCursorOpensTheAnimationWithoutClosing() {
        show.show(player(), APPLIED);

        assertThat(calls).containsExactly("sound", "open");
    }

    @Test
    void theAnimationTurnedOffOrAnotherScreenOpenOnlyPlaysTheSound() {
        settings = new ScramblerSettings(false, 30);
        show.show(player(), APPLIED);
        settings = ScramblerSettings.DEFAULTS;
        own = false;
        cursor = FakeItems.item("dirt", 3);
        show.show(player(), APPLIED);

        assertThat(calls).containsExactly("sound", "sound");
    }

    @Test
    void aScramblerThatWasNotUsedShowsNothing() {
        show.show(player(), ScramblerNotice.busy());
        show.show(player(), new ScramblerNotice(true, ScramblerNotice.APPLIED, Map.of(), Map.of(),
            new ScramblerApply.Plan(ScramblerApply.Outcome.APPLIED, BEFORE, null, LEGENDARY, null)));
        show.show(player(), new ScramblerNotice(true, ScramblerNotice.APPLIED, Map.of(), Map.of(),
            new ScramblerApply.Plan(ScramblerApply.Outcome.APPLIED, BEFORE, NEXT, null, null)));
        show.show(player(), new ScramblerNotice(false, ScramblerNotice.APPLIED, Map.of(), Map.of(),
            APPLIED.plan()));

        assertThat(calls).isEmpty();
    }
}
