![glintwork-title-compressed](https://cdn.modrinth.com/data/cached_images/b14d604e84543e8958b370adcec78833b3de1214.png)
**Glintwork** adds **custom enchantments** to Paper and Folia, with an in-game book shop, a searchable enchantment guide and the tools to create custom enchantments using plain YAML.

| In the shop | What it's good for |
| --- | --- |
| **Books and dust** | Buy a random book by rarity and improve its odds with dust. Mystery dust is a gamble. |
| **Scrolls** | White scrolls protect an item, black scrolls pull an enchantment off, transmog scrolls tidy the order. |
| **Crystals** | Add another enchantment slot or keep gear on death. |
| **Blacksmith** | Combine books or merge gear, with a preview of the result and cost. |
| **Tinkerer** | Trade in unwanted books and enchanted gear for rewards you choose. |

## Give your server an enchantment of its own

Take [Ember Ward](https://github.com/alazso/Glintwork/blob/v0.5.0/src/main/resources/enchantments/example.yml). This chestplate enchantment gives you Fire Resistance. Drop below half health and it can soften a melee hit and set the attacker on fire.

The whole thing fits in one commented YAML file. It ships disabled. Copy it, swap fire for a different effect, give it a name and try it out. No coding required.

You control book prices, slot limits by rank, cooldowns and conflicts. Charge XP or use Vault, VaultUnlocked, PlayerPoints or CoinsEngine. Every message is translatable, and each player sees their own language.

## When "it doesn't work" is the whole bug report

If Steve says VeinMiner stopped working, `/gw explain Steve veinminer` shows his last ten attempts, how many extra blocks broke and why others were left alone.

Check edits with `/gw validate` and apply them with `/gw reload`. If an enchantment file has an error, Glintwork keeps the last working version.

## Coming from CrazyEnchantments?

Glintwork attempts to read all supported books and items from CrazyEnchantments. Any unsupported enchantments stay on the item but will remain inactive. Run `/gw import crazyenchantments` to see which of your edited settings carry over, then add `apply` to make the changes.

If you're switching, remove the CrazyEnchantments jar and keep its data folder in place, Glintwork will do the rest.

## Alpha Release

**Glintwork is in an alpha development stage.** Test on a copy of your server first.

**Paper 26.1.2 build 66 or newer · Folia support · Java 25 · No required plugins**

[Setup guide](https://alaz.so/glintwork/docs/getting-started) · [Browse all enchantments](https://github.com/alazso/Glintwork/tree/v0.5.0/src/main/resources/enchantments) · [Discord](https://discord.gg/m3AKQfrMS5) · [Report a bug](https://github.com/alazso/Glintwork/issues)
