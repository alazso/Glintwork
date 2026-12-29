package so.alaz.glintwork.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.ce.CeFinalize;
import so.alaz.glintwork.ce.CeImporter;
import so.alaz.glintwork.ce.CePermissions;
import so.alaz.glintwork.ce.FinalizeConfirm;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.hook.ReviewEntry;
import so.alaz.glintwork.info.InfoDetail;
import so.alaz.glintwork.info.InfoPage;
import so.alaz.glintwork.info.InfoSearch;
import so.alaz.glintwork.info.InfoText;
import so.alaz.glintwork.hook.ReviewList;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookItems;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.DustItems;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.EnchantGate;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemEnchanter;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.ItemView;
import so.alaz.glintwork.item.LostBookItems;
import so.alaz.glintwork.item.ProtectionCrystalItems;
import so.alaz.glintwork.item.ScramblerItems;
import so.alaz.glintwork.item.Scroll;
import so.alaz.glintwork.item.ScrollItems;
import so.alaz.glintwork.item.SlotCrystalItems;
import so.alaz.glintwork.item.SlotLimit;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.glintwork.item.Verdict;
import so.alaz.glintwork.item.XpBottleItems;
import so.alaz.taffy.platform.CommandHelpers;
import so.alaz.taffy.platform.Importer;
import so.alaz.taffy.platform.Importers;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.Scheduler;

/**
 * The {@code /glintwork} command, alias {@code /gw}. Without a subcommand it opens the shop for a player who
 * may use it and lists the subcommands for anyone else. The subcommands: {@code add}, {@code remove},
 * {@code book}, {@code lostbook}, {@code dust}, {@code scroll}, {@code scrambler}, {@code slotcrystal},
 * {@code protectioncrystal}, {@code xpbottle}, {@code give}, {@code reload}, {@code validate}, {@code inspect},
 * {@code explain}, {@code diagnostics}, {@code status}, {@code transactions}, {@code definitions},
 * {@code tinkerer}, {@code info}, {@code list}, {@code limit}, {@code import}, {@code help}, {@code blacksmith} and
 * {@code kits}. {@code info}, {@code list} and {@code definitions} only read, and work while Glintwork stands by.
 * {@code definitions} opens the browser of the enchantment files for the player who runs it. {@code kits} alone
 * opens the kit menu for the player who runs it. {@code kits give} hands a kit to a player without the kit
 * permission and without a wait, {@code kits claim} claims one for a player with every check, and
 * {@code kits reset} ends the wait of a player, online or not, for a kit. {@code tinkerer} and {@code blacksmith}
 * open the menu for the player who runs them, or with {@code [player]} for another player.
 * {@code import <source> permissions} lists the
 * permissions that stand for those of the other plugin. {@code import finalize} shows a code, and with that code
 * ends the fallback to CrazyEnchantments for good.
 * A subcommand that changes a player's items runs on that player's thread. A remote console, which hears only what
 * is said while a command runs, is told at once that the answer a subcommand gives after it ends shows in the server
 * console, and the server console gets that answer.
 */
public final class GlintworkCommand {

    /** The start of the permission of each admin subcommand, followed by its name. */
    public static final String ADMIN = "glintwork.admin.";
    /** The permission for {@code help}. */
    public static final String HELP = "glintwork.player.help";
    /** The permission to open the shop with the command alone. */
    public static final String SHOP = "glintwork.player.shop";
    /** The permission for {@code blacksmith}. */
    public static final String BLACKSMITH = "glintwork.player.blacksmith";
    /** The permission for {@code tinkerer}. */
    public static final String TINKERER = "glintwork.player.tinkerer";
    /** The permission for {@code info}. */
    public static final String INFO = "glintwork.player.info";
    /** The permission for {@code list}. */
    public static final String LIST = "glintwork.player.list";
    /** The permission for {@code limit} on the item of the sender. */
    public static final String LIMIT = "glintwork.player.limit";
    /** The permission for {@code limit} on the item of another player. */
    public static final String LIMIT_OTHERS = ADMIN + "limit";
    /** The permission {@code import finalize} needs on top of the permission for {@code import}. */
    public static final String FINALIZE = ADMIN + "import.finalize";
    /** The permission for {@code tinkerer} with a player. */
    public static final String TINKERER_OTHERS = ADMIN + "tinkerer";
    /** The permission for {@code blacksmith} with a player. */
    public static final String BLACKSMITH_OTHERS = ADMIN + "blacksmith";
    /** The permission for {@code kits} alone, which opens the kit menu for the player who runs it. */
    public static final String KITS_MENU = "glintwork.player.kits";
    /** The key of the answer to a sender who is no player and runs {@code kits} alone. */
    public static final String KITS_PLAYERS_ONLY = "command.kits.players-only";
    /** The key of the answer to a sender who is no player and runs {@code definitions}. */
    public static final String DEFINITIONS_PLAYERS_ONLY = "command.definitions.players-only";
    /** The key of the answer to a player without {@link #KITS_MENU} who runs {@code kits} alone. */
    public static final String KITS_MENU_DENIED = "command.kits.menu-denied";
    /** The start of the permission of each subcommand of {@code kits}, followed by its name. */
    public static final String KITS = ADMIN + "kits.";
    /** The subcommands of {@code kits}, each with its own permission. */
    public static final List<String> KIT_COMMANDS = List.of("give", "claim", "reset");
    /** The subcommands every player may use, besides {@code help}. */
    public static final List<String> PLAYER_COMMANDS =
        List.of("blacksmith", "info", "kits", "limit", "list", "tinkerer");
    /** The admin subcommands. */
    public static final List<String> ADMIN_COMMANDS =
        List.of("add", "remove", "book", "lostbook", "dust", "scroll", "scrambler", "slotcrystal", "protectioncrystal",
            "xpbottle", "give",
            "reload", "validate", "inspect", "explain", "diagnostics", "status", "transactions", "import",
            "definitions");

    /** The percent of a dust given without one. */
    public static final int DEFAULT_DUST_PERCENT = 10;

    private final Catalog catalog;
    private final ItemAccess items;
    private final ItemEnchanter enchanter;
    private final BookItems books;
    private final LostBookItems lostBooks;
    private final DustItems dusts;
    private final ScrollItems scrolls;
    private final ScramblerItems scramblers;
    private final SlotCrystalItems crystals;
    private final ProtectionCrystalItems protectionCrystals;
    private final XpBottleItems bottles;
    private final Eligibility eligibility;
    private final Messages messages;
    private final Scheduler scheduler;
    private final RandomGenerator random;
    private final Supplier<List<String>> validate;
    private final Supplier<Boolean> reload;
    private final Tools tools;
    private final InfoText infoText;
    private @Nullable LiteralCommandNode<CommandSourceStack> tree;

