package so.alaz.glintwork.command;

import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Reads the usage of each subcommand from a registered command tree. */
public final class Usage {

    private Usage() {
    }

    /**
     * One subcommand.
     *
     * @param name the literal after the root
     * @param arguments its arguments in order, a required one as {@code <name>} and an optional one as {@code [name]}
     */
    public record Line(String name, String arguments) {

        /** The name with its arguments. */
        public String text() {
            return arguments.isEmpty() ? name : name + " " + arguments;
        }
    }

    /**
     * The subcommands of {@code root} that {@code source} may use, in the order of their names. The arguments of
     * a subcommand are those along its first branch of nodes {@code source} may use; an argument is optional when
     * the node before it runs. Where {@code source} may use several nodes right after the subcommand and all of
     * them are literals, their names stand together, as in {@code <give|reset>}, and the branch goes on along the
     * first.
     */
    public static <S> List<Line> of(CommandNode<S> root, S source) {
        List<Line> lines = new ArrayList<>();
        root.getChildren().stream().filter(child -> child.canUse(source))
            .sorted((first, second) -> first.getName().compareTo(second.getName())).forEach(child -> {
                List<String> arguments = new ArrayList<>();
                CommandNode<S> node = child;
                CommandNode<S> next = usable(node, source);
                while (next != null) {
                    String name = node == child ? names(node, source) : next.getName();
                    arguments.add(node.getCommand() == null ? "<" + name + ">" : "[" + name + "]");
                    node = next;
                    next = usable(node, source);
                }
                lines.add(new Line(child.getName(), String.join(" ", arguments)));
            });
        return lines;
    }

    /** The name of the first node after {@code node}, or of every one where all are literals. */
    private static <S> String names(CommandNode<S> node, S source) {
        List<CommandNode<S>> usable = node.getChildren().stream().filter(child -> child.canUse(source)).toList();
        if (usable.stream().allMatch(LiteralCommandNode.class::isInstance)) {
            return String.join("|", usable.stream().map(CommandNode::getName).toList());
        }
        return usable.getFirst().getName();
    }

    private static <S> @Nullable CommandNode<S> usable(CommandNode<S> node, S source) {
        return node.getChildren().stream().filter(child -> child.canUse(source)).findFirst().orElse(null);
    }
}
