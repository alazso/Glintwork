package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeNames;

class CeCommandsTest {

    private static final Set<String> PATHS = Set.of("", "help", "info", "limit", "reload", "add", "remove", "book",
        "lostbook", "dust", "scroll", "protectioncrystal", "scrambler", "slotcrystal", "xpbottle", "inspect",
        "tinkerer", "blacksmith", "tinkerer player", "blacksmith player", "kits", "kits claim", "kits reset");

    private final Set<String> granted = new HashSet<>(PATHS);
    private final List<Call> calls = new ArrayList<>();
    private final List<String> nones = new ArrayList<>();
    private final CommandSourceStack source = mock(CommandSourceStack.class);
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    private CeCommands commands;

    /** One run of a handler of Glintwork. */
    private record Call(String handler, CommandContext<CommandSourceStack> context) {

        String text(String name) {
            return context.getArgument(name, String.class);
        }

        int number(String name) {
            return context.getArgument(name, Integer.class);
        }
    }

    /** Reads up to the next space, as a player name or a selector is written. */
    private static final class UpToSpace implements ArgumentType<String> {

        @Override
        public String parse(StringReader reader) {
            int start = reader.getCursor();
            while (reader.canRead() && reader.peek() != ' ') {
                reader.skip();
            }
            return reader.getString().substring(start, reader.getCursor());
        }
    }

    private final class Fake implements CeCommands.Targets {

        @Override
        public Predicate<CommandSourceStack> requirement(String... path) {
            String joined = String.join(" ", path);
            assertThat(PATHS).contains(joined);
            return stack -> granted.contains(joined);
        }

        @Override
        public Command<CommandSourceStack> handler(String name) {
            return context -> {
                calls.add(new Call(name, context));
                return Command.SINGLE_SUCCESS;
            };
        }

        @Override
        public Command<CommandSourceStack> none(String command) {
            return context -> {
                nones.add(command);
                return 0;
            };
        }

        @Override
        public RequiredArgumentBuilder<CommandSourceStack, ?> player() {
            return RequiredArgumentBuilder.argument("player", new UpToSpace());
        }

        @Override
        public RequiredArgumentBuilder<CommandSourceStack, String> playerName() {
            return RequiredArgumentBuilder.argument("player", StringArgumentType.string());
        }

        @Override
        public Collection<String> enchantments() {
            return List.of("gears", "sticky_shot", "an_original");
        }

        @Override
        public Collection<String> categories() {
            return List.of("rare", "common");
        }

        @Override
        public Collection<String> kits() {
            return List.of("scout", "peacekeeper", "night_raid");
        }
    }

    @BeforeEach
    void register() {
        commands = new CeCommands(new Fake(), new CeNames(CeAliases.load()));
        for (List<String> labels : List.of(CeCommands.MAIN, CeCommands.TINKERER, CeCommands.BLACKSMITH,
            CeCommands.KITS)) {
            labels.forEach(label -> dispatcher.getRoot().addChild(commands.tree(label)));
        }
    }

    private Call run(String line) throws CommandSyntaxException {
        calls.clear();
        dispatcher.execute(line, source);
        assertThat(calls).as(line).hasSize(1);
        return calls.getFirst();
    }

    private List<String> suggestions(String line) {
        return dispatcher.getCompletionSuggestions(dispatcher.parse(line, source)).join().getList().stream()
            .map(Suggestion::getText).toList();
    }

    @Test
    void aBookLineOfAServerRunsTheBookHandlerWithTheSameValues() throws Exception {
        Call call = run("ce book Gears 2 3 Steve");

        assertThat(call.handler()).isEqualTo("book");
        assertThat(call.text("enchantment")).isEqualTo("gears");
        assertThat(call.number("level")).isEqualTo(2);
        assertThat(call.number("amount")).isEqualTo(3);
        assertThat(call.text("player")).isEqualTo("Steve");
    }

    @Test
    void aSelectorReachesThePlayerArgument() throws Exception {
        assertThat(run("ce book Gears 1 1 @p").text("player")).isEqualTo("@p");
    }

