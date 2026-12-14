# CrazyEnchantments 2.9.0 fixtures

Items and data files of CrazyEnchantments, for the tests of the code that reads them.

| | |
| --- | --- |
| CrazyEnchantments | 2.9.0, built from the upstream tag `v2.9.0` (commit `7a49bb31`) |
| Server | Paper 26.3 build 262 (`26.3-262-827eeeb`), data version 5023 |
| Java | 25.0.2 |
| Captured | 2026-12-14 |

`manifest.json` is written by the capture plugin and holds the same facts as the server reported them.

The jar was built from an unmodified checkout of the tag with one build-only change: the Feather Gradle
plugin went from 0.8.4 to 0.10.0 in `gradle/libs.versions.toml`, the version in the local Gradle cache. No
source file of the plugin was changed. CrazyEnchantments started with its default configuration files.

## How the items were made

No player was online. `capture/CeCapture.java` is a plugin that depends on CrazyEnchantments, calls the
builder CrazyEnchantments itself uses for each item during its own enable, and writes one file per item. Each
builder is the one the matching `/ce` command or listener calls, with one difference for the book (below).
The call is recorded in the `made-by` field.

| File in `items/` | Made by |
| --- | --- |
| `enchanted-item` | `EnchantmentBookSettings.addEnchantment` three times on a diamond sword: Viper 3, LifeSteal 2, DoubleDamage 1 |
| `book` | `new CEBook(Viper, 3, 1, 10, 90).buildBook(console)`: level 3, destroy rate 10, success rate 90. `/ce book` calls the same `buildBook` after the three argument constructor, which draws the two rates at random; the five argument constructor pins them |
| `lost-book-common`, `-rare`, `-legendary`, `-mythical` | `category.getLostBook().getLostBook(category, 1).build(console)`, one per category of the default `config.yml` |
| `dust-success`, `dust-destroy`, `dust-mystery`, `dust-failed` | `Dust.<TYPE>.getDust(console, percent, 1)` with 25, 5, 30 and 0 percent |
| `scroll-black`, `scroll-white`, `scroll-transmog` | `Scrolls.<TYPE>.getScroll(console, 1)` |
| `white-scroll-protected-item` | `Scrolls.addWhiteScrollProtection` on the enchanted sword |
| `protection-crystal` | `ProtectionCrystalSettings.getCrystal(console, 1)` |
| `crystal-protected-item` | `ProtectionCrystalSettings.addProtection` on the enchanted sword |
| `slot-crystal` | `CrazyItems.getSlotCrystal(null, 1)` |
| `scrambler` | `CrazyItems.getScramblers(null, 1)` |
| `limit-reducer-item` | `CrazyManager.changeEnchantmentLimiter(enchanted sword, 1)`, the call a failed book makes while `Change-On-Fail` is true (the default) |
| `xp-bottle` | `TinkererManager.getXPBottle(console, "100", Tinker.yml)` |

The slot crystal and scrambler builders take a `Player` that is only used for placeholders in the name and
lore. They were called with `null`. Placeholders such as `%category%` and `%percent%` are filled in by the Fusion
library inside the jar, so names and lore are as captured, not derived from the configuration text.

## File format

| Field | Content |
| --- | --- |
| `material`, `amount` | The item type key and the stack size |
| `persistent-data` | Every key of the item's persistent data container with the type it was stored as and its value. A Bukkit `BOOLEAN` is stored as a byte, so it reads as `byte` with value 1 |
| `custom-name-plain`, `custom-name-json` | The custom name as plain text and as a JSON component, when the item has one |
| `lore-plain`, `lore-json` | The lore lines as plain text and as JSON components |
| `components` | `ItemMeta.getAsComponentString()` |
| `item-bytes-base64` | `ItemStack.serializeAsBytes()`, Base64. `ItemStack.deserializeBytes` on Paper 26.3 or newer gives the item back |

## Stored keys

