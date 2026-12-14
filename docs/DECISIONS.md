# Glintwork decisions

Architecture decision records for Glintwork. Each record has a Plane card on the Glintwork board (GW) labelled `decision`. The owner approved all twelve on 2026-12-14: ADR-010 as option a, the others as recommended, with ADR-007 extended to require an engine that can grow.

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
Consequences: a server on CE 2.5.2 (1.21.1, Java 21) must update its server before switching. The importer still reads its data.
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

Status: approved by the owner 2026-12-14 as recommended. The key casing check in GW-15 still precedes GW-19. Card: GW-6.
Context: the research left the CE item layout unverified and designed for the worst case: scanners for player files, containers, vault plugins and auction plugins, an offline tool, a resumable journal and a verify step. The source read shows every CE item is self-describing in its own persistent data, and that the enchantment, book and dust formats are unchanged from `v2.0.0` (2023-07-25) to `v2.9.0`. `docs/PARITY.md` lists every key.
Decision: the item reader understands the CE keys as a second, read-only format. A CE item works in Glintwork wherever it turns up: a chest, a vault plugin, an auction listing, an offline player's inventory. When Glintwork changes such an item it writes its own data. The CE keys stay on the item until the operator runs finalize, after which they are removed as items are seen. There is no world scan, no offline file edit and no bulk conversion.
Alternatives: the research's scan, plan, apply, verify pipeline (cannot reach third-party storage, needs maintenance downtime, and its failure modes are the item loss it is meant to prevent).
Consequences:
- Rollback before finalize is removing Glintwork and restoring CrazyEnchantments: no CE key has been removed, and items Glintwork changed keep stale CE data that CE still reads.
- Third-party storage needs no adapters.
- Glintwork refuses to run effects while CrazyEnchantments is enabled, since both would act on the same items (GW-66).
- Lore-only items from before CE 2.0.0 are not read. CE has not read them since 2.0.0, and its one-item conversion command was removed in 2.6.0.
- `Limit_Reducer` is read as a signed integer: tags before 2.8.1 stored negative values for extra slots.
- The stored key casing (`crazyenchantments:crazyenchants`) is expected from Bukkit's lowercasing and is confirmed on a real item in GW-15 before GW-19 starts.
Cards: GW-6, GW-15, GW-19, GW-65, GW-66.

## ADR-007 Typed effect engine with built-in mechanics, built to grow

Status: approved by the owner 2026-12-14, with the owner's addition that the engine is designed to be expanded later. Card: GW-7.
Context: the research describes a general trigger, condition and effect pipeline with lineage, depth and fan-out budgets, stacking policies and formula evaluation. The audit of all 105 CE keys shows where generality pays and where it does not: 60 keys are a trigger, an optional chance and one or two simple effects; 45 need a mechanic with its own state or world access.
Decision: two tiers in one definition format.
- Declarative: `triggers` with typed `conditions` and typed `effects` and targets. This covers the 60 and is what server owners use to write their own.
- Built-in mechanics: a definition names a mechanic (`vein_break`, `area_break`, `tree_break`, `smelt_drops`, `pickup_drops`, `aura`, `summon`, `flight`, `rage`, `multi_arrow` and so on) and sets its typed options. The mechanic is Java.
There is no expression language, no command effect and no general recursion budget in 1.0. Damage dealt by an effect is tagged so it cannot trigger its own enchantment, and a mechanic that breaks blocks carries a re-entry guard.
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
Consequences: a new effect or mechanic is one class and one registration, with docs and validation generated; a new enchantment from existing parts is a file. The post-1.0 content packs (GW-81, GW-82) are the first test of the extension rules, and an expression form or third-party types can be added later without changing stored items or existing definition files.
Cards: GW-7, GW-16, GW-21, GW-23, GW-89.

## ADR-008 Parity follows intent, with differences listed