    @Test
    void theShorterFormsOfBookStillRun() throws Exception {
        assertThat(run("ce book Gears").handler()).isEqualTo("book");
        assertThat(run("ce book Gears 2").number("level")).isEqualTo(2);
        assertThat(run("ce book Gears 2 3").number("amount")).isEqualTo(3);
    }

    @Test
    void theRatesOfABookFollowThePlayer() throws Exception {
        Call call = run("enchanter book Gears 1 1 Steve 80 5");

        assertThat(call.number("success")).isEqualTo(80);
        assertThat(call.number("destroy")).isEqualTo(5);
    }

    @Test
    void stickyShotRunsUnderItsGlintworkId() throws Exception {
        assertThat(run("ce book Sticky-Shot 1 1 Steve").text("enchantment")).isEqualTo("sticky_shot");
    }

    @Test
    void aNameCrazyEnchantmentsDoesNotHaveReachesTheHandlerAsTyped() throws Exception {
        assertThat(run("ce book An_Original").text("enchantment")).isEqualTo("An_Original");
    }

    @Test
    void addAndRemoveTakeTheEnchantmentOfCrazyEnchantments() throws Exception {
        Call add = run("ce add Gears 3");
        assertThat(add.handler()).isEqualTo("add");
        assertThat(add.text("enchantment")).isEqualTo("gears");
        assertThat(add.number("level")).isEqualTo(3);
        assertThat(run("ce add Gears 3 Steve").text("player")).isEqualTo("Steve");

        Call remove = run("ce remove GEARS Steve");
        assertThat(remove.handler()).isEqualTo("remove");
        assertThat(remove.text("enchantment")).isEqualTo("gears");
        assertThat(remove.text("player")).isEqualTo("Steve");
    }

    @Test
    void dustTakesAmountPlayerPercentInTheOrderOfCrazyEnchantments() throws Exception {
        Call call = run("ce dust s 5 Steve 20");
        assertThat(call.handler()).isEqualTo("dust");
        assertThat(call.text("kind")).isEqualTo("success");
        assertThat(call.number("amount")).isEqualTo(5);
        assertThat(call.text("player")).isEqualTo("Steve");
        assertThat(call.number("percent")).isEqualTo(20);

        assertThat(run("ce dust MysteryDust 1").text("kind")).isEqualTo("mystery");
    }

    @Test
    void scrollNamesOfCrazyEnchantmentsRun() throws Exception {
        Call call = run("ce scroll BlackScroll 2 Steve");
        assertThat(call.handler()).isEqualTo("scroll");
        assertThat(call.text("kind")).isEqualTo("black");
        assertThat(call.number("amount")).isEqualTo(2);

        assertThat(run("ce scroll w").text("kind")).isEqualTo("white");
    }

    @Test
    void crystalRunsTheProtectionCrystalHandlerAndAsksItsPermission() throws Exception {
        Call call = run("ce crystal 4 Steve");
        assertThat(call.handler()).isEqualTo("protectioncrystal");
        assertThat(call.number("amount")).isEqualTo(4);
        assertThat(call.text("player")).isEqualTo("Steve");

        granted.remove("protectioncrystal");
        assertThatThrownBy(() -> dispatcher.execute("ce crystal 4 Steve", source))
            .isInstanceOf(CommandSyntaxException.class);
    }

    @Test
    void scramblerAndSlotCrystalKeepTheirNames() throws Exception {
        assertThat(run("ce scrambler 2 Steve").handler()).isEqualTo("scrambler");
        assertThat(run("ce slotcrystal").handler()).isEqualTo("slotcrystal");
    }

    @Test
    void bottleTakesPlayerXpAmount() throws Exception {
        Call call = run("ce bottle Steve 500 2");

        assertThat(call.handler()).isEqualTo("xpbottle");
        assertThat(call.text("player")).isEqualTo("Steve");
        assertThat(call.number("amount")).isEqualTo(500);
        assertThat(call.number("count")).isEqualTo(2);
        assertThat(run("ce bottle Steve 500").number("amount")).isEqualTo(500);
    }

    @Test
    void lbIsLostbook() throws Exception {
        Call call = run("ce lb Rare 2 Steve");
        assertThat(call.handler()).isEqualTo("lostbook");
        assertThat(call.text("category")).isEqualTo("Rare");
        assertThat(call.number("amount")).isEqualTo(2);

        assertThat(run("ce lostbook Rare").handler()).isEqualTo("lostbook");
    }

