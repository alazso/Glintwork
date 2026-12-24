package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.inventory.ClickType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitEnchant;
import so.alaz.glintwork.enchanter.KitGate;
import so.alaz.glintwork.enchanter.KitItem;
import so.alaz.glintwork.enchanter.KitNotices;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.gui.KitPreviewKind;
import so.alaz.glintwork.gui.KitsKind;
import so.alaz.glintwork.gui.KitsMenu;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.MenuSettings;
import so.alaz.taffy.platform.ThreadTag;

/**
 * The kit menu and the preview of a kit as players reach them: a survival player with and without the permission of
 * a kit or of the menu, a player on a touch screen who uses the toggle, a player with a full inventory and a player
 * in creative mode, none of them an operator. Steve is the player; his stand-in holds every permission but those
 * the rig denies, and the rig denies him the bypass of the kit waits.
 */
@ExtendWith({InlineMocks.class, DisplayCopies.class})
class KitMenuTest {

    private static final Duration SETTLED = MenuSettings.DEFAULTS.clickDebounce().plusMillis(1);
    private static final int KIT = MenuConservationTest.KIT;
    private static final int TOGGLE = 30;
    private static final int CLAIM = 49;
    private static final Kit SCOUT = MenuConservationTest.SCOUT;
    private static final Kit SNACK = KitRig.kit("snack", Duration.ZERO, false, List.of(), KitRig.item("bread", 8));

    @TempDir
    Path folder;

    private MenuConservationTest.Shop shop;
    private Rig rig;

    @BeforeEach
    void start() {
        shop = new MenuConservationTest.Shop(folder);
        rig = shop.rig;
        rig.bukkit.denied.add(KitGate.BYPASS);
    }

    /** Runs the tasks handed to the next tick, which open and redraw menus, and lets the debounce pass. */
    private void tick() {
        shop.tick();
        shop.testing.advance(SETTLED);
    }

    private void kits(Kit... kits) {
        Map<String, Kit> byId = new HashMap<>();
        for (Kit kit : kits) {
            byId.put(kit.id(), kit);
        }
        rig.kits = Map.copyOf(byId);
    }

    private String name(int slot) {
        Icon icon = shop.testing.icon(shop.menus.session(Board.STEVE).orElseThrow().getInventory(), slot);
        return PlainTextComponentSerializer.plainText().serialize(((Icon.Button) icon).name());
    }

    private List<String> storage() {
        List<String> items = new ArrayList<>();
        for (int slot = 0; slot < Board.STORAGE; slot++) {
            String item = rig.board.steve.get(slot);
            if (item != null) {
                items.add(item);
            }
        }
        return items;
    }

    private List<String> told() {
        return rig.told.stream().map(Rig.Told::key).toList();
    }

    private String menu() {
        return shop.menus.session(Board.STEVE).map(MenuSession::id).orElse("");
    }

    /** Has Steve press {@code slot} with {@code press}, runs every exchange to its end and lets the debounce pass. */
    private void press(Press press, int slot) {
        rig.act(Board.Area.STEVE, press, slot);
        rig.threads.drain();
        shop.testing.advance(SETTLED);
    }

    @Test
    void aLeftClickClaimsTheKitAndItsButtonThenShowsTheWait() {
        kits(SCOUT);
        shop.openKits();
        assertThat(shop.lines(KIT)).containsExactly("", "Ready to claim.", "Left click to claim.",
            "Right click to preview.");

        press(Press.LEFT, KIT);
        tick();

        assertThat(told()).containsExactly(KitNotices.CLAIMED);
        assertThat(storage()).containsExactlyInAnyOrder("bread*8", "iron_sword*1");
        assertThat(rig.kitClaims).hasSize(1);
        assertThat(shop.lines(KIT)).containsExactly("", "Ready again in 1h 0m.", "Right click to preview.");
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
    }

