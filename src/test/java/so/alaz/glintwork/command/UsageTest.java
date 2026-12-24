package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import org.junit.jupiter.api.Test;

class UsageTest {

    private static final String ADMIN = "admin";
    private static final String OWNER = "owner";
    private static final String BOTH = "both";

    private static LiteralArgumentBuilder<String> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    private static RequiredArgumentBuilder<String, String> word(String name) {
        return RequiredArgumentBuilder.argument(name, StringArgumentType.word());
    }

    /** A root whose import takes a source, and for an owner the literal finalize with a code. */
    private static CommandNode<String> root() {
        return literal("glintwork")
            .then(literal("status").executes(context -> 1))
            .then(literal("import").then(word("source").executes(context -> 1)
                    .then(literal("apply").executes(context -> 1)))
                .then(literal("finalize").requires(OWNER::equals).executes(context -> 1)
                    .then(word("code").executes(context -> 1))))
            .then(literal("secret").requires(OWNER::equals).then(word("name").executes(context -> 1)))
            .build();
    }

    @Test
    void aSubcommandShowsItsFirstBranchWithOptionalArgumentsInBrackets() {
        assertThat(Usage.of(root(), ADMIN)).extracting(Usage.Line::text)
            .containsExactly("import <source> [apply]", "status");
    }

    @Test
    void theFinalizeBranchLeavesTheUsageOfTheImportAsItWas() {
        assertThat(Usage.of(root(), OWNER)).extracting(Usage.Line::text)
            .containsExactly("import <source> [apply]", "secret <name>", "status");
        assertThat(root().getChild("import").getChild("finalize").getChild("code").getCommand()).isNotNull();
    }

    /** A root whose kits holds the literals give and reset, each for its own sender, as the kits subcommand does. */
    private static CommandNode<String> kits() {
        return literal("glintwork")
            .then(literal("kits").requires(source -> !source.equals("nobody"))
                .then(literal("give").requires(source -> source.equals(ADMIN) || source.equals(BOTH))
                    .then(word("kit").executes(context -> 1).then(word("player").executes(context -> 1))))
                .then(literal("reset").requires(source -> source.equals(OWNER) || source.equals(BOTH))
                    .then(word("kit").then(word("player").executes(context -> 1)))))
            .build();
    }

    @Test
    void aSubcommandOfOneUsableLiteralShowsThatLiteral() {
        assertThat(Usage.of(kits(), ADMIN)).extracting(Usage.Line::text).containsExactly("kits <give> <kit> [player]");
        assertThat(Usage.of(kits(), OWNER)).extracting(Usage.Line::text)
            .containsExactly("kits <reset> <kit> <player>");
        assertThat(Usage.of(kits(), "nobody")).isEmpty();
    }

    @Test
    void sisterLiteralsAreJoinedAndTheArgumentsAreThoseOfTheFirst() {
        assertThat(Usage.of(kits(), BOTH)).extracting(Usage.Line::text)
            .containsExactly("kits <give|reset> <kit> [player]");
    }

    @Test
    void literalsBesideAnArgumentAreNotJoined() {
        CommandNode<String> mixed = literal("glintwork")
            .then(literal("import").then(literal("apply").executes(context -> 1))
                .then(literal("undo").executes(context -> 1)).then(word("source").executes(context -> 1)))
            .then(literal("menu").executes(context -> 1).then(literal("open").executes(context -> 1))
                .then(literal("close").executes(context -> 1)))
            .build();

        assertThat(Usage.of(mixed, ADMIN)).extracting(Usage.Line::text)
            .containsExactly("import <apply>", "menu [open|close]");
    }
}
