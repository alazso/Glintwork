package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitClaim;
import so.alaz.glintwork.enchanter.KitItem;
import so.alaz.taffy.platform.ItemBuilder;
import so.alaz.taffy.platform.ItemSource;
import so.alaz.taffy.platform.SkullBuilder;

/**
 * Makes the stacks of a kit item entry, the copies the preview of a kit shows and the items of the kit menu. The
 * stacks of one entry are equal items: the item of the entry with its name, lore, flags, trim, model, head,
 * unbreakable mark and damage, the vanilla enchantments at the drawn levels, also above the highest level of the
 * enchantment, and the Glintwork enchantments written through {@link ItemEnchanter}. Needs a server. Call it on a
 * thread that may make items.
 */
public final class KitItems implements KitClaim.Stacks<ItemStack> {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    /** Holds every permission, so a kit gives each receiver the same items. */
    private static final Applicant KIT = Applicant.of("a kit", permission -> true);

    private final ItemEnchanter enchanter;
    private final Logger logger;

    /**
     * @param enchanter puts the Glintwork enchantments on
     * @param logger gets one warning for each entry that cannot be made, and the warning of the custom model data
     */
    public KitItems(ItemEnchanter enchanter, Logger logger) {
        this.enchanter = Objects.requireNonNull(enchanter, "enchanter");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    /**
     * The stacks of {@code item} with {@code levels}, in the sizes of {@link KitItem#amounts()}. Empty, with one
     * warning, when the server no longer has the item, an enchantment or a trim part of the entry, or when the
     * enchantment policy refuses a Glintwork enchantment of an entry without {@code bypass-policy}.
     *
     * @throws IllegalArgumentException when the server refuses the head or the damage of the entry
     */
    @Override
    public Optional<List<ItemStack>> build(KitItem item, List<KitClaim.Level> levels) {
        ItemStack base = base(item);
        if (base == null) {
            return missing(item, "the server has no such item");
        }
        ItemBuilder builder = new ItemBuilder(base);
        if (item.itemModel() != null) {
            NamespacedKey model = NamespacedKey.fromString(item.itemModel());
            if (model == null) {
                return missing(item, "the item model " + item.itemModel() + " is no key");
            }
            builder.itemModel(model);
        }
        if (!item.customModelData().isEmpty()) {
            builder.customModelData(item.customModelData(), logger);
        }
        if (item.unbreakable()) {
            builder.unbreakable(true);
        }
        if (item.damage() > 0) {
            builder.damage(item.damage());
        }
        KitItem.Trim trim = item.trim();
        if (trim != null) {
            TrimMaterial material = registered(RegistryKey.TRIM_MATERIAL, trim.material());
            TrimPattern pattern = registered(RegistryKey.TRIM_PATTERN, trim.pattern());
            if (material == null || pattern == null) {
                return missing(item, "the server has no trim " + trim.material() + " " + trim.pattern());
            }
            builder.trim(new ArmorTrim(material, pattern));
        }
        for (KitClaim.Level level : levels) {
            if (!level.vanilla()) {
                continue;
            }
            Enchantment enchantment = registered(RegistryKey.ENCHANTMENT, level.key());
            if (enchantment == null) {
                return missing(item, "the server has no enchantment " + level.key());
            }
            builder.enchant(enchantment, level.level());
        }
        ItemStack made = builder.build();
        dress(made, item);
        for (KitClaim.Level level : levels) {
            if (level.vanilla()) {
                continue;
            }
            ItemEnchanter.Outcome outcome =
                enchanter.add(made, level.key(), level.level(), KIT, item.bypassPolicy(), false);
            if (!outcome.written()) {
                return missing(item, level.key() + " " + level.level() + " cannot be put on it ("
                    + (outcome.verdict().allowed() ? "the item refuses it" : outcome.verdict().messageKey()) + ")");
            }
        }
        List<ItemStack> stacks = new ArrayList<>();
        for (int amount : item.amounts()) {
            ItemStack stack = made.clone();
            stack.setAmount(amount);
            stacks.add(stack);
        }
        return Optional.of(stacks);
    }

    /**
     * The copy of {@code item} the preview of a kit shows: the item of the entry with its name, lore, flags, trim,
     * model and head, as {@link BlacksmithItems#display} copies a stack, with no enchantment and no stored
     * enchantment, and a glint when {@code glint} holds or the item the entry names carries an enchantment itself.
     * Empty, with no warning, when the server no longer has the item. A model that is no key and a trim the server
     * lacks are left out.
     *
     * @param glint whether the enchantments the entry names make the copy glint
     */
    public Optional<ItemStack> preview(KitItem item, boolean glint) {
        ItemStack base = base(item);
        if (base == null) {
            return Optional.empty();
        }
        boolean enchanted = glint || !base.getEnchantments().isEmpty()
            || base.hasData(DataComponentTypes.STORED_ENCHANTMENTS);
        ItemBuilder builder = new ItemBuilder(base);
        NamespacedKey model = item.itemModel() == null ? null : NamespacedKey.fromString(item.itemModel());
        if (model != null) {
            builder.itemModel(model);
        }
        if (!item.customModelData().isEmpty()) {
            builder.customModelData(item.customModelData(), logger);
        }
        KitItem.Trim trim = item.trim();
        if (trim != null) {
            TrimMaterial material = registered(RegistryKey.TRIM_MATERIAL, trim.material());
            TrimPattern pattern = registered(RegistryKey.TRIM_PATTERN, trim.pattern());
            if (material != null && pattern != null) {
                builder.trim(new ArmorTrim(material, pattern));
            }
        }
        ItemStack made = builder.build();
        dress(made, item);
        ItemStack copy = BlacksmithItems.display(made);
        copy.unsetData(DataComponentTypes.ENCHANTMENTS);
        copy.unsetData(DataComponentTypes.STORED_ENCHANTMENTS);
        if (enchanted) {
            copy.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        copy.setAmount(1);
        return Optional.of(copy);
    }

    /**
     * The item of a kit in the kit menu when its icon names an item model or custom model data: the material of the
     * icon with that model, named {@code name}, with a glint when {@code glow} holds. Empty for an icon without
     * either, which the menu draws by its material, and for a material the server does not have as an item.
     */
    public Optional<ItemStack> icon(Kit.Icon icon, boolean glow, Component name) {
        if (icon.itemModel() == null && icon.customModelData().isEmpty()) {
            return Optional.empty();
        }
        Material material = Material.matchMaterial(icon.material());
        if (material == null || !material.isItem() || material.isAir()) {
            return Optional.empty();
        }
        ItemBuilder builder = new ItemBuilder(material).name(name).glow(glow);
        NamespacedKey model = icon.itemModel() == null ? null : NamespacedKey.fromString(icon.itemModel());
        if (model != null) {
            builder.itemModel(model);
        }
        if (!icon.customModelData().isEmpty()) {
            builder.customModelData(icon.customModelData(), logger);
        }
        return Optional.of(builder.build());
    }

    /** One stack of the item of the entry, with its head, or {@code null} when the server has no such item. */
    private static @Nullable ItemStack base(KitItem item) {
        KitItem.Head head = item.head();
        ItemStack skull = head == null ? null
            : head.texture() != null ? SkullBuilder.fromTexture(head.texture())
                : SkullBuilder.fromUrl(Objects.requireNonNull(head.url(), "url"));
        String text = item.item();
        if (text == null) {
            if (skull != null) {
                return skull;
            }
            Material material = Material.getMaterial(item.material().toUpperCase(Locale.ROOT));
            return material == null || !material.isItem() || material.isAir() ? null : new ItemStack(material);
        }
        ItemStack read = ItemSource.vanilla().lookup(text).item();
        if (read == null) {
            return null;
        }
        ItemStack one = read.clone();
        one.setAmount(1);
        ResolvableProfile profile = skull == null ? null : skull.getData(DataComponentTypes.PROFILE);
        if (profile != null) {
            one.setData(DataComponentTypes.PROFILE, profile);
        }
        return one;
    }

    /** Writes the name, the lore and the flags of the entry. A text is italic only where it says so. */
    private static void dress(ItemStack made, KitItem item) {
        if (item.name() != null) {
            made.setData(DataComponentTypes.CUSTOM_NAME, text(item.name()));
        }
        if (!item.lore().isEmpty()) {
            made.lore(item.lore().stream().map(KitItems::text).toList());
        }
        if (!item.flags().isEmpty()) {
            made.addItemFlags(item.flags().stream().map(flag -> ItemFlag.valueOf(flag.toUpperCase(Locale.ROOT)))
                .toArray(ItemFlag[]::new));
        }
    }

    private static Component text(String miniMessage) {
        return MINI.deserialize(miniMessage).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static <T extends Keyed> @Nullable T registered(RegistryKey<T> registry, String text) {
        NamespacedKey key = NamespacedKey.fromString(text);
        return key == null ? null : RegistryAccess.registryAccess().getRegistry(registry).get(key);
    }

    private Optional<List<ItemStack>> missing(KitItem item, String why) {
        logger.warning("A kit item of " + item.material() + " could not be made: " + why + ". Run /glintwork"
            + " validate to check the kit files.");
        return Optional.empty();
    }
}
