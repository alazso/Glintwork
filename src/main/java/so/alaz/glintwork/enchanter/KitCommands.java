package so.alaz.glintwork.enchanter;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Runs the commands of a kit after a claim or a give of it went through: from the console, in the order of the kit
 * file, in one task of the global thread. A command is not part of the exchange. One that fails is logged with the
 * kit and the player and changes nothing else: the items stay, the wait stays and the commands after it still run.
 */
public final class KitCommands {

    /** What a command writes where the name of the player goes. */
    public static final String PLAYER = "<player>";
    /** What a command writes where the id of the player goes. */
    public static final String ID = "<uuid>";

    private final Predicate<Runnable> global;
    private final Predicate<String> console;
    private final Consumer<String> log;

    /**
     * @param global runs a task on the global thread and says whether the server took it
     * @param console runs a command line without its slash from the console and says whether the server has such a
     *     command; called on the global thread only
     * @param log takes one line for each command that did not run or failed
     */
    public KitCommands(Predicate<Runnable> global, Predicate<String> console, Consumer<String> log) {
        this.global = Objects.requireNonNull(global, "global");
        this.console = Objects.requireNonNull(console, "console");
        this.log = Objects.requireNonNull(log, "log");
    }

    /**
     * Has the commands of the kit of {@code claimed} run for its player. May be called from any thread, and
     * returns before a command ran. The commands run also when the player has left by then.
     */
    public void run(KitClaim.Claimed claimed) {
        List<String> commands = claimed.kit().commands();
        if (commands.isEmpty()) {
            return;
        }
        String kit = claimed.kit().id();
        boolean taken = global.test(() -> {
            for (String command : commands) {
                dispatch(kit, claimed.name(), filled(command, claimed.name(), claimed.player()));
            }
        });
        if (!taken) {
            log.accept("Kit " + kit + ": the " + commands.size() + (commands.size() == 1 ? " command" : " commands")
                + " for " + claimed.name() + " did not run, because the server takes no more tasks.");
        }
    }

    private void dispatch(String kit, String player, String line) {
        try {
            if (!console.test(line)) {
                log.accept("Kit " + kit + ": the command \"" + line + "\" for " + player
                    + " did not run, because the server has no command of that name.");
            }
        } catch (RuntimeException failure) {
            log.accept("Kit " + kit + ": the command \"" + line + "\" for " + player + " failed: " + failure);
        }
    }

    /**
     * {@code command} with each {@link #PLAYER} as {@code name} and each {@link #ID} as {@code id}. Both are put in
     * as plain text in one pass, so nothing in a name is read as a pattern or as the other placeholder.
     */
    static String filled(String command, String name, UUID id) {
        StringBuilder line = new StringBuilder();
        int at = 0;
        while (at < command.length()) {
            if (command.startsWith(PLAYER, at)) {
                line.append(name);
                at += PLAYER.length();
            } else if (command.startsWith(ID, at)) {
                line.append(id);
                at += ID.length();
            } else {
                line.append(command.charAt(at));
                at++;
            }
        }
        return line.toString();
    }
}
