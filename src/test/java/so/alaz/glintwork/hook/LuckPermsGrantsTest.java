package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.context.ImmutableContextSet;
import net.luckperms.api.model.group.GroupManager;
import net.luckperms.api.model.user.UserManager;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.matcher.NodeMatcher;
import net.luckperms.api.node.matcher.NodeMatcherFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CePermissions;

class LuckPermsGrantsTest {

    private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID UNNAMED = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private final LuckPerms api = mock(LuckPerms.class);
    private final GroupManager groupManager = mock(GroupManager.class);
    private final UserManager userManager = mock(UserManager.class);
    private final CompletableFuture<Map<String, Collection<Node>>> groups = new CompletableFuture<>();
    private final CompletableFuture<Map<UUID, Collection<Node>>> users = new CompletableFuture<>();
    private final LuckPermsGrants grants = new LuckPermsGrants(() -> api, CePermissions.load(), CeAliases.load());

    @BeforeEach
    @SuppressWarnings("unchecked")
    void wire() {
        NodeMatcherFactory factory = mock(NodeMatcherFactory.class);
        NodeMatcher<Node> matcher = mock(NodeMatcher.class);
        when(api.getNodeMatcherFactory()).thenReturn(factory);
        when(factory.keyStartsWith("crazyenchantments.")).thenReturn(matcher);
        when(api.getGroupManager()).thenReturn(groupManager);
        when(api.getUserManager()).thenReturn(userManager);
        when(groupManager.<Node>searchAll(matcher)).thenReturn(groups);
        when(userManager.<Node>searchAll(matcher)).thenReturn(users);
    }

    private static Node node(String key, boolean value, boolean expires, Map<String, Set<String>> contexts) {
        Node node = mock(Node.class);
        ImmutableContextSet set = mock(ImmutableContextSet.class);
        when(set.toMap()).thenReturn(contexts);
        when(node.getKey()).thenReturn(key);
        when(node.getValue()).thenReturn(value);
        when(node.hasExpiry()).thenReturn(expires);
        when(node.getContexts()).thenReturn(set);
        return node;
    }

    private static Node node(String key) {
        return node(key, true, false, Map.of());
    }

    @Test
    void theLinesComeOnceLuckPermsAnsweredAndNeverBlockTheCaller() {
        CompletableFuture<String> name = new CompletableFuture<>();
        when(userManager.lookupUsername(STEVE)).thenReturn(name);

        CompletableFuture<List<String>> lines = grants.lines();

        assertThat(lines).isNotDone();
        groups.complete(Map.of("vip", List.of(node("crazyenchantments.tinker"),
            node("crazyenchantments.gui", false, false, Map.of("server", Set.of("survival"))))));
        assertThat(lines).isNotDone();
        users.complete(Map.of(STEVE, List.of(node("crazyenchantments.book"),
            node("crazyenchantments.dust", true, true, Map.of()))));
        assertThat(lines).isNotDone();
        name.complete("Steve");

        assertThat(lines).isCompletedWithValue(List.of(
            "lp group vip permission set glintwork.player.shop false server=survival",
            "lp group vip permission set glintwork.player.tinkerer true",
            "lp user Steve permission set glintwork.admin.book true",
            "user Steve holds crazyenchantments.dust for a limited time: no line is written for it."));
    }

    @Test
    void aPlayerWithoutAStoredNameIsNamedByTheUuid() {
        when(userManager.lookupUsername(UNNAMED)).thenReturn(CompletableFuture.completedFuture(null));
        when(userManager.lookupUsername(STEVE)).thenReturn(CompletableFuture.completedFuture("Steve"));
        groups.complete(Map.of());
        users.complete(Map.of(UNNAMED, List.of(node("crazyenchantments.add")),
            STEVE, List.of(node("crazyenchantments.add"))));

        assertThat(grants.lines()).isCompletedWithValue(List.of(
            "lp user " + UNNAMED + " permission set glintwork.admin.add true",
            "lp user Steve permission set glintwork.admin.add true"));
    }

    @Test
    void noHeldPermissionGivesNoLineAndWritesNothing() {
        groups.complete(Map.of());
        users.complete(Map.of());

        assertThat(grants.lines()).isCompletedWithValue(List.of());
        verify(userManager, never()).saveUser(any());
        verify(groupManager, never()).saveGroup(any());
    }

    @Test
    void aSearchThatFailsFailsTheLines() {
        groups.complete(Map.of());
        users.completeExceptionally(new IllegalStateException("storage is closed"));

        assertThat(grants.lines()).isCompletedExceptionally();
    }

    @Test
    void aFailureOfLuckPermsReachesTheOwnerWithItsOwnReason() {
        IllegalStateException closed = new IllegalStateException("storage is closed");
        when(userManager.lookupUsername(STEVE)).thenReturn(CompletableFuture.failedFuture(closed));
        groups.complete(Map.of());
        users.complete(Map.of(STEVE, List.of(node("crazyenchantments.add"))));
        AtomicReference<Throwable> shown = new AtomicReference<>();

        grants.lines().whenComplete((lines, failure) -> shown.set(failure));

        assertThat(shown.get()).isSameAs(closed);
        assertThat(shown.get().getMessage()).isEqualTo("storage is closed");
    }

    @Test
    void aNameThatCannotBeLookedUpFailsTheLines() {
        when(userManager.lookupUsername(STEVE))
            .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("storage is closed")));
        groups.complete(Map.of());
        users.complete(Map.of(STEVE, List.of(node("crazyenchantments.add"))));

        assertThat(grants.lines()).isCompletedExceptionally();
    }

    @Test
    void aLuckPermsThatIsNotLoadedFailsTheLines() {
        LuckPermsGrants unloaded = new LuckPermsGrants(() -> {
            throw new IllegalStateException("the LuckPerms API is not loaded");
        }, CePermissions.load(), CeAliases.load());

        assertThat(unloaded.lines()).isCompletedExceptionally();
    }
}
