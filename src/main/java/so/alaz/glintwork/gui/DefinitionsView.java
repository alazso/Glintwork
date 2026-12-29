package so.alaz.glintwork.gui;

import java.util.Locale;
import java.util.Objects;
import so.alaz.glintwork.definition.DefinitionFile;

/**
 * What the browser of the enchantment files shows.
 *
 * @param filter which files the list shows
 * @param page the index of the page of the list, counting from 0
 */
public record DefinitionsView(Filter filter, int page) {

    /** Which files the list shows. */
    public enum Filter {
        /** Every file, and the definitions whose file is gone. */
        ALL,
        /** The files with an error or a warning. */
        PROBLEMS,
        /** The files that say {@code enabled: false}. */
        SWITCHED_OFF;

        /** Whether the list shows {@code file}. */
        public boolean shows(DefinitionFile file) {
            return switch (this) {
                case ALL -> true;
                case PROBLEMS -> file.troubled();
                case SWITCHED_OFF -> file.state() == DefinitionFile.State.SWITCHED_OFF;
            };
        }

        /** The filter a click on the filter button picks next. */
        public Filter next() {
            Filter[] all = values();
            return all[(ordinal() + 1) % all.length];
        }

        /** The id of the filter in the keys of the language file, such as {@code switched-off}. */
        public String id() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    /** Checks that a filter is present. */
    public DefinitionsView {
        Objects.requireNonNull(filter, "filter");
    }

    /** Every file, on the first page. */
    public static DefinitionsView all() {
        return new DefinitionsView(Filter.ALL, 0);
    }

    /** The same view on the page {@code index}. */
    public DefinitionsView atPage(int index) {
        return new DefinitionsView(filter, index);
    }

    /** The next filter, on the first page. */
    public DefinitionsView filtered() {
        return new DefinitionsView(filter.next(), 0);
    }
}
