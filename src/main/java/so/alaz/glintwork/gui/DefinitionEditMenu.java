package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.editor.DefinitionChance;
import so.alaz.glintwork.editor.DefinitionChange;
import so.alaz.glintwork.editor.DefinitionEdits;
import so.alaz.glintwork.editor.DefinitionKey;
import so.alaz.glintwork.editor.DefinitionRefusal;
import so.alaz.glintwork.editor.DefinitionText;
import so.alaz.glintwork.editor.DefinitionValues;
import so.alaz.glintwork.editor.TriggerChance;
import so.alaz.glintwork.info.InfoText;
import so.alaz.taffy.gui.Cue;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.gui.Pager;
import so.alaz.taffy.gui.PagerLayout;
import so.alaz.taffy.gui.Route;
import so.alaz.taffy.platform.EntityThread;
import so.alaz.taffy.platform.Messages;

/**
 * The editor of one enchantment file, for admins: sets its max-level, its item groups, its categories and the chance of
 * each of its trigger entries, and saves them into the file through {@link DefinitionEdits}, which keeps every other
 * byte of the file. The list offers the item groups and the categories in effect; an id the file names that is not in
 * effect is listed on its tab and left out of a save of that key. The chance tab lists the base and the per-level of
 * each chance the editor sets, and each other entry as display only. A save puts the file in effect with the reload of
 * {@code /glintwork reload} when the viewer may run it. Works while Glintwork stands by.
 *
 * <p>Taffy runs {@link #title}, {@link #render} and every click handler on the viewer's entity thread. The file is
 * read and written on the executor given; the edit is checked on the viewer's entity thread.
 */
public final class DefinitionEditMenu implements Menu<DefinitionEditView> {

    /** The permission to edit the enchantment files, besides {@link DefinitionsMenu#PERMISSION}. */
    public static final String PERMISSION = "glintwork.admin.definitions.edit";
    /** The permission to run {@code /glintwork reload}, which a save then runs. */
    public static final String RELOAD = "glintwork.admin.reload";
    /** The start of the key of every chat line of the editor. */
    public static final String CHAT = "definition-edit.";
    /** How many levels the lore of a chance shows the percent of before it skips to the max level shown. */
    public static final int LEVELS_SHOWN = 10;

    private final MenuKind kind = DefinitionEditKind.kind();
    private final Menus menus;
    private final Parts parts;

    /**
     * What the editor reads and runs besides the menus.
     *
     * @param edits reads, changes and writes the files of the {@code enchantments} folder
     * @param files runs the reads and the writes of the files, off the server threads
     * @param entity runs the steps that follow a read or a write on the viewer's entity thread
     * @param groups the item groups in effect, which the list offers in their order
     * @param categories the categories in effect, which the list offers in their order and colors
     * @param groupsOnDisk the ids of the item groups a reload would put in effect
     * @param categoriesOnDisk the ids of the categories a reload would put in effect
     * @param text names the item groups and the categories
     * @param messages renders the chat lines
     * @param reload runs {@code /glintwork reload} for a viewer and tells the viewer what it answers, on the
     *     viewer's entity thread
     * @param logger is told of each save, and of a file that could not be read or written
     */
    public record Parts(Supplier<DefinitionEdits> edits, Executor files, EntityThread entity,
                        Supplier<ItemGroups> groups, Supplier<Categories> categories,
                        Supplier<Set<String>> groupsOnDisk, Supplier<Set<String>> categoriesOnDisk, InfoText text,
                        Messages messages, Consumer<Player> reload, Logger logger) {

        /** Checks that every part is present. */
        public Parts {
            Objects.requireNonNull(edits, "edits");
            Objects.requireNonNull(files, "files");
            Objects.requireNonNull(entity, "entity");
            Objects.requireNonNull(groups, "groups");
            Objects.requireNonNull(categories, "categories");
            Objects.requireNonNull(groupsOnDisk, "groupsOnDisk");
            Objects.requireNonNull(categoriesOnDisk, "categoriesOnDisk");
            Objects.requireNonNull(text, "text");
            Objects.requireNonNull(messages, "messages");
            Objects.requireNonNull(reload, "reload");
            Objects.requireNonNull(logger, "logger");
        }
    }

