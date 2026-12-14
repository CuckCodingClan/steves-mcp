# Tool catalog

All tools are read-only (`readOnlyHint: true`). Names and arguments are `snake_case`; every input
schema is `type: object`, `additionalProperties: false`, with an explicit `required` list.
Positions are integers `x`, `y`, `z` plus `dimension` (registry id, default
`minecraft:overworld`). Items, blocks and fluids are registry ids.

Common result conventions:
- Lists come as pages: `items`, `total`, `offset`, `has_more`. `limit` defaults to 50, max 200.
- An item stack is `{ "item": "minecraft:diamond", "count": 64 }`, plus `"name"` (cleaned) only
  when it has a custom name, and `"components"` (a short summary such as enchantments, damage,
  stored energy) when `detail: true` is passed.
- A block that is in an unloaded chunk answers `{ "loaded": false }`.
- Any answer that contains player-written text has `"untrusted": true`.
- `skipped` (integer, only present when above 0): list elements left out because the game threw
  while reading them (for example an odd modded item or block entity). One bad element never fails
  a whole list; totals and paging may still count the skipped ones. Registry ids that a mod never
  registered appear as `unregistered:<java class name>`.

## Which tool for which question

Typical player questions and the tool chain that answers them. Tools marked *(planned)* are not on `main`
yet; a client should only use tools that `tools/list` shows. Item names in a question ("iron", "ME
controller") become ids with `resolve_item` first.

| Question | Tools |
|---|---|
| Where is my X? How much X do we have? | `resolve_item` → `find_item_everywhere` (player or position) |
| What is in this chest / drawer / machine? | `read_container`; nearby blocks: `find_containers`, `find_item` |
| What is in my network? Which networks are near me? | `list_networks` → `ae2_list_items` / `rs_list_items` / `mek_qio_items` at the reported position |
| How many X are in the ME / RS system? | `ae2_get_item` / `rs_get_item` (any block of the network) |
| What is the system crafting? Can it autocraft X? | `ae2_crafting_jobs` / `rs_crafting_jobs`; `ae2_list_craftables` / `rs_list_craftables` |
| Can I craft X? What is missing? | `check_craft` (player, network or `source: around`); recipe detail: `get_recipes` |
| How much power do we have? | `energy_overview`; Flux Networks: `flux_list_networks` → `flux_network_info` *(planned)* |
| Is my Mekanism machine / induction matrix running? | `mek_read_block` |
| Why is the server lagging? | `tick_report`, then `server_info` for TPS per dimension |
| Who owns this place? Is it force-loaded? | `who_owns_here`; `ftb_claim_at`, `ftb_team_claims` |
| What is in my inventory / backpack? | `get_player_inventory`, `read_backpack` |
| Where is player Y? When was Y last online? | `get_player` (online), `get_offline_player` (offline) |
| Who is online? | `list_players` |
| What does my colony need? Why is the builder stuck? | `colony_list` → `colony_requests` (`group_by: item`), `colony_work_orders`; `colony_needs` *(planned)* |
| How is my colony doing? | `colony_info`, `colony_citizens`, `colony_buildings` → `colony_building`, `colony_research` |
| Which quests can I do next? | `ftb_quest_progress` (player), then `ftb_quest` for one quest |
| Which team is Y in? | `ftb_list_teams`, `ftb_team` (player) |
| Where is the nearest waystone? | `nearest_waystone`, `list_waystones` *(planned)* |
| What block is this? What is around me? | `get_block`, `query_blocks` (small box or player radius), `list_entities` |
| What happened in chat? Who died? | `read_events` (keep the cursor) |
| Did a mod throw errors? | `read_log` (`level: ERROR` or `search`) |
| Is mod Z installed? What is the time / weather? | `list_mods`; `get_world_state` |

An answer with `"loaded": false` means the chunk is not loaded: the contents are unknown, not empty.

## Server and world (always available)

| Tool | Arguments | Returns |
|---|---|---|
| `server_info` | optional `all_dimensions` (default false) | Minecraft, NeoForge and mod version, uptime, player count, list of loaded integrations, and TPS and MSPT per dimension, slowest (highest MSPT) first: the 10 slowest unless `all_dimensions` is true; `dimension_count` is the number of loaded dimensions |
| `list_players` | optional `offset`, `limit` | online players: name, UUID, dimension, x/y/z, game mode, health (2 = one heart), food (0–20), paged by name then UUID |
| `get_player` | `player` (online name or UUID) | one online player: the above plus XP level, effects (ticks), `spawn` (null if unset), `held_item` (main hand stack, null if empty), `biome` id, `claim` (FTB team, force-loaded; null if unclaimed or FTB Chunks absent) and `colony` (id, name, owner; null). Claim and colony come from `OwnershipProvider`s |
| `get_offline_player` | `player` (offline name or UUID) | UUID, last x/y/z and dimension, `last_seen` (ISO-8601, file mtime), health, XP level, `inventory` (20 largest stacks, with saved slot), `inventory_total`, `inventory_truncated` when cut, `spawn` (saved respawn point or null), `play_time_ticks` and `deaths` (from `world/stats/<uuid>.json`, null if absent) and `ender_chest_count` (occupied slots). Online players must use `get_player` |
| `get_player_inventory` | `player` (online name or UUID), optional `detail` | main inventory, armour, offhand, ender chest (occupied slots only), and `curios`: occupied Curios slots as `{slot_type, index, item, count, kind, ...}` (equipped stacks, not cosmetic ones). `curios` is left out when Curios is not installed. Backpacks: `read_backpack` |
| `list_mods` | optional `search`, `offset`, `limit` | loaded mods: id, name, version |
| `list_registry` | `registry`, optional `search`, `offset`, `limit` | ids in a registry (items, blocks, fluids, entity types...); `search` matches ids; `name_search` (item/block/fluid registries) matches English display names, ranked, and adds `name` to each row |
| `resolve_item` | `text`, optional `kind` (item\|block\|fluid), `limit` (default 5, max 25) | item name to ids: `matches` of `{id, name, kind, mod}` ranked exact name > prefix > word > substring, plus `total`, `has_more`, `truncated_reason`. Names from the server's en_us language map |
| `who_owns_here` | `x,y,z`+`dimension` or `player` | `claim` (`team`, `team_id`, `force_loaded`) and `colony` (`id`, `name`, `owner`), each null when none; `chunk_loaded`; colony unknown in unloaded chunks |
| `get_world_state` | optional `dimension`, `include_rules` (default false) | time in ticks, day, weather, difficulty; `game_rules` only with `include_rules: true` |
| `get_block` | position | block id, block state properties, block entity type, whether it has an item, fluid or energy handler |
| `query_blocks` | box `min_x`..`max_z` and optional `dimension`, **or** online `player` (name or UUID) and optional `radius` (1–15 blocks, default 8); optional `block`, `detail`, `offset`, `limit` | non-air blocks in a loaded box (max 32768 positions); `total`, `offset`, `has_more`, `scanned`. Non-default state properties only with `detail: true` |
| `list_entities` | position **or** online `player` (name or UUID), `radius` (1–64 blocks), optional `type`, `offset`, `limit` | entities nearest first (ties by UUID), dimension, `total`, `offset`, `has_more` |
| `read_log` | optional `lines` (default 20, max 200; above 50 needs `level` or `search`), `level`, `search` | newest matching server log lines, up to 400 code points each; `matched` in the scanned tail, `truncated` and `truncated_reason` when limited by the byte or line budget |
| `read_events` | optional `after`, `run`, `limit` | chat, join, leave, death and advancement events since a cursor: `events` (sequence, time, type, player, text), `cursor`, `latest`, `run` (random per server start), `dropped`, `reset`, `has_more`. Newest 500 kept in memory; a cursor from another run or ahead of the feed answers `reset: true` with the newest events |
| `get_recipes` | `item`, optional `type` (recipe type or serializer id), `offset`, `limit` (default 5) | recipes indexed by output, sorted by recipe id; `total`, `offset`, `has_more`. Rows show id, type, ingredients (first 5 alternatives per ingredient and known tags), result, and `result_count` (null if unknown for an inferred output). `result_inferred: true` marks a codec-derived match; `ingredients_truncated` indicates the 32-ingredient cap |

`get_offline_player` reads `<overworld save>/playerdata/<uuid>.dat` directly; it does not load a player or
run data migration. Names come from the server's saved `usercache.json` or, in offline mode, the exact-case
vanilla offline UUID. If the name is no longer cached, supply the UUID. `last_seen` is the save time,
not a login/logout event timestamp. Inventory summaries do not expand nested items or include custom names.

`read_log` exposes text written by mods, not just vanilla. It strips terminal escapes and invisible controls
and masks common credentials, Discord webhooks, IPs and home paths. This is best-effort redaction, not a
secrecy guarantee; operators can disable the tool with `disabledTools`. Filters match only cleaned lines in
the last 256 KiB. Both `read_log` and `read_events` run without submitting work to the game thread.

The recipe index is built at server start and refreshed on NeoForge 21.1's `OnDatapackSyncEvent` when
`getPlayer() == null` (the post-reload broadcast, not a player join). Recipes without a direct item output
are inferred from encoded `id`/`item` fields under result/output keys. Dynamic outputs and unsupported
codec shapes may still be missing. `incomplete_recipes`, when present, counts unresolved or capped
recipes across the index, not missing matches for the requested item.

## Containers (always available)

Uses NeoForge's item, fluid and energy capabilities, so it works for vanilla chests, barrels,
shulker boxes, Sophisticated Storage chests and barrels, Functional Storage drawers, Mekanism
bins and tanks, machines and most other modded blocks.

| Tool | Arguments | Returns |
|---|---|---|
| `read_container` | position, optional `side` (`down`..`east`, default no side), `detail`, `offset`, `limit` | `block`, `side`, `aggregate`, `slots`, `stacks` (non-empty slots: `slot`, `item`, `count`, `slot_limit` when above 64) with paging, fluid `tanks`, `energy` (`stored`, `capacity`, or null). Real counts above 64 (drawers, bins). `detail: true` adds custom item names (cleaned, answer `untrusted: true`) |
| `find_containers` | position, `radius` (1-32), paging | blocks with an item handler in loaded chunks: position, `block`, `distance`, `slots_used`, `slots_total`; nearest first; `scanned` and `truncated` (at most 2048 block entities are looked at) |
| `find_item` | position, `radius` (1-32), exactly one of `item` or `tag` (no `#`), paging | containers holding the item, each with `count`, nearest first, plus `total_count` over all containers |
| `read_backpack` | `player` (online), optional `slot` (inventory slot), `detail` | group `backpacks`, on when Sophisticated Backpacks is loaded. Each backpack in the inventory and (Curios loaded) Curios slots: `location`, `slot`, `item`, `opened`, `stacks`, `upgrades` (item ids). A never-filled backpack answers `opened: false` and no stacks; nothing is created |

Aggregators are left out of `find_containers` and `find_item` so nothing is counted twice: Functional Storage
drawer controllers and Sophisticated Storage controllers and IO blocks (matched by block id). They stay readable with
`read_container` (`aggregate: true`). A double chest is listed once. Ender drawers sharing a frequency share one
handler and are counted once. Not done: Mekanism bins' locked-but-empty item, Functional Storage locked-empty drawers.

## Energy overview (always available)

Group `energy`. FE capabilities of loaded block entities in range, Mekanism strict energy (Joules to FE through
Mekanism's conversion; one entry per formed multiblock such as an induction matrix) and AE2 grid energy (one entry
per grid) when those mods are loaded. A block counted by Mekanism or AE2 is not counted again as FE.

| Tool | Arguments | Returns |
|---|---|---|
| `energy_overview` | position or `player`, `radius` (1-64, default 32), `limit` (1-50, default 10) | `totals` (`stored_fe`, `capacity_fe`, `entries`), `groups` (`storage` = capacity >= 1M FE or id has battery/cell/cube/capacitor/energy_storage/induction/matrix, `generators` = extract only, `machines`; each `count`, `stored_fe`, `capacity_fe`), `top_storages` (position, `block`, `source`, FE, `distance`), `top_storages_total`, `not_counted` (Flux Networks blocks, with a hint to use `flux_*`), `sources_unavailable`, `scan` |

Safety: loaded chunks only, capability lookups only when the 8 neighbour chunks are loaded; capped at 4096 block
entities, 2000 entries, 200000 units and 40 ms (`scan.truncated_reason`).

## Flux Networks (`fluxnetworks`, 8.0.0)

Group `flux`. Read from the server's existing network manager; nothing is created (before Flux Networks has
loaded its saved data the tools answer an error to retry). Passwords and member lists are never returned, only
`member_count`. Network names, owner names and connection names are player-written: cleaned, `untrusted: true`.
Energy is FE; `input_fe_per_tick`/`output_fe_per_tick` are Flux's own 1-second averages of what plugs take in
and points give out, `stored_fe`/`buffer_fe` its 1-second statistics of loaded storages and device buffers.

