package so.alaz.glintwork.editor;

import java.util.Objects;
import org.jetbrains.annotations.Nullable;

/** Why the editor did not read, change or save a definition file. Nothing was written when it is thrown. */
public final class DefinitionRefusal extends Exception {

    /** What kept the editor from going on. */
    public enum Reason {

        /** The file is not in the folder. */
        GONE,

        /** The file is not UTF-8 text, or too large to be a definition file. */
        NOT_TEXT,

        /** The file is not valid YAML; the detail is the message of the parser. */
        NOT_YAML,

        /** The file has a {@code config-version} above the one this build reads. */
        NEWER,

        /** The bytes of the file changed since they were read. */
        CHANGED,

        /** A key to set is written in a form the editor does not change; the detail is the key. */
        FORM,

        /** The change gives an error at a key it sets; the detail is the problem. */
        ERROR,

        /** The file could not be read or written; the detail is the cause. */
        FAILED
    }

    private final Reason reason;
    private final @Nullable String detail;

    /**
     * @param reason what kept the editor from going on
     * @param detail what the reason names, or {@code null}
     */
    public DefinitionRefusal(Reason reason, @Nullable String detail) {
        this(reason, detail, null);
    }

    /**
     * @param reason what kept the editor from going on
     * @param detail what the reason names, or {@code null}
     * @param cause the failure behind {@link Reason#FAILED}, or {@code null}
     */
    public DefinitionRefusal(Reason reason, @Nullable String detail, @Nullable Throwable cause) {
        super(reason + (detail == null ? "" : ": " + detail), cause, false, false);
        this.reason = Objects.requireNonNull(reason, "reason");
        this.detail = detail;
    }

    /** What kept the editor from going on. */
    public Reason reason() {
        return reason;
    }

    /** What the reason names, or {@code null}. */
    public @Nullable String detail() {
        return detail;
    }
}
