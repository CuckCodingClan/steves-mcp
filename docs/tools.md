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
| `ftb_list_teams` | optional `search` | teams: id, name, type, owner, members |
| `ftb_team` | `team` (name or id) or `player` | one team with members and ranks |
| `ftb_claim_at` | position | owner team of the chunk, whether claimed and force-loaded |
| `ftb_team_claims` | `team` | claimed and force-loaded chunks per dimension, totals and limits |
| `ftb_quest_progress` | `team` or `player`, optional `chapter` | chapters with completed/total quests; per chapter the open quests |
| `ftb_quest` | `quest` (id or title search) | title, chapter, tasks, rewards, dependencies, and which teams completed it |

## Mekanism (`mekanism`)

Needs Mekanism 10.7.19+. QIO tools need a QIO block with a frequency set; otherwise they answer an error.

| Tool | Arguments | Returns |
|---|---|---|
| `mek_read_block` | position | `block`, `active`, `redstone_mode` (when the block has one), `energy` (per container: `stored_joules`, `capacity_joules`, and `stored_fe`, `capacity_fe` through Mekanism's configured conversion), `chemical_tanks` (`chemical`, `amount_mb`, `capacity_mb`), `fluid_tanks`, `items` with slot, item, real `count` (bins above 64) and `slot_limit` (up to 100 non-empty slots, `item_slots` is the total), `bin` (locked, locked item, capacity), `progress` (operating and required ticks, for progress machines), `multiblock` (see below). A block that is not a Mekanism block gives an error |
| `mek_qio_info` | position (any QIO block) | frequency name (untrusted), `items_used/total`, `types_used/total`, `drives` (drive item, position of the drive array, slot, items and types used/total; at most 100, `drive_count` is the total) |
| `mek_qio_items` | position, optional `search` (text in the item id), `offset`, `limit` | `frequency` plus a page of stored item types sorted by count, largest first: `item`, `count`, and `name` (untrusted) for custom-named items |

`multiblock` is present for casings, ports, valves and structural blocks: `type` (`induction_matrix`,
`dynamic_tank`, `boiler`, `sps`, `thermal_evaporation_plant`, or `multiblock`), `formed`, and when formed
`length`, `width`, `height`, `volume` plus type data (matrix: transfer cap, last input/output in Joules, cells,
providers; tank: fluid and chemical capacity; boiler: boil rates and superheating elements; SPS: process rate and
progress; evaporation: temperature and max fluid). Stored energy, chemicals and fluids of a formed structure are
reported in the usual `energy`, `chemical_tanks` and `fluid_tanks` fields. Left out: fission reactor, fusion
reactor and turbine specifics (they get the generic `multiblock` entry with size and contents).
