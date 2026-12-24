package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.inventory.ClickType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitGate;
import so.alaz.glintwork.enchanter.TimeLeft;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.taffy.platform.Messages;

class KitButtonTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Kit GLOWING = new Kit("scout", true, 0, Duration.ofHours(1), false,
        new Kit.Icon("chest", true, null, List.of()), List.of(), List.of(), List.of(), List.of());

    @TempDir
    Path folder;

    private Messages messages;

    @BeforeEach
    void load() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        messages = Messages.load(folder, () -> KitButtonTest.class.getResourceAsStream("/lang/en.yml"), logger, "en",
            true);
    }

    private List<String> lines(KitButton button) {
        TagResolver[] tags = button.tags().entrySet().stream()
            .map(entry -> Placeholder.unparsed(entry.getKey(), entry.getValue())).toArray(TagResolver[]::new);
        return messages.lines(Locale.ENGLISH, button.key(), tags).stream().map(PLAIN::serialize).toList();
    }

    private static Optional<Refusal> waiting(long millis) {
        TimeLeft left = TimeLeft.of(millis);
        return Optional.of(Refusal.policy(KitGate.COOLDOWN + left.unit().key(), left.tags()));
    }

    @Test
    void aKitThatCanBeClaimedSaysSoAndGlowsAsWritten() {
        KitButton button = KitButton.of(GLOWING, false, true, Optional.empty());

        assertThat(button.state()).isEqualTo(KitButton.State.READY);
        assertThat(button.glow()).isTrue();
        assertThat(lines(button)).containsExactly("", "Ready to claim.", "Left click to claim.",
            "Right click to preview.");
        assertThat(button.claims(ClickType.LEFT)).isTrue();
        assertThat(button.claims(ClickType.SHIFT_LEFT)).isTrue();
        assertThat(button.claims(ClickType.RIGHT)).isFalse();
        assertThat(button.claims(ClickType.SHIFT_RIGHT)).isFalse();
    }

    @Test
    void aWaitShowsTheTimeLeftInEachUnitWithoutTheGlow() {
        long minute = 60_000;

        assertThat(lines(KitButton.of(GLOWING, false, true, waiting(26 * 60 * minute))))
            .containsExactly("", "Ready again in 1d 2h.", "Right click to preview.");
        assertThat(lines(KitButton.of(GLOWING, false, true, waiting(90 * minute))))
            .containsExactly("", "Ready again in 1h 30m.", "Right click to preview.");
        assertThat(lines(KitButton.of(GLOWING, false, true, waiting(5 * minute))))
            .containsExactly("", "Ready again in 5m.", "Right click to preview.");
        assertThat(lines(KitButton.of(GLOWING, false, true, waiting(4_500))))
            .containsExactly("", "Ready again in 5s.", "Right click to preview.");
        KitButton button = KitButton.of(GLOWING, false, true, waiting(5 * minute));
        assertThat(button.state()).isEqualTo(KitButton.State.COOLDOWN);
        assertThat(button.key()).isEqualTo("gui.kits.kit.cooldown.minutes");
        assertThat(button.glow()).isFalse();
        assertThat(button.claims(ClickType.LEFT)).isTrue();
    }

    @Test
    void aKitWithoutThePermissionIsLockedWithoutTheGlow() {
        KitButton button = KitButton.of(GLOWING, false, true,
            Optional.of(Refusal.policy(KitGate.NO_PERMISSION, Map.of())));

        assertThat(button.state()).isEqualTo(KitButton.State.LOCKED);
        assertThat(button.glow()).isFalse();
        assertThat(lines(button)).containsExactly("", "You cannot claim this kit.", "Right click to preview.");
        assertThat(button.claims(ClickType.LEFT)).isTrue();
    }

    @Test
    void aStoreThatIsNotReadyOrKitsThatCannotBeClaimedShowThatNoKitCanBeClaimed() {
        KitButton store = KitButton.of(GLOWING, false, true,
            Optional.of(Refusal.policy(KitGate.UNAVAILABLE, Map.of())));
        KitButton off = KitButton.of(GLOWING, false, false, Optional.empty());

        assertThat(List.of(store, off)).allSatisfy(button -> {
            assertThat(button.state()).isEqualTo(KitButton.State.UNAVAILABLE);
            assertThat(button.glow()).isFalse();
            assertThat(lines(button)).containsExactly("", "Kits cannot be claimed right now.",
                "Right click to preview.");
        });
    }

    @Test
    void inPreviewModeEveryClickPreviewsAndTheGlowIsAsWritten() {
        KitButton button = KitButton.of(GLOWING, true, true, waiting(60_000));

        assertThat(button.state()).isEqualTo(KitButton.State.PREVIEW);
        assertThat(button.glow()).isTrue();
        assertThat(lines(button)).containsExactly("", "Click to preview.");
        assertThat(List.of(ClickType.LEFT, ClickType.SHIFT_LEFT, ClickType.RIGHT, ClickType.SHIFT_RIGHT))
            .noneMatch(button::claims);
    }

    @Test
    void aKitThatDoesNotGlowNeverGlows() {
        Kit plain = new Kit("snack", true, 0, Duration.ZERO, false, new Kit.Icon("bread", false, null, List.of()),
            List.of(), List.of(), List.of(), List.of());

        assertThat(KitButton.of(plain, false, true, Optional.empty()).glow()).isFalse();
        assertThat(KitButton.of(plain, true, true, Optional.empty()).glow()).isFalse();
    }
}