    /**
     * @param menus opens the editor and the page of the file after a save
     * @param parts what the editor reads and runs
     */
    public DefinitionEditMenu(Menus menus, Parts parts) {
        this.menus = Objects.requireNonNull(menus, "menus");
        this.parts = Objects.requireNonNull(parts, "parts");
    }

    /**
     * The layout of the menu: six rows of gray glass, the file on top, the max-level and the three tabs under it, the
     * list in the three rows over the footer, and the footer with the save button in the last row. Needs a running
     * server.
     */
    public static MenuLayout layout() {
        List<Material> materials = List.of(Material.WRITABLE_BOOK, Material.EXPERIENCE_BOTTLE, Material.ITEM_FRAME,
            Material.NAME_TAG, Material.RABBIT_FOOT, Material.ARROW, Material.ARROW, Material.LIME_CONCRETE,
            Material.ARROW, Material.BARRIER);
        MenuLayout layout = MenuLayout.of(DefinitionEditKind.MENU, DefinitionEditKind.ROWS)
            .filler(Material.GRAY_STAINED_GLASS_PANE).pager(PagerLayout.of(DefinitionEditKind.LIST)
                .emptySlot(DefinitionEditKind.EMPTY_SLOT).emptyMaterial(Material.GRAY_DYE));
        for (int index = 0; index < DefinitionEditKind.BUTTONS.size(); index++) {
            String action = DefinitionEditKind.BUTTONS.get(index);
            layout = layout.item(ItemLayout.of(action, List.of(DefinitionEditKind.SLOTS.get(index)),
                materials.get(index)).action(action));
        }
        return layout;
    }

    /** Whether {@code player} may edit the enchantment files. */
    public static boolean allowed(Player player) {
        return player.hasPermission(DefinitionsMenu.PERMISSION) && player.hasPermission(PERMISSION);
    }

    /**
     * Reads {@code file} off the server threads and opens the editor on it, with {@code from} to go back to; tells
     * the viewer why when the file cannot be edited, also when {@code from} closed in the meantime. Call it from a
     * click handler of {@code from}.
     *
     * @param fallback the max-level the editor starts from when the file holds none from 1 to 255
     */
    public <S> void open(MenuSession<S> from, Player viewer, String file, int fallback) {
        if (!allowed(viewer) || !DefinitionEdits.editable(file)) {
            return;
        }
        DefinitionEdits editor = parts.edits().get();
        CompletableFuture<Optional<DefinitionEditView>> opened = CompletableFuture.supplyAsync(() -> {
            try {
                DefinitionText content = editor.read(file);
                return new Read(content, editor.values(content), null);
            } catch (DefinitionRefusal refusal) {
                return new Read(null, null, refusal);
            }
        }, parts.files()).thenCompose(read -> parts.entity().call(viewer.getUniqueId(), player -> {
            if (read.refusal() != null) {
                refuse(player, file, read.refusal());
                return Optional.empty();
            }
            return Optional.of(DefinitionEditView.of(read.text(), editor.chanceless(read.text(), read.values()),
                fallback));
        }));
        menus.load(from, opened, (session, view) -> view.filter(shown -> allowed(viewer)).ifPresent(shown ->
            menus.openLater(viewer, new Route(DefinitionEditKind.MENU, shown, session.route()))));
    }

    private record Read(@Nullable DefinitionText text, @Nullable DefinitionValues values,
                        @Nullable DefinitionRefusal refusal) {
    }

    @Override
    public MenuKind kind() {
        return kind;
    }

    @Override
    public Class<? super DefinitionEditView> stateType() {
        return DefinitionEditView.class;
    }

    /** No file: the editor is opened from the page of a file with the file read. */
    @Override
    public DefinitionEditView initial(Player viewer) {
        return DefinitionEditView.none();
    }