    @Test
    void eachStateShowsItsLinesBelowTheDescription() {
        Kit example = new Kit("example", true, 0, Duration.ZERO, false, new Kit.Icon("chest", true, null, List.of()),
            List.of(KitRig.item("bread", 1)), List.of(), List.of(), List.of());
        Kit camp = KitRig.kit("camp", KitRig.HOUR, false, List.of(), KitRig.item("bread", 1));
        Kit locked = KitRig.kit("locked", Duration.ZERO, false, List.of(), KitRig.item("bread", 1));
        kits(example, camp, locked);
        rig.kitStore.begin(Board.STEVE, "camp", KitRig.NOW.toEpochMilli() + Duration.ofMinutes(90).toMillis());
        rig.bukkit.denied.add(KitGate.PERMISSION + "locked");
        shop.openKits();

        assertThat(name(KIT)).isEqualTo("Camp");
        assertThat(shop.lines(KIT)).containsExactly("", "Ready again in 1h 30m.", "Right click to preview.");
        assertThat(name(KIT + 1)).isEqualTo("Scout Kit");
        assertThat(shop.lines(KIT + 1)).containsExactly("Light armor for a first trip.", "", "Ready to claim.",
            "Left click to claim.", "Right click to preview.");
        assertThat(name(KIT + 2)).isEqualTo("Locked");
        assertThat(shop.lines(KIT + 2)).containsExactly("", "You cannot claim this kit.", "Right click to preview.");
        assertThat(((Icon.Button) shop.testing.icon(shop.menus.session(Board.STEVE).orElseThrow().getInventory(),
            KIT + 1)).glint()).isTrue();

        rig.kitsEnabled = false;
        shop.menus.rerenderLater(shop.menus.session(Board.STEVE).orElseThrow());
        tick();

        assertThat(shop.lines(KIT + 1)).containsExactly("Light armor for a first trip.", "",
            "Kits cannot be claimed right now.", "Right click to preview.");
        press(Press.LEFT, KIT + 1);
        assertThat(told()).containsExactly(KitNotices.DISABLED);
        assertThat(storage()).isEmpty();
    }

    @Test
    void aSurvivalPlayerWithoutThePermissionOfAKitSeesItLockedAndGetsNothing() {
        kits(SCOUT);
        rig.bukkit.denied.add(KitGate.PERMISSION + SCOUT.id());
        shop.openKits();

        press(Press.LEFT, KIT);

        assertThat(told()).containsExactly(KitGate.NO_PERMISSION);
        assertThat(storage()).isEmpty();
        assertThat(rig.kitStore.memory.endsAt(Board.STEVE, SCOUT.id())).isEmpty();
        assertThat(shop.lines(KIT)).contains("You cannot claim this kit.");
    }

    @Test
    void aPlayerWhoLosesTheMenuPermissionWhileItIsOpenClaimsAndPreviewsNothing() {
        kits(SCOUT);
        shop.openKits();
        rig.bukkit.denied.add(KitsMenu.PERMISSION);

        press(Press.LEFT, KIT);
        press(Press.RIGHT, KIT);
        press(Press.LEFT, TOGGLE);
        tick();

        assertThat(told()).isEmpty();
        assertThat(storage()).isEmpty();
        assertThat(menu()).isEqualTo(KitsKind.MENU);
        assertThat(shop.lines(KIT)).contains("Left click to claim.");
    }

    @Test
    void aTouchPlayerUsesTheToggleSoThatALeftClickPreviewsAndClaimsNothing() {
        kits(SCOUT);
        shop.openKits();
        assertThat(name(TOGGLE)).isEqualTo("Preview kits");

        press(Press.LEFT, TOGGLE);
        tick();

        assertThat(name(TOGGLE)).isEqualTo("Claim kits");
        assertThat(shop.lines(KIT)).containsExactly("", "Click to preview.");
        press(Press.LEFT, KIT);
        assertThat(told()).isEmpty();
        assertThat(storage()).isEmpty();
        assertThat(rig.kitClaims).isEmpty();
        tick();
        assertThat(menu()).isEqualTo(KitPreviewKind.MENU);

        press(Press.LEFT, CLAIM);

        assertThat(told()).containsExactly(KitNotices.CLAIMED);
        assertThat(storage()).containsExactlyInAnyOrder("bread*8", "iron_sword*1");
    }

    @Test
    void aLeftClickAfterTheToggleAndBeforeTheRedrawPreviewsAndClaimsNothing() {
        kits(SNACK);
        shop.openKits();

        press(Press.LEFT, TOGGLE);
        press(Press.LEFT, KIT);

        assertThat(told()).isEmpty();
        assertThat(storage()).isEmpty();
        tick();
        assertThat(menu()).isEqualTo(KitPreviewKind.MENU);
    }

    @Test
    void theToggleTurnsBackToClaiming() {
        kits(SNACK);
        shop.openKits();
        press(Press.LEFT, TOGGLE);
        tick();
        press(Press.LEFT, TOGGLE);
        tick();

        press(Press.LEFT, KIT);

        assertThat(told()).containsExactly(KitNotices.CLAIMED);
        assertThat(storage()).containsExactly("bread*8");
    }

