package so.alaz.glintwork.item;

import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.jspecify.annotations.Nullable;

/** Who asks for an enchantment to be put on an item. */
public interface Applicant {

    /** Something that holds every permission, such as the console or the plugin itself. */
    Applicant SYSTEM = of("the server", permission -> true);

    /** The name for the log. */
    String name();

    /** Whether the applicant holds {@code permission}. */
    boolean has(String permission);

    /**
     * The permissions the applicant holds with the value true, as far as they can be listed. Read for the limit
     * permissions, whose numbers cannot be asked one by one. Empty unless the applicant lists them.
     */
    default Collection<String> granted() {
        return List.of();
    }

    /** The sender this applicant reads its permissions from, or {@code null} for one built from a predicate. */
    default @Nullable CommandSender sender() {
        return null;
    }

    /** An applicant with {@code name} whose permissions {@code permissions} answers, and who lists none. */
    static Applicant of(String name, Predicate<String> permissions) {
        return of(name, permissions, List::of);
    }

    /**
     * An applicant with {@code name} whose permissions {@code permissions} answers and {@code granted} lists.
     *
     * @param granted gives the permissions held with the value true, asked at each {@link #granted()}
     */
    static Applicant of(String name, Predicate<String> permissions, Supplier<? extends Collection<String>> granted) {
        return of(name, permissions, granted, null);
    }

    private static Applicant of(String name, Predicate<String> permissions,
                                Supplier<? extends Collection<String>> granted, @Nullable CommandSender sender) {
        return new Applicant() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public boolean has(String permission) {
                return permissions.test(permission);
            }

            @Override
            public Collection<String> granted() {
                return List.copyOf(granted.get());
            }

            @Override
            public @Nullable CommandSender sender() {
                return sender;
            }
        };
    }

    /**
     * {@code sender} as an applicant: its name, its permissions as {@link Eligibility#permissions} reads them, and
     * its effective permissions with the value true. Call it on a thread that may read the permissions of the
     * sender.
     */
    static Applicant of(CommandSender sender) {
        return of(sender.getName(), Eligibility.permissions(sender::isPermissionSet, sender::hasPermission),
            () -> sender.getEffectivePermissions().stream().filter(PermissionAttachmentInfo::getValue)
                .map(PermissionAttachmentInfo::getPermission).toList(), sender);
    }

    /**
     * {@code sender} under another name for the log, such as {@code Example for Steve}: the permissions and the
     * granted permissions of {@code sender}, as {@link #of(CommandSender)} reads them. Call it on a thread that may
     * read the permissions of the sender.
     */
    static Applicant named(String name, CommandSender sender) {
        Applicant own = of(sender);
        return of(name, own::has, own::granted, sender);
    }

    /**
     * {@code sender} as an applicant on an item {@code holder} holds: the name and the permissions of
     * {@code sender}, and the permissions with the value true of {@code holder}, so that the limit numbers are
     * those of the holder. Its {@link #sender()} is {@code sender}. Call it on a thread that may read the
     * permissions of both.
     */
    static Applicant of(CommandSender sender, CommandSender holder) {
        Applicant own = of(sender);
        Applicant held = of(holder);
        return of(own.name(), own::has, held::granted, sender);
    }
}
