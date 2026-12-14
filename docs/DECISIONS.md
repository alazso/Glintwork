# Glintwork decisions

Architecture decision records for Glintwork. Each record has a Plane card on the Glintwork board (GW) labelled `decision`. The owner approved all twelve on 2026-12-14: ADR-010 as option a, the others as recommended, with ADR-007 extended to require an engine that can grow. ADR-001, 003, 006, 007, 009, 011 and 012 were amended the same day after an independent review, and the owner approved the amendments on 2026-12-14; the dispositions are at the end of this file.

Sources read for these records, 2026-12-14:

| Source | Ref |
| --- | --- |
| CrazyEnchantments | tag `v2.9.0` (2026-11-29), with `v2.0.0`, `v2.2.8`, `v2.5.2`, `v2.8.1`, `origin/main` and `origin/ver/5.0.0` for history |
| Taffy | `v0.4.22` = `3fb38a8`, `origin/main` = `c47cfdd` |
| Conduit | `v0.4.0` = `d675eab`, `e4a8311` |
| Ledger | `origin/master` = `361167c` |
| Tradefloor | `181e735` |
| ProVouchers | `08d1602` |
| taffy-template | `c2e2d09` |
| Ecosystem documents | `alazso/ecosystem` `DECISIONS.md`, `ECOSYSTEM_ARCHITECTURE.md` |

The research bundle in `enchantment-research/` is the input these records answer. Where a record departs from it, the record says so under Alternatives.

## ADR-001 Release split and 1.0 scope

Status: approved by the owner 2026-12-14 as recommended. Card: GW-1.
Context: the research proposes R0 to R4 with a nine-card research phase before any code, and leaves the definition of "replacement" open. The source audits done on 2026-12-14 answered most of R0: the parity inventory, the CE data formats, the shared-library matrix and the conventions are now facts in `docs/PARITY.md` and `docs/ARCHITECTURE.md`.
Decision: five dateless releases, each closed by a release-gate card. 0.1.0 Foundation, 0.2.0 Enchanter, 0.3.0 Full Catalog, 0.4.0 Switch, 1.0.0 Production. `docs/ROADMAP.md` holds the scope and gate of each. 1.0 means: all 105 CE 2.9.0 keys, every CE player workflow, CE items read in place, a config importer with a dry run, and a tested way back. 0.1.0 is already a public alpha that a server owner can try on a copy of a CE server, because existing CE gear works from the first release.
Amended 2026-12-14, amendment approved by the owner: the safety work a release needs ships in that release, not later. 0.1.0 carries import-only mode beside CE (GW-66), the vanilla consumer guards (GW-43) and bounded execution (GW-21). Three declarative keys that reach secondary targets (Paralyze, StormCaller, BattleCry) wait for the protection work in 0.3.0, so 0.1.0 ships 57 keys and starts with a ten-key slice. 0.3.0 adds a small pack of Glintwork originals built only from definition files (GW-90).
Alternatives: the research order, with migration in the third phase (first public sign of use arrives late, and the item format question it defers is already answered). A catalog-size target above 105 (the goal is replacement, not the largest catalog).
Consequences: R0 shrinks to twelve decision cards and one owner action (GW-15). Out of 1.0: Fabric and Spigot, a scripting or expression language, vanilla acquisition, native registry enchantments, an in-game editor, new content packs.
Cards: GW-1, GW-32, GW-46, GW-60, GW-73, GW-80.

## ADR-002 License, name and independent code

Status: approved by the owner 2026-12-14 as recommended. Card: GW-2.
Context: CrazyEnchantments is MIT, `Copyright (c) 2016-2023 CrazyCrew` (LICENSE at `v2.9.0`). EcoEnchants and ExcellentEnchants are GPL.
Decision: MIT, `Copyright (c) 2026 Alazso`. Project id `glintwork`, package and group `so.alaz.glintwork`, GitHub `alazso/glintwork`, site `alaz.so/glintwork`. Glintwork copies no code, config text, default message or asset from CrazyEnchantments even though its license would allow it with attribution. It reads CE data formats, which are facts recorded in `docs/PARITY.md`. GPL projects are never read as code sources. No CrazyCrew branding, no claim of affiliation, no `com.badbones69` package and no CE API facade. No CE defect is named in public text unless it was reproduced on a live server.
Alternatives: reuse CE code under MIT (ties the design to the structure being replaced and invites a dispute over an independent claim).
Consequences: default enchantment descriptions are written fresh. The importer carries a server's own edited CE text across, which is the server owner's content.
Cards: GW-2.