    @Test
    void aRightClickShowsTheItemsGivenThenTheItemsShownWithTheirLines() {
        KitItem sword = new KitItem("iron_sword", null, 1, 1, null, List.of(), List.of(
            new KitEnchant("minecraft:sharpness", true, 1, 3), new KitEnchant("viper", false, 2, 2),
            new KitEnchant("unknown", false, 0, 1)), List.of(),
            null, null, List.of(), null, false, 0, false);
        KitItem bread = KitRig.item("bread", 70);
        KitItem shown = KitRig.item("diamond", 1);
        Kit kit = new Kit("hero", true, 0, Duration.ZERO, false, new Kit.Icon("chest", false, null, List.of()),
            List.of(sword, bread), List.of(shown), List.of(), List.of());
        kits(kit);
        shop.openKits();

        press(Press.RIGHT, KIT);
        tick();

        assertThat(menu()).isEqualTo(KitPreviewKind.MENU);
        assertThat(shop.lines(KIT)).containsExactly("enchantment.minecraft.sharpness 1 to 3", "Viper 2");
        assertThat(shop.lines(KIT + 1)).containsExactly("Amount: 70");
        assertThat(shop.lines(KIT + 2)).isEmpty();
        assertThat(((Icon.Real) shop.testing.icon(shop.menus.session(Board.STEVE).orElseThrow().getInventory(),
            KIT + 1)).amount()).isEqualTo(64);
        assertThat(name(CLAIM)).isEqualTo("Claim Hero");
        assertThat(told()).isEmpty();
        assertThat(storage()).isEmpty();

        press(Press.LEFT, 45);
        tick();
        assertThat(menu()).isEqualTo(KitsKind.MENU);
    }

    @Test
    void aPlayerWithAFullInventoryIsRefusedAndNoWaitBegins() {
        kits(SCOUT);
        for (int slot = 0; slot < Board.STORAGE; slot++) {
            rig.board.steve.set(slot, "dirt*64");
        }
        shop.openKits();

        press(Press.LEFT, KIT);
        tick();

        assertThat(told()).containsExactly(KitNotices.CAPACITY);
        assertThat(storage()).hasSize(Board.STORAGE).containsOnly("dirt*64");
        assertThat(rig.kitStore.memory.endsAt(Board.STEVE, SCOUT.id())).isEmpty();
        assertThat(shop.lines(KIT)).contains("Ready to claim.");
    }

    @Test
    void aCreativePlayerTakesNoCopyFromThePreview() {
        kits(SCOUT);
        shop.openKitPreview();
        List<Press> creative = Press.all().stream().filter(Press::creative).toList();
        assertThat(creative).isNotEmpty();

        for (Press press : creative) {
            for (int slot : List.of(KIT, KIT + 1, CLAIM)) {
                Rig.Pressed pressed = rig.press(Board.Area.STEVE, press, slot, List.of(KIT, KIT + 1));
                assertThat(pressed.cancelled()).as(press + " on " + slot).isTrue();
                Ledger.assertUnchanged(pressed.before(), pressed.after());
                shop.testing.advance(SETTLED);
            }
        }

        assertThat(rig.board.steve.get(Slots.CURSOR)).isNull();
        assertThat(storage()).isEmpty();
        assertThat(told()).isEmpty();
    }

    @Test
    void aCreativePlayerClaimsByALeftClickAsAnyPlayerDoes() {
        kits(SNACK);
        shop.openKits();

        press(new Press("creative-left", Press.Kind.SLOT, ClickType.LEFT, 0, true), KIT);

        assertThat(told()).containsExactly(KitNotices.CLAIMED);
        assertThat(storage()).containsExactly("bread*8");
    }

    @Test
    void aMenuDrawnBeforeAReloadGivesNothingOfAKitThatChangedOrWent() {
        kits(SCOUT, SNACK);
        shop.openKits();
        Kit longer = new Kit(SCOUT.id(), true, 0, Duration.ofHours(2), false, SCOUT.icon(), SCOUT.items(),
            List.of(), List.of(), List.of());
        kits(longer);

        rig.act(Board.Area.STEVE, Press.LEFT, KIT);
        rig.threads.drain();
        rig.act(Board.Area.STEVE, Press.LEFT, KIT + 1);
        rig.threads.drain();

        assertThat(told()).containsExactly(KitGate.CHANGED, KitGate.GONE);
        assertThat(storage()).isEmpty();
        assertThat(rig.kitClaims).isEmpty();
        assertThat(rig.kitStore.memory.endsAt(Board.STEVE, SCOUT.id())).isEmpty();

        tick();
        press(Press.LEFT, KIT + 1);
        assertThat(told()).hasSize(2);
        press(Press.LEFT, KIT);

        assertThat(told()).containsExactly(KitGate.CHANGED, KitGate.GONE, KitNotices.CLAIMED);
        assertThat(rig.kitClaims).singleElement().extracting(claimed -> claimed.kit()).isEqualTo(longer);
    }