| Tool | Arguments | Returns |
|---|---|---|
| `flux_list_networks` | optional `search` (network or owner name), `offset`, `limit` | page of networks by id: `id`, `name`, `color` (`#RRGGBB`), `owner` (`id`, `name`), `security` (`public`, `encrypted`, `private`), `member_count`, `connections` (all, loaded or not), `loaded_connections`, `loaded_by_type` (plug, point, storage, controller), `stored_fe`, `capacity_fe` (loaded storages), `buffer_fe`, `input_fe_per_tick`, `output_fe_per_tick`, `average_tick_micros`, `counts_truncated` when the capacity sum stopped at 1000 storages; `unit: FE` |
| `flux_network_info` | exactly one of `network_id`, `network` (exact name, ignoring case; several matches list their ids) or `x/y/z` (+`dimension`) of any Flux block; optional `type` (`plug`, `point`, `storage`, `controller`), `offset`, `limit` | the list row plus `connection_rows` sorted by type, then dimension and position: `type`, `x/y/z`, `dimension`, `chunk_x/chunk_z`, `chunk_loaded`, `block` (loaded only), `name`, `priority`, `surge`, `limit_fe_per_tick` (null when the limit is disabled), `limit_disabled`, `transfer_last_tick_fe` (plug: received, point: negative = sent, storage: added minus removed), `buffer_fe` or for storage `stored_fe` and `capacity_fe` (null when unloaded), `forced_loading`; paging `total`, `offset`, `has_more`; `truncated`/`truncated_reason` above 2000 connections |