Status: approved by the owner 2026-12-14 as recommended. Card: GW-8.
Context: reading CE 2.9.0 found behaviour that differs from its own descriptions. These are code reads, not reproductions. Examples: the 2.9.0 loader puts `Chance-System.Increase` in the base and drops `Base` (fixed on `origin/main` after the tag); operators always pass chance rolls; the movement processor throws on armor without Angel, which stops HellForged, Implants, Commander and Nursery; the GreenThumb grow path, the Harvester area and the Tiller hydration do nothing; Recover and Revenge check the opposite player; Execute has no health check; two worn pieces with the same potion keep the first found.
Decision: the CE profile reproduces each enchantment as its description and default numbers state it. Stacking takes the highest level. Operators are not exempt from chance. Every difference from observed CE behaviour is a row in `docs/PARITY.md` and on the docs differences page. The duplicate keys stay separate ids sharing one effect. A server's edited CE values are imported as written.
Alternatives: bug-for-bug parity (reproduces defects upstream is already fixing). Merging duplicates (an item would lose an enchantment id).
Consequences: a player may see an enchantment start working after the switch. That is stated in the migration guide, not hidden.
Cards: GW-8, GW-24, GW-58.

## ADR-009 No escrow

Status: approved by the owner 2026-12-14 as recommended. Card: GW-9.
Context: the research specifies a planner and commit abstraction for every write, transaction ids, compensation, a durable recovery journal and an adversarial test matrix. The CE reports behind it (CE-2, CE-68, CE-868, CE-4, CE-119) share one cause: a menu or a task holds the player's items or has taken payment while the outcome is pending. CE's blacksmith and tinkerer hold items in a menu; its scrambler removes the book for the length of an animation; its protection crystal holds drops in memory between death and respawn.
Decision: no Glintwork menu, task or map ever holds a player's item.
- Books, dust, scrolls and crystals act in place in the click event.
- The blacksmith and the tinkerer are selection menus: the player clicks items in their own inventory, the menu shows copies, confirm rechecks the exact slots and consumes from them in one tick.
- The scrambler writes its result to the book's slot first and animates copies.
- Protection crystals use Paper's kept-items list on death.
- A purchase checks capacity (`InventoryFit`), withdraws, and gives in the same tick. A result that is not a completed move gives nothing. An exception gives nothing and logs player, amount, currency and item.
Alternatives: the planner and journal (large, and still exposed to the windows it guards). Asking Taffy for input-slot menus (taffy-gui cancels every click by design; an input slot reintroduces escrow).
Consequences: the selection flow differs from CE's put-items-in-the-menu flow; the migration guide says so. taffy-gui is enough as it is. The remaining risk is a click race inside one tick, covered by GW-45.
Cards: GW-9, GW-38, GW-40, GW-41, GW-42, GW-45.

## ADR-010 Kits