    /** {@code gui.definition-edit.title} with the name of the file. */
    @Override
    public Component title(Frame<DefinitionEditView> frame) {
        return frame.text().label(frame.locale(), DefinitionEditKind.TITLE,
            Placeholder.unparsed("file", frame.state().file()));
    }

    /** Draws the file, the max-level, the three tabs, the list of the tab shown, the save button and the footer. */
    @Override
    public void render(Frame<DefinitionEditView> frame) {
        DefinitionEditView view = frame.state();
        Locale locale = frame.locale();
        MenuSession<DefinitionEditView> session = frame.session();
        Set<String> knownGroups = parts.groups().get().ids();
        Set<String> knownCategories = parts.categories().get().ids();
        frame.action(DefinitionEditKind.FILE, Frame.Spec.display().with(Placeholder.unparsed("file", view.file())));
        maxLevel(frame, view, session);
        tab(frame, view, session, DefinitionKey.GROUPS, knownGroups);
        tab(frame, view, session, DefinitionKey.CATEGORIES, knownCategories);
        chanceTab(frame, view, session);
        save(frame, view, session, knownGroups, knownCategories);
        if (view.tab() == DefinitionKey.CHANCE) {
            chances(frame, view, session);
            return;
        }
        List<String> listed = List.copyOf(view.tab() == DefinitionKey.GROUPS ? knownGroups : knownCategories);
        DefinitionKey tab = view.tab();
        boolean fixed = view.opened().fixed().contains(tab);
        Pager.Page page = frame.list(listed.size(), view.page(), position -> {
            String id = listed.get(position);
            boolean chosen = view.chosen(view.tab()).contains(id);
            Icon icon = new Icon.Button(chosen ? Material.LIME_DYE : Material.GRAY_DYE, 1, name(locale, view.tab(), id),
                frame.text().lines(locale, fixed ? DefinitionEditKind.SHOWN_ONLY
                    : chosen ? DefinitionEditKind.CHOSEN : DefinitionEditKind.UNCHOSEN), chosen);
            String key = tab.key() + ":" + id + ":" + fixed;
            if (fixed) {
                return Frame.Entry.display(icon).key(key);
            }
            return Frame.Entry.click(icon, click -> {
                if (allowed(click.player()) && session.state().tab() == tab) {
                    session.state(session.state().toggled(tab, id));
                    menus.rerenderLater(session);
                }
            }).exclusively().key(key);
        });
        if (listed.isEmpty()) {
            frame.empty();
        }
        frame.footer(page, index -> session.state().atPage(index), null);
    }

    private void maxLevel(Frame<DefinitionEditView> frame, DefinitionEditView view,
                          MenuSession<DefinitionEditView> session) {
        Integer inFile = view.opened().maxLevel();
        TagResolver[] tags = {Placeholder.unparsed("level", Integer.toString(view.shownLevel())),
            Placeholder.unparsed("file-level", inFile == null ? "-" : inFile.toString())};
        if (view.opened().fixed().contains(DefinitionKey.MAX_LEVEL)) {
            frame.action(DefinitionEditKind.MAX_LEVEL, Frame.Spec.display().with(tags)
                .lore(frame.text().lines(frame.locale(), DefinitionEditKind.FIXED)));
            return;
        }
        frame.action(DefinitionEditKind.MAX_LEVEL, Frame.Spec.click(click -> {
            if (allowed(click.player())) {
                session.state(session.state().moved(step(click.type())));
                menus.rerenderLater(session);
            }
        }).clicks(Set.of(ClickType.LEFT, ClickType.SHIFT_LEFT, ClickType.RIGHT, ClickType.SHIFT_RIGHT))
            .exclusively().glint(view.levelChanged()).with(tags));
    }

    /** How far a click of {@code type} moves a number: 1, or 10 with shift, up on a left click, down on a right. */
    private static int step(ClickType type) {
        return switch (type) {
            case LEFT -> 1;
            case SHIFT_LEFT -> 10;
            case RIGHT -> -1;
            case SHIFT_RIGHT -> -10;
            default -> 0;
        };
    }

