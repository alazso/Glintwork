package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.editor.DefinitionChance;
import so.alaz.glintwork.editor.DefinitionChange;
import so.alaz.glintwork.editor.DefinitionKey;
import so.alaz.glintwork.editor.DefinitionText;
import so.alaz.glintwork.editor.DefinitionValues;
import so.alaz.glintwork.editor.TriggerChance;

/**
 * What the editor of one enchantment file shows: the file as it was read, what it holds, and the draft of the
 * changes.
 *
 * @param text the file as the editor read it
 * @param opened what the file held for the keys the editor sets
 * @param tab what the list shows: the ids of {@link DefinitionKey#GROUPS} or {@link DefinitionKey#CATEGORIES}, or
 *     the chance of each trigger entry for {@link DefinitionKey#CHANCE}
 * @param page the index of the page of the list, counting from 0
 * @param start the max-level shown while the draft leaves it as the file holds it, from 1 to 255
 * @param level the max-level of the draft, from 1 to 255, or {@code null} to leave it as the file holds it
 * @param groups the item groups of the draft, in the order they are written
 * @param categories the categories of the draft, in the order they are written
 * @param chances the chance of the draft for each trigger entry it changes, by the index of the entry
 */
public record DefinitionEditView(DefinitionText text, DefinitionValues opened, DefinitionKey tab, int page, int start,
                                 @Nullable Integer level, List<String> groups, List<String> categories,
                                 SortedMap<Integer, DefinitionChance> chances) {

    /** The highest max-level a file may hold. */
    public static final int MAX = 255;

    /** Copies the lists without repeats and the chances, and keeps both levels from 1 to {@link #MAX}. */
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
        chances = Collections.unmodifiableSortedMap(new TreeMap<>(chances));
    }

    /** A view of no file, which the editor shows until it is opened with one. */
    public static DefinitionEditView none() {
        return of(new DefinitionText("", "", ""), new DefinitionValues("", "", null, List.of(), List.of(), Set.of(),
            List.of()), 1);
    }

    /**
     * The draft of a file as it was read: nothing changed, the list on the item groups.
     *
     * @param fallback the max-level shown when the file holds none from 1 to 255
     */
    public static DefinitionEditView of(DefinitionText text, DefinitionValues values, int fallback) {
        return new DefinitionEditView(text, values, DefinitionKey.GROUPS, 0,
            values.maxLevel() == null ? fallback : values.maxLevel(), null, values.groups(), values.categories(),
            new TreeMap<>());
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
        return new DefinitionEditView(text, opened, tab, index, start, level, groups, categories, chances);
    }

    /** The same view with the list on {@code key}, on its first page. */
    public DefinitionEditView showing(DefinitionKey key) {
        return new DefinitionEditView(text, opened, key, 0, start, level, groups, categories, chances);
    }

    /** The same view with the max-level of the draft moved by {@code by} from the one shown, kept from 1 to 255. */
    public DefinitionEditView moved(int by) {
        return new DefinitionEditView(text, opened, tab, page, start, shownLevel() + by, groups, categories,
            chances);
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
            ? new DefinitionEditView(text, opened, tab, page, start, level, ids, categories, chances)
            : new DefinitionEditView(text, opened, tab, page, start, level, groups, ids, chances);
    }

    /**
     * The chance the editor shows for the trigger entry {@code index}, which the editor sets: that of the draft, or
     * the one the entry starts from.
     */
    public DefinitionChance chance(int index) {
        DefinitionChance draft = chances.get(index);
        return draft != null ? draft : opened.chances().get(index).shown();
    }

    /**
     * The same view with the base, or the per-level when {@code base} is false, of the chance of the trigger entry
     * {@code index} moved by {@code by}. A chance moved back to the one the entry starts from leaves the draft.
     */
    public DefinitionEditView chanceMoved(int index, boolean base, int by) {
        TriggerChance entry = opened.chances().get(index);
        if (entry.state() != TriggerChance.State.EDITABLE) {
            return this;
        }
        DefinitionChance moved = base ? chance(index).baseMoved(by) : chance(index).perLevelMoved(by);
        TreeMap<Integer, DefinitionChance> draft = new TreeMap<>(chances);
        if (moved.equals(entry.shown())) {
            draft.remove(index);
        } else {
            draft.put(index, moved);
        }
        return new DefinitionEditView(text, opened, tab, page, start, level, groups, categories, draft);
    }

    /** Whether the draft sets a max-level the file does not hold. */
    public boolean levelChanged() {
        return level != null && !level.equals(opened.maxLevel());
    }

    /**
     * Whether the draft holds other ids of {@code key} than the file, others and not the same ones in another order;
     * for {@link DefinitionKey#CHANCE}, whether it changes the chance of a trigger entry.
     */
    public boolean changed(DefinitionKey key) {
        if (key == DefinitionKey.CHANCE) {
            return !chances.isEmpty();
        }
        return !Set.copyOf(chosen(key)).equals(Set.copyOf(opened.entries(key)));
    }

    /**
     * The change the draft makes: the keys it changes, each list of ids without those that are not in effect, and
     * each chance it changes, or {@code null} when it changes nothing or leaves no item group in effect.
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
        DefinitionChange change = new DefinitionChange(levelChanged() ? level : null, newGroups, newCategories,
            chances);
        return change.empty() ? null : change;
    }

    private static List<String> known(List<String> ids, Collection<String> known) {
        return ids.stream().filter(known::contains).toList();
    }
}
