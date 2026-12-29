package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.item.BookItems;
import so.alaz.glintwork.item.DustItems;
import so.alaz.glintwork.item.LostBookItems;
import so.alaz.glintwork.item.ProtectionCrystalItems;
import so.alaz.glintwork.item.ScramblerItems;
import so.alaz.glintwork.item.ScrollItems;
import so.alaz.glintwork.item.SlotCrystalItems;
import so.alaz.glintwork.item.XpBottleItems;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.Scheduler;

class RemoteConsoleAnswersTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final String LATER = "The result shows in the server console. A remote console only hears what a"
        + " command says before it ends.";
    private static final String NO_ITEM = "Steve holds no item.";

    @TempDir
    Path plugins;

    private final ConsoleCommandSender console = mock(ConsoleCommandSender.class);
    private final Player steve = mock(Player.class);
    private final List<Runnable> ticks = new ArrayList<>();
    private final CompletableFuture<Path> diagnostics = new CompletableFuture<>();
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();

    @BeforeEach
    void start() throws CommandSyntaxException {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        Messages messages = Messages.load(plugins.resolve("Glintwork"),
            () -> RemoteConsoleAnswersTest.class.getResourceAsStream("/lang/en.yml"), logger, "en", true);
        Scheduler scheduler = mock(Scheduler.class);
        doAnswer(call -> ticks.add(call.getArgument(1, Runnable.class))).when(scheduler)
            .entity(any(Entity.class), any(Runnable.class));
        ItemStack nothing = mock(ItemStack.class);
        when(nothing.isEmpty()).thenReturn(true);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(inventory.getItemInMainHand()).thenReturn(nothing);
        when(inventory.getItem(any(EquipmentSlot.class))).thenReturn(nothing);
        when(steve.getName()).thenReturn("Steve");
        when(steve.getInventory()).thenReturn(inventory);
        EnchantmentDefinition viper = mock(EnchantmentDefinition.class);
        when(viper.id()).thenReturn("viper");
        when(viper.maxLevel()).thenReturn(5);
        EnchantmentRegistry enchantments = mock(EnchantmentRegistry.class);
        when(enchantments.find("viper")).thenReturn(Optional.of(viper));
        Categories categories = mock(Categories.class);
        when(categories.find("common")).thenReturn(Optional.of(mock(Category.class)));
        Catalog catalog = mock(Catalog.class);
        when(catalog.enchantments()).thenReturn(enchantments);
        when(catalog.categories()).thenReturn(categories);
        GlintworkCommand command = new GlintworkCommand(catalog, null, null, mock(BookItems.class),
            mock(LostBookItems.class), mock(DustItems.class), mock(ScrollItems.class), mock(ScramblerItems.class),
            mock(SlotCrystalItems.class), mock(ProtectionCrystalItems.class), mock(XpBottleItems.class), null,
            messages, scheduler, new Random(1), List::of, () -> true, new GlintworkCommand.Tools(null, null, null,
                () -> diagnostics, () -> false, null, null, null, null, null, null, null, null, Optional.empty(),
                null, () -> console, ZoneOffset.UTC, List::of, null, null, null));
        PlayerSelectorArgumentResolver named = mock(PlayerSelectorArgumentResolver.class);
        when(named.resolve(any())).thenReturn(List.of(steve));
        ArgumentType<PlayerSelectorArgumentResolver> player = reader -> {
            reader.readUnquotedString();
            return named;
        };
        try (MockedStatic<ArgumentTypes> types = mockStatic(ArgumentTypes.class)) {
            types.when(ArgumentTypes::player).thenReturn(player);
            dispatcher.getRoot().addChild(command.tree());
        }
    }

    /** Each command that answers after it ends, with what it then says. */
    static Stream<Arguments> commands() {
        return Stream.of(
            Arguments.of("glintwork add viper 1 Steve", List.of(NO_ITEM)),
            Arguments.of("glintwork remove viper Steve", List.of(NO_ITEM)),
            Arguments.of("glintwork book viper 1 1 Steve", List.of("Gave Steve 1 of the book viper 1.")),
            Arguments.of("glintwork lostbook common 1 Steve",
                List.of("Gave Steve 1 lost books of the category common.")),
            Arguments.of("glintwork dust success 10 1 Steve", List.of("Gave Steve 1 success dust of 10%.")),
            Arguments.of("glintwork scroll white 1 Steve", List.of("Gave Steve 1 white scrolls.")),
            Arguments.of("glintwork scrambler 1 Steve", List.of("Gave Steve 1 scramblers.")),
            Arguments.of("glintwork slotcrystal 1 Steve", List.of("Gave Steve 1 slot crystals.")),
            Arguments.of("glintwork protectioncrystal 1 Steve", List.of("Gave Steve 1 protection crystals.")),
            Arguments.of("glintwork xpbottle 100 1 Steve", List.of("Gave Steve 1 bottles of 100 experience points.")),
            Arguments.of("glintwork limit Steve", List.of(NO_ITEM)),
            Arguments.of("glintwork inspect Steve", List.of("Held and worn items of Steve",
                "Steve holds and wears nothing with an enchantment.")),
            Arguments.of("glintwork diagnostics", List.of("Wrote diagnostics.txt.")));
    }

    private static <T extends CommandSender> T sender(Class<T> type) {
        T sender = mock(type);
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(sender.getName()).thenReturn("Admin");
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

    /** Runs what the command left for the thread of the player and ends the diagnostics it started. */
    private void later() {
        ticks.forEach(Runnable::run);
        diagnostics.complete(Path.of("diagnostics.txt"));
    }

    @ParameterizedTest
    @MethodSource("commands")
    void aRemoteConsoleIsAnsweredAtOnceAndTheConsoleGetsTheResult(String line, List<String> result)
        throws CommandSyntaxException {
        RemoteConsoleCommandSender rcon = sender(RemoteConsoleCommandSender.class);

        assertThat(dispatcher.execute(line, source(rcon))).isEqualTo(1);

        assertThat(said(rcon)).containsExactly(LATER);
        verify(console, never()).sendMessage(any(Component.class));
        later();
        assertThat(said(console)).containsExactlyElementsOf(result);
        assertThat(said(rcon)).containsExactly(LATER);
    }

    @ParameterizedTest
    @MethodSource("commands")
    void aPlayerAndTheConsoleGetTheResultThemselves(String line, List<String> result) throws CommandSyntaxException {
        Player admin = sender(Player.class);
        ConsoleCommandSender own = sender(ConsoleCommandSender.class);

        assertThat(dispatcher.execute(line, source(admin))).isEqualTo(1);
        assertThat(dispatcher.execute(line, source(own))).isEqualTo(1);

        verify(admin, never()).sendMessage(any(Component.class));
        verify(own, never()).sendMessage(any(Component.class));
        later();
        assertThat(said(admin)).containsExactlyElementsOf(result);
        assertThat(said(own)).containsExactlyElementsOf(result);
        verify(console, never()).sendMessage(any(Component.class));
    }
}
