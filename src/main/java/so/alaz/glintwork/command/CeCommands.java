package so.alaz.glintwork.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.bukkit.plugin.Plugin;
import so.alaz.glintwork.ce.CeKitIds;
import so.alaz.glintwork.ce.CeNames;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.platform.CommandHelpers;

/**
 * The command names of CrazyEnchantments 2.9.0, which run the subcommands of {@code /glintwork}. Each takes its
 * arguments in the order CrazyEnchantments took them and asks for the permission of the Glintwork subcommand it
 * runs. {@code /gkitz} opens the kit menu, and its {@code give} claims a kit with every check, never without them.
 */
public final class CeCommands {

    /** The labels of CrazyEnchantments 2.9.0 that run the main command. */
    public static final List<String> MAIN = List.of("ce", "enchanter", "crazyenchantments");
    /** The labels that open the tinkerer. */
    public static final List<String> TINKERER = List.of("tinkerer", "tinker");
    /** The labels that open the blacksmith. */
    public static final List<String> BLACKSMITH = List.of("blacksmith", "bsmith", "bs");
    /** The labels that open the kit menu and claim and reset kits. */
    public static final List<String> KITS = List.of("gkitz");
    /** The subcommands of CrazyEnchantments that Glintwork has no command for. */
    public static final List<String> NONE = List.of("spawn", "debug", "migrate");

    private static final String DESCRIPTION = "Runs /glintwork with the arguments of CrazyEnchantments";
    private static final int PRIORITY = 1000;
    private static final String SETTING = "import.ce-aliases";
    private static final List<String> FLAGS = List.of("-p", "--player");

    private final Targets targets;
    private final CeNames names;

    /**
     * @param targets what the trees run and ask for
     * @param names turns the names CrazyEnchantments took into those of Glintwork
     */
    public CeCommands(Targets targets, CeNames names) {
        this.targets = Objects.requireNonNull(targets, "targets");
        this.names = Objects.requireNonNull(names, "names");
    }

    /** What the trees run and ask for. */
    public interface Targets {

        /** The requirement of the node of {@code /glintwork} at {@code path}; an empty path is the root. */
        Predicate<CommandSourceStack> requirement(String... path);

        /**
         * The handler of the {@code /glintwork} subcommand {@code name}. An empty name is the command alone, and
         * {@code info-menu} is {@code info} without a name.
         */
        Command<CommandSourceStack> handler(String name);

        /** Answers that Glintwork has no such command; {@code command} is shown after the slash. */
        Command<CommandSourceStack> none(String command);

        /** A new argument named {@code player}. */
        RequiredArgumentBuilder<CommandSourceStack, ?> player();

        /**
         * A new argument named {@code player} that reads a player who may be offline as one string, as
         * {@code kits reset} reads one, with the suggestions of that command.
         */
        RequiredArgumentBuilder<CommandSourceStack, String> playerName();

        /** The ids of the enchantments of Glintwork. */
        Collection<String> enchantments();

        /** The ids of the categories of Glintwork. */
        Collection<String> categories();

        /** The ids of the kits of Glintwork. */
        Collection<String> kits();
    }

    /**
     * The labels by what became of them.
     *
     * @param registered the labels that now run Glintwork commands
     * @param taken the labels another command has, which are left alone
     */
    public record Registered(List<String> registered, List<String> taken) {

        /** Copies the lists. */
        public Registered {
            registered = List.copyOf(registered);
            taken = List.copyOf(taken);
        }
    }

    /**
     * The tree of {@code label}.
     *
     * @throws IllegalArgumentException when {@code label} is not one of {@link #MAIN}, {@link #TINKERER},
     *     {@link #BLACKSMITH} or {@link #KITS}
     */
    public LiteralCommandNode<CommandSourceStack> tree(String label) {
        if (MAIN.contains(label)) {
            return main(label);
        }
        if (TINKERER.contains(label)) {
            return menu(label, "tinkerer");
        }
        if (BLACKSMITH.contains(label)) {
            return menu(label, "blacksmith");
        }
        if (KITS.contains(label)) {
            return kits(label);
        }
        throw new IllegalArgumentException(label + " is not a command name of CrazyEnchantments");
    }