    @Test
    void aClickRightAfterAReloadRedrewAnEditedKitIsDropped() {
        kits(SCOUT);
        shop.openKits();
        Kit longer = new Kit(SCOUT.id(), true, 0, Duration.ofDays(7), false, SCOUT.icon(), SCOUT.items(),
            List.of(), List.of(), List.of());
        kits(longer);
        shop.menus.session(Board.STEVE).ifPresent(shop.menus::rerenderLater);
        shop.tick();

        rig.act(Board.Area.STEVE, Press.LEFT, KIT);
        rig.threads.drain();

        assertThat(told()).isEmpty();
        assertThat(storage()).isEmpty();
        assertThat(rig.kitClaims).isEmpty();
        assertThat(rig.kitStore.memory.endsAt(Board.STEVE, SCOUT.id())).isEmpty();
        shop.testing.advance(SETTLED);
        press(Press.LEFT, KIT);
        assertThat(told()).containsExactly(KitNotices.CLAIMED);
        assertThat(rig.kitClaims).singleElement().extracting(claimed -> claimed.kit()).isEqualTo(longer);
    }

    @Test
    void aRedrawOfAKitThatDidNotChangeKeepsItsButtonClickable() {
        kits(SNACK);
        shop.openKits();
        kits(KitRig.kit("snack", Duration.ZERO, false, List.of(), KitRig.item("bread", 8)));
        shop.menus.session(Board.STEVE).ifPresent(shop.menus::rerenderLater);
        shop.tick();

        press(Press.LEFT, KIT);

        assertThat(told()).containsExactly(KitNotices.CLAIMED);
        assertThat(storage()).containsExactly("bread*8");
    }

    @Test
    void aClaimRightAfterAReloadRedrewThePreviewOfAnEditedKitIsDropped() {
        kits(SCOUT);
        shop.openKitPreview();
        Kit wooden = new Kit(SCOUT.id(), true, 0, SCOUT.cooldown(), false, SCOUT.icon(),
            List.of(KitRig.item("wooden_sword", 1)), List.of(), List.of(), List.of());
        kits(wooden);
        shop.menus.session(Board.STEVE).ifPresent(shop.menus::rerenderLater);
        shop.tick();

        rig.act(Board.Area.STEVE, Press.LEFT, CLAIM);
        rig.threads.drain();
        shop.tick();
        rig.act(Board.Area.STEVE, Press.LEFT, CLAIM);
        rig.threads.drain();

        assertThat(told()).isEmpty();
        assertThat(storage()).isEmpty();
        assertThat(rig.kitClaims).isEmpty();
        assertThat(name(CLAIM)).isEqualTo("Claim Scout");
        assertThat(Stacks.text(((Icon.Real) shop.testing.icon(shop.menus.session(Board.STEVE).orElseThrow()
            .getInventory(), KIT)).base())).isEqualTo("wooden_sword*1");
        shop.testing.advance(SETTLED);
        press(Press.LEFT, CLAIM);
        assertThat(told()).containsExactly(KitNotices.CLAIMED);
        assertThat(storage()).containsExactly("wooden_sword*1");
    }

    @Test
    void theListFollowsTheOrderOfEachKitThenItsId() {
        kits(ordered("b", 0), ordered("a", 5), ordered("c", 0));
        shop.openKits();

        assertThat(List.of(name(KIT), name(KIT + 1), name(KIT + 2))).containsExactly("B", "C", "A");
    }

    @Test
    void aKitOnTheSecondPageIsReachedByTheNextPageButtonAndClaimedThere() {
        List<Kit> many = new ArrayList<>();
        for (char id = 'a'; id <= 'n'; id++) {
            many.add(ordered(String.valueOf(id), 0));
        }
        many.add(KitRig.kit("o", Duration.ZERO, false, List.of(), KitRig.item("diamond", 1)));
        kits(many.toArray(Kit[]::new));
        shop.openKits();
        assertThat(name(25)).isEqualTo("N");

        press(Press.LEFT, 34);
        tick();
        assertThat(name(KIT)).isEqualTo("O");
        press(Press.LEFT, KIT);

        assertThat(told()).containsExactly(KitNotices.CLAIMED);
        assertThat(storage()).containsExactly("diamond*1");
        assertThat(rig.kitClaims).singleElement().extracting(claimed -> claimed.kit().id()).isEqualTo("o");
    }

