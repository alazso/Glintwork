package so.alaz.glintwork.ce;

import java.io.IOException;
import java.util.Set;
import java.util.function.Supplier;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.MaterialSource;
import so.alaz.taffy.platform.ImportReport;

/** Imports {@code Tinker.yml}, {@code BlockList.yml} and {@code HeadMap.yml} of CrazyEnchantments. */
public final class CeFilesImport {

    private final CeTinkerImport tinker;
    private final CeBlockImport blocks;
    private final CeHeadImport heads;

    /**
     * @param defaults the default values of CrazyEnchantments
     * @param aliases the Glintwork id of each enchantment of CrazyEnchantments
     * @param source the item and block types of the server
     * @param catalog gives the ids of the Glintwork enchantments
     * @param serverEnchantments the keys of the enchantments of the server, such as {@code minecraft:sharpness}
     */
    public CeFilesImport(CeSettingsDefaults defaults, CeAliases aliases, MaterialSource source,
                         Supplier<Set<String>> catalog, Set<String> serverEnchantments) {
        this.tinker = new CeTinkerImport(defaults, aliases, catalog, serverEnchantments);
        this.blocks = new CeBlockImport(defaults, source);
        this.heads = new CeHeadImport(defaults);
    }

    /**
     * Imports the parsed {@code Tinker.yml} {@code source}.
     *
     * @param latin1 whether the file was read as Latin-1, so that a letter outside ASCII may be wrong
     * @param tinkerer the {@code tinkerer.yml} of Glintwork
     * @param lang where the texts go, or {@code null} when no text is imported
     * @param dryRun whether nothing is written
     * @throws IOException when {@code tinkerer} cannot be read or written
     */
    void tinker(YamlConfiguration source, boolean latin1, ImportFile tinkerer, CeLangImport.@Nullable Lang lang,
                boolean dryRun, ImportReport.Builder report) throws IOException {
        tinker.run(source, latin1, tinkerer, lang, dryRun, report);
    }

    /**
     * Imports the parsed {@code BlockList.yml} {@code source}.
     *
     * @param groups the {@code groups.yml} of Glintwork
     * @param blast {@code enchantments/blast.yml} of Glintwork, which is only read
     * @throws IOException when a file of Glintwork cannot be read or written
     */
    void blocks(YamlConfiguration source, ImportFile groups, ImportFile blast, ImportReport.Builder report)
        throws IOException {
        blocks.run(source, groups, blast, report);
    }

    /** Reports the parsed {@code HeadMap.yml} {@code source} when a server edited it. */
    void heads(YamlConfiguration source, ImportReport.Builder report) {
        heads.run(source, report);
    }
}