Every key is in the namespace `crazyenchantments` and is the lower case form of the name in
`api/enums/pdc/DataKeys.java`. The type column is what was stored. `DataKeys` declares
`White_Scroll_Protection` as a string and `Slot_Crystal` as a boolean, and the writers store a boolean and an
empty string.

| Key | Type | Value | On |
| --- | --- | --- | --- |
| `crazyenchantments:crazyenchants` | string | `{"enchants":{"DoubleDamage":1,"Viper":3,"LifeSteal":2}}` | Enchanted items |
| `crazyenchantments:stored_enchantments` | string | `{"name":"Viper","success":90,"destroy":10,"level":3}` | Enchantment book |
| `crazyenchantments:lost_book_type` | string | `Common`, `Rare`, `Legendary`, `Mythical` | Lost book |
| `crazyenchantments:crazy_dust` | string | `{"name":"SuccessDust","min":2,"max":30,"chance":25}` | Success, destroy and mystery dust |
| `crazyenchantments:crazy_scroll` | string | `BlackScroll`, `WhiteScroll`, `TransmogScroll` | Scrolls |
| `crazyenchantments:white_scroll_protection` | byte | 1 | White scroll protected item |
| `crazyenchantments:is_protections_crystal` | byte | 1 | Protection crystal |
| `crazyenchantments:isprotected` | byte | 1 | Crystal protected item |
| `crazyenchantments:slot_crystal` | string | empty | Slot crystal |
| `crazyenchantments:isscrambler` | byte | 1 | Scrambler |
| `crazyenchantments:limit_reducer` | integer | 1 | Item after one failed book |
| `crazyenchantments:experience` | string | `100` | Tinkerer bottle |

Failed dust carries no persistent data. The order of the names inside `enchants` is the hash order of a
`HashMap`, not the order the enchantments were added, and a reader must not depend on it.

## Built fixtures

The files in `built/` were not produced by CrazyEnchantments 2.9.0.

| File | What it is |
| --- | --- |
| `negative-limit-reducer-item.json` | The enchanted sword with `Limit_Reducer` set to -1 by the capture plugin through `new NamespacedKey(CrazyEnchantments, "Limit_Reducer")`. CrazyEnchantments 2.2.8 to 2.7.2 stored -1 after one slot crystal. From 2.8.0 the writer removes the key at zero or below, so 2.9.0 cannot produce it |
| `data-2.8.1.yml` | `Data.yml` in the layout of 2.8.1 and older: `Players.<uuid>.GKitz.<kit>`. Written by hand |
| `data-2.9.0.yml` | `Data.yml` in the layout 2.9.0 writes: `<uuid>.GKitz.<kit>` at the root. Written by hand |
| `data-2.9.0-upgraded.yml` | The layout expected on a server that moved from 2.8.1 to 2.9.0: the old `Players` block next to a root entry. 2.9.0 has no code that reads, moves or deletes the old block; that its save keeps the block was not captured. Written by hand |

Each cooldown value is the epoch millisecond at which the cooldown ends. 2.9.0 reads cooldowns from
`<uuid>.GKitz.GKitz.<kit>`, so it does not read back the layout it writes. 2.9.0 also reads the length of a
cooldown from the key `Time` while the default `GKitz.yml` has `Cooldown`, so on a default 2.9.0 server the
stored end time is the time the kit was taken. The kit names are kits of the default
`GKitz.yml`. The layouts come from reading `api/CrazyManager.java` at the tags `v2.8.1` and `v2.9.0`. The
exact text a server writes (key order, the `Players: {}` line of a fresh 2.9.0 file) was not captured, since
CrazyEnchantments writes the file only for a player who was online.

## Making them again

1. Build CrazyEnchantments at the tag `v2.9.0`.
2. Compile `capture/CeCapture.java` against that jar and the Paper API, and put it in a jar with
   `capture/plugin.yml`.
3. Start a Paper 26.3 server with both jars. The files appear in `plugins/CeCapture/out`.

Names and lore in the items are the default texts of CrazyEnchantments, which is MIT licensed.
