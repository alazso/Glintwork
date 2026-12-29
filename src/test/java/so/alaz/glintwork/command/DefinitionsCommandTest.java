package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.Scheduler;

/** {@code /glintwork definitions}, which opens the browser of the enchantment files for the player who runs it. */
class DefinitionsCommandTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final String PERMISSION = GlintworkCommand.ADMIN + "definitions";

    @TempDir
    Path plugins;

    private final List<Player> opened = new ArrayList<>();
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();

    @BeforeEach
    void start() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        Messages messages = Messages.load(plugins.resolve("Glintwork"),
            () -> DefinitionsCommandTest.class.getResourceAsStream("/lang/en.yml"), logger, "en", true);
        GlintworkCommand command = new GlintworkCommand(null, null, null, null, null, null, null, null, null, null,
            null, null, messages, mock(Scheduler.class), new Random(1), List::of, () -> true,
            new GlintworkCommand.Tools(null, null, null, null, () -> true, null, null, null, null, null, null, null,
                null, Optional.empty(), null, null, ZoneOffset.UTC, List::of, null, null, opened::add));
        ArgumentType<PlayerSelectorArgumentResolver> player = reader -> {
            reader.readUnquotedString();
            return mock(PlayerSelectorArgumentResolver.class);
        };
        try (MockedStatic<ArgumentTypes> types = mockStatic(ArgumentTypes.class)) {
            types.when(ArgumentTypes::player).thenReturn(player);
            dispatcher.getRoot().addChild(command.tree());
        }
    }

    /** A sender who holds exactly {@code held}, whatever its operator flag says. */
    private static <T extends CommandSender> T sender(Class<T> type, String... held) {
        T sender = mock(type);
        Set<String> permissions = Set.of(held);
        when(sender.hasPermission(anyString())).thenAnswer(call -> permissions.contains(call.getArgument(0)));
        when(sender.isOp()).thenReturn(true);
        when(sender.getName()).thenReturn("Admin");
        return sender;
    }

    private static CommandSourceStack source(CommandSender sender) {
        CommandSourceStack source = mock(CommandSourceStack.class);
        when(source.getSender()).thenReturn(sender);
        if (sender instanceof Entity entity) {
            when(source.getExecutor()).thenReturn(entity);
        }
        return source;
    }

    private static List<String> said(CommandSender sender) {
        ArgumentCaptor<Component> lines = ArgumentCaptor.forClass(Component.class);
        verify(sender, atLeast(1)).sendMessage(lines.capture());
        return lines.getAllValues().stream().map(PLAIN::serialize).toList();
    }

    private CommandNode<CommandSourceStack> root() {
        return dispatcher.getRoot().getChild("glintwork");
    }

    @Test
    void aPlayerWithThePermissionOpensTheBrowser() throws CommandSyntaxException {
        Player admin = sender(Player.class, PERMISSION);

        assertThat(dispatcher.execute("glintwork definitions", source(admin))).isOne();

        assertThat(opened).containsExactly(admin);
        verify(admin, never()).sendMessage(any(Component.class));
    }

    @Test
    void thePermissionAloneShowsTheCommandAndItsLineOfTheHelp() {
        CommandSourceStack admin = source(sender(Player.class, PERMISSION));

        assertThat(root().canUse(admin)).isTrue();
        assertThat(Usage.of(root(), admin)).extracting(Usage.Line::text).containsExactly("definitions");
    }

    @Test
    void anOperatorWithoutThePermissionCannotRunIt() {
        CommandSourceStack plain = source(sender(Player.class, "glintwork.player.help"));

        assertThat(root().getChild("definitions").canUse(plain)).isFalse();
        assertThatThrownBy(() -> dispatcher.execute("glintwork definitions", plain))
            .isInstanceOf(CommandSyntaxException.class);
        assertThat(opened).isEmpty();
    }

    @Test
    void theConsoleIsToldThatOnlyAPlayerOpensTheBrowserAndWhereTheProblemsAre() throws CommandSyntaxException {
        ConsoleCommandSender console = sender(ConsoleCommandSender.class, PERMISSION);

        assertThat(dispatcher.execute("glintwork definitions", source(console))).isZero();

        assertThat(said(console)).containsExactly("Only a player can open the browser of the enchantment files."
            + " /glintwork validate lists their problems.");
        assertThat(opened).isEmpty();
    }
}
