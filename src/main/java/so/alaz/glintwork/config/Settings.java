package so.alaz.glintwork.config;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.engine.OptionType;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigReader;

/**
 * The settings of {@code config.yml}.
 *
 * @param lore how enchantments are shown on an item
 * @param engine the limits of the engine
 * @param enchant the rules for putting an enchantment on an item
 * @param books the rules for enchantment books
 * @param locale the language settings
 * @param economy the economy behind the currency {@code money}
 * @param shop the settings of the shop
 * @param lostBooks the settings of lost books
 * @param dust the settings of dust
 * @param scrolls the settings of scrolls
 * @param scrambler the settings of the scrambler
 * @param protectionCrystals the settings of protection crystals
 * @param info the settings of the enchantment info
 * @param blacksmith the prices of the blacksmith
 * @param protection how effects on another entity respect other plugins
 * @param relations who counts as a friend
 * @param imports the switches the import from another plugin sets
 * @param acquisition the vanilla sources of Glintwork books
 * @param kits whether players can open the kit menu and claim kits
 * @param metrics whether pseudonymous usage statistics and error reports are sent
 */
public record Settings(LoreSettings lore, EngineSettings engine, EnchantSettings enchant, BookSettings books,
                       LocaleSettings locale, EconomySettings economy, ShopSettings shop, LostBookSettings lostBooks,
                       DustSettings dust, ScrollSettings scrolls, ScramblerSettings scrambler,
                       ProtectionCrystalSettings protectionCrystals, InfoSettings info,
                       BlacksmithSettings blacksmith, ProtectionSettings protection, RelationSettings relations,
                       ImportSettings imports, AcquisitionSettings acquisition, boolean kits, boolean metrics) {

    private static final OptionType<String> LANGUAGE = new OptionType<>() {
        @Override
        public String expected() {
            return "a language code in lower case, such as en or pt_br";
        }

        @Override
        public @Nullable String read(ConfigReader reader, String path) {
            String code = OptionTypes.text().read(reader, path);
            if (code != null && !code.matches("[a-z]{2,3}(_[a-z0-9]{2,8})?")) {
                reader.error(path, "is " + code + ", which is not " + expected(), "set it to " + expected());
                return null;
            }
            return code;
        }
    };

    private static final OptionType<String> LOSS =
        OptionTypes.choice("a loss", () -> List.of("enchantment", "item"));

    private static final OptionType<String> ECONOMY =
        OptionTypes.choice("an economy", () -> EconomySettings.PROVIDERS);

    private static final OptionType<Integer> PERCENT = OptionTypes.integer(0, 100);

    private static final OptionType<String> CURRENCY = OptionTypes.choice("a currency", () -> Categories.CURRENCIES);

    private static final OptionType<Integer> COST = OptionTypes.integer(0, 1_000_000_000);

    private static final OptionType<Integer> DUST_PERCENT = OptionTypes.integer(1, 100);

    private static final String SHOP_ITEMS = "shop.items";

    private static final OptionType<String> POSITION = OptionTypes.choice("a position", () -> List.of("top", "bottom"));
    private static final OptionType<String> FALLBACK = OptionTypes.choice("a check",
        () -> Arrays.stream(ProtectionSettings.Fallback.values()).map(ProtectionSettings.Fallback::id).toList());
    private static final OptionType<String> TEAMS = OptionTypes.choice("a team rule",
        () -> Arrays.stream(RelationSettings.Teams.values()).map(RelationSettings.Teams::id).toList());
    private static final OptionType<String> SORT =
        OptionTypes.choice("an order", () -> List.of("category", "name", "id"));

    /**
     * Reads a parsed {@code config.yml}. A key the file lacks has its shipped value, except
     * {@code enchanting.base-limit}, which then has the value of {@code enchanting.limit}.
     *
     * @param fileName the name of the file, for the problems
     * @throws ConfigLoadException when a value is not one the key accepts, with every error as a problem
     */
    public static Settings read(YamlConfiguration yaml, String fileName) throws ConfigLoadException {
        return read(yaml, fileName, line -> { });
    }

    /**
     * Reads a parsed {@code config.yml}. A key the file lacks has its shipped value, except
     * {@code enchanting.base-limit}, which then has the value of {@code enchanting.limit}.
     *
     * @param fileName the name of the file, for the problems
     * @param warnings takes each problem that leaves the file readable, as one line
     * @throws ConfigLoadException when a value is not one the key accepts, with every error as a problem
     */
    public static Settings read(YamlConfiguration yaml, String fileName, Consumer<String> warnings)
        throws ConfigLoadException {
        ConfigReader reader = new ConfigReader(yaml, fileName, line -> { });
        LoreSettings defaults = LoreSettings.DEFAULTS;
        String position = or(reader, "lore.position", POSITION, defaults.top() ? "top" : "bottom");
        Boolean hide = or(reader, "lore.hide-level-at-max-one", OptionTypes.bool(), defaults.hideLevelAtMaxOne());
        Boolean color = or(reader, "lore.color-by-category", OptionTypes.bool(), defaults.colorByCategory());
        String sort = or(reader, "lore.sort", SORT, defaults.sort().name().toLowerCase(Locale.ROOT));
        Boolean glint = or(reader, "lore.glint", OptionTypes.bool(), defaults.glint());
        EngineSettings limits = EngineSettings.DEFAULTS;
        Integer targets = or(reader, "engine.budget.targets", OptionTypes.integer(1, 1024), limits.targets());
        Integer blocks = or(reader, "engine.budget.blocks", OptionTypes.integer(1, 4096), limits.blocks());
        Boolean mobs = or(reader, "engine.mobs", OptionTypes.bool(), limits.mobs());
        Integer alliesPerPlayer = or(reader, "engine.allies.per-player", OptionTypes.integer(1, 64),
            limits.alliesPerPlayer());
        Integer alliesPerChunk = or(reader, "engine.allies.per-chunk", OptionTypes.integer(1, 256),
            limits.alliesPerChunk());
        EnchantSettings rules = EnchantSettings.DEFAULTS;
        Integer limit = or(reader, "enchanting.limit", OptionTypes.integer(0, 1000), rules.limit());
        Integer baseLimit;
        if (reader.value("enchanting.base-limit") == null) {
            baseLimit = limit;
            if (limit != null) {
                reader.warn("enchanting.base-limit", "is missing, so the base is enchanting.limit of " + limit
                    + " and a slot crystal adds no place", "set it below enchanting.limit for slot crystals to add"
                    + " places");
            }
        } else {
            baseLimit = or(reader, "enchanting.base-limit", OptionTypes.integer(0, 1000), rules.baseLimit());
            if (baseLimit != null && limit != null && baseLimit > limit) {
                reader.warn("enchanting.base-limit", "is " + baseLimit + ", above enchanting.limit of " + limit
                    + ", so the maximum is " + baseLimit + ", an item without lost places has " + baseLimit
                    + " and a slot crystal only gives back places failed books took", "set it to " + limit
                    + " or less");
            }
        }
        Boolean vanilla = or(reader, "enchanting.count-vanilla", OptionTypes.bool(), rules.countVanilla());
        Boolean permission =
            or(reader, "enchanting.require-permission", OptionTypes.bool(), rules.requirePermission());
        BookSettings book = BookSettings.DEFAULTS;
        Boolean upgrade = or(reader, "books.upgrade", OptionTypes.bool(), book.upgrade());
        String loss = or(reader, "books.upgrade-destroy", LOSS,
            book.upgradeBreaksEnchantment() ? "enchantment" : "item");
        Boolean slot = or(reader, "books.fail-takes-slot", OptionTypes.bool(), book.failTakesSlot());
        Boolean creative = or(reader, "books.creative", OptionTypes.bool(), book.creative());
        Boolean chances = or(reader, "books.chances", OptionTypes.bool(), book.chances());
        String language = or(reader, "locale.default", LANGUAGE, LocaleSettings.DEFAULTS.fallback());
        Boolean perPlayer = or(reader, "locale.per-player", OptionTypes.bool(), LocaleSettings.DEFAULTS.perPlayer());
        Boolean grindstone =
            or(reader, "enchanting.grindstone-removes", OptionTypes.bool(), rules.grindstoneRemoves());
        Boolean metrics = or(reader, "metrics.enabled", OptionTypes.bool(), true);
        Boolean kits = or(reader, "kits.enabled", OptionTypes.bool(), true);
        Boolean table =
            or(reader, "shop.enchanting-table", OptionTypes.bool(), ShopSettings.DEFAULTS.enchantingTable());
        Boolean sound = or(reader, "lost-books.sound", OptionTypes.bool(), LostBookSettings.DEFAULTS.sound());
        Boolean firework =
            or(reader, "lost-books.firework", OptionTypes.bool(), LostBookSettings.DEFAULTS.firework());
        DustSettings dust = DustSettings.DEFAULTS;
        Integer dustSuccess = or(reader, "dust.mystery.success", OptionTypes.integer(0, 1000), dust.success());
        Integer dustDestroy = or(reader, "dust.mystery.destroy", OptionTypes.integer(0, 1000), dust.destroy());
        Integer dustFailed = or(reader, "dust.mystery.failed", OptionTypes.integer(0, 1000), dust.failed());
        Integer dustLowest = or(reader, "dust.mystery.lowest", OptionTypes.integer(1, 100), dust.lowest());
        if (dustSuccess != null && dustDestroy != null && dustFailed != null
            && dustSuccess + dustDestroy + dustFailed == 0) {
            reader.error("dust.mystery", "has 0 for success, destroy and failed, so a mystery dust has no outcome",
                "set one of the three above 0");
        }
        ScrollSettings scroll = ScrollSettings.DEFAULTS;
        if (reader.value("scrolls.black") != null && !reader.isSection("scrolls.black")) {
            reader.error("scrolls.black", "is " + ConfigReader.describe(reader.value("scrolls.black"))
                + ", which is not a section", "write success and destroy beneath it");
        }
        IntRange blackSuccess = percents(reader, "scrolls.black.success", scroll.blackSuccess());
        IntRange blackDestroy = percents(reader, "scrolls.black.destroy", scroll.blackDestroy());
        ScramblerSettings scrambler = ScramblerSettings.DEFAULTS;
        if (reader.value("scrambler") != null && !reader.isSection("scrambler")) {
            reader.error("scrambler", "is " + ConfigReader.describe(reader.value("scrambler"))
                + ", which is not a section", "write animation and animation-ticks beneath it");
        }
        Boolean animation = or(reader, "scrambler.animation", OptionTypes.bool(), scrambler.animation());
        Integer animationTicks = or(reader, "scrambler.animation-ticks",
            OptionTypes.integer(ScramblerSettings.LEAST_TICKS, ScramblerSettings.MOST_TICKS),
            scrambler.animationTicks());
        ProtectionCrystalSettings crystals = ProtectionCrystalSettings.DEFAULTS;
        if (reader.value("protection-crystals") != null && !reader.isSection("protection-crystals")) {
            reader.error("protection-crystals", "is " + ConfigReader.describe(reader.value("protection-crystals"))
                + ", which is not a section", "write success and lose-protection-on-death beneath it");
        }
        Integer crystalSuccess = or(reader, "protection-crystals.success", PERCENT, crystals.success());
        Boolean loseOnDeath = or(reader, "protection-crystals.lose-protection-on-death", OptionTypes.bool(),
            crystals.loseOnDeath());
        if (reader.value("info") != null && !reader.isSection("info")) {
            reader.error("info", "is " + ConfigReader.describe(reader.value("info"))
                + ", which is not a section", "write book-right-click and open-on-held-item beneath it");
        }
        Boolean bookRightClick =
            or(reader, "info.book-right-click", OptionTypes.bool(), InfoSettings.DEFAULTS.bookRightClick());
        Boolean openOnHeldItem =
            or(reader, "info.open-on-held-item", OptionTypes.bool(), InfoSettings.DEFAULTS.openOnHeldItem());
        BlacksmithSettings smith = BlacksmithSettings.DEFAULTS;
        if (reader.value("blacksmith") != null && !reader.isSection("blacksmith")) {
            reader.error("blacksmith", "is " + ConfigReader.describe(reader.value("blacksmith"))
                + ", which is not a section", "write currency and cost beneath it");
        }
        if (reader.value("blacksmith.cost") != null && !reader.isSection("blacksmith.cost")) {
            reader.error("blacksmith.cost", "is " + ConfigReader.describe(reader.value("blacksmith.cost"))
                + ", which is not a section", "write level and enchantment beneath it");
        }
        String smithCurrency = or(reader, "blacksmith.currency", CURRENCY, smith.currency());
        Integer smithLevel = or(reader, "blacksmith.cost.level", OptionTypes.integer(0, BlacksmithSettings.MOST),
            smith.level());
        Integer smithEnchantment = or(reader, "blacksmith.cost.enchantment",
            OptionTypes.integer(0, BlacksmithSettings.MOST), smith.enchantment());
        EconomySettings money = EconomySettings.DEFAULTS;
        String provider = or(reader, "economy.provider", ECONOMY, money.provider());
        // An empty text is a value here, which the text type reads as a missing one.
        String currency = reader.value("economy.currency") instanceof String text ? text.strip()
            : or(reader, "economy.currency", OptionTypes.text(), money.currency());
        if (provider != null && currency != null && new EconomySettings(provider, currency).unnamedCurrency()) {
            reader.warn("economy.currency", "is empty while economy.provider is coinsengine, so the currency money"
                + " cannot be used", "set it to the id of an ExcellentEconomy currency");
        }
        if (reader.value("protection") != null && !reader.isSection("protection")) {
            reader.error("protection", "is " + ConfigReader.describe(reader.value("protection"))
                + ", which is not a section", "write unhooked-pvp-check beneath it");
        }
        String fallback = or(reader, "protection.unhooked-pvp-check", FALLBACK,
            ProtectionSettings.DEFAULTS.unhookedPvpCheck().id());
        if (reader.value("relations") != null && !reader.isSection("relations")) {
            reader.error("relations", "is " + ConfigReader.describe(reader.value("relations"))
                + ", which is not a section", "write scoreboard-teams beneath it");
        }
        // YAML reads a bare off as the boolean false.
        String teams = reader.value("relations.scoreboard-teams") instanceof Boolean on && !on
            ? RelationSettings.Teams.OFF.id()
            : or(reader, "relations.scoreboard-teams", TEAMS, RelationSettings.DEFAULTS.scoreboardTeams().id());
        if (reader.value("import") != null && !reader.isSection("import")) {
            reader.error("import", "is " + ConfigReader.describe(reader.value("import"))
                + ", which is not a section", "write ce-aliases beneath it");
        }
        Boolean ceAliases = or(reader, "import.ce-aliases", OptionTypes.bool(), ImportSettings.DEFAULTS.ceAliases());
        Map<ShopItem, ShopItemSettings> shopItems = shopItems(reader, provider);
        AcquisitionSettings acquisition = AcquisitionSettings.read(reader);
        List<ConfigProblem> problems = reader.problems().stream()
            .filter(problem -> problem.severity() == ConfigProblem.Severity.ERROR).toList();
        if (!problems.isEmpty()) {
            throw ConfigLoadException.withProblems(
                String.join(" ", problems.stream().map(ConfigProblem::message).toList()), problems);
        }
        reader.problems().stream().filter(problem -> problem.severity() == ConfigProblem.Severity.WARNING)
            .map(ConfigProblem::message).forEach(warnings);
        return new Settings(new LoreSettings("top".equals(position), hide, color,
            LoreSettings.Sort.valueOf(sort.toUpperCase(Locale.ROOT)), glint),
            new EngineSettings(targets, blocks, mobs, alliesPerPlayer, alliesPerChunk),
            new EnchantSettings(baseLimit, limit, vanilla, permission, grindstone),
            new BookSettings(upgrade, "enchantment".equals(loss), slot, creative, chances),
            new LocaleSettings(language, perPlayer), new EconomySettings(provider, currency),
            new ShopSettings(table, shopItems),
            new LostBookSettings(sound, firework), new DustSettings(dustSuccess, dustDestroy, dustFailed, dustLowest),
            new ScrollSettings(blackSuccess, blackDestroy), new ScramblerSettings(animation, animationTicks),
            new ProtectionCrystalSettings(crystalSuccess, loseOnDeath),
            new InfoSettings(bookRightClick, openOnHeldItem),
            new BlacksmithSettings(smithCurrency, smithLevel, smithEnchantment),
            new ProtectionSettings(ProtectionSettings.Fallback.valueOf(fallback.toUpperCase(Locale.ROOT))),
            new RelationSettings(RelationSettings.Teams.of(teams)), new ImportSettings(ceAliases), acquisition, kits,
            metrics);
    }

    /**
     * The price of each item of {@code shop.items}. A key the file lacks has its shipped value. An item the shop
     * does not sell and a price in {@code money} while {@code economy.provider} is {@code none} are warnings.
     *
     * @param provider the economy provider read, or {@code null} after an error
     * @return the prices, which lack an item after an error
     */
    private static Map<ShopItem, ShopItemSettings> shopItems(ConfigReader reader, @Nullable String provider) {
        Map<ShopItem, ShopItemSettings> items = new EnumMap<>(ShopItem.class);
        if (reader.value(SHOP_ITEMS) != null && !reader.isSection(SHOP_ITEMS)) {
            reader.error(SHOP_ITEMS, "is " + ConfigReader.describe(reader.value(SHOP_ITEMS))
                + ", which is not a section", "write the items of the shop beneath it");
            return items;
        }
        for (ShopItem item : ShopItem.CONFIGURED) {
            String path = SHOP_ITEMS + "." + item.id();
            ShopItemSettings fallback = ShopSettings.DEFAULTS.items().get(item);
            if (reader.value(path) != null && !reader.isSection(path)) {
                reader.error(path, "is " + ConfigReader.describe(reader.value(path)) + ", which is not a section",
                    "write enabled, cost and currency beneath it");
                continue;
            }
            Boolean enabled = or(reader, path + ".enabled", OptionTypes.bool(), fallback.price().enabled());
            Integer cost = or(reader, path + ".cost", COST, fallback.price().cost());
            String currency = or(reader, path + ".currency", CURRENCY, fallback.price().currency());
            Integer percent = item.hasPercent() ? or(reader, path + ".percent", DUST_PERCENT, fallback.percent())
                : Integer.valueOf(0);
            if (enabled == null || cost == null || currency == null || percent == null) {
                continue;
            }
            items.put(item, new ShopItemSettings(new Price(enabled, cost, currency), percent));
            if (enabled && cost > 0 && Categories.MONEY.equals(currency) && EconomySettings.NONE.equals(provider)) {
                reader.warn(path + ".currency", "is money while economy.provider is none, so the shop cannot sell"
                    + " this item", "set it to xp_levels or xp_points, or name an economy in economy.provider");
            }
        }
        if (reader.isSection(SHOP_ITEMS)) {
            List<String> known = ShopItem.CONFIGURED.stream().map(ShopItem::id).toList();
            for (String id : reader.children(SHOP_ITEMS)) {
                Optional<ShopItem> item = ShopItem.of(id);
                if (item.filter(ShopItem.CONFIGURED::contains).isPresent()) {
                    continue;
                }
                if (item.isPresent() || id.equals(ShopItem.LOST_BOOK.group())) {
                    reader.warn(SHOP_ITEMS + "." + id, "sets no price here: the price of a lost book is under "
                        + Categories.LOST_BOOK + " of each category in categories.yml", "move it there");
                    continue;
                }
                String closest = Suggest.closest(id, known);
                reader.warn(SHOP_ITEMS + "." + id, "is not an item the shop sells, so it is left out",
                    closest == null ? "remove it" : "rename it to " + closest + ", or remove it");
            }
        }
        return items;
    }

    /**
     * A range of percents at {@code path}: one whole number for a fixed percent, or {@code min} and {@code max}
     * beneath the key, each taken from {@code fallback} when the file lacks it. A section with neither is an error.
     *
     * @return the range, or {@code null} after an error
     */
    private static @Nullable IntRange percents(ConfigReader reader, String path, IntRange fallback) {
        if (reader.value(path) != null && !reader.isSection(path)) {
            return IntRange.single(reader, path, 0, 100);
        }
        if (reader.isSection(path) && reader.value(path + ".min") == null && reader.value(path + ".max") == null) {
            reader.error(path, "has neither min nor max", "set min and max beneath it, or one number");
            return null;
        }
        Integer min = or(reader, path + ".min", PERCENT, fallback.min());
        Integer max = or(reader, path + ".max", PERCENT, fallback.max());
        if (min == null || max == null) {
            return null;
        }
        if (min > max) {
            reader.error(path, "has a min of " + min + " above its max of " + max + ", so it is no range",
                "set min to " + max + " or less");
            return null;
        }
        return new IntRange(min, max);
    }

    /**
     * The value at {@code path} read as {@code type}, or {@code fallback} when the file lacks the key.
     *
     * @return the value, or {@code null} after an error
     */
    static <T> @Nullable T or(ConfigReader reader, String path, OptionType<T> type, T fallback) {
        return reader.value(path) == null ? fallback : type.read(reader, path);
    }
}
