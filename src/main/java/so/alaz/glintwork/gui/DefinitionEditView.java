package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.editor.DefinitionChange;
import so.alaz.glintwork.editor.DefinitionKey;
import so.alaz.glintwork.editor.DefinitionText;
import so.alaz.glintwork.editor.DefinitionValues;

/**
 * What the editor of one enchantment file shows: the file as it was read, what it holds, and the draft of the
 * changes.
 *
 * @param text the file as the editor read it
 * @param opened what the file held for the keys the editor sets
 * @param tab the key whose ids the list shows, {@link DefinitionKey#GROUPS} or {@link DefinitionKey#CATEGORIES}
 * @param page the index of the page of the list, counting from 0
 * @param start the max-level shown while the draft leaves it as the file holds it, from 1 to 255
 * @param level the max-level of the draft, from 1 to 255, or {@code null} to leave it as the file holds it
 * @param groups the item groups of the draft, in the order they are written
 * @param categories the categories of the draft, in the order they are written
 */
public record DefinitionEditView(DefinitionText text, DefinitionValues opened, DefinitionKey tab, int page, int start,
                                 @Nullable Integer level, List<String> groups, List<String> categories) {

    /** The highest max-level a file may hold. */
    public static final int MAX = 255;

    /** Copies the lists without repeats and keeps both levels from 1 to {@link #MAX}. */
    public DefinitionEditView {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(opened, "opened");
        if (tab == DefinitionKey.MAX_LEVEL) {
            throw new IllegalArgumentException("max-level has no tab");
        }
        start = Math.clamp(start, 1, MAX);
        level = level == null ? null : Math.clamp(level, 1, MAX);
        groups = List.copyOf(new LinkedHashSet<>(groups));
        categories = List.copyOf(new LinkedHashSet<>(categories));
    }

    /** A view of no file, which the editor shows until it is opened with one. */
    public static DefinitionEditView none() {
        return of(new DefinitionText("", "", ""), new DefinitionValues("", "", null, List.of(), List.of(), Set.of()),
            1);
    }

    /**
     * The draft of a file as it was read: nothing changed, the list on the item groups.
     *
     * @param fallback the max-level shown when the file holds none from 1 to 255
     */
    public static DefinitionEditView of(DefinitionText text, DefinitionValues values, int fallback) {
        return new DefinitionEditView(text, values, DefinitionKey.GROUPS, 0,
            values.maxLevel() == null ? fallback : values.maxLevel(), null, values.groups(), values.categories());
    }

    /** The name of the file. */
    public String file() {
        return text.file();
    }

    /** The max-level the editor shows: that of the draft, or {@link #start} while the draft leaves it. */
    public int shownLevel() {
        return level == null ? start : level;
    }

    /** The same view on the page {@code index}. */
    public DefinitionEditView atPage(int index) {
        return new DefinitionEditView(text, opened, tab, index, start, level, groups, categories);
    }

    /** The same view with the list on the ids of {@code key}, on its first page. */
    public DefinitionEditView showing(DefinitionKey key) {
        return new DefinitionEditView(text, opened, key, 0, start, level, groups, categories);
    }

    /** The same view with the max-level of the draft moved by {@code by} from the one shown, kept from 1 to 255. */
    public DefinitionEditView moved(int by) {
        return new DefinitionEditView(text, opened, tab, page, start, shownLevel() + by, groups, categories);
    }

    /** The ids of {@code key} in the draft. */
    public List<String> chosen(DefinitionKey key) {
        return key == DefinitionKey.GROUPS ? groups : categories;
    }

    /** The same view with {@code id} added to the ids of {@code key}, or taken out when they hold it. */
    public DefinitionEditView toggled(DefinitionKey key, String id) {
        List<String> ids = new ArrayList<>(chosen(key));
        if (!ids.remove(id)) {
            ids.add(id);
        }
        return key == DefinitionKey.GROUPS
            ? new DefinitionEditView(text, opened, tab, page, start, level, ids, categories)
            : new DefinitionEditView(text, opened, tab, page, start, level, groups, ids);
    }

    /** Whether the draft sets a max-level the file does not hold. */
    public boolean levelChanged() {
        return level != null && !level.equals(opened.maxLevel());
    }

    /** Whether the draft holds other ids of {@code key} than the file: others, not the same ones in another order. */
    public boolean changed(DefinitionKey key) {
        return !Set.copyOf(chosen(key)).equals(Set.copyOf(opened.entries(key)));
    }

    /**
     * The change the draft makes: the keys it changes, each list of ids without those that are not in effect, or
     * {@code null} when it changes no key or leaves no item group in effect.
     *
     * @param knownGroups the item groups in effect
     * @param knownCategories the categories in effect
     */
    public @Nullable DefinitionChange change(Collection<String> knownGroups, Collection<String> knownCategories) {
        List<String> newGroups = changed(DefinitionKey.GROUPS) ? known(groups, knownGroups) : null;
        if (newGroups != null && newGroups.isEmpty()) {
            return null;
        }
        List<String> newCategories = changed(DefinitionKey.CATEGORIES) ? known(categories, knownCategories) : null;
        DefinitionChange change = new DefinitionChange(levelChanged() ? level : null, newGroups, newCategories);
        return change.empty() ? null : change;
    }

    private static List<String> known(List<String> ids, Collection<String> known) {
        return ids.stream().filter(known::contains).toList();
    }
}