    private void chanceTab(Frame<DefinitionEditView> frame, DefinitionEditView view,
                           MenuSession<DefinitionEditView> session) {
        frame.action(DefinitionEditKind.CHANCE, Frame.Spec.click(click -> {
            if (allowed(click.player())) {
                session.state(session.state().showing(DefinitionKey.CHANCE));
                menus.rerenderLater(session);
            }
        }).exclusively().glint(view.tab() == DefinitionKey.CHANCE)
            .with(Placeholder.unparsed("count", Integer.toString(view.opened().chances().size()))));
    }

    /** One row of the chance tab: the base or the per-level of a chance the editor sets, or another entry. */
    private record Row(TriggerChance entry, @Nullable Boolean base) {
    }

    /** Draws the chance tab: two rows for each chance the editor sets, one for each other trigger entry. */
    private void chances(Frame<DefinitionEditView> frame, DefinitionEditView view,
                         MenuSession<DefinitionEditView> session) {
        Locale locale = frame.locale();
        List<TriggerChance> entries = view.opened().chances();
        List<Row> rows = new ArrayList<>();
        for (TriggerChance entry : entries) {
            if (entry.state() == TriggerChance.State.EDITABLE) {
                rows.add(new Row(entry, true));
                rows.add(new Row(entry, false));
            } else {
                rows.add(new Row(entry, null));
            }
        }
        Pager.Page page;
        if (rows.isEmpty()) {
            Icon empty = new Icon.Button(Material.GRAY_DYE, 1,
                frame.text().label(locale, DefinitionEditKind.CHANCE_EMPTY + ".name"),
                frame.text().lines(locale, DefinitionEditKind.CHANCE_EMPTY + ".lore"), false);
            page = frame.list(1, 0, position -> Frame.Entry.display(empty).key("chance:none"));
        } else {
            page = frame.list(rows.size(), view.page(), position -> row(frame, view, session, rows.get(position),
                entries.size()));
        }
        frame.footer(page, index -> session.state().atPage(index), null);
    }

    private Frame.Entry row(Frame<DefinitionEditView> frame, DefinitionEditView view,
                            MenuSession<DefinitionEditView> session, Row row, int count) {
        Locale locale = frame.locale();
        TriggerChance entry = row.entry();
        int index = entry.index();
        Component trigger = triggerName(frame, entry, count);
        Boolean base = row.base();
        if (base == null) {
            boolean none = entry.state() == TriggerChance.State.NONE;
            String text = none ? DefinitionEditKind.CHANCE_NONE : DefinitionEditKind.CHANCE_FIXED;
            List<Component> lore = new ArrayList<>(frame.text().lines(locale, text + ".lore"));
            effects(frame, entry, lore);
            return Frame.Entry.display(new Icon.Button(none ? Material.LIGHT_GRAY_DYE : Material.PAPER, 1,
                frame.text().label(locale, text + ".name", Placeholder.component("trigger", trigger)), lore, false))
                .key("chance:" + index + ":" + entry.state());
        }
        DefinitionChance shown = view.chance(index);
        DefinitionChance start = entry.shown();
        TagResolver[] tags = {Placeholder.component("trigger", trigger),
            Placeholder.unparsed("base", DefinitionChance.number(shown.base())),
            Placeholder.unparsed("per-level", (shown.perLevel() > 0 ? "+" : "")
                + DefinitionChance.number(shown.perLevel())),
            Placeholder.component("file", entry.chance() == null
                ? frame.text().label(locale, DefinitionEditKind.CHANCE_VALUE + ".none")
                : words(frame, entry.chance())),
            Placeholder.component("levels", levels(frame, shown, view.shownLevel()))};
        String text = base ? DefinitionEditKind.CHANCE_BASE : DefinitionEditKind.CHANCE_PER_LEVEL;
        List<Component> lore = new ArrayList<>(frame.text().lines(locale, text + ".lore", tags));
        if (shown.max() != null) {
            lore.add(frame.text().line(locale, DefinitionEditKind.CHANCE_MAX,
                Placeholder.unparsed("max", DefinitionChance.number(shown.max()))));
        }
        effects(frame, entry, lore);
        lore.addAll(frame.text().lines(locale, DefinitionEditKind.CHANCE_CLICKS));
        boolean moved = base ? shown.base() != start.base() : shown.perLevel() != start.perLevel();
        Icon icon = new Icon.Button(base ? Material.RABBIT_FOOT : Material.GLOWSTONE_DUST, 1,
            frame.text().label(locale, text + ".name", tags), lore, moved);
        return Frame.Entry.click(icon, click -> {
            int by = step(click.type());
            if (allowed(click.player()) && session.state().tab() == DefinitionKey.CHANCE && by != 0) {
                session.state(session.state().chanceMoved(index, base, by));
                menus.rerenderLater(session);
            }
        }).exclusively().key("chance:" + index + ":" + (base ? "base" : "per-level"));
    }