    @Test
    void checkIsInspect() throws Exception {
        assertThat(run("ce check Steve").handler()).isEqualTo("inspect");
        assertThat(run("ce checkenchants").handler()).isEqualTo("inspect");
    }

    @Test
    void infoWithoutANameOpensTheMenuAndWithANameShowsTheEnchantment() throws Exception {
        assertThat(run("ce info").handler()).isEqualTo("info-menu");

        Call call = run("ce info Gears");
        assertThat(call.handler()).isEqualTo("info");
        assertThat(call.text("enchantment")).isEqualTo("gears");
    }

    @Test
    void helpLimitAndReloadRunTheirHandlers() throws Exception {
        assertThat(run("ce help").handler()).isEqualTo("help");
        assertThat(run("ce limit").handler()).isEqualTo("limit");
        assertThat(run("ce reload").handler()).isEqualTo("reload");
    }

    @Test
    void theCommandAloneRunsTheRootHandler() throws Exception {
        for (String label : CeCommands.MAIN) {
            assertThat(run(label).handler()).as(label).isEmpty();
        }
    }

    @Test
    void tinkererAndBlacksmithOpenForTheSenderAndWithTheFlagForAPlayer() throws Exception {
        assertThat(run("tinkerer").handler()).isEqualTo("tinkerer");
        assertThat(run("blacksmith").handler()).isEqualTo("blacksmith");
        assertThat(run("bsmith").handler()).isEqualTo("blacksmith");

        Call tinker = run("tinker -p Steve");
        assertThat(tinker.handler()).isEqualTo("tinkerer");
        assertThat(tinker.text("player")).isEqualTo("Steve");
        Call smith = run("bs --player Steve");
        assertThat(smith.handler()).isEqualTo("blacksmith");
        assertThat(smith.text("player")).isEqualTo("Steve");

        granted.remove("tinkerer player");
        granted.remove("blacksmith player");
        assertThat(run("tinker").handler()).isEqualTo("tinkerer");
        assertThatThrownBy(() -> dispatcher.execute("tinker -p Steve", source))
            .isInstanceOf(CommandSyntaxException.class);
        assertThatThrownBy(() -> dispatcher.execute("bs --player Steve", source))
            .isInstanceOf(CommandSyntaxException.class);
    }

    @Test
    void aSubcommandWithoutAGlintworkEqualAnswersWithOneLine() throws Exception {
        assertThat(dispatcher.execute("ce spawn -e Gears", source)).isZero();
        assertThat(dispatcher.execute("ce debug", source)).isZero();
        assertThat(dispatcher.execute("crazyenchantments migrate TINKER", source)).isZero();

        assertThat(nones).containsExactly("ce spawn", "ce debug", "crazyenchantments migrate");
        assertThat(calls).isEmpty();
    }

    @Test
    void everySubcommandAsksForThePermissionOfTheCommandItRuns() {
        Map<String, String> rows = Map.ofEntries(Map.entry("ce", ""), Map.entry("ce spawn -e Gears", ""),
            Map.entry("ce help", "help"), Map.entry("ce info", "info"), Map.entry("ce info Gears", "info"),
            Map.entry("ce limit", "limit"), Map.entry("ce reload", "reload"), Map.entry("ce add Gears", "add"),
            Map.entry("ce remove Gears", "remove"), Map.entry("ce book Gears 1 1 Steve", "book"),
            Map.entry("ce lostbook Rare", "lostbook"), Map.entry("ce lb Rare", "lostbook"),
            Map.entry("ce dust s", "dust"), Map.entry("ce scroll b", "scroll"),
            Map.entry("ce crystal", "protectioncrystal"), Map.entry("ce scrambler", "scrambler"),
            Map.entry("ce slotcrystal", "slotcrystal"), Map.entry("ce bottle Steve 5", "xpbottle"),
            Map.entry("ce check", "inspect"), Map.entry("ce checkenchants Steve", "inspect"),
            Map.entry("tinkerer", "tinkerer"), Map.entry("tinker", "tinkerer"),
            Map.entry("blacksmith", "blacksmith"), Map.entry("bs", "blacksmith"),
            Map.entry("tinkerer -p Steve", "tinkerer player"), Map.entry("bsmith --player Steve", "blacksmith player"),
            Map.entry("gkitz", "kits"), Map.entry("gkitz give Scout", "kits claim"),
            Map.entry("gkitz give Scout Steve", "kits claim"), Map.entry("gkitz reset Scout Steve", "kits reset"));

        rows.forEach((line, path) -> {
            granted.addAll(PATHS);
            calls.clear();
            nones.clear();
            assertThat(catchSyntax(line)).as(line + " with every permission").isFalse();
            assertThat(calls.size() + nones.size()).as(line).isEqualTo(1);

            granted.remove(path);
            calls.clear();
            nones.clear();
            assertThat(catchSyntax(line)).as(line + " without " + path).isTrue();
            assertThat(calls).as(line).isEmpty();
            assertThat(nones).as(line).isEmpty();
        });
    }

