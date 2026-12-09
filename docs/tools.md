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

## Server and world (always available)

| Tool | Arguments | Returns |
|---|---|---|
| `server_info` | none | Minecraft, NeoForge and mod version, TPS and MSPT per dimension, uptime, player count, list of loaded integrations |
| `list_players` | none | online players: name, uuid, dimension, position, game mode, health, food |
| `get_player` | `player` | one online player: the above plus XP level, effects, spawn point |
| `get_player_inventory` | `player`, optional `detail` | main inventory, armour, offhand, ender chest, Curios slots if present |
| `list_mods` | optional `search`, `offset`, `limit` | loaded mods: id, name, version |
| `list_registry` | `registry`, optional `search`, `offset`, `limit` | ids in a registry (items, blocks, fluids, entity types...) |
| `get_world_state` | `dimension` | time, day, weather, difficulty, game rules |
| `get_block` | position | block id, block state properties, block entity type, whether it has an item, fluid or energy handler |
| `query_blocks` | `dimension`, box `min_x`..`max_z`, optional `block`, `limit` | non-air blocks in a box (max 32768 blocks scanned) |
| `list_entities` | position, `radius` (1-64), optional `type`, `limit` | entities nearest first |
| `read_log` | optional `lines`, `level`, `search` | newest server log lines, IPs masked |
| `read_events` | optional `after`, `run`, `limit` | chat, join, leave, death and advancement events since a cursor |
| `get_recipes` | `item`, optional `type`, `limit` | recipes that produce the item, from the live recipe manager (KubeJS changes included) |

## Containers (always available)

Uses NeoForge's item, fluid and energy capabilities, so it works for vanilla chests, barrels,
shulker boxes, Sophisticated Storage chests and barrels, Functional Storage drawers, Mekanism
bins and tanks, machines and most other modded blocks.

| Tool | Arguments | Returns |
|---|---|---|
| `read_container` | position, optional `side`, `detail`, `offset`, `limit` | block id, slot count, stacks with slot numbers, fluid tanks, energy stored/capacity. Large stacks (drawers, bins) report their real count |
| `find_containers` | position, `radius` (1-32) | containers in loaded chunks around a point: position, block id, slots used/total |
| `find_item` | `item` or `tag`, position, `radius` (1-32), optional `limit` | containers holding the item, with counts, nearest first, plus the total |
| `read_backpack` | `player`, optional `slot`, `detail` | contents of a Sophisticated Backpack in a player's inventory or Curios slot, including its upgrades |

## Applied Energistics 2 (`ae2`)

A network is addressed by the position of any block that belongs to it (controller, drive, cable,
terminal, interface).

| Tool | Arguments | Returns |
|---|---|---|
| `ae2_network_info` | position | online/powered, channels used, energy stored and usage, number of drives and cells, item and fluid storage bytes used/total |
| `ae2_list_items` | position, optional `search`, `kind` (`item`, `fluid`, `chemical`), `sort` (`count`, `name`), `offset`, `limit` | stored stacks with counts and whether they are craftable |
| `ae2_get_item` | position, `item` | stored amount, craftable, number of patterns for it |
| `ae2_list_craftables` | position, optional `search`, `offset`, `limit` | everything the network can craft |
| `ae2_crafting_jobs` | position | running jobs: output, amount, progress, CPU, elapsed time; CPUs and their state |

## Refined Storage 2 (`refinedstorage`)

Same shape as AE2: `rs_network_info`, `rs_list_items`, `rs_get_item`, `rs_list_craftables`,
`rs_crafting_jobs`, addressed by the position of any network block.

## MineColonies (`minecolonies`)

| Tool | Arguments | Returns |
|---|---|---|
| `colony_list` | none | colonies: id, name, dimension, town hall position, owner, citizen count, happiness |
| `colony_info` | `colony` (id) | overview: citizens, max citizens, happiness and its factors, raids, research in progress, number of buildings, open requests and work orders |
| `colony_citizens` | `colony`, optional `job`, `offset`, `limit` | citizens: name, job, workplace, level/skills, happiness, health, saturation, current status, whether idle or sick |
| `colony_buildings` | `colony`, optional `type`, `offset`, `limit` | buildings: type, level, max level, position, style, assigned workers, whether built, upgrading or damaged |
| `colony_building` | `colony`, position | one building in detail: workers, settings, stored items in its racks, open requests of the building |
| `colony_requests` | `colony`, optional `state` (`open`, `in_progress`, `all`), `offset`, `limit` | requests: what is requested, amount, requester, state, and what is missing to fulfil it |
| `colony_work_orders` | `colony` | builder work orders: building, target level, assigned builder, progress, missing resources |
| `colony_research` | `colony` | finished and running research, with progress |

## FTB Teams, Chunks and Quests (`ftbteams`, `ftbchunks`, `ftbquests`)

| Tool | Arguments | Returns |
|---|---|---|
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
| `ftb_team` | `team` or `player` | the above plus description, color, free_to_join and members (id, name, rank, online) |
| `ftb_claim_at` | position | chunk_x, chunk_z, `claimed`; if claimed the owner team, force_loaded, actually_force_loaded (flag set and the team may force-load offline), claimed_at_ms, force_loaded_since_ms. A map lookup; never loads the chunk. Unknown dimension is an error |
| `ftb_team_claims` | `team` | claimed and force-loaded chunks per dimension (chunk coordinates, at most 500 listed, `truncated` says if cut), totals, and `limits`: exempt (server teams), max_claims, max_force_loads, extra_claims, extra_force_loads, offline_force_loading. Limits are `null` when FTB Chunks has not computed them (it stores -1 until a member logs in) or the team has no claims, and `extra_*` is null for party teams |
| `ftb_quest_progress` | `team` or `player`, optional `chapter` (hex id or title text), `offset`, `limit` | has_progress (false = team has no progress yet, counts as 0), completed_quests/total_quests over the selected chapters, and a page of chapters: id, title, completed, total, percent, open_total and the first 20 open quests (id, title, available = dependencies done, started). Answers "quests not loaded yet" before the server has finished starting |
| `ftb_quest` | `quest` (16-digit hex id, or title text) | id, title, chapter, optional, repeatable, tasks (id, type, title, max_progress), rewards (type, title, team_reward), dependencies, completed_by_total and up to 20 completed_by (team id, name, time). A title search with one hit answers like an id; with several it returns `ambiguous: true` and up to 20 `matches` (id, title, chapter) and `more` |

Left out: per-player reward claim state, item/fluid detail of tasks and rewards, quest subtitles and
descriptions, and quest visibility (hidden quests are listed like any other).

## Mekanism (`mekanism`)

| Tool | Arguments | Returns |
|---|---|---|
| `mek_read_block` | position | for machines, tanks, bins, energy cubes, induction matrix and multiblocks: energy, chemical tanks, fluid tanks, items, progress, redstone mode |
| `mek_qio_info` | position (QIO drive array, dashboard or any QIO block) | frequency, item types and count used/total, drives |
| `mek_qio_items` | position, optional `search`, `offset`, `limit` | items stored in the QIO frequency |