    private static void effects(Frame<DefinitionEditView> frame, TriggerChance entry, List<Component> lore) {
        if (!entry.effects().isEmpty()) {
            lore.add(frame.text().line(frame.locale(), DefinitionEditKind.CHANCE_EFFECTS,
                Placeholder.unparsed("effects", String.join(", ", entry.effects()))));
        }
    }

    /** The name of {@code entry}: its trigger, with its number when the file has more than one entry. */
    private Component triggerName(Frame<DefinitionEditView> frame, TriggerChance entry, int count) {
        TagResolver number = Placeholder.unparsed("number", Integer.toString(entry.index() + 1));
        if (entry.trigger() == null) {
            return frame.text().label(frame.locale(), DefinitionEditKind.NO_TRIGGER, number);
        }
        Component trigger = parts.text().trigger(frame.locale(), entry.trigger());
        return count > 1 ? frame.text().label(frame.locale(), DefinitionEditKind.TRIGGER, number,
            Placeholder.component("trigger", trigger)) : trigger;
    }

    /** {@code chance} in words: its base, what each level adds or takes, and the max the file sets. */
    private static Component words(Frame<DefinitionEditView> frame, DefinitionChance chance) {
        String form = chance.perLevel() > 0 ? "more" : chance.perLevel() < 0 ? "less" : "flat";
        Component value = frame.text().label(frame.locale(), DefinitionEditKind.CHANCE_VALUE + "." + form,
            Placeholder.unparsed("base", DefinitionChance.number(chance.base())),
            Placeholder.unparsed("per-level", DefinitionChance.number(Math.abs(chance.perLevel()))));
        if (chance.max() == null) {
            return value;
        }
        return frame.text().label(frame.locale(), DefinitionEditKind.CHANCE_VALUE + ".max",
            Placeholder.component("value", value), Placeholder.unparsed("max", DefinitionChance.number(chance.max())));
    }

    /**
     * The percent of {@code chance} at each level up to {@code shownLevel}: all of them when they are at most one more
     * than {@link #LEVELS_SHOWN}, else the first {@link #LEVELS_SHOWN} and the one at {@code shownLevel}.
     */
    private static Component levels(Frame<DefinitionEditView> frame, DefinitionChance chance, int shownLevel) {
        int listed = shownLevel <= LEVELS_SHOWN + 1 ? shownLevel : LEVELS_SHOWN;
        List<Double> percents = IntStream.rangeClosed(1, listed).mapToObj(chance::at).toList();
        Component levels = Component.text(InfoText.percents(percents));
        if (listed == shownLevel) {
            return levels;
        }
        return levels.append(Component.text(", ..., ")).append(frame.text().label(frame.locale(),
            DefinitionEditKind.CHANCE_LAST, Placeholder.unparsed("level", Integer.toString(shownLevel)),
            Placeholder.unparsed("percent", InfoText.percents(List.of(chance.at(shownLevel))))));
    }

