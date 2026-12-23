package so.alaz.glintwork.ce;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.MaterialSource;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries an edited {@code Block-List} of the {@code BlockList.yml} of CrazyEnchantments, the blocks Blast breaks,
 * over to the block group {@code blast_blocks} of {@code groups.yml}, which then holds exactly the blocks of the
 * list. A name that is no block of the server is left out. Nothing is changed unless
 * {@code enchantments/blast.yml} breaks that group and no other, and no other group is written.
 */
final class CeBlockImport {

    /** The block group the list is written to. */
    static final String GROUP = "blast_blocks";

    private static final String FILE = "groups.yml";
    private static final String LIST = "Block-List";
    private static final String SOURCE = "BlockList.yml of CrazyEnchantments: ";
    private static final String KEY = ItemGroups.BLOCK_GROUPS + "." + GROUP;
    /** The start of the warning that names the block groups that include {@link #GROUP}. */
    static final String FOLLOWING = "These block groups include " + GROUP + " and follow the change: ";

    private static final String OFF = "To switch Blast off, set enabled: false in enchantments/blast.yml.";

    /**
     * The names of the default {@code BlockList.yml} of CrazyEnchantments 2.9.0 that name no block, in lower case,
     * with the block each stands for.
     */
    private static final Map<String, String> TYPOS = typos();

    private final CeSettingsDefaults defaults;
    private final MaterialSource source;