A position in an unloaded chunk answers `loaded: false`; a non-Flux block or a Flux block without a network is an
error. Unloaded connections show the values saved when their chunk unloaded. Not read: network members, wireless
charging settings, per-player access.

## Storage search (always available)

One call over every storage near a point or player, with network contents counted once. Group `storage`; AE2,
Refined Storage, QIO and drawer controllers are included when their mod is loaded. Radius up to 64.

| Tool | Arguments | Returns |
|---|---|---|
| `list_networks` | position or `player`, `radius` (1-64, default 32), optional `kind` (`ae2`, `rs`, `qio`, `controller`), `limit` (1-100, default 50) | `networks` (`id`, `kind`, nearest member `x/y/z`, `distance`, `members_seen`, `online`, `storage_links`, kind facts), `contained` (systems mounted in another), `total`, `has_more`, `sources_unavailable`, `scan`. Any member position works for `ae2_*`, `rs_*`, `mek_qio_*` |
| `find_item_everywhere` | position or `player`, `radius`, exactly one of `item` or `tag`, `sort` (`count`, `distance`), `limit` (1-100, default 20) | `total`, `sources` (one row per network or `containers`), `not_counted` (offline or included in another), `locations` (containers, with `via` and `link` when a network already shows them), `locations_total`, `has_more`, `uncertain`, `overlaps`, `approximate`, `sources_unavailable`, `scan` |