    /**
     * @param crystals makes slot crystals
     * @param protectionCrystals makes protection crystals
     * @param eligibility gives the limit of an item for a player
     * @param validate reads every file without putting it in effect and gives one line for each error
     * @param reload reads every file again and says whether all of them are in effect
     * @param tools what inspect, explain, diagnostics and transactions read
     */
    public GlintworkCommand(Catalog catalog, ItemAccess items, ItemEnchanter enchanter, BookItems books,
                            LostBookItems lostBooks, DustItems dusts, ScrollItems scrolls, ScramblerItems scramblers,
                            SlotCrystalItems crystals, ProtectionCrystalItems protectionCrystals,
                            XpBottleItems bottles, Eligibility eligibility, Messages messages,
                            Scheduler scheduler,
                            RandomGenerator random,
                            Supplier<List<String>> validate, Supplier<Boolean> reload, Tools tools) {
        this.catalog = catalog;
        this.items = items;
        this.enchanter = enchanter;
        this.books = books;
        this.lostBooks = lostBooks;
        this.dusts = dusts;
        this.scrolls = scrolls;
        this.scramblers = scramblers;
        this.crystals = crystals;
        this.protectionCrystals = protectionCrystals;
        this.bottles = bottles;
        this.eligibility = eligibility;
        this.messages = messages;
        this.scheduler = scheduler;
        this.random = random;
        this.validate = validate;
        this.reload = reload;
        this.tools = tools;
        this.infoText = new InfoText(messages);
    }

    /**
     * What inspect, explain, diagnostics and transactions read.
     *
     * @param equipment reads the enchantments of an item
     * @param pipeline holds the trace of attempts
     * @param denied whether a player has the deny permission of an enchantment
     * @param diagnostics writes the diagnostics file and gives its path
     * @param standby whether Glintwork stands by, which refuses every subcommand that changes an item and is said
     *     first by inspect and explain
     * @param transactions the exchanges that need an admin
     * @param shop opens the shop for a player
     * @param tinkerer opens the tinkerer for a player
     * @param info opens the enchantment info for a player
     * @param blacksmith opens the blacksmith for a player
     * @param importers the imports from other plugins
     * @param imports runs an import and writes its report
     * @param permissions which permissions of Glintwork stand for those of CrazyEnchantments
     * @param grants gives the lines for the permissions of CrazyEnchantments the permission plugin of the server
     *     holds, or empty on a server without one Glintwork reads
     * @param ceFinalize ends the fallback to CrazyEnchantments
     * @param console the server console, which gets the later answers of a remote console
     * @param zone the time zone of the server, in which the transactions are shown
     * @param withdrawnKits gives the ids of the kits the last reload withdrew, because their file has an error
     * @param kits what the kits subcommands run
     * @param kitsMenu opens the kit menu for a player
     * @param definitions opens the browser of the enchantment files for a player
     */
    public record Tools(EquipmentReader equipment, Pipeline pipeline, BiPredicate<Player, String> denied,
                        Supplier<CompletableFuture<Path>> diagnostics, BooleanSupplier standby,
                        ReviewList transactions, Consumer<Player> shop, Consumer<Player> tinkerer,
                        Consumer<Player> info, Consumer<Player> blacksmith, Importers importers,
                        ImportRunner imports, CePermissions permissions,
                        Optional<Supplier<CompletableFuture<List<String>>>> grants, CeFinalize ceFinalize,
                        Supplier<CommandSender> console, ZoneId zone, Supplier<List<String>> withdrawnKits,
                        KitOrders<Player> kits, Consumer<Player> kitsMenu, Consumer<Player> definitions) {
    }