    @Test
    void aCopyInThePreviewGlintsOnlyForAnEnchantmentAClaimPutsOn() {
        rig.enchantments = ShopFixtures.registry(ShopFixtures.enchantment("viper", true, 3, "rare"),
            ShopFixtures.enchantment("dormant", false, 2, "rare"));
        Kit tools = new Kit("tools", true, 0, Duration.ZERO, false, new Kit.Icon("chest", false, null, List.of()),
            List.of(enchanted("iron_pickaxe", new KitEnchant("viper", false, 1, 1)),
                enchanted("iron_sword", new KitEnchant("dormant", false, 2, 2)),
                enchanted("iron_axe", new KitEnchant("minecraft:efficiency", true, 0, 2)), KitRig.item("bread", 1)),
            List.of(), List.of(), List.of());
        kits(tools);

        shop.openKitPreview();

        assertThat(rig.kitGlints).containsExactlyInAnyOrder("iron_pickaxe", "iron_axe");
        assertThat(shop.lines(KIT + 1)).isEmpty();
    }

    /** A kit of one bread that stands at {@code order} in the list. */
    private static Kit ordered(String id, int order) {
        return new Kit(id, true, order, Duration.ZERO, false, new Kit.Icon("chest", false, null, List.of()),
            List.of(KitRig.item("bread", 1)), List.of(), List.of(), List.of());
    }

    /** One {@code material} with {@code enchantment}. */
    private static KitItem enchanted(String material, KitEnchant enchantment) {
        return new KitItem(material, null, 1, 1, null, List.of(), List.of(enchantment), List.of(), null, null,
            List.of(), null, false, 0, false);
    }

    @Test
    void aPreviewDrawnBeforeAReloadClaimsNothingOfAKitThatWent() {
        kits(SCOUT);
        shop.openKitPreview();
        kits(SNACK);

        press(Press.LEFT, CLAIM);

        assertThat(told()).containsExactly(KitGate.GONE);
        assertThat(storage()).isEmpty();
        tick();
        assertThat(shop.lines(22)).isEmpty();
        assertThat(name(22)).isEqualTo("This kit gives no items");
        press(Press.LEFT, CLAIM);
        assertThat(told()).hasSize(1);
    }

    @Test
    void twoQuickClicksClaimAKitWithoutAWaitOnce() {
        kits(SNACK);
        shop.openKits();
        rig.threads.folia(ThreadTag.entity(Board.STEVE));

        rig.act(Board.Area.STEVE, Press.LEFT, KIT);
        rig.act(Board.Area.STEVE, Press.LEFT, KIT);
        shop.testing.advance(SETTLED);
        rig.act(Board.Area.STEVE, new Press("shift-left", Press.Kind.SLOT, ClickType.SHIFT_LEFT, 0, false), KIT);
        rig.threads.drain();

        assertThat(rig.kitClaims).hasSize(1);
        assertThat(storage()).containsExactly("bread*8");
        assertThat(told()).containsExactly(KitNotices.CLAIMED);
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
    }

    @Test
    void standbyKitsSwitchedOffAndAFileWithAMistakeKeepTheMenuClosed() {
        kits(SCOUT);
        rig.standby = true;
        shop.parts.kits().open(rig.bukkit.player(Board.Area.STEVE));
        rig.standby = false;
        rig.kitsEnabled = false;
        shop.parts.kits().open(rig.bukkit.player(Board.Area.STEVE));
        rig.kitsEnabled = true;
        rig.kitsOpen = false;
        shop.parts.kits().open(rig.bukkit.player(Board.Area.STEVE));

        assertThat(rig.nextTick).isEmpty();
        assertThat(rig.bukkit.said.get(Board.Area.STEVE)).hasSize(3).satisfies(said -> {
            assertThat(said.get(0)).contains("stands by");
            assertThat(said.get(1)).isEqualTo("Kits are switched off.");
            assertThat(said.get(2)).isEqualTo("Kits cannot be claimed right now. Tell an admin.");
        });
    }

    @Test
    void aKitThatIsSwitchedOffIsNotListed() {
        Kit off = new Kit("off", false, 0, Duration.ZERO, false, SCOUT.icon(), SCOUT.items(), List.of(), List.of(),
            List.of());
        kits(off);
        shop.openKits();

        assertThat(name(13)).isEqualTo("No kits yet");
        press(Press.LEFT, KIT);
        assertThat(told()).isEmpty();
    }
}
