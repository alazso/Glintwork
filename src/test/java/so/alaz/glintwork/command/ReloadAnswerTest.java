package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.ConsoleCommandSender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.Scheduler;

class ReloadAnswerTest {

    private static final String FAILED = "A file has errors, listed in the console. A file that was in effect keeps"
        + " what it had. A new file with errors is not loaded.";

    @TempDir
    Path plugins;

    private List<String> reload(boolean loaded, List<String> withdrawn) throws CommandSyntaxException {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        Messages messages = Messages.load(plugins.resolve("Glintwork"),
            () -> ReloadAnswerTest.class.getResourceAsStream("/lang/en.yml"), logger, "en", true);
        GlintworkCommand command = new GlintworkCommand(null, null, null, null, null, null, null, null, null, null,
            null, null, messages, mock(Scheduler.class), new Random(1), List::of, () -> loaded,
            new GlintworkCommand.Tools(null, null, null, null, () -> false, null, null, null, null, null, null, null,
                null, Optional.empty(), null, null, ZoneOffset.UTC, () -> withdrawn, null, null, null));
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        ArgumentType<PlayerSelectorArgumentResolver> player = reader -> mock(PlayerSelectorArgumentResolver.class);
        try (MockedStatic<ArgumentTypes> types = mockStatic(ArgumentTypes.class)) {
            types.when(ArgumentTypes::player).thenReturn(player);
            dispatcher.getRoot().addChild(command.tree());
        }
        ConsoleCommandSender sender = mock(ConsoleCommandSender.class);
        when(sender.hasPermission(anyString())).thenReturn(true);
        CommandSourceStack source = mock(CommandSourceStack.class);
        when(source.getSender()).thenReturn(sender);

        dispatcher.execute("glintwork reload", source);

        ArgumentCaptor<Component> lines = ArgumentCaptor.forClass(Component.class);
        verify(sender, atLeast(1)).sendMessage(lines.capture());
        return lines.getAllValues().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList();
    }

    @Test
    void aReloadThatWithdrewAKitNamesIt() throws Exception {
        assertThat(reload(false, List.of("hero", "starter"))).containsExactly(FAILED,
            "A kit file with errors gives no kit. Withdrawn until the file is fixed: hero, starter.");
    }

    @Test
    void aReloadThatWithdrewNoKitSaysNothingAboutKits() throws Exception {
        assertThat(reload(false, List.of())).containsExactly(FAILED);
        assertThat(reload(true, List.of())).containsExactly("Every file is read and in effect.");
    }
}