    /**
     * Registers each label no command has yet. Call it inside a handler of the commands event, after the other
     * plugins registered theirs.
     */
    public Registered register(Commands registrar) {
        List<String> registered = new ArrayList<>();
        List<String> taken = new ArrayList<>();
        for (List<String> labels : List.of(MAIN, TINKERER, BLACKSMITH, KITS)) {
            for (String label : labels) {
                if (registrar.getDispatcher().getRoot().getChild(label) == null) {
                    registrar.register(tree(label), DESCRIPTION, List.of());
                    registered.add(label);
                } else {
                    taken.add(label);
                }
            }
        }
        return new Registered(registered, taken);
    }

    /**
     * Registers the labels at each commands event of {@code plugin} at which {@code on} holds, after the handlers
     * of the other plugins.
     *
     * @param on whether the labels are registered, read at each event
     * @param log receives one line for the registered labels and one for the labels left alone
     */
    public void register(Plugin plugin, BooleanSupplier on, Consumer<String> log) {
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS
            .newHandler(event -> register(event.registrar(), on, log)).priority(PRIORITY));
    }

    /** Registers the labels when {@code on} holds, and tells {@code log} what became of them. */
    void register(Commands registrar, BooleanSupplier on, Consumer<String> log) {
        if (!on.getAsBoolean()) {
            return;
        }
        Registered labels = register(registrar);
        if (!labels.registered().isEmpty()) {
            log.accept(slashed(labels.registered()) + (labels.registered().size() == 1 ? " runs" : " run")
                + " Glintwork commands (" + SETTING + ").");
        }
        if (!labels.taken().isEmpty()) {
            log.accept("Another plugin has " + slashed(labels.taken()) + ", so " + SETTING
                + (labels.taken().size() == 1 ? " leaves it alone." : " leaves them alone."));
        }
    }

    private static String slashed(List<String> labels) {
        return String.join(", ", labels.stream().map(label -> "/" + label).toList());
    }

    private LiteralCommandNode<CommandSourceStack> menu(String label, String name) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(label)
            .requires(targets.requirement(name)).executes(targets.handler(name));
        for (String flag : FLAGS) {
            root.then(Commands.literal(flag).requires(targets.requirement(name, "player"))
                .then(targets.player().executes(targets.handler(name))));
        }
        return root.build();
    }

    /**
     * The tree of {@code /gkitz}: alone it opens the kit menu, {@code give} with a kit and an optional player
     * claims the kit with every check, and {@code reset} with a kit and a player ends a wait. A kit is named as
     * CrazyEnchantments named it and read as {@link CeKitIds#id} gives its id.
     */
    private LiteralCommandNode<CommandSourceStack> kits(String label) {
        SuggestionProvider<CommandSourceStack> kits = (context, builder) ->
            CommandHelpers.suggest(builder, new TreeSet<>(targets.kits()));
        Command<CommandSourceStack> claim = targets.handler("kits-claim");
        return Commands.literal(label).requires(targets.requirement("kits")).executes(targets.handler("kits"))
            .then(Commands.literal("give").requires(targets.requirement("kits", "claim"))
                .then(word("kit", CeKitIds::id, kits).executes(claim).then(targets.player().executes(claim))))
            .then(Commands.literal("reset").requires(targets.requirement("kits", "reset"))
                .then(word("kit", CeKitIds::id, kits).then(targets.playerName()
                    .executes(targets.handler("kits-reset")))))
            .build();
    }

    private LiteralCommandNode<CommandSourceStack> main(String label) {
        SuggestionProvider<CommandSourceStack> keys = (context, builder) -> CommandHelpers.suggest(builder,
            new TreeSet<>(targets.enchantments().stream().map(names::key).toList()));
        SuggestionProvider<CommandSourceStack> categories = (context, builder) ->
            CommandHelpers.suggest(builder, new TreeSet<>(targets.categories()));
        SuggestionProvider<CommandSourceStack> dusts = (context, builder) ->
            CommandHelpers.suggest(builder, List.of("success", "destroy", "mystery", "failed"));
        SuggestionProvider<CommandSourceStack> scrolls = (context, builder) ->
            CommandHelpers.suggest(builder, List.of("black", "white", "transmog"));
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(label)
            .requires(targets.requirement()).executes(targets.handler(""));
        root.then(sub("help", "help").executes(targets.handler("help")));
        root.then(sub("info", "info").executes(targets.handler("info-menu"))
            .then(word("enchantment", names::enchantment, keys).executes(targets.handler("info"))));
        root.then(sub("limit", "limit").executes(targets.handler("limit")));
        root.then(sub("reload", "reload").executes(targets.handler("reload")));
        Command<CommandSourceStack> add = targets.handler("add");
        root.then(sub("add", "add").then(word("enchantment", names::enchantment, keys).executes(add)
            .then(level().executes(add).then(targets.player().executes(add)))));
        Command<CommandSourceStack> remove = targets.handler("remove");
        root.then(sub("remove", "remove").then(word("enchantment", names::enchantment, keys).executes(remove)
            .then(targets.player().executes(remove))));
        Command<CommandSourceStack> book = targets.handler("book");
        root.then(sub("book", "book").then(word("enchantment", names::enchantment, keys).executes(book)
            .then(level().executes(book).then(amount().executes(book).then(targets.player().executes(book)
                .then(Commands.argument("success", IntegerArgumentType.integer(0, 100)).executes(book)
                    .then(Commands.argument("destroy", IntegerArgumentType.integer(0, 100)).executes(book))))))));
        Command<CommandSourceStack> lostBook = targets.handler("lostbook");
        for (String name : List.of("lostbook", "lb")) {
            root.then(sub(name, "lostbook").then(Commands.argument("category", StringArgumentType.word())
                .suggests(categories).executes(lostBook)
                .then(amount().executes(lostBook).then(targets.player().executes(lostBook)))));
        }
        Command<CommandSourceStack> dust = targets.handler("dust");
        root.then(sub("dust", "dust").then(word("kind", names::dust, dusts).executes(dust)
            .then(amount().executes(dust).then(targets.player().executes(dust)
                .then(Commands.argument("percent", IntegerArgumentType.integer(1, 100)).executes(dust))))));
        Command<CommandSourceStack> scroll = targets.handler("scroll");
        root.then(sub("scroll", "scroll").then(word("kind", names::scroll, scrolls).executes(scroll)
            .then(amount().executes(scroll).then(targets.player().executes(scroll)))));
        root.then(given("crystal", "protectioncrystal"));
        root.then(given("scrambler", "scrambler"));
        root.then(given("slotcrystal", "slotcrystal"));
        Command<CommandSourceStack> bottle = targets.handler("xpbottle");
        root.then(sub("bottle", "xpbottle").then(targets.player()
            .then(Commands.argument("amount", IntegerArgumentType.integer(1)).executes(bottle)
                .then(Commands.argument("count", IntegerArgumentType.integer(1, 64)).executes(bottle)))));
        Command<CommandSourceStack> inspect = targets.handler("inspect");
        for (String name : List.of("check", "checkenchants")) {
            root.then(sub(name, "inspect").executes(inspect).then(targets.player().executes(inspect)));
        }
        for (String name : NONE) {
            Command<CommandSourceStack> none = targets.none(label + " " + name);
            root.then(Commands.literal(name).requires(targets.requirement()).executes(none)
                .then(Commands.argument("rest", StringArgumentType.greedyString()).executes(none)));
        }
        return root.build();
    }

    /** The literal {@code name}, which asks for what the subcommand {@code glintwork} of Glintwork asks for. */
    private LiteralArgumentBuilder<CommandSourceStack> sub(String name, String glintwork) {
        return Commands.literal(name).requires(targets.requirement(glintwork));
    }

    /** The literal {@code name} with an amount and a player, which runs the subcommand {@code glintwork}. */
    private LiteralArgumentBuilder<CommandSourceStack> given(String name, String glintwork) {
        Command<CommandSourceStack> handler = targets.handler(glintwork);
        return sub(name, glintwork).executes(handler)
            .then(amount().executes(handler).then(targets.player().executes(handler)));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> word(
        String name, UnaryOperator<String> convert, SuggestionProvider<CommandSourceStack> suggestions) {
        return Commands.argument(name, new CeWord(convert)).suggests(suggestions);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> level() {
        return Commands.argument("level", IntegerArgumentType.integer(1, Eligibility.HIGHEST_LEVEL));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> amount() {
        return Commands.argument("amount", IntegerArgumentType.integer(1, 64));
    }
}