## ADR-003 Platform

Status: approved by the owner 2026-12-14 as recommended. Card: GW-3.
Context: Taffy 0.4.22 compiles against paper-api `26.3.build.256-stable` with `26.1.2 build 66` as its floor, needs Java 25 and is Paper-only. CE 2.9.0 targets 26.3 and Java 25 and is a Bukkit-descriptor plugin that uses Paper-only APIs.
Decision: Paper only. Compile against paper-api 26.3, oldest supported server Paper 26.1.2 build 66, Java 25 toolchain, hand-written `paper-plugin.yml` with `api-version: "26.1"`, `load: POSTWORLD`. `folia-supported: true` is set in the descriptor; the README claims Folia only after the 0.1.0 gate passes its Folia smoke test, and each release lists Purpur as tested or not.
Alternatives: support older 1.21 minors (CE-948 asks CE for this; Taffy cannot go below its floor, and every CE 2.8.1 or 2.9.0 server is already on 26.x).
Consequences: a server on CE 2.5.2 (1.21.1, Java 21) must update its server before switching. The importer still reads its data. Amended 2026-12-14, amendment approved by the owner: the README and listings state the floor plainly, so a 1.21.x server owner learns it before downloading. Compiling against 26.3 while supporting 26.1.2 is checked two ways: CI compiles against the floor's paper-api as well (GW-14), and each gate runs its feature checks on the floor build, not only a start (GW-32, GW-74).
Cards: GW-3, GW-74.

## ADR-004 Shared libraries, build and layout

Status: approved by the owner 2026-12-14 as recommended. Card: GW-4.
Context: the research lists Taffy modules by name and proposes Glintwork build a config compiler, a scheduler adapter, a locale service, diagnostics and an importer shape. The Taffy audit shows these exist (see the matrix in `docs/ARCHITECTURE.md`). The newest build pattern is `taffy-template`: the `so.alaz.taffy.settings` and `so.alaz.taffy.paper-plugin` Gradle plugins and the `alaz` catalog. Tradefloor and ProVouchers still use a hand-rolled build with the same outputs.
Decision: follow `taffy-template` at Taffy 0.4.22, shaded and relocated under `so.alaz.glintwork.libs.taffy`. Modules: taffy-platform, taffy-config, taffy-hooks, taffy-gui, taffy-metrics, taffy-test; taffy-storage for kit cooldowns (ADR-010). Layout: root plugin module plus `glintwork-api`, as Tradefloor and ProVouchers. Feature packages under `so.alaz.glintwork`: `definition`, `item`, `engine`, `mechanic`, `enchanter`, `ce`, `command`, `hook`, `gui`. `glintwork-api` names no Taffy type. Java, not Kotlin. Commits are plain imperative sentences; versions live in `gradle.properties` and the catalog.
Alternatives: the research's five modules `enchant-api`, `enchant-core`, `enchant-paper`, `enchant-migration-ce`, `enchant-test-fixtures` (no second consumer exists for any of them; packages give the same boundaries without the build cost). The Tradefloor hand-rolled build (proven, but it duplicates what the Taffy plugins now supply).
Consequences: the ecosystem production gate (ecosystem ADR-011, TFY-102) applies to Glintwork's 1.0 build, and is a line in GW-80. Gaps found in Taffy are listed in `docs/ARCHITECTURE.md`; a gap that is generic is raised as a TFY card before plugin-local code is written.
Cards: GW-4, GW-13, GW-14.

## ADR-005 Stored item data, not registry enchantments