Rules: a network count covers the whole network, also outside the radius. A chest behind an AE2 storage bus, RS
external storage or a drawer controller is listed with `via` and not added again. A container in two counted systems
is subtracted once (`overlaps`, `approximate: true`; a bus partition that hides the item makes the correction too
large). A storage bus whose target side cannot be told is `uncertain`: counted, may be too high. An unpowered AE2 or
unpowered RS network is `not_counted` and its links are ignored. Network ids (`ae2#1`) are valid for one answer only.
Safety: only loaded chunks (and chests whose 8 neighbour chunks are loaded), loot containers that were never opened
are skipped, no block entity means no capability lookup, work is capped (4096 block entities, 200000 units, 40 ms;
`scan.truncated_reason`). Items only (no fluids or chemicals), items inside items are not opened. QIO frequency
names are player text: cleaned, answer `untrusted: true`.

## Crafting check (always available)

Group `crafting`. Recipes come from the same snapshot as `get_recipes`; stock from the chosen source.

| Tool | Arguments | Returns |
|---|---|---|
| `check_craft` | `item`, optional `count` (default 1), optional `recipe` id (default: the item's own crafting recipe, e.g. `minecraft:chest`, then other crafting recipes; decompress/uncraft recipes last), a source: `x/y/z` (+`dimension`) of any AE2 or RS network block, or `player` (inventory + offhand), or `source: around` with `x/y/z` or `player` and `radius` (1-64, default 16; chests, drawers and networks via the `find_item_everywhere` engine) | `recipe` (`id`, `type`, `result_count`), `crafts`, `produces`, `ingredients` (`options` first 5 ids, `alternatives`, `tags`, `needed`, `have`, `missing`, and for a network `craftable_by_network`), `can_craft`, `max_crafts`, `max_items`, `source`, `levels: 1`, `approximate`, `recipes_total`, `other_recipes` |

One level only: a missing ingredient is not expanded into its own recipe, and `craftable_by_network` only says a
pattern exists. Identical ingredient slots are added up (stick: 2 planks per craft). An ingredient with tags counts
every item of its tags (at most 256 per tag); two different ingredient rows that accept the same item are counted
separately (`approximate`). Item stock only, exact item ids (components ignored). Player and network sources need an
online player and a powered, booted network (an error names `list_networks` / `rs_network_info` otherwise); the
`around` source runs at most 24 searches per call and reports `approximate` when a search was cut.

## Applied Energistics 2 (`ae2`)

A network is addressed by the position of any block that belongs to it (controller, drive, cable,
terminal, interface). A position in an unloaded chunk answers `loaded: false`. A position that is not an AE2 block,
or an empty grid, is an error (`ToolNotAvailable`). `ae2_network_info` still answers for an unpowered or booting
network (`powered`, `booting` say so); the tools that read storage, patterns or CPUs fail with a clear message then.

Amounts are `long`. Items are counted in items, fluids and chemicals in **mB**; other types use
AE2 raw units. Non-item rows carry `unit`. `kind` is `item`, `fluid`, `chemical` (key type id contains `chemical`, for
example Applied Mekanistics) or `other`; `key_type` is the AE2 key type id (`ae2:i`, `ae2:f`, ...). Stacks with
different components (NBT, custom names) are separate entries (`has_components`); such entries and CPU names are
player-written and the answer is marked `untrusted`.

| Tool | Arguments | Returns |
|---|---|---|
| `ae2_network_info` | position | `online` (powered and not booting), `powered`, `booting`, `controller_state`, `channel_mode`, `channels_used` (no grid-wide maximum exists in the API), `energy` (stored/max in AE and FE, idle/average usage and injection in AE per tick), `drives`, `cells`, `stored_key_types`, and `item_storage`, `fluid_storage`, `other_storage` each with `cells`, `total_bytes`, `used_bytes` (null when AE2 internals cannot be read), `cells_without_byte_info` (creative and third-party cells) |
| `ae2_list_items` | position, optional `search` (registry id only, not display names), `kind`, `sort` (`count` default, highest first, or `name` = id order), `craftable` (only craftable), `offset`, `limit` | paged stacks: `kind`, `key_type`, `item`, `count`, `unit`, `name`, `has_components`, `craftable` |
| `ae2_get_item` | position, `item` (registry id), optional `kind` (auto-detected when omitted) | `count` summed over all variants of the selected kind, `variants`, `craftable`, `patterns`, `name` |
| `ae2_list_craftables` | position, optional `search` (registry id), `kind`, `offset`, `limit` | paged keys the network has a pattern for, sorted by id, with `patterns` |
| `ae2_crafting_jobs` | position | `cpus` (index, name, busy, storage bytes, co-processors, selection mode, has_job) and `jobs` (`item`, `count`, `progress_percent`, `elapsed_seconds`); AE2 does not report real progress item counts and hides unpowered CPUs |

AE2, RS and QIO storage lists default to 25 rows (max 200, max offset 10,000). If the scan
hits 20,000 entries or its time budget, `truncated_reason` explains why; `total` and the page then
cover only the portion scanned. AE2 may rebuild its own inventory cache before scanning.

Not done: searching display names, and per-item NBT detail. `used_bytes` reads AE2's internal `BasicCellInventory`.

## Refined Storage 2 (`refinedstorage`, 2.0.9)

A network is addressed by the position of any block that belongs to it (controller, disk drive, cable, grid,
autocrafter...). The network is looked up again on every call. A block that is not an RS block, or whose
network is not initialised yet (right after placing it), gives an error result.

| Tool | Arguments | Returns |
|---|---|---|
| `rs_network_info` | position | `online`, `energy` (`stored_fe`, `capacity_fe`, both null if `infinite`; `usage_fe_per_tick`), `controllers`, `storage_nodes`, `resource_types_stored`, `item_storage` and `fluid_storage` (`used`, `total`, `unlimited`), `patterns`, `craftable_resources`, `running_tasks` |
| `rs_list_items` | position, optional `search` (id), `kind` (`item`, `fluid`, `chemical`, `other`), `sort` (`count` desc, default, or `name`), `craftable`, `offset`, `limit` | page of `{kind, item, count, unit?, craftable, has_components, name?}`; fluids/chemicals in mB; component variants are separate and custom names are cleaned and marked untrusted |
| `rs_get_item` | position, `item` (id), optional `kind` | `item`, `kind`, `count` summed over variants of one kind, `unit` for non-items, `variants`, `craftable`, `patterns`; specify kind when ids are shared |
| `rs_list_craftables` | position, optional `search`, `offset`, `limit` | page of `{kind, item, patterns}`: everything some autocrafter pattern outputs |
| `rs_crafting_jobs` | position | `jobs` (max 100): task `id`, `kind`, `item`, `count`, `state`, `progress_percent`, `start_time_millis`, `rejected_items`, `missing_items`, `locked_items`; plus `total`, `has_more` |

Not available in Refined Storage 2.0.9, so not answered: crafting CPUs (RS2 has none), ETA, elapsed time,
who started a task, the list of missing or used items of a task, history of finished tasks, channels.
`missing_items` counts the task items RS flags as not found; it is not an item list. Storage `used`/`total`
count only active drives and storage blocks; an external storage block is not counted separately.

## MineColonies (`minecolonies`)

Colony ids are only unique per dimension in MineColonies, so every tool that takes `colony` also
takes an optional `dimension`; it is needed only when the id exists in several dimensions (the
answer says so). Colony, citizen, building and requester names are player-written: cleaned, and the
answers carry `"untrusted": true`. Nothing is loaded or created: colonies are read from existing
save data only. A colony id that does not exist answers "not available", pointing at `colony_list`.

| Tool | Arguments | Returns |
|---|---|---|
| `colony_list` | optional `owner` (exact player name, case-insensitive), `offset`, `limit` | colonies: id, name, dimension, town hall `x`/`y`/`z`, owner, citizen count, happiness (0–10) |
| `colony_info` | `colony`, optional `dimension` | overview: citizens, max citizens, style, active, under attack, raided, day, happiness factors (modifier name and number of citizens), number of buildings, open requests and work orders, research in progress |
| `colony_citizens` | `colony`, optional `dimension`, `job`, `status_filter`, `detail`, `offset`, `limit` (default 25, max 200) | compact rows by default: id, name, job, happiness, status, `job_status` (`IDLE`, `WORKING`, `STUCK`), sick, workplace type. `detail: true` adds workplace and home position, skills, health (`null` when the citizen entity is not loaded), saturation, asleep, position. `job` is a text filter on the job id. `status_filter`: `idle` (has a job, `job_status` not `WORKING`), `sick`, `hungry` (saturation below MineColonies' low mark, 6), `homeless` (no home building), `unemployed` (adult without a job); combines with `job` |
| `colony_buildings` | `colony`, optional `dimension`, `type`, `offset`, `limit` | buildings: type, schematic, name, level, max level, hut `x`/`y`/`z`, style, assigned workers, built, upgrading (an upgrade work order exists) |
| `colony_building` | `colony`, optional `dimension`, `x`, `y`, `z` of the hut | the building as above plus items stored in its racks (`item`, `count`; loaded racks only; `racks`, `racks_scanned`, `racks_not_loaded`, `racks_missing`) and up to 20 open requests. Open requests are read from the existing request store only; if it does not exist they are skipped with `truncated_reason: request_store_unavailable` (nothing is created) |
| `colony_requests` | `colony`, optional `dimension`, `state` (`open` default, `in_progress`, `all`), `group_by` (`none` default, `item`), `offset`, `limit` | requests: id, state, kind, requester (name, building type, `x`/`y`/`z`), description, `tag`, requested stacks (`item`, `count`, `kind`, optional `name`), `amount`. No expensive display-stack expansion is done and no second copy of the request is returned. `group_by: item` sums the open (or chosen state) requested item counts per item id; requests that name a tag, several alternatives or a tool are not assigned to an item and are counted in `ungrouped_requests`. The request index scan is bounded; a cut sets `truncated` and `truncated_reason` |
| `colony_work_orders` | `colony`, optional `dimension`, `all_items` (default false), `offset`, `limit` (default 10) | work orders: type, building, `x`/`y`/`z`, current and target level, claimed builder, stage, `missing` items still short, biggest shortfall first (`item`, `kind`, `count` short = needed − available − in delivery, `needed`, `available`, `in_delivery`, `availability`; at most 20, `missing_total`, `truncated_reason: missing_resource_limit`). `all_items: true` lists covered items too (`count` 0, last). `missing` is `null` with a `missing_note` when unclaimed or when MineColonies internals changed. The list is the claiming builder hut's current resource list |
| `colony_research` | `colony`, optional `dimension` | finished research ids (first 100, with the total) and running research with progress and required time |
| `colony_needs` | exactly one of `colony` (with optional `dimension`), `owner` (player name; must own exactly one colony, else the error lists the ids) or `player` (online; the colony whose claimed chunk they stand in) | `id`, `name`, `dimension`, `owner`, and `needs` in importance order: `builder_resource` rows (`item`, `kind`, `count` short summed over builder huts, each hut counted once, `work_orders` ids, at most 5; at most 20 rows), then `request` rows (open requests summed by item as in `group_by: item`, `also_builder_resource` when the item is also on a builder list; at most 20), then `citizens` rows (`problem` `sick`, `hungry`, `homeless`, `idle`, `unemployed` with `count` > 0 and the `next` call). Also `builder_items_total`, `requested_items_total`, `ungrouped_requests`, `work_orders`, `work_orders_unreadable` (claimed orders whose builder list could not be read). Cuts: `truncated_reason` lists `work_order_limit` (first 50 orders read), `builder_item_limit`, `request_item_limit` and request-scan reasons |

## FTB Teams, Chunks and Quests (`ftbteams`, `ftbchunks`, `ftbquests`)

Three groups, one per mod, each switched off when its mod is missing: `ftbteams` (`ftb_list_teams`,
`ftb_team`), `ftbchunks` (`ftb_claim_at`, `ftb_team_claims`), `ftbquests` (`ftb_quest_progress`, `ftb_quest`).
Team names, player names and quest titles are player-written: cleaned, and the answer has `"untrusted": true`.
Quest titles also lose their `&` colour codes. The tools only read: they never create a team, claim data or quest
progress entry.

A `team` argument is a team id (uuid), a short name (`Name#1a2b3c4d`, unique), or a display name (exact, ignoring
case). If a display name fits several teams the error lists their ids. `player` is a player name or uuid and means
that player's effective team (the party if they are in one).

| Tool | Arguments | Returns |
|---|---|---|
| `ftb_list_teams` | optional `search` (name, short name or id), `offset`, `limit` | page of teams: id, name, short_name, type (`player`, `party`, `server`), owner (id, name; null for server teams), member_count |
| `ftb_team` | exactly one of `team` or `player`, optional `offset`, `limit` | the above plus description, color, free_to_join and paged `members` (id, name, rank, online); `total`, `offset`, `has_more` refer to members |
| `ftb_claim_at` | online `player` (name or UUID), **or** block `x`, `z` and optional `dimension` (`y` accepted but ignored) | `chunk_x`, `chunk_z`, `block_x`, `block_z` (minimum corner), `claimed`; if claimed: owner team, `force_loaded`, `actually_force_loaded` (flag set and team may force-load offline), `claimed_at_ms`, `force_loaded_since_ms` (epoch ms). Does not load chunks |
| `ftb_team_claims` | exactly one of `team` or `player`, optional `detail` (default false), `offset`, `limit` | `claimed_total`, `force_loaded_total`, `dimensions` with claimed and force-loaded counts and inclusive `bounds` (`min_chunk_x`, `max_chunk_x`, etc., and matching `min_block_x`, `max_block_x`, etc.). `limits`: exempt (server teams), max_claims, max_force_loads, extra_claims, extra_force_loads, offline_force_loading. With `detail: true`, also a global `chunks` page (dimension, chunk coordinates, block corner, force_loaded) sorted by dimension then chunk X and Z |
| `ftb_quest_progress` | exactly one of `team` or `player`, optional `chapter` (hex id or title text), `offset`, `limit` (default 10), `only_available` (default true), `open_per_chapter` (default 5, max 20; 0 for counts only) | `has_progress`, `completed_quests` / `total_quests` across all matching chapters, and a page of chapters in id order: id, title, completed, total, optional_total, percent, open_total, open_quests (id, title, available, started), open_truncated |
| `ftb_quest` | `quest` (16-digit hex id, or title text) | id, title, chapter, optional, repeatable, tasks (id, type, title, max_progress), rewards (type, title, team_reward), dependencies, completed_by_total and up to 20 completed_by (team id, name, epoch ms). A title search with one hit gives detail; several hits return `ambiguous: true` and up to 20 `matches` (id, title, chapter); a cut search reports `truncated` and `truncated_reason` |

FTB pages default to 25 rows (10 for quest chapters), max 200. Claim bounds are a rectangle, not
proof that every chunk within it is claimed. Limits are `null` when not computed or no claims are
available to read them from; `extra_*` is `null` for party teams. `player` can be a known offline
player for team, quest progress, and claims summaries, but only online for `ftb_claim_at`.

Quest completion counts every quest in the selected chapters, including optional and locked quests,
excluding quest links and always-invisible chapters. `optional_total` counts quests flagged optional.
`percent` is the integer percentage rounded down from the same `completed` / `total` (0 for an empty
chapter), not FTB's partial task progress. No progress record means zero completed and no record is
created. `open_total` counts unfinished quests after applying `only_available`; available means FTB's
dependency requirement is met. Ready quests come first, then locked quests when requested; both
preserve book order within their group. `open_truncated` indicates that the list omits some of that
count. Per-quest visibility, subtitles and descriptions, task and reward item/fluid details, and
per-player reward claims are not read.

## Mekanism (`mekanism`)

Needs Mekanism 10.7.19+. QIO tools need a QIO block with a frequency set; otherwise they answer an error.

| Tool | Arguments | Returns |
|---|---|---|
| `mek_read_block` | position | `block`, `active`, `redstone_mode` (when the block has one), `energy` (per container: `stored_joules`, `capacity_joules`, and `stored_fe`, `capacity_fe` through Mekanism's configured conversion), `chemical_tanks` (`chemical`, `amount_mb`, `capacity_mb`), `fluid_tanks`, `items` with slot, item, real `count` (bins above 64) and `slot_limit` (up to 100 non-empty slots, `item_slots` is the total), `bin` (locked, locked item, capacity), `progress` (operating and required ticks, for progress machines), `multiblock` (see below). A block that is not a Mekanism block gives an error |
| `mek_qio_info` | position (any QIO block) | frequency name (untrusted), `items_used/total`, `types_used/total`, `drives` (drive item, position of the drive array, slot, items and types used/total; at most 100, `drive_count` is the total) |
| `mek_qio_items` | position, optional `search` (item id text), `sort` (`count` descending or `name` for id order), `offset`, `limit` | `frequency` plus a page of `item`, `count`, `kind: item`, and `name` for custom names (untrusted) |

`multiblock` is present for casings, ports, valves and structural blocks: `type` (`induction_matrix`,
`dynamic_tank`, `boiler`, `sps`, `thermal_evaporation_plant`, or `multiblock`), `formed`, and when formed
`length`, `width`, `height`, `volume` plus type data (matrix: transfer cap, last input/output in Joules, cells,
providers; tank: fluid and chemical capacity; boiler: boil rates and superheating elements; SPS: process rate and
progress; evaporation: temperature and max fluid). Stored energy, chemicals and fluids of a formed structure are
reported in the usual `energy`, `chemical_tanks` and `fluid_tanks` fields. Left out: fission reactor, fusion
reactor and turbine specifics (they get the generic `multiblock` entry with size and contents).

## Performance (always available)

| Tool | Arguments | Returns |
|---|---|---|
| `tick_report` | none | `dimensions` (sorted by id): `dimension`, `tps`, `mspt`, `loaded_chunks`, `players`, `entity_count`, `top_entities` (10 most numerous `{type, count}`), `block_entity_count`, `top_block_entities`, and `complete: false` if the scan was cut. `top_chunks`: 10 chunks with most block entities + entities (`dimension`, `chunk_x`, `chunk_z`, `block_entities`, `entities`, `total`). `truncated`/`truncated_reason` (`time` or `budget`) when the scan hit its budget; counts are then lower bounds. `spark` (only when spark is loaded): `tps` (10s, 1m, 5m), `mspt` (windows 10s, 1m, 5m: mean, median, p95, p99), `cpu_process`, `cpu_system` (0..1; 10s, 1m, 15m) |

Counts cover loaded chunks only (block entities: chunks that have a ticking chunk; no chunk is ever loaded). The
scan has a 40 ms total time budget and a 300000-item cap on the server thread. Per-block-entity tick times are not
available without instrumentation (no mixins here); use a spark profiler run to find the costly block. The spark
section uses only spark's public API (`me.lucko.spark.api`) and is left out when spark is absent or not ready.

## Waystones (`waystones`, 21.1.41)

| Tool | Arguments | Returns |
|---|---|---|
| `list_waystones` | optional `search` (text in the name, case-insensitive), `player` (online) or `x`/`y`/`z` + `dimension`, `radius` (needs a centre), `dimension` (filter when no centre), `offset`, `limit` | page of waystones: `name` (player-written, cleaned), `type` (`waystone`, `sharestone`, `warp_plate`, `warp_portal`, `fleeting_memorial`, ...), `type_id`, `dimension`, `x`/`y`/`z`, `global`, `owner` (global waystones only, when known), `id`; with a centre only that dimension, nearest first, plus `distance` (blocks) and `center`; otherwise sorted by dimension, then name, then id. `untrusted: true` when any name or owner appears; `truncated`/`truncated_reason: "cap"` past 10000 waystones |
| `nearest_waystone` | `player` (online) or `x`/`y`/`z` + `dimension`, optional `count` (1-10, default 3) | `center`, `waystones` (rows as above with `distance`, nearest first, same dimension only), `in_dimension` (waystones in that dimension), `note` when there is none, `untrusted` |

Read from the Waystones saved data on the server (`WaystoneManagerImpl`) with a load-only lookup: a world without
waystone data answers an empty list and no data file is created. Waystones that are picked up (transient) are left
out. Which player activated which waystone is never read or shown. Owners are shown for global waystones only:
the stored owner name, else the name of the owner if online; the profile cache is not consulted.

