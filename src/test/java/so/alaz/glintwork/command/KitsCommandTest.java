package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.tree.CommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeNames;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.Scheduler;

class KitsCommandTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final String LATER = "The result shows in the server console. A remote console only hears what a"
        + " command says before it ends.";

    @TempDir
    Path plugins;

    private final ConsoleCommandSender console = mock(ConsoleCommandSender.class);
    private final Player steve = mock(Player.class);
    private final List<Runnable> ticks = new ArrayList<>();
    private final List<Runnable> retired = new ArrayList<>();
    private final List<String> orders = new ArrayList<>();
    private final List<Player> opened = new ArrayList<>();
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    private boolean standby;
    private List<String> withdrawn = List.of();
    private ShopNotice answer = notice(true, "command.kits.given");

    private static ShopNotice notice(boolean done, String key) {
        return new ShopNotice(done, key, Map.of("kit", "Example", "player", "Steve", "slots", "3"),
            Map.of("kit", "kit.example.name"));
    }

    private final KitOrders<Player> kits = new KitOrders<>() {
        @Override
        public Collection<String> ids() {
            return List.of("example");
        }

        @Override
        public boolean known(String kit) {
            return kit.equals("example");
        }

        @Override
        public void give(Player receiver, String kit, boolean own, Consumer<ShopNotice> said) {
            orders.add("give " + kit + " " + receiver.getName() + (own ? " own" : ""));
            said.accept(answer);
        }

        @Override
        public void claim(Player receiver, String kit, boolean own, Consumer<ShopNotice> said) {
            orders.add("claim " + kit + " " + receiver.getName() + (own ? " own" : ""));
            said.accept(answer);
        }

        @Override
        public ShopNotice reset(String kit, String player) {
            orders.add("reset " + kit + " " + player);
            return answer;
        }
    };

    @BeforeEach
    void start() throws CommandSyntaxException {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        Messages messages = Messages.load(plugins.resolve("Glintwork"),
            () -> KitsCommandTest.class.getResourceAsStream("/lang/en.yml"), logger, "en", true);
        Scheduler scheduler = mock(Scheduler.class);
        doAnswer(call -> {
            ticks.add(call.getArgument(1, Runnable.class));
            retired.add(call.getArgument(2, Runnable.class));
            return null;
        }).when(scheduler).entity(any(Entity.class), any(Runnable.class), any(Runnable.class));
        when(steve.getName()).thenReturn("Steve");
        GlintworkCommand command = new GlintworkCommand(null, null, null, null, null, null, null, null, null, null,
            null, null, messages, scheduler, new Random(1), List::of, () -> true, new GlintworkCommand.Tools(null,
                null, null, null, () -> standby, null, null, null, null, null, null, null, null, Optional.empty(),
                null, () -> console, ZoneOffset.UTC, () -> withdrawn, kits, opened::add, null));
        PlayerSelectorArgumentResolver named = mock(PlayerSelectorArgumentResolver.class);
        when(named.resolve(any())).thenReturn(List.of(steve));
        ArgumentType<PlayerSelectorArgumentResolver> player = reader -> {
            reader.readUnquotedString();
            return named;
        };
        try (MockedStatic<ArgumentTypes> types = mockStatic(ArgumentTypes.class)) {
            types.when(ArgumentTypes::player).thenReturn(player);
            dispatcher.getRoot().addChild(command.tree());
            dispatcher.getRoot().addChild(new CeCommands(command.targets(), new CeNames(CeAliases.load()))
                .tree("gkitz"));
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

    private static <T extends CommandSender> T admin(Class<T> type) {
        return sender(type, "glintwork.admin.kits.give", "glintwork.admin.kits.claim", "glintwork.admin.kits.reset");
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

    private CommandNode<CommandSourceStack> kitsNode() {
        return dispatcher.getRoot().getChild("glintwork").getChild("kits");
    }

    @Test
    void anOperatorWithoutAKitPermissionCannotUseTheBranch() {
        CommandSourceStack plain = source(sender(Player.class, "glintwork.player.help"));

        assertThat(dispatcher.getRoot().getChild("glintwork").canUse(plain)).isTrue();
        assertThat(kitsNode().canUse(plain)).isFalse();
        assertThatThrownBy(() -> dispatcher.execute("glintwork kits give example Steve", plain))
            .isInstanceOf(CommandSyntaxException.class);
        assertThat(orders).isEmpty();
    }

    @Test
    void eachKitSubcommandAsksItsOwnPermission() {
        CommandSourceStack resetter = source(sender(ConsoleCommandSender.class, "glintwork.admin.kits.reset"));
        CommandSourceStack giver = source(sender(Player.class, "glintwork.admin.kits.give"));

        assertThat(dispatcher.getRoot().getChild("glintwork").canUse(resetter)).isTrue();
        assertThat(kitsNode().canUse(resetter)).isTrue();
        assertThat(kitsNode().getChild("reset").canUse(resetter)).isTrue();
        assertThat(kitsNode().getChild("give").canUse(resetter)).isFalse();
        assertThat(kitsNode().getChild("claim").canUse(resetter)).isFalse();
        assertThat(kitsNode().getChild("give").canUse(giver)).isTrue();
        assertThat(kitsNode().getChild("claim").canUse(giver)).isFalse();
        assertThat(kitsNode().getChild("reset").canUse(giver)).isFalse();
        assertThat(Usage.of(dispatcher.getRoot().getChild("glintwork"), giver)).extracting(Usage.Line::text)
            .containsExactly("kits [give] <kit> [player]");
        assertThat(Usage.of(dispatcher.getRoot().getChild("glintwork"), resetter)).extracting(Usage.Line::text)
            .containsExactly("kits [reset] <kit> <player>");
        assertThat(Usage.of(dispatcher.getRoot().getChild("glintwork"), source(admin(Player.class))))
            .extracting(Usage.Line::text).containsExactly("kits [give|claim|reset] <kit> [player]");
    }

    @Test
    void aPlayerWithTheKitMenuPermissionOpensTheMenuAndSeesNoSubcommand() throws CommandSyntaxException {
        Player player = sender(Player.class, "glintwork.player.kits");
        CommandSourceStack source = source(player);

        assertThat(dispatcher.getRoot().getChild("glintwork").canUse(source)).isTrue();
        assertThat(kitsNode().canUse(source)).isTrue();
        assertThat(Usage.of(dispatcher.getRoot().getChild("glintwork"), source)).extracting(Usage.Line::text)
            .containsExactly("kits");
        assertThat(dispatcher.execute("glintwork kits", source)).isEqualTo(1);
        assertThatThrownBy(() -> dispatcher.execute("glintwork kits claim example", source))
            .isInstanceOf(CommandSyntaxException.class);

        assertThat(opened).containsExactly(player);
        assertThat(orders).isEmpty();
    }

    @Test
    void aPlayerWithoutTheKitMenuPermissionCannotOpenIt() {
        CommandSourceStack source = source(sender(Player.class, "glintwork.player.help"));

        assertThatThrownBy(() -> dispatcher.execute("glintwork kits", source))
            .isInstanceOf(CommandSyntaxException.class);
        assertThat(opened).isEmpty();
    }

    @Test
    void aPlayerWhoHoldsOnlyAnAdminKitPermissionIsToldThatTheKitMenuIsNotForThem() throws CommandSyntaxException {
        Player resetter = sender(Player.class, "glintwork.admin.kits.reset");

        assertThat(dispatcher.execute("glintwork kits", source(resetter))).isZero();
        assertThat(dispatcher.execute("gkitz", source(resetter))).isZero();

        assertThat(said(resetter)).containsExactly("You may not open the kit menu.", "You may not open the kit menu.");
        assertThat(opened).isEmpty();
    }

    @Test
    void gkitzGiveRunsTheCheckedClaimAndAsksItsPermission() throws CommandSyntaxException {
        ConsoleCommandSender claimer = sender(ConsoleCommandSender.class, "glintwork.admin.kits.claim");
        CommandSourceStack giver = source(sender(ConsoleCommandSender.class, "glintwork.admin.kits.give"));

        assertThat(dispatcher.execute("gkitz give Example Steve", source(claimer))).isEqualTo(1);
        ticks.forEach(Runnable::run);

        assertThat(orders).containsExactly("claim example Steve");
        assertThat(said(claimer)).containsExactly("You gave Scout Kit to Steve.");
        assertThatThrownBy(() -> dispatcher.execute("gkitz give Example Steve", giver))
            .isInstanceOf(CommandSyntaxException.class);
        assertThat(orders).containsExactly("claim example Steve");
    }

    @Test
    void gkitzAloneOpensTheKitMenuAndResetEndsAWait() throws Exception {
        Player player = sender(Player.class, "glintwork.player.kits");
        ConsoleCommandSender resetter = sender(ConsoleCommandSender.class, "glintwork.admin.kits.reset");
        Server server = mock(Server.class);
        doReturn(List.of(steve)).when(server).getOnlinePlayers();
        when(resetter.getServer()).thenReturn(server);
        answer = notice(true, "command.kits.reset");

        assertThat(dispatcher.execute("gkitz", source(player))).isEqualTo(1);
        assertThat(suggested("gkitz reset example st", resetter)).containsExactly("Steve");
        assertThat(dispatcher.execute("gkitz reset Example Steve", source(resetter))).isEqualTo(1);

        assertThat(opened).containsExactly(player);
        assertThat(orders).containsExactly("reset example Steve");
        assertThatThrownBy(() -> dispatcher.execute("gkitz reset example Steve", source(player)))
            .isInstanceOf(CommandSyntaxException.class);
    }

    @Test
    void theConsoleIsToldThatOnlyAPlayerOpensTheKitMenu() throws CommandSyntaxException {
        ConsoleCommandSender own = admin(ConsoleCommandSender.class);

        assertThat(dispatcher.execute("glintwork kits", source(own))).isZero();

        assertThat(said(own)).containsExactly("Only a player can open the kit menu.");
        assertThat(opened).isEmpty();
    }

    @Test
    void aRemoteConsoleIsAnsweredAtOnceAndTheConsoleGetsTheEndOfAGiveAndAClaim() throws CommandSyntaxException {
        RemoteConsoleCommandSender rcon = admin(RemoteConsoleCommandSender.class);

        assertThat(dispatcher.execute("glintwork kits give example Steve", source(rcon))).isEqualTo(1);
        assertThat(dispatcher.execute("glintwork kits claim example Steve", source(rcon))).isEqualTo(1);

        assertThat(said(rcon)).containsExactly(LATER, LATER);
        verify(console, never()).sendMessage(any(Component.class));
        assertThat(orders).isEmpty();
        ticks.forEach(Runnable::run);
        assertThat(orders).containsExactly("give example Steve", "claim example Steve");
        assertThat(said(console)).containsExactly("You gave Scout Kit to Steve.", "You gave Scout Kit to Steve.");
        assertThat(said(rcon)).containsExactly(LATER, LATER);
    }

    @Test
    void theConsoleGetsTheEndItselfAndHasToNameThePlayer() throws CommandSyntaxException {
        ConsoleCommandSender own = admin(ConsoleCommandSender.class);
        answer = notice(false, "command.kits.capacity");

        assertThat(dispatcher.execute("glintwork kits give example", source(own))).isZero();
        assertThat(dispatcher.execute("glintwork kits claim example", source(own))).isZero();
        assertThat(ticks).isEmpty();
        assertThat(dispatcher.execute("glintwork kits claim example Steve", source(own))).isEqualTo(1);
        ticks.forEach(Runnable::run);

        assertThat(said(own)).containsExactly("Name a player at the end of the command.",
            "Name a player at the end of the command.",
            "Steve has no room for Scout Kit. It takes at most 3 free slots. Nothing was given.");
        assertThat(orders).containsExactly("claim example Steve");
    }

    @Test
    void aPlayerWhoNamesNobodyGetsTheKitThemselves() throws CommandSyntaxException {
        Player admin = admin(Player.class);

        assertThat(dispatcher.execute("glintwork kits claim example", source(admin))).isEqualTo(1);
        assertThat(dispatcher.execute("glintwork kits give EXAMPLE Steve", source(admin))).isEqualTo(1);
        ticks.forEach(Runnable::run);

        assertThat(orders).containsExactly("claim example Admin own", "give example Steve");
    }

    @Test
    void aKitThatIsNotThereIsAnsweredAtOnceAndNothingRuns() throws CommandSyntaxException {
        RemoteConsoleCommandSender rcon = admin(RemoteConsoleCommandSender.class);

        assertThat(dispatcher.execute("glintwork kits give hero Steve", source(rcon))).isZero();
        assertThat(dispatcher.execute("glintwork kits claim hero Steve", source(rcon))).isZero();
        assertThat(dispatcher.execute("glintwork kits reset hero Steve", source(rcon))).isZero();

        assertThat(said(rcon)).containsExactly("There is no kit named hero.", "There is no kit named hero.",
            "There is no kit named hero.");
        assertThat(ticks).isEmpty();
        assertThat(orders).isEmpty();
    }

    @Test
    void aKitWhoseFileHasAMistakeIsAnsweredWithTheCommandThatNamesTheMistake() throws CommandSyntaxException {
        RemoteConsoleCommandSender rcon = admin(RemoteConsoleCommandSender.class);
        withdrawn = List.of("starter");
        String line = "The file of the kit starter has a mistake, so the kit is not in use. /glintwork validate"
            + " names the mistake.";

        assertThat(dispatcher.execute("glintwork kits give Starter Steve", source(rcon))).isZero();
        assertThat(dispatcher.execute("glintwork kits claim starter Steve", source(rcon))).isZero();
        assertThat(dispatcher.execute("glintwork kits reset starter Steve", source(rcon))).isZero();

        assertThat(said(rcon)).containsExactly(line, line, line);
        assertThat(ticks).isEmpty();
        assertThat(orders).isEmpty();
    }

    @Test
    void aResetSuggestsANameWithASpaceInQuotesSoThatItReadsAsOneArgument() throws Exception {
        ConsoleCommandSender own = admin(ConsoleCommandSender.class);
        Server server = mock(Server.class);
        Player junior = mock(Player.class);
        when(junior.getName()).thenReturn(".Steve Jr");
        doReturn(List.of(steve, junior)).when(server).getOnlinePlayers();
        when(own.getServer()).thenReturn(server);

        assertThat(suggested("glintwork kits reset example ", own)).containsExactly("\".Steve Jr\"", "Steve");
        assertThat(suggested("glintwork kits reset example .st", own)).containsExactly("\".Steve Jr\"");
        assertThat(suggested("glintwork kits reset example \".Steve J", own)).containsExactly("\".Steve Jr\"");
        assertThat(suggested("glintwork kits reset example ste", own)).containsExactly("Steve");
        assertThat(new StringReader(GlintworkCommand.argument("a \"b\\ c")).readString()).isEqualTo("a \"b\\ c");
        assertThat(GlintworkCommand.argument("Steve_1.-+")).isEqualTo("Steve_1.-+");

        answer = notice(true, "command.kits.reset");
        dispatcher.execute("glintwork kits reset example " + GlintworkCommand.argument(".Steve Jr"), source(own));
        assertThat(orders).containsExactly("reset example .Steve Jr");
    }

    private List<String> suggested(String input, CommandSender sender) throws Exception {
        return dispatcher.getCompletionSuggestions(dispatcher.parse(input, source(sender))).get().getList().stream()
            .map(Suggestion::getText).toList();
    }

    @Test
    void standbyRefusesAGiveAndAClaimAtOnce() throws CommandSyntaxException {
        ConsoleCommandSender own = admin(ConsoleCommandSender.class);
        standby = true;

        assertThat(dispatcher.execute("glintwork kits give example Steve", source(own))).isZero();
        assertThat(dispatcher.execute("glintwork kits claim example Steve", source(own))).isZero();

        assertThat(said(own)).hasSize(2).allMatch(line -> line.startsWith("Glintwork stands by"));
        assertThat(ticks).isEmpty();
        assertThat(orders).isEmpty();
    }

    @Test
    void aReceiverWhoseThreadIsGoneIsReportedAsLeft() throws CommandSyntaxException {
        ConsoleCommandSender own = admin(ConsoleCommandSender.class);

        assertThat(dispatcher.execute("glintwork kits give example Steve", source(own))).isEqualTo(1);
        retired.forEach(Runnable::run);

        assertThat(said(own)).containsExactly("Steve left. Nothing was given.");
        assertThat(orders).isEmpty();
    }

    @Test
    void aResetAnswersWhileTheCommandRunsAlsoForARemoteConsole() throws CommandSyntaxException {
        RemoteConsoleCommandSender rcon = admin(RemoteConsoleCommandSender.class);
        answer = notice(true, "command.kits.reset");

        assertThat(dispatcher.execute("glintwork kits reset example Steve", source(rcon))).isEqualTo(1);
        assertThat(dispatcher.execute("glintwork kits reset example 00000000-0000-0007-0000-000000000009",
            source(rcon))).isEqualTo(1);
        standby = true;
        answer = notice(false, "command.kits.no-cooldown");
        assertThat(dispatcher.execute("glintwork kits reset example \"*Steve Jr\"", source(rcon))).isZero();

        assertThat(orders).containsExactly("reset example Steve",
            "reset example 00000000-0000-0007-0000-000000000009", "reset example *Steve Jr");
        assertThat(said(rcon)).containsExactly("Steve can claim Scout Kit again.",
            "Steve can claim Scout Kit again.", "Steve has no wait on Scout Kit.");
        verify(console, never()).sendMessage(any(Component.class));
        assertThat(ticks).isEmpty();
    }

    @Test
    void aResetNeedsAPlayer() {
        ConsoleCommandSender own = admin(ConsoleCommandSender.class);

        assertThatThrownBy(() -> dispatcher.execute("glintwork kits reset example", source(own)))
            .isInstanceOf(CommandSyntaxException.class);
        assertThat(orders).isEmpty();
    }
}