Status: approved by the owner 2026-12-14 as recommended. Card: GW-5.
Context: the research makes this an L-sized spike that blocks the architecture. The constraints already decide it.
Decision: enchantments live in the item's persistent data under the `glintwork` namespace: a container mapping enchantment id to level with a schema version, a slot adjustment, and protection flags. There is one writer and one reader. Lore and the glint override are generated presentation and are never read to decide anything. Unknown ids and future schema versions are preserved and reported.
Reasons:
- Registry entries are frozen at bootstrap. A definition added or edited in YAML would need a restart, which defeats config-authored enchantments, the one structural gap CE states in its own FAQ.
- A CE book carries its own success and destroy rate, an item carries a slot counter, and levels above the maximum are allowed. A registry enchantment holds a level and nothing else, so a second store would exist anyway.
- Removing the plugin leaves registry keys on items that the server no longer knows. Stored data that nothing reads is inert.
- ExcellentEnchants' open reports (EE-190, EE-228, EE-235, EE-238) are registry sync, reload and datapack failures on this path.
Alternatives: run the spike first (delays every item card for an answer that changes nothing in 1.0). Dual storage (two sources of truth).
Consequences: no native enchanting table, anvil or loot behaviour in 1.0; those come as explicit opt-in sources after 1.0 (GW-84). A native mode stays an evaluation (GW-85).
Cards: GW-5, GW-18, GW-20, GW-85.

## ADR-006 CrazyEnchantments items are read in place

Status: approved by the owner 2026-12-14 as recommended; amended 2026-12-14 (authority, mirroring, and what going back means), amendment approved by the owner. The key casing check in GW-15 still precedes GW-19. Card: GW-6.
Context: the research left the CE item layout unverified and designed for the worst case: scanners for player files, containers, vault plugins and auction plugins, an offline tool, a resumable journal and a verify step. The source read shows every CE item is self-describing in its own persistent data, and that the enchantment, book and dust formats are unchanged from `v2.0.0` (2023-07-25) to `v2.9.0`. `docs/PARITY.md` lists every key.
Decision: the item reader understands the CE keys as a second format. A CE item works in Glintwork wherever it turns up: a chest, a vault plugin, an auction listing, an offline player's inventory. There is no world scan, no offline file edit and no bulk conversion.
Authority, for one item:
- No Glintwork data: the CE data is the state. Reading never writes, so an item Glintwork only reads is byte-identical afterwards.
- Glintwork data present: it is the state.
- First write: Glintwork takes the item over. It writes its own data and, in the same write, brings the CE data into line with the new state (mirror mode) or removes it (after finalize). The two formats on one item never disagree after a Glintwork write.
- Empty state: when the last enchantment or flag goes, the Glintwork data and the CE data for it are both removed in that write. Nothing is left to fall back to, so a removed enchantment or a consumed protection cannot come back, and the cleaned item still stacks. No empty marker is needed.
- Mirror mode, on from the first start that finds a CrazyEnchantments folder until finalize: every Glintwork write also writes the CE form of whatever CE can represent (enchantments with a CE key, book rates, dust percent, slot adjustment, protection flags). The CE formats are one JSON map, three small JSON objects, one integer and flags, so the mirror is a few lines in the one writer. Glintwork stores a hash of the CE values it wrote; if they differ on a later read, CrazyEnchantments changed the item in between, and the CE values win for what CE can represent.
- After finalize (GW-65): CE data is removed as items are written or seen, and mirroring stops.
What going back means, stated the same way in the docs and the import report:

| Situation | Guarantee |
| --- | --- |
| Glintwork only read the item | Unchanged. CrazyEnchantments sees exactly what it wrote |
| Glintwork changed the item in mirror mode | CrazyEnchantments sees the current state for everything it can represent. Glintwork-only enchantments stay stored and do nothing under CE. Lore is Glintwork's rendering |
| After finalize | CE data is gone from items as they are seen. Going back needs a backup |
| Complete rollback (items, balances, kit cooldowns, config) | Restoring a consistent backup taken before the switch. Nothing else is called rollback |

