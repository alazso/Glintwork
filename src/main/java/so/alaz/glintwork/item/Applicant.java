package so.alaz.glintwork.item;

/** Who asks for an enchantment to be put on an item. */
public interface Applicant {

    /** Something that holds every permission, such as the console or the plugin itself. */
    Applicant SYSTEM = of("the server", permission -> true);

    /** The name for the log. */
    String name();

    /** Whether the applicant holds {@code permission}. */
    boolean has(String permission);

    /** An applicant with {@code name} whose permissions {@code permissions} answers. */
    static Applicant of(String name, java.util.function.Predicate<String> permissions) {
        return new Applicant() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public boolean has(String permission) {
                return permissions.test(permission);
            }
        };
    }
}
