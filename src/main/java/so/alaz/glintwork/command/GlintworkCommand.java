package so.alaz.glintwork.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookItems;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemEnchanter;
import so.alaz.glintwork.item.Verdict;
import so.alaz.taffy.platform.CommandHelpers;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.Scheduler;

/**
 * The {@code /glintwork} command, alias {@code /gw}: {@code add}, {@code remove}, {@code book}, {@code give},
 * {@code reload}, {@code validate} and {@code help}. A subcommand that changes a player's items runs on that
 * player's thread.
 */
public final class GlintworkCommand {

    /** The start of the permission of each admin subcommand, followed by its name. */
    public static final String ADMIN = "glintwork.admin.";
    /** The permission for {@code help}. */
    public static final String HELP = "glintwork.player.help";
    /** The admin subcommands. */
    public static final List<String> ADMIN_COMMANDS = List.of("add", "remove", "book", "give", "reload", "validate");

    private final Catalog catalog;
    private final ItemAccess items;
    private final ItemEnchanter enchanter;
    private final BookItems books;
    private final Messages messages;
    private final Scheduler scheduler;
    private final RandomGenerator random;
    private final Supplier<List<String>> validate;
    private final Supplier<Boolean> reload;
    private @Nullable LiteralCommandNode<CommandSourceStack> tree;

    /**
     * @param validate reads every file without putting it in effect and gives one line for each error
     * @param reload reads every file again and says whether all of them are in effect
     */
    public GlintworkCommand(Catalog catalog, ItemAccess items, ItemEnchanter enchanter, BookItems books,
                            Messages messages, Scheduler scheduler, RandomGenerator random,
                            Supplier<List<String>> validate, Supplier<Boolean> reload) {
        this.catalog = catalog;
        this.items = items;
        this.enchanter = enchanter;
        this.books = books;
        this.messages = messages;
        this.scheduler = scheduler;
        this.random = random;
        this.validate = validate;
        this.reload = reload;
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
            .requires(source -> source.getSender().hasPermission(HELP)
                || ADMIN_COMMANDS.stream().anyMatch(name -> source.getSender().hasPermission(ADMIN + name)))
            .executes(this::help);
        root.then(Commands.literal("help").requires(CommandHelpers.permission(HELP)).executes(this::help));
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
        root.then(admin("give").then(word("item", materials).then(word("enchantment", ids).executes(this::give)
            .then(level().executes(this::give).then(player().executes(this::give))))));
        root.then(admin("reload").executes(context -> {
            boolean loaded = reload.get();
            send(context.getSource().getSender(), loaded ? "command.reload.done" : "command.reload.failed", Map.of());
            return loaded ? Command.SINGLE_SUCCESS : 0;
        }));
        root.then(admin("validate").executes(context -> {
            CommandSender sender = context.getSource().getSender();
            List<String> lines = validate.get();
            send(sender, lines.isEmpty() ? "command.validate.clean" : "command.validate.problems",
                Map.of("count", Integer.toString(lines.size())));
            lines.forEach(line -> send(sender, "command.validate.line", Map.of("line", line)));
            return lines.isEmpty() ? Command.SINGLE_SUCCESS : 0;
        }));
        built = root.build();
        tree = built;
        return built;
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

    private int add(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        String id = id(context);
        int level = optional(context, "level", Integer.class, 1);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        scheduler.entity(target, () -> {
            ItemStack item = target.getInventory().getItemInMainHand();
            if (item.isEmpty()) {
                send(sender, "command.no-item", Map.of("player", target.getName()));
                return;
            }
            ItemEnchanter.Outcome outcome = enchanter.add(item, id, level, applicant(sender), true);
            if (!outcome.written()) {
                refuse(sender, outcome.verdict());
                return;
            }
            target.getInventory().setItemInMainHand(item);
            send(sender, "command.add.done", Map.of("enchantment", id, "level", Integer.toString(level),
                "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int remove(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
        String id = id(context);
        Player target = target(context);
        if (target == null) {
            return 0;
        }
        scheduler.entity(target, () -> {
            ItemStack item = target.getInventory().getItemInMainHand();
            Map<String, String> details = Map.of("enchantment", id, "player", target.getName());
            if (item.isEmpty()) {
                send(sender, "command.no-item", details);
            } else if (items.edit(item, state -> state.without(id)) != ItemAccess.Edit.CHANGED) {
                send(sender, "command.remove.not-held", details);
            } else {
                target.getInventory().setItemInMainHand(item);
                send(sender, "command.remove.done", details);
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    private int book(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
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
        scheduler.entity(target, () -> {
            for (int given = 0; given < amount; given++) {
                Book book = BookRates.draw(definition, level, catalog.categories(), success, destroy, random);
                hand(target, books.create(book));
            }
            send(sender, "command.book.done", Map.of("enchantment", definition.id(), "level", Integer.toString(level),
                "amount", Integer.toString(amount), "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int give(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSender sender = context.getSource().getSender();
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
        scheduler.entity(target, () -> {
            ItemStack item = new ItemStack(material);
            ItemEnchanter.Outcome outcome = enchanter.add(item, id, level, applicant(sender), true);
            if (!outcome.written()) {
                refuse(sender, outcome.verdict());
                return;
            }
            hand(target, item);
            send(sender, "command.give.done", Map.of("enchantment", id, "level", Integer.toString(level),
                "item", name, "player", target.getName()));
        });
        return Command.SINGLE_SUCCESS;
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

    private static Applicant applicant(CommandSender sender) {
        return Applicant.of(sender.getName(), sender::hasPermission);
    }

    private void refuse(CommandSender sender, Verdict verdict) {
        send(sender, verdict.reason() == Verdict.Reason.NONE ? "command.newer-item" : verdict.messageKey(),
            verdict.details());
    }

    private static @Nullable Locale locale(CommandSender sender) {
        return sender instanceof Player player ? player.locale() : null;
    }

    private void send(CommandSender sender, String key, Map<String, String> details) {
        TagResolver[] tags = details.entrySet().stream()
            .map(entry -> Placeholder.unparsed(entry.getKey(), entry.getValue())).toArray(TagResolver[]::new);
        sender.sendMessage(messages.render(locale(sender), key, tags));
    }
}