Alternatives: the research's scan, plan, apply, verify pipeline (cannot reach third-party storage, needs maintenance downtime, and its failure modes are the item loss it is meant to prevent). Leaving CE data untouched after a Glintwork write, as first approved (CE would read stale data, and an emptied item would fall back to it). An empty-state marker on the item (works, but the item no longer stacks with a clean one, and CE would still read stale data). A separate reverse exporter (the mirror is that exporter, applied at each write, where it cannot miss an item).
Consequences:
- Reinstalling CrazyEnchantments before finalize is a working fallback for item state, not a rollback. The migration guide still requires a backup first.
- Third-party storage needs no adapters.
- Glintwork runs no effect and writes no item while CrazyEnchantments is enabled (GW-66, now in 0.1.0).
- Lore-only items from before CE 2.0.0 are not read. CE has not read them since 2.0.0.
- `Limit_Reducer` is read as a signed integer: tags before 2.8.1 stored negative values for extra slots. The mirror writes it as 2.9.0 does.
- The stored key casing is confirmed on a real item in GW-15 before GW-19 starts.
Cards: GW-6, GW-15, GW-18, GW-19, GW-65, GW-66, GW-71.

## ADR-007 Typed effect engine with built-in mechanics, built to grow

Status: approved by the owner 2026-12-14, with the owner's addition that the engine is designed to be expanded later. Card: GW-7.
Context: the research describes a general trigger, condition and effect pipeline with lineage, depth and fan-out budgets, stacking policies and formula evaluation. The audit of all 105 CE keys shows where generality pays and where it does not: 60 keys are a trigger, an optional chance and one or two simple effects; 45 need a mechanic with its own state or world access.
Decision: two tiers in one definition format.
- Declarative: `triggers` with typed `conditions` and typed `effects` and targets. This covers the 60 and is what server owners use to write their own.
- Built-in mechanics: a definition names a mechanic (`vein_break`, `area_break`, `tree_break`, `smelt_drops`, `pickup_drops`, `aura`, `summon`, `flight`, `rage`, `multi_arrow` and so on) and sets its typed options. The mechanic is Java.
There is no expression language and no command effect in 1.0.
Bounded execution (amended 2026-12-14, amendment approved by the owner; the first text only stopped an enchantment from triggering itself):
- Every activation runs in an execution context: the origin event, the enchantment, the depth, and a budget of targets and blocks.
- While a context is open, anything Glintwork causes (damage, a block break, a potion, a launch, a spawn) is generated. Server events are dispatched on the calling thread, so the open context identifies them on Paper and on Folia; a delayed effect carries its context into the task.
- A generated event activates no trigger by default. That stops a cycle between two different enchantments as well as self-recursion: a reflect answered by a reflect ends after one exchange.
- A trigger may opt in with `on-generated: true`. Depth is then capped at one further level, so a chain is at most two activations long.
- Area and block effects spend the budget; an effect that runs out stops and says so in explain.
- Drop transforms are the one built-in use of the opt-in: they act on drops from Glintwork's own multi-block breaks.
Extension rules, so that 1.0 is small without being closed:
- Triggers, conditions, effects, targets and mechanics are each a type registered by id in a registry. The built-in ones register through the same call an add-on would use; the engine has no switch over a fixed list and no built-in type gets a private path.
- Each type declares its options as a typed schema (name, value type, range, default, description). The loader validates a definition against the schema, so a new type gets path-level errors, the generated docs reference and the info menu text without further code.
- The pipeline passes one context object (actor, item, slot, level, target, event, world position). A new trigger adds fields through typed keys on the context, not through new method parameters, so existing effects keep compiling.
- A scaled number is read by one value type that accepts a plain number or `{base, per-level, max}`. Further forms, such as a per-level list, are added to that one type and reach every option at once.
- Every definition file carries `config-version` and is upgraded through taffy-config `ConfigUpgrade`, so a format change never strands a server's own definitions.
- An unknown type id is a load error that names the id and the file. A definition is never loaded partially.
- Stored item data holds enchantment ids and levels only, never effect data, so engine changes need no item migration.
- The registries are internal in 1.0. The interfaces are shaped as the future add-on API and open in `glintwork-api` after 1.0 (GW-89), once the built-in catalog has proven them. Until then a type's signature may change without a deprecation cycle.
Alternatives: express every mechanic through composable primitives (EcoEnchants' model; years of surface for a single maintainer). One Java class per enchantment (CE's model; gives owners nothing to author). A closed enum of effect types (cheapest now; every later content pack would touch the engine core).
Consequences: a new effect or mechanic is one class and one registration, with docs and validation generated; a new enchantment from existing parts is a file. The originals pack in 0.3.0 (GW-90) and the post-1.0 content packs (GW-81, GW-82) are the tests of the extension rules, and an expression form or third-party types can be added later without changing stored items or existing definition files.
Cards: GW-7, GW-16, GW-21, GW-23, GW-89, GW-90.

