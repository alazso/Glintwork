package so.alaz.glintwork.hook;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.matcher.NodeMatcher;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CePermissions;
import so.alaz.glintwork.ce.GrantLines;

/** Reads from LuckPerms who holds a permission of CrazyEnchantments. It changes nothing in LuckPerms. */
public final class LuckPermsGrants {

    private final Supplier<LuckPerms> api;
    private final CePermissions table;
    private final CeAliases aliases;

    /**
     * Reads from the LuckPerms of the server. Create it only on a server that has LuckPerms.
     *
     * @param table says which permissions of Glintwork stand for a permission
     * @param aliases the enchantment keys of CrazyEnchantments
     */
    public LuckPermsGrants(CePermissions table, CeAliases aliases) {
        this(LuckPermsProvider::get, table, aliases);
    }

    LuckPermsGrants(Supplier<LuckPerms> api, CePermissions table, CeAliases aliases) {
        this.api = Objects.requireNonNull(api, "api");
        this.table = Objects.requireNonNull(table, "table");
        this.aliases = Objects.requireNonNull(aliases, "aliases");
    }

    /**
     * The LuckPerms commands that give the Glintwork permission wherever a group or a user holds a permission of
     * CrazyEnchantments, then one line for each held permission that gets no command. Never blocks the caller. A
     * user LuckPerms has no name for is named by the UUID. The future fails with the failure of LuckPerms when
     * LuckPerms cannot be read.
     */
    public CompletableFuture<List<String>> lines() {
        LuckPerms luckPerms;
        NodeMatcher<Node> matcher;
        CompletableFuture<Map<String, Collection<Node>>> groups;
        CompletableFuture<Map<UUID, Collection<Node>>> users;
        try {
            luckPerms = api.get();
            matcher = luckPerms.getNodeMatcherFactory().keyStartsWith(CePermissions.PREFIX);
            groups = luckPerms.getGroupManager().searchAll(matcher);
            users = luckPerms.getUserManager().searchAll(matcher);
        } catch (RuntimeException failure) {
            return CompletableFuture.failedFuture(failure);
        }
        CompletableFuture<List<GrantLines.Held>> named = users.thenCompose(found -> {
            CompletableFuture<List<GrantLines.Held>> all = CompletableFuture.completedFuture(new ArrayList<>());
            for (Map.Entry<UUID, Collection<Node>> user : found.entrySet()) {
                CompletableFuture<String> name = luckPerms.getUserManager().lookupUsername(user.getKey());
                all = all.thenCombine(name, (held, stored) -> {
                    String holder = stored == null ? user.getKey().toString() : stored;
                    user.getValue().forEach(node -> held.add(held(false, holder, node)));
                    return held;
                });
            }
            return all;
        });
        CompletableFuture<List<String>> lines = new CompletableFuture<>();
        groups.thenCombine(named, (found, held) -> {
            List<GrantLines.Held> all = new ArrayList<>(held);
            found.forEach((group, nodes) -> nodes.forEach(node -> all.add(held(true, group, node))));
            return GrantLines.of(all, table, aliases);
        }).whenComplete((made, failure) -> {
            if (failure == null) {
                lines.complete(made);
            } else {
                lines.completeExceptionally(failure instanceof CompletionException && failure.getCause() != null
                    ? failure.getCause() : failure);
            }
        });
        return lines;
    }

    private static GrantLines.Held held(boolean group, String holder, Node node) {
        return new GrantLines.Held(group, holder, node.getKey(), node.getValue(), node.hasExpiry(),
            node.getContexts().toMap());
    }
}
