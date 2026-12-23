package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Writes the LuckPerms commands that give the permissions of Glintwork to whoever holds a permission of
 * CrazyEnchantments, and one line for each held permission that gets no command.
 */
public final class GrantLines {

    private GrantLines() {
    }

    /**
     * One permission a group or a user holds.
     *
     * @param group whether the holder is a group
     * @param holder the name of the group or the user
     * @param key the permission
     * @param value whether it is held as true
     * @param expires whether it is held for a limited time
     * @param contexts the contexts it is held in, each key with its values
     */
    public record Held(boolean group, String holder, String key, boolean value, boolean expires,
                       Map<String, Set<String>> contexts) {

        /** Copies the contexts, sorted by key and value. */
        public Held {
            Map<String, Set<String>> sorted = new TreeMap<>();
            contexts.forEach((context, values) -> sorted.put(context, new TreeSet<>(values)));
            contexts = sorted;
        }

        private String who() {
            return (group ? "group " : "user ") + holder;
        }
    }

    /**
     * The lines for {@code held}: first the commands, then the lines for what gets none, each line once. Groups
     * come before users, each sorted by name, and the permissions of one holder by key. A command is written
     * without a leading slash and carries the value and the contexts of the held permission.
     *
     * @param table says which permissions of Glintwork stand for a permission
     * @param aliases gives the Glintwork id of a denied enchantment
     */
    public static List<String> of(Collection<Held> held, CePermissions table, CeAliases aliases) {
        List<Held> sorted = held.stream().sorted(Comparator.comparing((Held one) -> !one.group())
            .thenComparing(Held::holder).thenComparing(Held::key).thenComparing(one -> !one.value())
            .thenComparing(one -> one.contexts().toString())).toList();
        Set<String> commands = new LinkedHashSet<>();
        Set<String> notes = new LinkedHashSet<>();
        for (Held one : sorted) {
            String start = one.who() + " holds " + one.key();
            if (one.expires()) {
                notes.add(start + " for a limited time: no line is written for it.");
                continue;
            }
            switch (table.match(one.key(), aliases)) {
                case CePermissions.Nodes nodes -> nodes.nodes().forEach(node -> commands.add(command(one, node)));
                case CePermissions.None _ ->
                    notes.add(start + ": no Glintwork permission stands for it.");
                case CePermissions.Wildcard _ -> notes.add(start + ": a wildcard has no line. Give the"
                    + " Glintwork permissions it should stand for by hand.");
                case CePermissions.Number _ -> notes.add(start + ": Glintwork reads a number from 0 to 1000."
                    + " Give glintwork.limit.<n> or glintwork.base-limit.<n> by hand.");
                case CePermissions.Enchantment enchantment -> notes.add(start + ": " + enchantment.key()
                    + " is not an enchantment of CrazyEnchantments 2.9.0.");
                case CePermissions.Unread _ ->
                    notes.add(start + ": CrazyEnchantments 2.9.0 does not read it.");
            }
        }
        List<String> lines = new ArrayList<>(commands);
        lines.addAll(notes);
        return List.copyOf(lines);
    }

    private static String command(Held held, String node) {
        StringBuilder line = new StringBuilder("lp ").append(held.group() ? "group " : "user ")
            .append(held.holder()).append(" permission set ").append(node).append(' ').append(held.value());
        held.contexts().forEach((context, values) -> values.forEach(value -> {
            String pair = context + "=" + value;
            line.append(' ').append(pair.indexOf(' ') < 0 ? pair : "\"" + pair + "\"");
        }));
        return line.toString();
    }
}
