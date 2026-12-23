package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.InstantSource;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.CommandMinecart;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import so.alaz.glintwork.ce.CeFinalize;
import so.alaz.glintwork.ce.CeMirror;
import so.alaz.glintwork.ce.FinalizeConfirm;
import so.alaz.taffy.platform.Messages;

class ImportBranchTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final String IMPORT = GlintworkCommand.ADMIN + "import";
    private static final String SENDER = "Only a player or the console can finalize the import.";

    @TempDir
    Path plugins;

    private CeMirror mirror;
    private CommandNode<CommandSourceStack> branch;
    private CommandDispatcher<CommandSourceStack> dispatcher;

    @BeforeEach
    void start() throws IOException {
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        mirror = CeMirror.detect(plugins.resolve("Glintwork"), plugins.resolve("CrazyEnchantments"), failure -> { });
        CeFinalize finalize = new CeFinalize(mirror, () -> false,
            new FinalizeConfirm(InstantSource.system(), new SecureRandom()), () -> { }, failure -> { });
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        Messages messages = Messages.load(plugins.resolve("Glintwork"),
            () -> ImportBranchTest.class.getResourceAsStream("/lang/en.yml"), logger, "en", true);
        GlintworkCommand command = new GlintworkCommand(null, null, null, null, null, null, null, null, null, null,
            null, null, messages, null, null, null, null, new GlintworkCommand.Tools(null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, finalize));
        branch = command.importBranch().build();
        dispatcher = new CommandDispatcher<>();
        dispatcher.getRoot().addChild(branch);
    }

    private static <T extends CommandSender> T sender(Class<T> type, Set<String> permissions) {
        T sender = mock(type);
        when(sender.hasPermission(anyString())).thenAnswer(asked -> permissions.contains(asked.<String>getArgument(0)));
        return sender;
    }

    private static CommandSourceStack source(CommandSender sender) {
        CommandSourceStack source = mock(CommandSourceStack.class);
        when(source.getSender()).thenReturn(sender);
        return source;
    }

    private static List<String> said(CommandSender sender) {
        ArgumentCaptor<Component> lines = ArgumentCaptor.forClass(Component.class);
        verify(sender, atLeast(1)).sendMessage(lines.capture());
        return lines.getAllValues().stream().map(PLAIN::serialize).toList();
    }

    private static String code(CommandSender sender) {
        List<String> said = said(sender);
        String confirm = said.get(said.size() - 1);
        String start = "/glintwork import finalize ";
        int from = confirm.indexOf(start) + start.length();
        return confirm.substring(from, from + FinalizeConfirm.LENGTH);
    }

    @Test
    void theImportPermissionAloneDoesNotReachFinalize() {
        CommandSourceStack importer = source(sender(ConsoleCommandSender.class, Set.of(IMPORT)));
        CommandSourceStack owner =
            source(sender(ConsoleCommandSender.class, Set.of(IMPORT, GlintworkCommand.FINALIZE)));
        CommandSourceStack other = source(sender(ConsoleCommandSender.class, Set.of(GlintworkCommand.FINALIZE)));

        assertThat(branch.canUse(importer)).isTrue();
        assertThat(branch.getChild("finalize").canUse(importer)).isFalse();
        assertThat(branch.getChild("finalize").canUse(owner)).isTrue();
        assertThat(branch.canUse(other)).isFalse();
        assertThat(branch.getChild("source").canUse(importer)).isTrue();
    }

    @Test
    void theSourceTakesApplyAndPermissionsAndTheBranchTakesFinalize() {
        CommandNode<CommandSourceStack> source = branch.getChild("source");

        assertThat(source.getCommand()).isNotNull();
        assertThat(source.getChild("apply").getCommand()).isNotNull();
        assertThat(source.getChild("permissions").getCommand()).isNotNull();
        assertThat(source.getChild("permissions").getChild("table").getCommand()).isNotNull();
        assertThat(branch.getChild("finalize").getChild("code").getCommand()).isNotNull();
    }

    @Test
    void theUsageOfTheImportNamesTheSourceForEverySender() {
        CommandNode<CommandSourceStack> root = dispatcher.getRoot();

        for (Set<String> permissions : List.of(Set.of(IMPORT), Set.of(IMPORT, GlintworkCommand.FINALIZE))) {
            assertThat(Usage.of(root, source(sender(ConsoleCommandSender.class, permissions))))
                .extracting(Usage.Line::text).containsExactly("import <source> [apply]");
        }
    }

    @Test
    void aSenderThatIsNoPlayerAndNotTheConsoleIsRefusedBeforeACodeIsMade() throws CommandSyntaxException {
        Set<String> all = Set.of(IMPORT, GlintworkCommand.FINALIZE);
        for (Class<? extends CommandSender> type : List.of(BlockCommandSender.class,
            RemoteConsoleCommandSender.class, CommandMinecart.class)) {
            CommandSender sender = sender(type, all);

            assertThat(dispatcher.execute("import finalize", source(sender))).as(type.getSimpleName()).isZero();
            assertThat(dispatcher.execute("import finalize ABCDEF", source(sender))).isZero();

            assertThat(said(sender)).as(type.getSimpleName()).containsExactly(SENDER, SENDER);
        }
        assertThat(mirror.finalized()).isFalse();
    }

    @Test
    void theCodeOfTheConsoleFinalizesOnlyForTheConsole() throws CommandSyntaxException {
        Set<String> all = Set.of(IMPORT, GlintworkCommand.FINALIZE);
        ConsoleCommandSender console = sender(ConsoleCommandSender.class, all);
        Player player = sender(Player.class, all);
        when(player.getUniqueId()).thenReturn(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        CommandSender block = sender(BlockCommandSender.class, all);

        assertThat(dispatcher.execute("import finalize", source(console))).isEqualTo(1);
        assertThat(said(console)).hasSize(4);
        String code = code(console);
        assertThat(dispatcher.execute("import finalize " + code, source(block))).isZero();
        assertThat(dispatcher.execute("import finalize " + code, source(player))).isZero();
        assertThat(mirror.finalized()).isFalse();

        assertThat(dispatcher.execute("import finalize " + code, source(console))).isEqualTo(1);

        assertThat(mirror.finalized()).isTrue();
        assertThat(said(player)).containsExactly(
            "No finalize waits for you. Run /glintwork import finalize first and read what it says.");
    }

    @Test
    void aPlayerFinalizesWithTheirOwnCode() throws CommandSyntaxException {
        Player player = sender(Player.class, Set.of(IMPORT, GlintworkCommand.FINALIZE));
        when(player.getUniqueId()).thenReturn(UUID.fromString("00000000-0000-0000-0000-000000000001"));

        assertThat(dispatcher.execute("import finalize", source(player))).isEqualTo(1);
        assertThat(dispatcher.execute("import finalize " + code(player), source(player))).isEqualTo(1);

        assertThat(mirror.finalized()).isTrue();
    }
}