    /**
     * @param defaults the default values of CrazyEnchantments
     * @param source the item and block types of the server
     */
    CeBlockImport(CeSettingsDefaults defaults, MaterialSource source) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
        this.source = Objects.requireNonNull(source, "source");
    }

    private static Map<String, String> typos() {
        Map<String, String> typos = new LinkedHashMap<>();
        typos.put("stone_brick", "stone_bricks");
        typos.put("brow_terracotta", "brown_terracotta");
        typos.put("nether_brick", "nether_bricks");
        return typos;
    }

    /**
     * Imports the parsed {@code BlockList.yml} {@code list}.
     *
     * @param groups the {@code groups.yml} of Glintwork
     * @param blast {@code enchantments/blast.yml} of Glintwork, which is only read
     * @param report receives one read, one imported line when the group is replaced, and a skipped line or a
     *     warning for what is not carried over
     * @throws IOException when a file of Glintwork cannot be read or written
     */
    void run(YamlConfiguration list, ImportFile groups, ImportFile blast, ImportReport.Builder report)
        throws IOException {
        report.read(1);
        if (!list.isList(LIST)) {
            report.skipped(SOURCE + LIST + " is not a list, so Blast broke no block. It is not imported. " + OFF);
            return;
        }
        List<String> listed = list.getStringList(LIST);
        if (!defaults.edited(CeKeys.rule(CeKeys.BLOCKS, LIST).orElseThrow(), CeKeys.BLOCKS, LIST, listed)) {
            return;
        }
        Set<String> valid = valid(listed, report);
        if (valid.isEmpty()) {
            report.skipped(SOURCE + LIST + " holds no block of this server, so it is not imported. A block group of"
                + " Glintwork needs a block. " + OFF);
            return;
        }
        if (!breaksGroupAlone(blast)) {
            report.skipped("enchantments/blast.yml does not break the block group " + GROUP + " alone, so the block"
                + " list is not imported. Set the blocks of the group it breaks in " + FILE + " by hand.");
            return;
        }
        String broken = FILE + " has errors, so the block list is not imported. Fix it, then import again.";
        String before;
        try {
            before = groups.read();
        } catch (CharacterCodingException failure) {
            report.skipped(broken);
            return;
        }
        if (before == null) {
            report.skipped(FILE + " does not exist, so the block list is not imported.");
            return;
        }
        ItemGroups loaded = load(before);
        if (loaded == null) {
            report.skipped(broken);
            return;
        }
        if (loaded.blocks(GROUP).equals(valid)) {
            return;
        }
        Optional<String> after = GroupsEdit.replaceBlocks(before, GROUP, List.copyOf(valid));
        ItemGroups check = after.map(this::load).orElse(null);
        if (check == null || !check.blocks(GROUP).equals(valid) || !sameItems(loaded, check)
            || !others(before).equals(others(after.get()))) {
            report.skipped(FILE + ": " + KEY + " could not be replaced, because the file writes the group in a form"
                + " the import does not change. Set its materials to the blocks of " + LIST + " by hand.");
            return;
        }
        if (!groups.write(before, after.get())) {
            report.skipped(FILE + " changed while the import ran, so nothing was written to it. Import again.");
            return;
        }
        report.imported(FILE + ": " + KEY + " is now the " + valid.size() + (valid.size() == 1 ? " block" : " blocks")
            + " of " + LIST);
        List<String> following = check.blockIds().stream()
            .filter(id -> !id.equals(GROUP) && !check.blocks(id).equals(loaded.blocks(id))).toList();
        if (!following.isEmpty()) {
            report.warning(FOLLOWING + String.join(", ", following) + ".");
        }
    }

    /**
     * The blocks of the server that {@code listed} names, in its order, each once. A name is the part of an entry
     * before the first {@code :} or {@code #}, read without regard to letter case.
     *
     * @param report receives a skipped line for each other name, one for the entries without a name, and one warning
     *     for the names of {@link #TYPOS}
     */
    private Set<String> valid(List<String> listed, ImportReport.Builder report) {
        Set<String> valid = new LinkedHashSet<>();
        Set<String> seen = new LinkedHashSet<>();
        List<String> typos = new ArrayList<>();
        List<String> meant = new ArrayList<>();
        for (String entry : listed) {
            String name = entry.strip();
            String id = name.split("[:#]", 2)[0].strip().toLowerCase(Locale.ROOT).replace(' ', '_');
            if (!seen.add(id)) {
                continue;
            }
            if (id.isEmpty()) {
                report.skipped(SOURCE + "an entry of " + LIST + " names no block. CrazyEnchantments reads it as"
                    + " stone. It is left out.");
            } else if (this.source.blocks().contains(id)) {
                valid.add(id);
            } else if (TYPOS.containsKey(id)) {
                typos.add(name);
                meant.add(TYPOS.get(id));
            } else if (this.source.items().contains(id)) {
                report.skipped(SOURCE + name + " is an item and no block, so Blast never broke it. It is left out.");
            } else {
                report.skipped(SOURCE + name + " is not a block of this server. CrazyEnchantments reads it as stone."
                    + " It is left out.");
            }
        }
        if (typos.size() == 1) {
            report.warning(SOURCE + typos.getFirst() + " comes from the default file and names no block, so it is"
                + " left out. The block it stands for is " + meant.getFirst() + "; add it to " + KEY + " in " + FILE
                + " by hand to have Blast break it.");
        } else if (!typos.isEmpty()) {
            report.warning(SOURCE + String.join(", ", typos) + " come from the default file and name no block, so"
                + " they are left out. The blocks they stand for are " + String.join(", ", meant) + "; add them to "
                + KEY + " in " + FILE + " by hand to have Blast break them.");
        }
        return valid;
    }

    /** Whether {@code blast} loads as YAML and each of its {@code area_break} effects breaks {@link #GROUP}. */
    private static boolean breaksGroupAlone(ImportFile blast) throws IOException {
        String text;
        try {
            text = blast.read();
        } catch (CharacterCodingException failure) {
            return false;
        }
        YamlConfiguration yaml = text == null ? null : parse(text);
        if (yaml == null) {
            return false;
        }
        Set<String> broken = new LinkedHashSet<>();
        for (Map<?, ?> trigger : yaml.getMapList("triggers")) {
            if (!(trigger.get("effects") instanceof List<?> effects)) {
                continue;
            }
            for (Object effect : effects) {
                if (effect instanceof Map<?, ?> keys && "area_break".equals(keys.get("type"))) {
                    broken.add(String.valueOf(keys.get("blocks")));
                }
            }
        }
        return broken.equals(Set.of(GROUP));
    }

    private static boolean sameItems(ItemGroups before, ItemGroups after) {
        if (!before.ids().equals(after.ids())) {
            return false;
        }
        return before.ids().stream().allMatch(id -> before.materials(id).equals(after.materials(id)));
    }

    /** Every value of {@code text} outside the group that is not a section, by its path. */
    private static Map<String, Object> others(String text) {
        Map<String, Object> others = new LinkedHashMap<>();
        YamlConfiguration yaml = parse(text);
        if (yaml != null) {
            yaml.getValues(true).forEach((path, value) -> {
                if (!(value instanceof ConfigurationSection) && !path.equals(KEY) && !path.startsWith(KEY + ".")) {
                    others.put(path, value);
                }
            });
        }
        return others;
    }

    /** The groups of {@code text} as the plugin loads them, or {@code null} when it has an error. */
    private @Nullable ItemGroups load(String text) {
        YamlConfiguration yaml = parse(text);
        if (yaml == null) {
            return null;
        }
        try {
            return ItemGroups.read(yaml, FILE, source, shipped());
        } catch (ConfigLoadException failure) {
            return null;
        }
    }

    /** The {@code groups.yml} of the plugin jar, parsed. */
    private static YamlConfiguration shipped() {
        try (InputStream stream = CeBlockImport.class.getResourceAsStream("/" + FILE)) {
            if (stream == null) {
                throw new IllegalStateException("the jar holds no /" + FILE);
            }
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            return yaml;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        } catch (InvalidConfigurationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static @Nullable YamlConfiguration parse(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
            return yaml;
        } catch (InvalidConfigurationException failure) {
            return null;
        }
    }
}
