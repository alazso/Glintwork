package so.alaz.glintwork.command;

import com.mojang.brigadier.tree.CommandNode;
import java.util.ArrayList;
import java.util.List;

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
     * a subcommand are those along its first branch; an argument is optional when the node before it runs.
     */
    public static <S> List<Line> of(CommandNode<S> root, S source) {
        List<Line> lines = new ArrayList<>();
        root.getChildren().stream().filter(child -> child.canUse(source))
            .sorted((first, second) -> first.getName().compareTo(second.getName())).forEach(child -> {
                List<String> arguments = new ArrayList<>();
                CommandNode<S> node = child;
                while (!node.getChildren().isEmpty()) {
                    CommandNode<S> next = node.getChildren().iterator().next();
                    arguments.add(node.getCommand() == null ? "<" + next.getName() + ">" : "[" + next.getName() + "]");
                    node = next;
                }
                lines.add(new Line(child.getName(), String.join(" ", arguments)));
            });
        return lines;
    }
}