    private void tab(Frame<DefinitionEditView> frame, DefinitionEditView view, MenuSession<DefinitionEditView> session,
                     DefinitionKey key, Set<String> known) {
        List<Component> lore = new ArrayList<>();
        List<String> unknown = view.opened().entries(key).stream().filter(id -> !known.contains(id)).toList();
        if (!unknown.isEmpty()) {
            lore.addAll(frame.text().lines(frame.locale(), DefinitionEditKind.UNKNOWN,
                Placeholder.unparsed("ids", String.join(", ", unknown))));
        }
        if (view.opened().fixed().contains(key)) {
            lore.addAll(frame.text().lines(frame.locale(), DefinitionEditKind.FIXED));
        }
        long chosen = view.chosen(key).stream().filter(known::contains).count();
        frame.action(DefinitionEditKind.tab(key), Frame.Spec.click(click -> {
            if (allowed(click.player())) {
                session.state(session.state().showing(key));
                menus.rerenderLater(session);
            }
        }).exclusively().glint(view.tab() == key).lore(lore)
            .with(Placeholder.unparsed("count", Long.toString(chosen))));
    }

    private void save(Frame<DefinitionEditView> frame, DefinitionEditView view, MenuSession<DefinitionEditView> session,
                      Set<String> knownGroups, Set<String> knownCategories) {
        Locale locale = frame.locale();
        DefinitionChange change = view.change(knownGroups, knownCategories);
        List<Component> lore = new ArrayList<>();
        if (change == null) {
            boolean noGroup = view.changed(DefinitionKey.GROUPS)
                && view.groups().stream().noneMatch(knownGroups::contains);
            lore.addAll(frame.text().lines(locale, noGroup ? DefinitionEditKind.NO_GROUP
                : DefinitionEditKind.NO_CHANGE));
            frame.action(DefinitionEditKind.SAVE, Frame.Spec.display().lore(lore)
                .icon(new Icon.Button(Material.GRAY_CONCRETE, 1,
                    frame.text().label(locale, DefinitionEditKind.TEXT + ".save.name"), lore, false)));
            return;
        }
        if (change.maxLevel() != null) {
            lore.add(changeLine(frame, DefinitionKey.MAX_LEVEL, change.maxLevel().toString()));
        }
        if (change.groups() != null) {
            lore.add(changeLine(frame, DefinitionKey.GROUPS, String.join(", ", change.groups())));
        }
        if (change.categories() != null) {
            lore.add(changeLine(frame, DefinitionKey.CATEGORIES, change.categories().isEmpty() ? "[]"
                : String.join(", ", change.categories())));
        }
        for (Map.Entry<Integer, DefinitionChance> chance : change.chances().entrySet()) {
            TriggerChance entry = view.opened().chances().get(chance.getKey());
            lore.add(frame.text().line(locale, DefinitionEditKind.SAVE_CHANCE,
                Placeholder.component("trigger", triggerName(frame, entry, view.opened().chances().size())),
                Placeholder.component("value", words(frame, chance.getValue()))));
        }
        if (!change.chances().isEmpty()) {
            lore.addAll(frame.text().lines(locale, DefinitionEditKind.SAVE_COMMENTS));
        }
        lore.addAll(frame.text().lines(locale, DefinitionEditKind.SAVES, Placeholder.unparsed("file", view.file())));
        frame.action(DefinitionEditKind.SAVE, Frame.Spec.click(click -> saveClicked(click.player(), session))
            .exclusively().lore(lore));
    }

    private Component changeLine(Frame<DefinitionEditView> frame, DefinitionKey key, String value) {
        return frame.text().line(frame.locale(), DefinitionEditKind.CHANGE, Placeholder.unparsed("key", key.key()),
            Placeholder.unparsed("value", value));
    }