## ADR-008 Parity follows intent, with differences listed

Status: approved by the owner 2026-12-14 as recommended. Card: GW-8.
Context: reading CE 2.9.0 found behaviour that differs from its own descriptions. These are code reads, not reproductions. Examples: the 2.9.0 loader puts `Chance-System.Increase` in the base and drops `Base` (fixed on `origin/main` after the tag); operators always pass chance rolls; the movement processor throws on armor without Angel, which stops HellForged, Implants, Commander and Nursery; the GreenThumb grow path, the Harvester area and the Tiller hydration do nothing; Recover and Revenge check the opposite player; Execute has no health check; two worn pieces with the same potion keep the first found.
Decision: the CE profile reproduces each enchantment as its description and default numbers state it. Stacking takes the highest level. Operators are not exempt from chance. Every difference from observed CE behaviour is a row in `docs/PARITY.md` and on the docs differences page. The duplicate keys stay separate ids sharing one effect. A server's edited CE values are imported as written.
Alternatives: bug-for-bug parity (reproduces defects upstream is already fixing). Merging duplicates (an item would lose an enchantment id).
Consequences: a player may see an enchantment start working after the switch. That is stated in the migration guide, not hidden.
Cards: GW-8, GW-24, GW-58.

## ADR-009 No escrow, and coordinated exchanges

Status: approved by the owner 2026-12-14 as recommended; amended 2026-12-14 (exchange outcomes and compensation), amendment approved by the owner. Card: GW-9.
Context: the research specifies a planner and commit abstraction for every write, transaction ids, compensation, a durable recovery journal and an adversarial test matrix. The CE reports behind it (CE-2, CE-68, CE-868, CE-4, CE-119) share one cause: a menu or a task holds the player's items or has taken payment while the outcome is pending. CE's blacksmith and tinkerer hold items in a menu; its scrambler removes the book for the length of an animation; its protection crystal holds drops in memory between death and respawn.
Decision, part one: no Glintwork menu, task or map ever holds a player's item.
- Books, dust, scrolls and crystals act in place in the click event.
- The blacksmith and the tinkerer are selection menus: the player clicks items in their own inventory, the menu shows copies, confirm rechecks the exact slots and consumes from them in one tick.
- The scrambler writes its result to the book's slot first and animates copies.
- Protection crystals use Paper's kept-items list on death.
Decision, part two: holding nothing removes escrow loss; it does not make a payment and a delivery atomic. Every exchange of value (shop purchase, blacksmith cost, tinkerer payout, kit claim) goes through one small coordinator with fixed steps and a named outcome.
1. Validate: policy, exact slots, capacity (`InventoryFit`), balance.
2. Take: withdraw, or remove the input items.
3. Recheck: the take can call other plugins, so slots and capacity are checked again.
4. Give: the item, the result, or the payout.
5. Compensate if step 3 or 4 fails: refund the withdrawal, or put the removed items back in the slots they came from.
6. Record the outcome.

| Outcome | Meaning | Player sees |
| --- | --- | --- |
| `SUCCESS` | Take and give both done | The result |
| `REFUSED` | Validation failed, nothing touched | The reason |
| `PAYMENT_FAILED` | The provider declined, nothing taken | The reason |
| `REVERTED` | Give failed, the take was undone | A message; nothing lost |
| `PAYMENT_UNKNOWN` | The provider threw during the take; whether it charged is unknown | A message; nothing given, nothing refunded, never retried |
| `NEEDS_REVIEW` | Give failed and the undo failed too | A message with a reference |