    private boolean catchSyntax(String line) {
        try {
            dispatcher.execute(line, source);
            return false;
        } catch (CommandSyntaxException refused) {
            return true;
        }
    }

    @Test
    void theUsageOfEachSubcommandIsTheCrazyEnchantmentsOrder() {
        assertThat(Usage.of(commands.tree("ce"), source)).extracting(Usage.Line::text).containsExactly(
            "add <enchantment> [level] [player]",
            "book <enchantment> [level] [amount] [player] [success] [destroy]",
            "bottle <player> <amount> [count]",
            "check [player]",
            "checkenchants [player]",
            "crystal [amount] [player]",
            "debug [rest]",
            "dust <kind> [amount] [player] [percent]",
            "help",
            "info [enchantment]",
            "lb <category> [amount] [player]",
            "limit",
            "lostbook <category> [amount] [player]",
            "migrate [rest]",
            "reload",
            "remove <enchantment> [player]",
            "scrambler [amount] [player]",
            "scroll <kind> [amount] [player]",
            "slotcrystal [amount] [player]",
            "spawn [rest]");
        assertThat(Usage.of(commands.tree("tinker"), source)).extracting(Usage.Line::text)
            .containsExactly("--player <player>", "-p <player>");
        assertThat(Usage.of(commands.tree("bs"), source)).extracting(Usage.Line::text)
            .containsExactly("--player <player>", "-p <player>");
        assertThat(Usage.of(commands.tree("gkitz"), source)).extracting(Usage.Line::text)
            .containsExactly("give <kit> [player]", "reset <kit> <player>");
    }

    @Test
    void theNamesOfCrazyEnchantmentsAreSuggested() {
        assertThat(suggestions("ce book ")).containsExactlyInAnyOrder("Gears", "Sticky-Shot", "an_original");
        assertThat(suggestions("ce book St")).containsExactly("Sticky-Shot");
        assertThat(suggestions("ce lb ")).containsExactlyInAnyOrder("common", "rare");
        assertThat(suggestions("ce dust ")).containsExactlyInAnyOrder("success", "destroy", "mystery", "failed");
        assertThat(suggestions("ce scroll ")).containsExactlyInAnyOrder("black", "white", "transmog");
    }

    @Test
    void aNumberOutsideTheRangeOfGlintworkIsRefused() {
        assertThatThrownBy(() -> dispatcher.execute("ce book Gears 1 65", source))
            .isInstanceOf(CommandSyntaxException.class);
        assertThatThrownBy(() -> dispatcher.execute("ce dust s 1 Steve 101", source))
            .isInstanceOf(CommandSyntaxException.class);
        assertThat(calls).isEmpty();
    }

    @Test
    void gkitzAloneOpensTheKitMenu() throws Exception {
        assertThat(run("gkitz").handler()).isEqualTo("kits");
    }

    @Test
    void theGkitzGiveNameRunsTheCheckedClaimAndNeverTheFreeGive() throws Exception {
        Call own = run("gkitz give PeaceKeeper");
        assertThat(own.handler()).isEqualTo("kits-claim");
        assertThat(own.text("kit")).isEqualTo("peacekeeper");

        Call named = run("gkitz give Night-Raid Steve");
        assertThat(named.handler()).isEqualTo("kits-claim");
        assertThat(named.text("kit")).isEqualTo("night_raid");
        assertThat(named.text("player")).isEqualTo("Steve");
    }