    /** Registers the command for {@code plugin}. Call it while the plugin is enabled. */
    public void register(Plugin plugin) {
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
            event.registrar().register(tree(), "Glintwork enchantments", List.of("gw")));
    }

    /** The command tree. */
    public LiteralCommandNode<CommandSourceStack> tree() {
        LiteralCommandNode<CommandSourceStack> built = tree;
        if (built != null) {
            return built;
        }
        SuggestionProvider<CommandSourceStack> ids = (context, builder) ->
            CommandHelpers.suggest(builder, new TreeSet<>(catalog.enchantments().ids()));
        SuggestionProvider<CommandSourceStack> held = (context, builder) -> CommandHelpers.suggest(builder,
            context.getSource().getExecutor() instanceof Player player
                ? new TreeSet<>(items.view(player.getInventory().getItemInMainHand()).state().enchants().keySet())
                : new TreeSet<>(catalog.enchantments().ids()));
        SuggestionProvider<CommandSourceStack> materials = (context, builder) -> {
            Collection<String> fitting = new TreeSet<>();
            catalog.groups().ids().forEach(group -> fitting.addAll(catalog.groups().materials(group)));
            return CommandHelpers.suggest(builder, fitting);
        };
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("glintwork")
            .requires(source -> source.getSender().hasPermission(HELP) || source.getSender().hasPermission(SHOP)
                || source.getSender().hasPermission(BLACKSMITH)
                || source.getSender().hasPermission(TINKERER)
                || source.getSender().hasPermission(INFO) || source.getSender().hasPermission(LIST)
                || source.getSender().hasPermission(LIMIT)
                || source.getSender().hasPermission(KITS_MENU)
                || source.getSender().hasPermission(TINKERER_OTHERS)
                || source.getSender().hasPermission(BLACKSMITH_OTHERS)
                || ADMIN_COMMANDS.stream().anyMatch(name -> source.getSender().hasPermission(ADMIN + name))
                || KIT_COMMANDS.stream().anyMatch(name -> source.getSender().hasPermission(KITS + name)))
            .executes(this::shop);
        root.then(Commands.literal("help").requires(CommandHelpers.permission(HELP)).executes(this::help));
        root.then(Commands.literal("blacksmith").requires(source -> source.getExecutor() instanceof Player
                && source.getSender().hasPermission(BLACKSMITH)
                || source.getSender().hasPermission(BLACKSMITH_OTHERS)).executes(this::blacksmith)
            .then(player().requires(CommandHelpers.permission(BLACKSMITH_OTHERS)).executes(this::blacksmith)));
        SuggestionProvider<CommandSourceStack> enabled = (context, builder) -> CommandHelpers.suggest(builder,
            new TreeSet<>(catalog.enchantments().all().stream().filter(EnchantmentDefinition::enabled)
                .map(EnchantmentDefinition::id).toList()));
        root.then(Commands.literal("info").requires(CommandHelpers.permission(INFO)).executes(this::infoMenu)
            .then(word("enchantment", enabled).executes(this::info)));
        root.then(Commands.literal("list").requires(CommandHelpers.permission(LIST)).executes(this::list)
            .then(Commands.argument("page", IntegerArgumentType.integer(1)).executes(this::list)));
        root.then(admin("add").then(word("enchantment", ids).executes(this::add)
            .then(level().executes(this::add).then(player().executes(this::add)))));
        root.then(admin("remove").then(word("enchantment", held).executes(this::remove)
            .then(player().executes(this::remove))));
        root.then(admin("book").then(word("enchantment", ids).executes(this::book)
            .then(level().executes(this::book)
                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64)).executes(this::book)
                    .then(player().executes(this::book)
                        .then(Commands.argument("success", IntegerArgumentType.integer(0, 100)).executes(this::book)
                            .then(Commands.argument("destroy", IntegerArgumentType.integer(0, 100))
                                .executes(this::book))))))));
        SuggestionProvider<CommandSourceStack> categories = (context, builder) ->
            CommandHelpers.suggest(builder, new TreeSet<>(catalog.categories().ids()));
        root.then(admin("lostbook").then(word("category", categories).executes(this::lostBook)
            .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64)).executes(this::lostBook)
                .then(player().executes(this::lostBook)))));
        SuggestionProvider<CommandSourceStack> kinds = (context, builder) -> CommandHelpers.suggest(builder,
            Arrays.stream(Dust.Kind.values()).map(Dust.Kind::id).toList());
        root.then(admin("dust").then(word("kind", kinds).executes(this::dust)
            .then(Commands.argument("percent", IntegerArgumentType.integer(1, 100)).executes(this::dust)
                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64)).executes(this::dust)
                    .then(player().executes(this::dust))))));
        SuggestionProvider<CommandSourceStack> scrollKinds = (context, builder) -> CommandHelpers.suggest(builder,
            Arrays.stream(Scroll.values()).map(Scroll::id).toList());
        root.then(admin("scroll").then(word("kind", scrollKinds).executes(this::scroll)
            .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64)).executes(this::scroll)
                .then(player().executes(this::scroll)))));
        root.then(admin("scrambler").executes(this::scrambler)
            .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64)).executes(this::scrambler)
                .then(player().executes(this::scrambler))));
        root.then(admin("slotcrystal").executes(this::slotCrystal)
            .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64)).executes(this::slotCrystal)
                .then(player().executes(this::slotCrystal))));
        root.then(admin("protectioncrystal").executes(this::protectionCrystal)
            .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64)).executes(this::protectionCrystal)
                .then(player().executes(this::protectionCrystal))));
        SuggestionProvider<CommandSourceStack> points = (context, builder) ->
            CommandHelpers.suggest(builder, List.of("100", "1000", "10000"));
        root.then(admin("xpbottle").then(Commands.argument("amount", IntegerArgumentType.integer(1))
            .suggests(points).executes(this::xpBottle)
            .then(Commands.argument("count", IntegerArgumentType.integer(1, 64)).executes(this::xpBottle)
                .then(player().executes(this::xpBottle)))));
        root.then(Commands.literal("tinkerer").requires(source -> source.getSender().hasPermission(TINKERER)
                || source.getSender().hasPermission(TINKERER_OTHERS)).executes(this::tinkerer)
            .then(player().requires(CommandHelpers.permission(TINKERER_OTHERS)).executes(this::tinkerer)));
        root.then(Commands.literal("limit").requires(source -> source.getSender().hasPermission(LIMIT)
                || source.getSender().hasPermission(LIMIT_OTHERS)).executes(this::limit)
            .then(player().requires(CommandHelpers.permission(LIMIT_OTHERS)).executes(this::limit)));
        root.then(admin("give").then(word("item", materials).then(word("enchantment", ids).executes(this::give)
            .then(level().executes(this::give).then(player().executes(this::give))))));
        root.then(admin("reload").executes(this::reload));
        root.then(admin("validate").executes(context -> {
            CommandSender sender = context.getSource().getSender();
            List<String> lines = validate.get();
            send(sender, lines.isEmpty() ? "command.validate.clean" : "command.validate.problems",
                Map.of("count", Integer.toString(lines.size())));
            lines.forEach(line -> send(sender, "command.validate.line", Map.of("line", line)));
            return lines.isEmpty() ? Command.SINGLE_SUCCESS : 0;
        }));
        root.then(admin("inspect").executes(this::inspect).then(player().executes(this::inspect)));
        root.then(admin("explain").then(player().then(word("enchantment", ids).executes(this::explain))));
        root.then(admin("diagnostics").executes(context -> {
            CommandSender sender = later(context.getSource().getSender(), "command.later");
            tools.diagnostics().get().whenComplete((path, failure) -> send(sender,
                failure == null ? "command.diagnostics.done" : "command.diagnostics.failed",
                Map.of("file", failure == null ? path.toString() : String.valueOf(failure.getMessage()))));
            return Command.SINGLE_SUCCESS;
        }));
        root.then(admin("status").executes(context -> {
            send(context.getSource().getSender(),
                tools.standby().getAsBoolean() ? "command.status.standby" : "command.status.running",
                Map.of("count", Integer.toString(catalog.enchantments().size())));
            return Command.SINGLE_SUCCESS;
        }));
        SuggestionProvider<CommandSourceStack> open = (context, builder) -> CommandHelpers.suggest(builder,
            tools.transactions().open().stream().map(ReviewEntry::reference).toList());
        root.then(admin("transactions").executes(this::transactions)
            .then(Commands.literal("resolve").then(word("reference", open).executes(this::resolve))));
        root.then(admin("definitions").executes(this::definitions));
        root.then(importBranch());
        root.then(kitsBranch());
        built = root.build();
        tree = built;
        return built;
    }

    /**
     * The {@code import} subcommand: a source with an optional {@code apply} or {@code permissions}, and for a
     * sender with {@link #FINALIZE} the literal {@code finalize} with an optional code.
     */
    LiteralArgumentBuilder<CommandSourceStack> importBranch() {
        SuggestionProvider<CommandSourceStack> sources = (context, builder) ->
            CommandHelpers.suggest(builder, tools.importers().presentIds());
        return admin("import").then(word("source", sources).executes(context -> runImport(context, true))
            .then(Commands.literal("apply").executes(context -> runImport(context, false)))
            .then(Commands.literal("permissions").executes(context -> permissions(context, false))
                .then(Commands.literal("table").executes(context -> permissions(context, true)))))
            .then(Commands.literal("finalize").requires(CommandHelpers.permission(FINALIZE))
                .executes(this::askFinalize)
                .then(Commands.argument("code", StringArgumentType.word()).executes(this::confirmFinalize)));
    }

    /**
     * The {@code kits} subcommand: alone, it opens the kit menu for the player who runs it; {@code give} and
     * {@code claim} with a kit and an optional player, and {@code reset} with a kit and a player, who is named by
     * text since the player may be offline; an online name that does not read as one unquoted text is suggested in
     * quotes. Each of the three asks its own permission, and the branch shows to a player with {@link #KITS_MENU}
     * and to a sender who holds one of them.
     */
    private LiteralArgumentBuilder<CommandSourceStack> kitsBranch() {
        SuggestionProvider<CommandSourceStack> kits = (context, builder) ->
            CommandHelpers.suggest(builder, tools.kits().ids());
        return Commands.literal("kits")
            .requires(source -> source.getExecutor() instanceof Player && source.getSender().hasPermission(KITS_MENU)
                || KIT_COMMANDS.stream().anyMatch(name -> source.getSender().hasPermission(KITS + name)))
            .executes(this::kitsMenu)
            .then(Commands.literal("give").requires(CommandHelpers.permission(KITS + "give"))
                .then(word("kit", kits).executes(context -> kit(context, false))
                    .then(player().executes(context -> kit(context, false)))))
            .then(Commands.literal("claim").requires(CommandHelpers.permission(KITS + "claim"))
                .then(word("kit", kits).executes(context -> kit(context, true))
                    .then(player().executes(context -> kit(context, true)))))
            .then(Commands.literal("reset").requires(CommandHelpers.permission(KITS + "reset"))
                .then(word("kit", kits).then(playerName().executes(this::kitReset))));
    }

    /**
     * A new argument named {@code player} that reads a player, who may be offline, by name or by id as one string,
     * and suggests the names of the players online, each in quotes where it does not read as one unquoted string.
     */
    private static RequiredArgumentBuilder<CommandSourceStack, String> playerName() {
        SuggestionProvider<CommandSourceStack> online = (context, builder) -> {
            String typed = builder.getRemainingLowerCase();
            String start = typed.startsWith("\"") ? typed.substring(1) : typed;
            new TreeSet<>(context.getSource().getSender().getServer().getOnlinePlayers().stream()
                .map(Player::getName).toList()).stream()
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(start))
                .forEach(name -> builder.suggest(argument(name)));
            return builder.buildFuture();
        };
        return Commands.argument("player", StringArgumentType.string()).suggests(online);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
        return Commands.literal(name).requires(CommandHelpers.permission(ADMIN + name));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> word(
        String name, SuggestionProvider<CommandSourceStack> suggestions) {
        return Commands.argument(name, StringArgumentType.word()).suggests(suggestions);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> level() {
        return Commands.argument("level", IntegerArgumentType.integer(1, Eligibility.HIGHEST_LEVEL));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, PlayerSelectorArgumentResolver> player() {
        return Commands.argument("player", ArgumentTypes.player());
    }

    /**
     * What the command names of CrazyEnchantments run and ask for: the handlers and the requirements of this
     * command.
     */
    public CeCommands.Targets targets() {
        return new CeCommands.Targets() {
            @Override
            public Predicate<CommandSourceStack> requirement(String... path) {
                CommandNode<CommandSourceStack> node = tree();
                for (String name : path) {
                    node = node.getChild(name);
                    if (node == null) {
                        throw new IllegalArgumentException("/glintwork has no " + String.join(" ", path));
                    }
                }
                return node.getRequirement();
            }

            @Override
            public Command<CommandSourceStack> handler(String name) {
                return GlintworkCommand.this.handler(name);
            }

            @Override
            public Command<CommandSourceStack> none(String command) {
                return context -> {
                    send(context.getSource().getSender(), "command.ce.none", Map.of("command", command));
                    return 0;
                };
            }

            @Override
            public RequiredArgumentBuilder<CommandSourceStack, ?> player() {
                return GlintworkCommand.player();
            }

            @Override
            public RequiredArgumentBuilder<CommandSourceStack, String> playerName() {
                return GlintworkCommand.playerName();
            }

            @Override
            public Collection<String> enchantments() {
                return new TreeSet<>(catalog.enchantments().ids());
            }

            @Override
            public Collection<String> categories() {
                return new TreeSet<>(catalog.categories().ids());
            }

            @Override
            public Collection<String> kits() {
                return new TreeSet<>(tools.kits().ids());
            }
        };
    }

    private Command<CommandSourceStack> handler(String name) {
        return switch (name) {
            case "" -> this::shop;
            case "help" -> this::help;
            case "info" -> this::info;
            case "info-menu" -> this::infoMenu;
            case "limit" -> this::limit;
            case "reload" -> this::reload;
            case "add" -> this::add;
            case "remove" -> this::remove;
            case "book" -> this::book;
            case "lostbook" -> this::lostBook;
            case "dust" -> this::dust;
            case "scroll" -> this::scroll;
            case "scrambler" -> this::scrambler;
            case "slotcrystal" -> this::slotCrystal;
            case "protectioncrystal" -> this::protectionCrystal;
            case "xpbottle" -> this::xpBottle;
            case "inspect" -> this::inspect;
            case "tinkerer" -> this::tinkerer;
            case "blacksmith" -> this::blacksmith;
            case "kits" -> this::kitsMenu;
            case "kits-claim" -> context -> kit(context, true);
            case "kits-reset" -> this::kitReset;
            default -> throw new IllegalArgumentException("/glintwork has no " + name);
        };
    }

    private int shop(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        if (context.getSource().getSender() instanceof Player player && player.hasPermission(SHOP)) {
            tools.shop().accept(player);
            return Command.SINGLE_SUCCESS;
        }
        if (!context.getSource().getSender().hasPermission(HELP)) {
            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().create();
        }
        return help(context);
    }

    private int reload(CommandContext<CommandSourceStack> context) {
        return reload(context.getSource().getSender()) ? Command.SINGLE_SUCCESS : 0;
    }

    /**
     * Runs the reload of {@code /glintwork reload} and tells {@code sender} what it tells the sender of the command.
     * Runs on the thread of the caller, which is one a command of {@code sender} would run on.
     *
     * @return whether every file loaded
     */
    public boolean reload(CommandSender sender) {
        boolean loaded = reload.get();
        send(sender, loaded ? "command.reload.done" : "command.reload.failed", Map.of());
        List<String> withdrawn = tools.withdrawnKits().get();
        if (!withdrawn.isEmpty()) {
            send(sender, "command.reload.kit-withdrawn", Map.of("kits", String.join(", ", withdrawn)));
        }
        return loaded;
    }

    private int tinkerer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return open(context, TINKERER, tools.tinkerer(), "command.tinkerer.players-only");
    }

    private int blacksmith(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return open(context, BLACKSMITH, tools.blacksmith(), "command.name-a-player");
    }

    /**
     * Opens the kit menu for the player who runs the command. A player without {@link #KITS_MENU}, whom the branch
     * shows for a kit subcommand, is told that the menu is not open to them, and any other sender that only a player
     * opens it.
     */
    private int kitsMenu(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        if (source.getExecutor() instanceof Player && !source.getSender().hasPermission(KITS_MENU)) {
            send(source.getSender(), KITS_MENU_DENIED, Map.of());
            return 0;
        }
        return open(context, KITS_MENU, tools.kitsMenu(), KITS_PLAYERS_ONLY);
    }

    /**
     * Opens a menu for the player of the {@code player} argument on that player's thread, or for the player who
     * runs the command when the sender holds {@code own}.
     *
     * @param nobody the key of the message for a sender with no player to open the menu for
     */
    private int open(CommandContext<CommandSourceStack> context, String own, Consumer<Player> menu, String nobody)
        throws CommandSyntaxException {
        PlayerSelectorArgumentResolver named = optional(context, "player", PlayerSelectorArgumentResolver.class, null);
        if (named != null) {
            Player target = named.resolve(context.getSource()).getFirst();
            scheduler.entity(target, () -> menu.accept(target));
            return Command.SINGLE_SUCCESS;
        }
        if (context.getSource().getExecutor() instanceof Player player
            && context.getSource().getSender().hasPermission(own)) {
            menu.accept(player);
            return Command.SINGLE_SUCCESS;
        }
        send(context.getSource().getSender(), nobody, Map.of());
        return 0;
    }

    /**
     * Gives or claims the kit of the {@code kit} argument for the player of the {@code player} argument, or for
     * the player who runs the command, on the thread of that player. The sender is answered once the kit is given
     * or refused, and at once for a kit that is not there or whose file has a mistake.
     *
     * @param claimed whether the kit is claimed with every check rather than given
     */
    private int kit(CommandContext<CommandSourceStack> context, boolean claimed) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        String id = StringArgumentType.getString(context, "kit").toLowerCase(Locale.ROOT);
        KitOrders<Player> kits = tools.kits();
        if (!kits.known(id)) {
            noKit(sender, id);
            return 0;
        }
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        boolean own = sender == target;
        String name = target.getName();
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            if (claimed) {
                kits.claim(target, id, own, answer -> say(reply, answer));
            } else {
                kits.give(target, id, own, answer -> say(reply, answer));
            }
        }, () -> say(reply, KitDesk.offline(id, name)));
        return Command.SINGLE_SUCCESS;
    }

    /**
     * The text that reads back as {@code name} where a command takes a string: the name itself, or in double
     * quotes with its quotes and backslashes escaped where it holds a character an unquoted string cannot.
     */
    static String argument(String name) {
        if (!name.isEmpty() && name.chars().allMatch(letter -> StringReader.isAllowedInUnquotedString((char) letter))) {
            return name;
        }
        return '"' + name.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    /** Answers {@code sender} that no kit in effect has {@code id}, or that its file has a mistake. */
    private void noKit(CommandSender sender, String id) {
        say(sender, tools.withdrawnKits().get().contains(id) ? KitDesk.withdrawn(id) : KitDesk.unknown(id));
    }

    private int kitReset(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        String id = StringArgumentType.getString(context, "kit").toLowerCase(Locale.ROOT);
        if (!tools.kits().known(id)) {
            noKit(sender, id);
            return 0;
        }
        ShopNotice answer = tools.kits().reset(id, StringArgumentType.getString(context, "player"));
        say(sender, answer);
        return answer.bought() ? Command.SINGLE_SUCCESS : 0;
    }

    private int help(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        send(sender, "command.help.header", Map.of());
        for (Usage.Line line : Usage.of(tree(), context.getSource())) {
            sender.sendMessage(messages.render(locale(sender), "command.help.line",
                Placeholder.unparsed("usage", line.text()),
                Placeholder.component("description",
                    messages.render(locale(sender), "command.describe." + line.name()))));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int definitions(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        if (sender instanceof Player player) {
            tools.definitions().accept(player);
            return Command.SINGLE_SUCCESS;
        }
        send(sender, DEFINITIONS_PLAYERS_ONLY, Map.of());
        return 0;
    }

    private int infoMenu(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        if (sender instanceof Player player) {
            tools.info().accept(player);
            return Command.SINGLE_SUCCESS;
        }
        send(sender, "command.name-an-enchantment", Map.of());
        return 0;
    }

    private int info(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        String id = id(context);
        EnchantmentRegistry registry = catalog.enchantments();
        Optional<EnchantmentDefinition> found = registry.find(id);
        if (found.isEmpty() || !found.get().enabled()) {
            send(sender, found.isEmpty() ? "policy.unknown" : "policy.disabled", Map.of("enchantment", id));
            return 0;
        }
        infoText.chat(locale(sender), InfoDetail.of(found.get(), registry, catalog.groups(), catalog.categories()))
            .forEach(sender::sendMessage);
        return Command.SINGLE_SUCCESS;
    }

    private int list(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        Locale locale = locale(sender);
        EnchantmentRegistry registry = catalog.enchantments();
        List<EnchantmentDefinition> enabled = InfoSearch.sorted(
            registry.all().stream().filter(EnchantmentDefinition::enabled).toList(),
            id -> infoText.plainName(locale, id));
        InfoPage<EnchantmentDefinition> page = InfoPage.of(enabled, InfoText.PAGE,
            optional(context, "page", Integer.class, 1));
        InfoPage<InfoDetail> details = new InfoPage<>(page.entries().stream()
            .map(definition -> InfoDetail.of(definition, registry, catalog.groups(), catalog.categories())).toList(),
            page.page(), page.pages(), page.total());
        infoText.list(locale, details, sender.hasPermission(INFO)).forEach(sender::sendMessage);
        return Command.SINGLE_SUCCESS;
    }

    private int add(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        String id = id(context);
        int level = optional(context, "level", Integer.class, 1);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            ItemStack item = target.getInventory().getItemInMainHand();
            if (item.isEmpty()) {
                send(reply, "command.no-item", Map.of("player", target.getName()));
                return;
            }
            Applicant applicant = Applicant.of(sender, target);
            ItemEnchanter.Result result = enchanter.change(new EnchantGate.Origin(EnchantGate.Route.COMMAND, target,
                null), item, id, level, applicant, true);
            switch (result.status()) {
                case CHANGED, UNCHANGED -> {
                    target.getInventory().setItemInMainHand(item);
                    send(reply, "command.add.done", Map.of("enchantment", id, "level", Integer.toString(level),
                        "player", target.getName()));
                }
                case REFUSED -> refuse(reply, Objects.requireNonNull(result.verdict(), "verdict"));
                case CANCELLED -> send(reply, "command.cancelled", Map.of("player", target.getName()));
                // Nothing was written: the reply names a rule that refuses, else the data of the item.
                case NO_ITEM, STANDBY, NEWER -> refuse(reply, enchanter.check(item, id, level, applicant, true));
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    private int remove(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        String id = id(context);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            ItemStack item = target.getInventory().getItemInMainHand();
            Map<String, String> details = Map.of("enchantment", id, "player", target.getName());
            if (item.isEmpty()) {
                send(reply, "command.no-item", details);
            } else if (items.edit(item, state -> state.without(id)) != ItemAccess.Edit.CHANGED) {
                send(reply, "command.remove.not-held", details);
            } else {
                target.getInventory().setItemInMainHand(item);
                send(reply, "command.remove.done", details);
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    private int book(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        EnchantmentDefinition definition = definition(sender, id(context));
        if (definition == null) {
            return 0;
        }
        int level = optional(context, "level", Integer.class, 1);
        if (level > definition.maxLevel()) {
            send(sender, "policy.level", Map.of("enchantment", definition.id(), "level", Integer.toString(level),
                "max", Integer.toString(definition.maxLevel())));
            return 0;
        }
        int amount = optional(context, "amount", Integer.class, 1);
        Integer success = optional(context, "success", Integer.class, null);
        Integer destroy = optional(context, "destroy", Integer.class, null);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            for (int given = 0; given < amount; given++) {
                Book book = BookRates.draw(definition, level, catalog.categories(), success, destroy, random,
                    !books.sure());
                hand(target, books.create(book));
            }
            send(reply, "command.book.done", Map.of("enchantment", definition.id(), "level", Integer.toString(level),
                "amount", Integer.toString(amount), "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int lostBook(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        String category = StringArgumentType.getString(context, "category").toLowerCase(Locale.ROOT);
        if (catalog.categories().find(category).isEmpty()) {
            send(sender, "command.lostbook.unknown", Map.of("category", category));
            return 0;
        }
        int amount = optional(context, "amount", Integer.class, 1);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            hand(target, lostBooks.create(category, amount));
            send(reply, "command.lostbook.done", Map.of("category", category,
                "amount", Integer.toString(amount), "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int dust(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        String id = StringArgumentType.getString(context, "kind").toLowerCase(Locale.ROOT);
        Optional<Dust.Kind> kind = Dust.Kind.of(id);
        if (kind.isEmpty()) {
            send(sender, "command.dust.unknown", Map.of("kind", id));
            return 0;
        }
        Dust dust = Dust.of(kind.get(), optional(context, "percent", Integer.class, DEFAULT_DUST_PERCENT))
            .orElseThrow();
        int amount = optional(context, "amount", Integer.class, 1);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            hand(target, dusts.create(dust, amount));
            send(reply, dust.kind() == Dust.Kind.FAILED ? "command.dust.done-failed" : "command.dust.done",
                Map.of("kind", id, "percent", Integer.toString(dust.percent()), "amount", Integer.toString(amount),
                    "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int scroll(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        String id = StringArgumentType.getString(context, "kind").toLowerCase(Locale.ROOT);
        Optional<Scroll> scroll = Scroll.of(id);
        if (scroll.isEmpty()) {
            send(sender, "command.scroll.unknown", Map.of("kind", id));
            return 0;
        }
        int amount = optional(context, "amount", Integer.class, 1);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            hand(target, scrolls.create(scroll.get(), amount));
            send(reply, "command.scroll.done", Map.of("kind", id, "amount", Integer.toString(amount),
                "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int scrambler(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        int amount = optional(context, "amount", Integer.class, 1);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            hand(target, scramblers.create(amount));
            send(reply, "command.scrambler.done", Map.of("amount", Integer.toString(amount),
                "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int slotCrystal(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        int amount = optional(context, "amount", Integer.class, 1);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            hand(target, crystals.create(amount));
            send(reply, "command.slotcrystal.done", Map.of("amount", Integer.toString(amount),
                "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int protectionCrystal(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        int amount = optional(context, "amount", Integer.class, 1);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            hand(target, protectionCrystals.create(amount));
            send(reply, "command.protectioncrystal.done", Map.of("amount", Integer.toString(amount),
                "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int xpBottle(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        int amount = IntegerArgumentType.getInteger(context, "amount");
        int count = optional(context, "count", Integer.class, 1);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            hand(target, bottles.create(amount, count));
            send(reply, "command.xpbottle.done", Map.of("amount", Integer.toString(amount),
                "count", Integer.toString(count), "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int limit(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            ItemStack item = target.getInventory().getItemInMainHand();
            if (item.isEmpty()) {
                send(reply, "command.no-item", Map.of("player", target.getName()));
                return;
            }
            ItemView view = items.view(item);
            if (!view.writable()) {
                send(reply, "command.limit.newer", Map.of("player", target.getName(),
                    "item", item.getType().getKey().getKey()));
                return;
            }
            ItemState state = view.state();
            SlotLimit slots = eligibility.slots(state, Applicant.of(target));
            Reports.limit(target.getName(), item.getType().getKey().getKey(), slots,
                eligibility.used(state, item.getEnchantments().size()))
                .forEach(line -> send(reply, line.key(), line.tags()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int give(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        if (standby(sender)) {
            return 0;
        }
        String name = StringArgumentType.getString(context, "item").toLowerCase(Locale.ROOT);
        Material material = NamespacedKey.fromString(name) == null ? null
            : Registry.MATERIAL.get(NamespacedKey.fromString(name));
        if (material == null || !material.isItem() || material.isAir()) {
            send(sender, "command.give.no-item", Map.of("item", name));
            return 0;
        }
        String id = id(context);
        int level = optional(context, "level", Integer.class, 1);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            ItemStack item = new ItemStack(material);
            ItemEnchanter.Outcome outcome = enchanter.add(item, id, level, Applicant.of(sender, target), true);
            if (!outcome.written()) {
                refuse(reply, outcome.verdict());
                return;
            }
            hand(target, item);
            send(reply, "command.give.done", Map.of("enchantment", id, "level", Integer.toString(level),
                "item", name, "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int inspect(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        standby(sender);
        CommandSender reply = later(sender, "command.later");
        scheduler.entity(target, () -> {
            send(reply, "command.inspect.header", Map.of("player", target.getName()));
            boolean any = false;
            for (Slot slot : Slot.values()) {
                ItemStack item = target.getInventory().getItem(EquipmentReader.bukkit(slot));
                if (item.isEmpty()) {
                    continue;
                }
                ItemView view = items.describe(item);
                List<StoredEnchant> stored = tools.equipment().stored(item);
                if (stored.isEmpty() && view.notes().isEmpty() && view.writable()) {
                    continue;
                }
                any = true;
                send(reply, "command.inspect.item", Map.of("slot", slot.id(),
                    "item", item.getType().getKey().getKey(),
                    "source", view.source().name().toLowerCase(Locale.ROOT)));
                for (StoredEnchant enchant : stored) {
                    Reports.Standing standing = Reports.standing(enchant, slot, EquipmentReader.natural(item),
                        tools.denied().test(target, enchant.id()));
                    reply.sendMessage(messages.render(locale(reply), "command.inspect.enchant",
                        Placeholder.unparsed("enchantment", enchant.id()),
                        Placeholder.unparsed("level", Integer.toString(enchant.level())),
                        Placeholder.component("status",
                            messages.render(locale(reply), "command.inspect.status." + standing.key()))));
                }
                view.notes().forEach(note -> send(reply, "command.inspect.note", Map.of("note", note)));
            }
            if (!any) {
                send(reply, "command.inspect.empty", Map.of("player", target.getName()));
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    private int explain(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        standby(sender);
        String id = id(context);
        Map<String, String> details = Map.of("enchantment", id, "player", target.getName());
        long now = System.currentTimeMillis();
        List<Reports.Shown> shown = Reports.explain(tools.pipeline().trace().of(target.getUniqueId()), id, now);
        List<Reports.Message> checks = Reports.checks(tools.pipeline().trace().checks(target.getUniqueId()), id,
            target.getName(), now);
        String idle = Reports.idle(catalog.enchantments().find(id).orElse(null));
        if (idle != null) {
            send(sender, idle, details);
        }
        if (!shown.isEmpty()) {
            send(sender, "command.explain.header", details);
        } else if (idle == null && checks.isEmpty()) {
            send(sender, "command.explain.none", details);
        }
        for (Reports.Shown line : shown) {
            send(sender, "command.explain.line", Map.of("ago", line.ago(), "trigger", line.attempt().trigger(),
                "level", Integer.toString(line.attempt().level()),
                "outcome", line.attempt().outcome().name().toLowerCase(Locale.ROOT), "detail", line.detail()));
        }
        checks.forEach(line -> send(sender, line.key(), line.tags()));
        return Command.SINGLE_SUCCESS;
    }

    private int transactions(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        List<Map<String, String>> lines = Reports.transactions(tools.transactions().open(), tools.zone());
        send(sender, lines.isEmpty() ? "command.transactions.empty" : "command.transactions.header",
            Map.of("count", Integer.toString(lines.size())));
        lines.forEach(line -> send(sender, "command.transactions.line", line));
        return Command.SINGLE_SUCCESS;
    }

    private int resolve(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        String reference = StringArgumentType.getString(context, "reference").toUpperCase(Locale.ROOT);
        boolean resolved = tools.transactions().resolve(reference, sender.getName());
        send(sender, resolved ? "command.transactions.resolved" : "command.transactions.unknown",
            Map.of("reference", reference));
        return resolved ? Command.SINGLE_SUCCESS : 0;
    }

    private static void hand(Player target, ItemStack item) {
        target.getInventory().addItem(item).values()
            .forEach(left -> target.getWorld().dropItem(target.getLocation(), left));
    }

    private static String id(CommandContext<CommandSourceStack> context) {
        return StringArgumentType.getString(context, "enchantment").toLowerCase(Locale.ROOT);
    }

    private @Nullable EnchantmentDefinition definition(CommandSender sender, String id) {
        Optional<EnchantmentDefinition> found = catalog.enchantments().find(id);
        if (found.isEmpty()) {
            send(sender, "policy.unknown", Map.of("enchantment", id));
        }
        return found.orElse(null);
    }

    /** The player of the {@code player} argument, or the one who runs the command. Tells a sender who is neither. */
    private @Nullable Player target(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        PlayerSelectorArgumentResolver named = optional(context, "player", PlayerSelectorArgumentResolver.class, null);
        if (named != null) {
            return named.resolve(context.getSource()).getFirst();
        }
        if (context.getSource().getExecutor() instanceof Player player) {
            return player;
        }
        send(context.getSource().getSender(), "command.name-a-player", Map.of());
        return null;
    }

    private static <T> @Nullable T optional(CommandContext<CommandSourceStack> context, String name, Class<T> type,
                                            @Nullable T fallback) {
        try {
            return context.getArgument(name, type);
        } catch (IllegalArgumentException absent) {
            return fallback;
        }
    }

    /** Tells {@code sender} that Glintwork stands by when it does, and says whether it does. */
    private boolean standby(CommandSender sender) {
        if (!tools.standby().getAsBoolean()) {
            return false;
        }
        send(sender, "command.status.standby", Map.of());
        return true;
    }

    private void refuse(CommandSender sender, Verdict verdict) {
        send(sender, refusalKey(verdict), verdict.details());
    }

    /** The key of the message for a change that was not written. An allowed change was refused by the item. */
    static String refusalKey(Verdict verdict) {
        return verdict.allowed() ? "command.newer-item" : verdict.messageKey();
    }

    private static @Nullable Locale locale(CommandSender sender) {
        return sender instanceof Player player ? player.locale() : null;
    }

    /** {@code sender}, or for a remote console, which hears only what is said while a command runs, the console. */
    static CommandSender answers(CommandSender sender, Supplier<CommandSender> console) {
        return sender instanceof RemoteConsoleCommandSender ? console.get() : sender;
    }

    /**
     * The sender that gets what a command says after it returns. A remote console is first told with the message
     * {@code key} that the answer shows in the server console.
     */
    private CommandSender later(CommandSender sender, String key) {
        if (!(sender instanceof RemoteConsoleCommandSender)) {
            return sender;
        }
        send(sender, key, Map.of());
        return answers(sender, tools.console());
    }

    /**
     * Runs the import the sender named, and shows its report to the sender, or to the server console for a remote
     * console, on the global thread once it ends.
     *
     * @param dryRun whether nothing is written
     */
    private int runImport(CommandContext<CommandSourceStack> context, boolean dryRun) {
        CommandSender sender = context.getSource().getSender();
        String source = StringArgumentType.getString(context, "source");
        Importer importer = tools.importers().byId(source).filter(Importer::present).orElse(null);
        if (importer == null) {
            send(sender, "command.import.unknown", Map.of("source", source));
            return 0;
        }
        CommandSender reply = later(sender, "command.import.later");
        tools.imports().run(importer, dryRun).whenComplete((outcome, failure) -> scheduler.global(() -> {
            if (failure != null) {
                send(reply, "command.import.failed", Map.of("reason", String.valueOf(failure.getMessage())));
                return;
            }
            ImportChat.lines(outcome, importer.displayName(), source, dryRun)
                .forEach(line -> send(reply, line.key(), line.details()));
        }));
        return Command.SINGLE_SUCCESS;
    }

    /**
     * Shows which permissions of Glintwork stand for those of CrazyEnchantments: the commands that give them to
     * whoever holds one, read off the server threads and shown on the global thread, or the table.
     *
     * @param table whether the table is shown also on a server whose permission plugin Glintwork reads
     */
    private int permissions(CommandContext<CommandSourceStack> context, boolean table) {
        CommandSender sender = context.getSource().getSender();
        String source = StringArgumentType.getString(context, "source");
        if (!source.equals(CeImporter.ID)) {
            send(sender, "command.import.unknown", Map.of("source", source));
            return 0;
        }
        if (table || tools.grants().isEmpty()) {
            send(sender, "command.import.permissions.table", Map.of());
            tools.permissions().table()
                .forEach(line -> send(sender, "command.import.permissions.line", Map.of("line", line)));
            return Command.SINGLE_SUCCESS;
        }
        CommandSender reply = later(sender, "command.later");
        tools.grants().get().get().whenComplete((lines, failure) -> scheduler.global(() -> {
            if (failure != null) {
                send(reply, "command.import.permissions.failed",
                    Map.of("reason", String.valueOf(failure.getMessage())));
            } else if (lines.isEmpty()) {
                send(reply, "command.import.permissions.none-held", Map.of());
            } else {
                send(reply, "command.import.permissions.grants", Map.of());
                lines.forEach(line -> send(reply, "command.import.permissions.line", Map.of("line", line)));
            }
        }));
        return Command.SINGLE_SUCCESS;
    }

    /** The name the finalize knows {@code sender} by, or {@code null} for a sender that may not finalize. */
    private static @Nullable String finalizeSender(CommandSender sender) {
        if (sender instanceof Player player) {
            return player.getUniqueId().toString();
        }
        return sender instanceof ConsoleCommandSender ? "console" : null;
    }

    private int askFinalize(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        String name = finalizeSender(sender);
        if (name == null) {
            send(sender, "command.import.finalize.sender", Map.of());
            return 0;
        }
        CeFinalize.Asked asked = tools.ceFinalize().ask(name);
        if (asked.result() != CeFinalize.Result.ASKED) {
            send(sender, finalizeKey(asked.result()), Map.of());
            return 0;
        }
        send(sender, "command.import.finalize.warning-1", Map.of());
        send(sender, "command.import.finalize.warning-2", Map.of());
        send(sender, "command.import.finalize.warning-3", Map.of());
        send(sender, "command.import.finalize.confirm", Map.of("code", asked.code(),
            "seconds", Long.toString(FinalizeConfirm.LIFE.toSeconds())));
        return Command.SINGLE_SUCCESS;
    }

    private int confirmFinalize(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        String name = finalizeSender(sender);
        if (name == null) {
            send(sender, "command.import.finalize.sender", Map.of());
            return 0;
        }
        CeFinalize.Result result = tools.ceFinalize().confirm(name, StringArgumentType.getString(context, "code"));
        send(sender, finalizeKey(result), Map.of());
        return result == CeFinalize.Result.DONE ? Command.SINGLE_SUCCESS : 0;
    }

    /** The key of the message for a result of the finalize other than a new code. */
    static String finalizeKey(CeFinalize.Result result) {
        return "command.import.finalize." + switch (result) {
            case DONE -> "done";
            case ALREADY -> "already";
            case STANDBY -> "standby";
            case NO_CODE -> "no-code";
            case WRONG_CODE -> "wrong-code";
            case EXPIRED -> "expired";
            case FAILED -> "failed";
            case ASKED -> "confirm";
        };
    }

    /**
     * Sends {@code notice} to {@code sender}. A value the language file holds is shown as its text there, and as
     * the plain value of the same placeholder where the file lacks the key.
     */
    private void say(CommandSender sender, ShopNotice notice) {
        Locale locale = locale(sender);
        Map<String, TagResolver> tags = new LinkedHashMap<>();
        notice.tags().forEach((tag, value) -> tags.put(tag, Placeholder.unparsed(tag, value)));
        notice.named().forEach((tag, key) -> {
            if (messages.has(locale, key) || !tags.containsKey(tag)) {
                tags.put(tag, Placeholder.component(tag, messages.render(locale, key)));
            }
        });
        sender.sendMessage(messages.render(locale, notice.key(), tags.values().toArray(TagResolver[]::new)));
    }

    private void send(CommandSender sender, String key, Map<String, String> details) {
        TagResolver[] tags = details.entrySet().stream()
            .map(entry -> Placeholder.unparsed(entry.getKey(), entry.getValue())).toArray(TagResolver[]::new);
        sender.sendMessage(messages.render(locale(sender), key, tags));
    }
}