Status: approved by the owner 2026-12-14, option a. Card: GW-10.
Context: CE GKits are a kit menu with per-kit permissions and cooldowns. `GKitz.yml` writes kit items as option strings; `Data.yml` stores cooldown end times in epoch milliseconds, under `Players.<uuid>.GKitz.<kit>` through 2.8.1 and `<uuid>.GKitz.<kit>` at 2.9.0. A server that uses GKits cannot remove CE until something gives those kits, and CE cannot stay installed beside Glintwork (ADR-006). The research defers the question to R3.
Decision: minimal kits ship in 0.4.0: kit files, menu, per-kit permissions, cooldowns in taffy-storage, a display-only preview, and an importer for `GKitz.yml` and both `Data.yml` layouts.
Alternatives: no kits, with a give command for other kit plugins and GKits named as a blocker in the import report (leaves CE's core factions audience unable to switch). Kits after 1.0 (same gap at the stable release).
Consequences: taffy-storage joins the Taffy modules in ADR-004, with SQLite as the default. `/gkitz` is among the CE aliases in GW-67. Kits stay minimal: no kit editor, no gems, no kit economy in 1.0.
Cards: GW-10, GW-68, GW-69.

## ADR-011 Protection by event probe, relations by provider

Status: approved by the owner 2026-12-14 as recommended. Card: GW-11.
Context: the research proposes a protection service that resolves actor, victim, block and action through hooks, WorldGuard first and others by demand, failing closed when a hook errors. Taffy's `RegionProvider` covers WorldGuard only. CE 2.9.0 integrates eight protection and claim plugins through its own support classes and uses them for two different questions: may this happen here, and are these two players friendly.
Decision: split the two questions.
- May this happen: effects on the direct target run inside an event that protection plugins already allowed. Every extra block is broken through the player break path, one cancellable event each. Before an effect lands on any other entity, a cancellable damage event is fired for that pair. Any protection plugin vetoes without a hook.
- Are they friendly: a relation provider with scoreboard teams built in, and claim or party sources added by beta demand (GW-49).
Alternatives: per-plugin hooks first (eight integrations to match CE before any server asks, each a place for CE-958 style null errors).
Consequences: a protection plugin that does not listen to break or damage events is not respected; none of the eight is known to work that way, and GW-47 tests WorldGuard at region borders. Synthetic events can confuse logging and anti-cheat plugins; breaks use the real player break path and probes are marked. The six ally-dependent keys work on any server with teams, where CE needs a hook plugin for them to do anything.
Cards: GW-11, GW-47, GW-48, GW-49.

## ADR-012 Currencies

Status: approved by the owner 2026-12-14 as recommended. Card: GW-12.
Context: CE supports `Vault`, `XP_Level` and `XP_Total`; its defaults charge XP levels and pay the tinkerer in XP. The ecosystem rule is that economy access goes through Conduit, and ecosystem ADR-009 keeps Taffy's `EconomyProvider` as a compatibility utility for Vault-family servers. Slate chose Vault through Taffy for the same audience (SLATE-18, SLATE-37).
Decision: one internal `Currency` port. 1.0 sources: XP levels, XP points (exact vanilla point math, kept separate), and money through taffy-hooks `EconomyProvider` (Vault, VaultUnlocked, PlayerPoints, CoinsEngine). Conduit becomes a source behind the same port after 1.0 (GW-87). Glintwork stores no balances.
Alternatives: Conduit only (CE servers run Vault; a required second economy plugin is a reason not to switch). Both in 1.0 (two failure models to test before the first user).
Consequences: with Vault an ambiguous provider failure is an exception; Glintwork gives nothing and logs it. PlayerPoints, which CE declined in CE-882, comes at no cost.
Cards: GW-12, GW-33, GW-87.

## Research recommendations not adopted

| Research recommendation | Ruling | Reason |
| --- | --- | --- |
| Nine research cards before any code (R0) | Replaced by twelve decision cards and GW-15 | The audits on 2026-12-14 answered ENCH-001, 004 and 005 |
| Native versus metadata spike first (ENCH-006) | Decided on constraints, ADR-005 | A spike result would not change 1.0 |
| Config compiler, scheduler adapter, locale service, diagnostics, importer shape built in the plugin | Adopt Taffy, ADR-004 | They exist in Taffy 0.4.22 |
| Transaction planner, journal, compensation (ENCH-015, 016) | Removed, ADR-009 | Nothing is held, so nothing needs recovery |
| World, container and third-party storage scanners; journaled apply (ENCH-038, 039) | Removed, ADR-006 | CE items are self-describing |
| CE fixture servers at 2.5.2, 2.8.1 and 2.9.0 | One 2.9.0 capture, GW-15 | The format is unchanged since 2.0.0 |
| Reproduce CE issues before design (ENCH-007) | Dropped as a phase | Closed CE issues are used as test ideas only; nothing is published about CE defects |
| 100-player benchmark rig with MSPT budgets (ENCH-049) | One spark profile, GW-59 | A bot rig is a project of its own |
| Per-plugin protection hooks first (ENCH-019, 047) | Event probes first, ADR-011 | Covers every protection plugin at once |
| Kits decided in R3 (ENCH-051) | Approved for 0.4.0, ADR-010 | It determines who can switch at all |
| Modern weapons as a late engine card (ENCH-043) | Item groups in 0.1.0, GW-17 | It is configuration, not engine work |
| Property tests on an inventory model | Slot-level tests with taffy-gui `MenuTesting`, GW-45 | Fewer moving parts to model once escrow is gone |