    @Test
    void gkitzResetEndsTheWaitOfANamedPlayer() throws Exception {
        Call call = run("gkitz reset PeaceKeeper Steve");

        assertThat(call.handler()).isEqualTo("kits-reset");
        assertThat(call.text("kit")).isEqualTo("peacekeeper");
        assertThat(call.text("player")).isEqualTo("Steve");
        assertThatThrownBy(() -> dispatcher.execute("gkitz reset PeaceKeeper", source))
            .isInstanceOf(CommandSyntaxException.class);
    }

    @Test
    void theKitsOfGlintworkAreSuggestedAfterGkitz() {
        assertThat(suggestions("gkitz give ")).containsExactlyInAnyOrder("night_raid", "peacekeeper", "scout");
        assertThat(suggestions("gkitz reset p")).containsExactly("peacekeeper");
    }

    @Test
    void anyOtherNameHasNoTree() {
        assertThatIllegalArgumentException().isThrownBy(() -> commands.tree("kit"));
        assertThat(dispatcher.getRoot().getChild("kit")).isNull();
    }

    private static Commands registrar(String... taken) {
        CommandDispatcher<CommandSourceStack> server = new CommandDispatcher<>();
        for (String label : taken) {
            server.register(LiteralArgumentBuilder.<CommandSourceStack>literal(label).executes(context -> 1));
        }
        Commands registrar = mock(Commands.class);
        when(registrar.getDispatcher()).thenReturn(server);
        return registrar;
    }

    @Test
    @SuppressWarnings("unchecked")
    void aLabelAnotherPluginHasIsLeftAlone() {
        Commands registrar = registrar("bs", "ce");

        CeCommands.Registered labels = commands.register(registrar);

        assertThat(labels.registered()).containsExactly("enchanter", "crazyenchantments", "tinkerer", "tinker",
            "blacksmith", "bsmith", "gkitz");
        assertThat(labels.taken()).containsExactly("ce", "bs");
        ArgumentCaptor<LiteralCommandNode<CommandSourceStack>> nodes =
            ArgumentCaptor.forClass(LiteralCommandNode.class);
        verify(registrar, times(7)).register(nodes.capture(), anyString(), any(Collection.class));
        assertThat(nodes.getAllValues()).extracting(LiteralCommandNode::getName).containsExactly("enchanter",
            "crazyenchantments", "tinkerer", "tinker", "blacksmith", "bsmith", "gkitz");
    }

    @Test
    void theConsoleIsToldWhichNamesRunGlintworkAndWhichAreLeftAlone() {
        List<String> log = new ArrayList<>();

        commands.register(registrar("bs"), () -> true, log::add);

        assertThat(log).containsExactly("/ce, /enchanter, /crazyenchantments, /tinkerer, /tinker, /blacksmith, /bsmith,"
            + " /gkitz run Glintwork commands (import.ce-aliases).",
            "Another plugin has /bs, so import.ce-aliases leaves it alone.");
    }

    @Test
    void withEveryNameTakenOrFreeOnlyOneLineIsLogged() {
        List<String> log = new ArrayList<>();

        commands.register(registrar(), () -> true, log::add);
        commands.register(registrar("ce", "enchanter", "crazyenchantments", "tinkerer", "tinker", "blacksmith",
            "bsmith", "gkitz"), () -> true, log::add);

        assertThat(log).hasSize(3);
        assertThat(log.get(0)).endsWith("/bs, /gkitz run Glintwork commands (import.ce-aliases).");
        assertThat(log.get(1)).isEqualTo("/bs runs Glintwork commands (import.ce-aliases).");
        assertThat(log.get(2)).isEqualTo("Another plugin has /ce, /enchanter, /crazyenchantments, /tinkerer, /tinker,"
            + " /blacksmith, /bsmith, /gkitz, so import.ce-aliases leaves them alone.");
    }

    @Test
    void whileTheSettingIsOffNoNameIsRegistered() {
        Commands registrar = mock(Commands.class);
        List<String> log = new ArrayList<>();

        commands.register(registrar, () -> false, log::add);

        verifyNoInteractions(registrar);
        assertThat(log).isEmpty();
    }
}