`PAYMENT_UNKNOWN` and `NEEDS_REVIEW` are written to `transactions.log` with player, time, currency, amount, items and the error, raise a console warning, and are listed by `/glintwork transactions` until an admin marks them resolved. A kit claim writes its cooldown in the same step as the grant and removes it again on `REVERTED`.
Alternatives: the planner and durable journal (written for held items, which no longer exist). A write-ahead record before each withdrawal (the case it would cover is a server crash between two in-memory steps of one tick; the economy plugin and the player data are each saved later and separately, so a record cannot reconcile them, and a disk sync on the main thread would be paid on every purchase). Same-tick ordering with a log line and no compensation, as first approved (a give that fails after a completed withdrawal would cost the player).
Consequences: the selection flow differs from CE's put-items-in-the-menu flow; the migration guide says so. taffy-gui is enough as it is. What is not covered and is said so in the docs: a server crash in the middle of an exchange, and a provider that reports success without charging. The remaining click races inside one tick are covered by GW-45.
Cards: GW-9, GW-33, GW-34, GW-38, GW-40, GW-41, GW-42, GW-45, GW-69.

## ADR-010 Kits

Status: approved by the owner 2026-12-14, option a. Card: GW-10.
Context: CE GKits are a kit menu with per-kit permissions and cooldowns. `GKitz.yml` writes kit items as option strings; `Data.yml` stores cooldown end times in epoch milliseconds, under `Players.<uuid>.GKitz.<kit>` through 2.8.1 and `<uuid>.GKitz.<kit>` at 2.9.0. A server that uses GKits cannot remove CE until something gives those kits, and CE cannot stay installed beside Glintwork (ADR-006). The research defers the question to R3.
Decision: minimal kits ship in 0.4.0: kit files, menu, per-kit permissions, cooldowns in taffy-storage, a display-only preview, and an importer for `GKitz.yml` and both `Data.yml` layouts.
Alternatives: no kits, with a give command for other kit plugins and GKits named as a blocker in the import report (leaves CE's core factions audience unable to switch). Kits after 1.0 (same gap at the stable release).
Consequences: taffy-storage joins the Taffy modules in ADR-004, with SQLite as the default. `/gkitz` is among the CE aliases in GW-67. Kits stay minimal: no kit editor, no gems, no kit economy in 1.0.
Cards: GW-10, GW-68, GW-69.

## ADR-011 Protection by action, relations by provider

Status: approved by the owner 2026-12-14 as recommended; amended 2026-12-14 (action-aware checks; the probe demoted to a fallback), amendment approved by the owner. Card: GW-11.
Context: the research proposes a protection service that resolves actor, victim, block and action through hooks, WorldGuard first and others by demand, failing closed when a hook errors. Taffy's `RegionProvider` covers WorldGuard only (`regionsAt`, `canBuild`). CE 2.9.0 integrates eight protection and claim plugins and uses them for two questions: may this happen here, and are these two players friendly. The first approved text answered the first question with a synthetic damage event for every secondary target. A damage event is a notification, not a query: other plugins answer it with combat tags, skill experience, statistics and their own effects, and it is the wrong question for a cobweb, a tilled block or a potion.
Decision: one internal check, `allows(action, actor, place or target)`, with an answer per action from the most direct source available.

| Action | Used by | How it is checked |
| --- | --- | --- |
| `BREAK_BLOCK` | Blast, VeinMiner, TreeFeller, Harvester | The real player break path, one cancellable event per block. This is the action itself, not a probe |
| `PLACE_BLOCK` | Sticky-Shot webs, Planter | Region provider build query where one is hooked, then the real place event for the block being placed |
| `MODIFY_BLOCK` | Tiller, GreenThumb | Region provider build query where one is hooked, then the interact or block-change event the vanilla action fires |
| `DAMAGE_ENTITY` | Area and reflected damage | Real damage with the player as the cause. The server fires the real event and a cancel means no damage. A combat tag is then correct, because damage happened |
| `APPLY_EFFECT`, `MOVE_ENTITY` on a secondary target | Auras, pulls, pushes, area debuffs | No server event exists. Order: vanilla rules (world PvP, game mode, invulnerable, team friendly fire), the relation provider, a hooked region provider's PvP answer, then the fallback below |
| `SPAWN_ENTITY` | Ally summons | The real spawn event, plus a region provider answer where hooked |
| `ALLOW_FLIGHT` | Wings | Configured worlds, and regions through the region provider |

- Effects on the direct target of an event run inside that event, which the protection plugins have already allowed or cancelled.
- Fallback for `APPLY_EFFECT` and `MOVE_ENTITY` where no hooked provider covers the place: `protection.unhooked-pvp-check`, default `probe` (one zero-damage, marked, cancellable event per pair, at most once per pair per second), or `deny`, or `allow`. The default is `probe` because a hostile aura reaching into an unhooked claim is the worse failure; the docs name its side effects and the two other settings.
- A hooked provider that throws: the action is denied, the error is logged once per provider, and diagnostics shows the provider as failed.
- Friendly or not is a separate relation provider: scoreboard teams built in, claim and party sources by beta demand.
- Explicit providers are added per plugin by beta demand (GW-49), each skipping the fallback for the places it covers.
Compatibility claims: the docs carry a table per protection plugin with what was tested on which version. A plugin not in the table is listed as untested, whatever the events would suggest.
Alternatives: per-plugin hooks for everything first (eight integrations before any server asks). Synthetic damage events for every secondary target, as first approved (side effects in other plugins, and the wrong question for non-damaging actions). Deny by default with no provider (auras and pulls would do nothing on most servers).
Consequences: Taffy's `RegionProvider` has no PvP or flag query; that is a TFY card raised when GW-47 starts. The six ally-dependent keys work on any server with teams, where CE needs a hook plugin for them to do anything.
Cards: GW-11, GW-47, GW-48, GW-49.

## ADR-012 Currencies

Status: approved by the owner 2026-12-14 as recommended. Card: GW-12.
Context: CE supports `Vault`, `XP_Level` and `XP_Total`; its defaults charge XP levels and pay the tinkerer in XP. The ecosystem rule is that economy access goes through Conduit, and ecosystem ADR-009 keeps Taffy's `EconomyProvider` as a compatibility utility for Vault-family servers. Slate chose Vault through Taffy for the same audience (SLATE-18, SLATE-37).
Decision: one internal `Currency` port. 1.0 sources: XP levels, XP points (exact vanilla point math, kept separate), and money through taffy-hooks `EconomyProvider` (Vault, VaultUnlocked, PlayerPoints, CoinsEngine). Conduit becomes a source behind the same port after 1.0 (GW-87). Glintwork stores no balances.
Alternatives: Conduit only (CE servers run Vault; a required second economy plugin is a reason not to switch). Both in 1.0 (two failure models to test before the first user).
Consequences: with Vault an ambiguous provider failure is an exception. That is the `PAYMENT_UNKNOWN` outcome of ADR-009: nothing given, nothing refunded, never retried, listed for an admin. A declined or completed result is taken from the provider's answer. PlayerPoints, which CE declined in CE-882, comes at no cost.
Amended 2026-12-14, amendment approved by the owner: outcomes aligned with the exchange coordinator in ADR-009.
Cards: GW-12, GW-33, GW-87.

## Research recommendations not adopted

| Research recommendation | Ruling | Reason |
| --- | --- | --- |
| Nine research cards before any code (R0) | Replaced by twelve decision cards and GW-15 | The audits on 2026-12-14 answered ENCH-001, 004 and 005 |
| Native versus metadata spike first (ENCH-006) | Decided on constraints, ADR-005 | A spike result would not change 1.0 |
| Config compiler, scheduler adapter, locale service, diagnostics, importer shape built in the plugin | Adopt Taffy, ADR-004 | They exist in Taffy 0.4.22 |
| Transaction planner and journal (ENCH-015, 016) | Replaced by no escrow plus an exchange coordinator, ADR-009 | Nothing is held; compensation and named outcomes are kept, the durable journal is not |
| World, container and third-party storage scanners; journaled apply (ENCH-038, 039) | Removed, ADR-006 | CE items are self-describing |
| CE fixture servers at 2.5.2, 2.8.1 and 2.9.0 | One 2.9.0 capture plus built fixtures for the two historical differences, GW-15 | The format is unchanged since 2.0.0 except the signed slot value and the cooldown path |
| Reproduce CE issues before design (ENCH-007) | Dropped as a phase | Closed CE issues are used as test ideas only; nothing is published about CE defects |
| 100-player benchmark rig with MSPT budgets (ENCH-049) | Built-in counters, repeatable engine timing tests and seven named live scenarios, GW-59 | Repeatable without a bot rig |
| Per-plugin protection hooks first (ENCH-019, 047) | Checks by action: real event paths first, providers by demand, ADR-011 | Hooks are added where a server asks, and compatibility is claimed per tested plugin |
| Kits decided in R3 (ENCH-051) | Approved for 0.4.0, ADR-010 | It determines who can switch at all |
| Modern weapons as a late engine card (ENCH-043) | Item groups in 0.1.0, GW-17 | It is configuration, not engine work |
| Property tests on an inventory model | Slot-level tests with taffy-gui `MenuTesting`, GW-45 | Fewer moving parts to model once escrow is gone |

## Independent review of 2026-12-14

An outside review of these documents raised seven concerns and one addition. Rulings by the lead, applied to the records above and to the cards named, and approved by the owner on 2026-12-14.

| Concern | Ruling | What changed | Cards |
| --- | --- | --- | --- |
| Going back to CE reads stale data; an emptied item falls back to old CE data (ADR-006) | Accepted, with a different mechanism than the marker proposed | Authority rules; mirror mode keeps CE data in step until finalize; empty state removes both formats; "rollback" now means a backup restore | GW-18, GW-19, GW-65, GW-71, gates GW-32 and GW-73 |
| Same tick is not atomic across inventory and economy (ADR-009, ADR-012) | Accepted in the light form proposed | Exchange coordinator with six outcomes, compensation, an admin review list | GW-33, GW-34, GW-41, GW-42, GW-69, gate GW-46 |
| Synthetic damage events are not permission queries (ADR-011) | Partially accepted | Checks by action; real damage, break, place and spawn paths; providers by demand; the probe kept only as a configurable fallback for non-damaging effects on secondary targets; per-plugin tested table | GW-47, GW-48, GW-49, gate GW-60; TFY card for a PvP query when GW-47 starts |
| Self-tagging does not stop cycles between enchantments (ADR-007) | Accepted | Execution context, generated events activate nothing by default, opt-in capped at one level, effect budget | GW-21, GW-23 |
| Release order: guards and coexistence too late; area effects before protection | Accepted, except Cactus and Rocket | GW-43 and GW-66 moved to 0.1.0; Paralyze, StormCaller and BattleCry moved to 0.3.0; a ten-key slice opens GW-24. Cactus needs only the generated-damage rule, now in GW-21, and Rocket needs only per-player state from the same card, so both stay | GW-24, GW-43, GW-54, GW-66 |
| One spark profile is not enough | Partially accepted | Counters in diagnostics from 0.1.0, repeatable engine timing and retained-state tests in CI, seven named live scenarios with recorded numbers. No bot rig | GW-28, GW-59, gates GW-60 and GW-80 |
| Paper 26.x narrows the market; a start on the floor build proves little | Accepted as a consequence; the decision stands | The floor is stated in the README and listings; CI compiles against the floor API; gates run feature checks on the floor build | GW-14, GW-31, GW-32, GW-74 |
| Bring five to ten exclusive enchantments before 1.0 | Partially accepted | Up to eight originals in 0.3.0, shipped as definition files with at most two new registered types and no engine change. Auto-reel stays out pending an AFK review. The larger packs stay after 1.0 | GW-90, GW-81, GW-82 |
| Keep explain in 0.1.0 | Accepted | Removed from the cut list; the trace is part of the pipeline card | GW-21, GW-28 |
| Historical CE fixtures | Partially accepted | Built fixtures for negative slot values and both cooldown layouts, since each is one integer or one path; a real 2.5.2 capture only if a backup exists | GW-15 |

Not adopted from the review: an explicit empty-state marker on items (the mirror removes the stale data instead and keeps items stackable), a `RECONCILIATION_REQUIRED` state separate from the unknown-payment state (both land in one admin list), and denying by default where no protection provider is hooked.