    private void saveClicked(Player viewer, MenuSession<DefinitionEditView> session) {
        if (!allowed(viewer)) {
            return;
        }
        DefinitionEditView view = session.state();
        DefinitionChange change = view.change(parts.groups().get().ids(), parts.categories().get().ids());
        if (change == null) {
            return;
        }
        List<String> pending = pending(view, change);
        if (!pending.isEmpty()) {
            viewer.sendMessage(parts.messages().render(viewer.locale(), CHAT + "reload-first",
                Placeholder.unparsed("file", view.file()), Placeholder.unparsed("ids", String.join(", ", pending))));
            menus.play(viewer, Cue.FAIL);
            return;
        }
        DefinitionEdits editor = parts.edits().get();
        String edited;
        try {
            edited = editor.edit(view.text(), change);
        } catch (DefinitionRefusal refusal) {
            refuse(viewer, view.file(), refusal);
            return;
        }
        String name = viewer.getName();
        CompletableFuture<Boolean> saved = CompletableFuture.supplyAsync(() -> {
            try {
                editor.write(view.text(), edited);
                parts.logger().info(name + " saved enchantments/" + view.file() + " in the editor.");
                return Optional.<DefinitionRefusal>empty();
            } catch (DefinitionRefusal refusal) {
                return Optional.of(refusal);
            }
        }, parts.files()).thenCompose(refusal -> parts.entity().call(viewer.getUniqueId(), player -> {
            if (refusal.isPresent()) {
                refuse(player, view.file(), refusal.get());
                return refusal.get().reason() == DefinitionRefusal.Reason.CHANGED
                    || refusal.get().reason() == DefinitionRefusal.Reason.GONE;
            }
            tell(player, "saved", view.file(), null, null);
            menus.play(player, Cue.SUCCESS);
            if (player.hasPermission(RELOAD)) {
                parts.reload().accept(player);
            } else {
                tell(player, "reload-hint", view.file(), null, null);
            }
            return true;
        }));
        menus.load(session, saved, (done, leave) -> {
            Route back = done.route().back();
            if (leave && back != null) {
                menus.openLater(viewer, back);
            }
        });
    }

    /**
     * The ids that {@code change} leaves out because they are not in effect, though a reload would put them in
     * effect.
     */
    private List<String> pending(DefinitionEditView view, DefinitionChange change) {
        List<String> pending = new ArrayList<>();
        if (change.groups() != null) {
            Set<String> onDisk = parts.groupsOnDisk().get();
            view.groups().stream().filter(id -> !change.groups().contains(id) && onDisk.contains(id))
                .forEach(pending::add);
        }
        if (change.categories() != null) {
            Set<String> onDisk = parts.categoriesOnDisk().get();
            view.categories().stream().filter(id -> !change.categories().contains(id) && onDisk.contains(id))
                .forEach(pending::add);
        }
        return pending;
    }

    private void refuse(Player viewer, String file, DefinitionRefusal refusal) {
        if (refusal.reason() == DefinitionRefusal.Reason.FAILED) {
            parts.logger().log(Level.WARNING, "The editor could not read or write enchantments/" + file + ": "
                + refusal.getCause(), refusal.getCause());
        }
        String key = refusal.reason().name().toLowerCase(Locale.ROOT).replace('_', '-');
        String detail = refusal.detail();
        tell(viewer, "refused." + key, file, refusal.reason() == DefinitionRefusal.Reason.FORM ? detail : null,
            refusal.reason() == DefinitionRefusal.Reason.FORM ? null : detail);
        menus.play(viewer, Cue.FAIL);
    }

    private void tell(Player viewer, String key, String file, @Nullable String definitionKey,
                      @Nullable String detail) {
        viewer.sendMessage(parts.messages().render(viewer.locale(), CHAT + key, Placeholder.unparsed("file", file),
            Placeholder.unparsed("key", definitionKey == null ? "" : definitionKey),
            Placeholder.unparsed("detail", detail == null ? "" : detail)));
    }

    private Component name(Locale locale, DefinitionKey key, String id) {
        if (key == DefinitionKey.GROUPS) {
            return parts.text().group(locale, id);
        }
        Category category = parts.categories().get().find(id).orElse(null);
        return category == null ? Component.text(id) : parts.text().category(locale, category);
    }

    /** The chat keys the editor sends. */
    public static List<String> texts() {
        List<String> keys = new ArrayList<>(List.of(CHAT + "saved", CHAT + "reload-hint", CHAT + "reload-first"));
        for (DefinitionRefusal.Reason reason : DefinitionRefusal.Reason.values()) {
            keys.add(CHAT + "refused." + reason.name().toLowerCase(Locale.ROOT).replace('_', '-'));
        }
        return List.copyOf(keys);
    }
}
