package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.jspecify.annotations.Nullable;

/** An item stack whose material, amount, data and lore are held in memory, for tests without a server. */
public class MemoryItem extends ItemStack {

    private final Material material;
    private final MemoryData data;
    private int amount;
    private @Nullable List<Component> lore;

    /** One diamond sword without data. */
    public MemoryItem() {
        this(Material.DIAMOND_SWORD, 1, new MemoryData());
    }

    /** @param data the data of the item, which the item keeps and changes */
    public MemoryItem(Material material, int amount, MemoryData data) {
        this.material = material;
        this.amount = amount;
        this.data = data;
    }

    /** The data of the item. */
    public MemoryData data() {
        return data;
    }

    @Override
    public PersistentDataContainerView getPersistentDataContainer() {
        return data;
    }

    @Override
    public boolean editPersistentDataContainer(Consumer<PersistentDataContainer> consumer) {
        consumer.accept(data);
        return true;
    }

    @Override
    public @Nullable List<Component> lore() {
        return lore;
    }

    @Override
    public void lore(@Nullable List<? extends Component> lore) {
        this.lore = lore == null ? null : List.copyOf(lore);
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    @Override
    public Material getType() {
        return material;
    }

    @Override
    public int getAmount() {
        return amount;
    }

    @Override
    public void setAmount(int amount) {
        this.amount = amount;
    }

    @Override
    public String toString() {
        return amount + " " + material + " " + data.snapshot();
    }

    @Override
    public MemoryItem clone() {
        MemoryItem copy = new MemoryItem(material, amount, data.copy());
        copy.lore = lore;
        return copy;
    }
}
