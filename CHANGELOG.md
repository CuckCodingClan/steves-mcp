# Changelog

Versions are `YYMM.n`: year and month, then a counter that restarts at 1 every month. See README, "Versions".

## 2612.1

First release. 57 read-only tools for an ATM10 8.1 server (Minecraft 1.21.1, NeoForge 21.1.249, Java 21).
Tested against the full ATM10 8.1 pack with 461 mods: unit tests, NeoForge GameTests and a smoke test that
calls every tool on a running server.

### Tool groups

Groups switch themselves off when their mod is missing; their tools then do not appear in `tools/list`.

- **Server and world** (always): `server_info`, `list_mods`, `list_players`, `get_player`,
  `get_offline_player`, `get_player_inventory` (with Curios), `list_registry`, `resolve_item`,
  `who_owns_here`, `get_world_state`, `get_block`, `query_blocks`, `list_entities`, `read_log`,
  `read_events`, `get_recipes`.
- **Containers** (always): `read_container`, `find_containers`, `find_item`. Works through NeoForge
  capabilities for vanilla, Sophisticated Storage, Functional Storage, Mekanism and most modded blocks.
  `read_backpack` needs Sophisticated Backpacks.
- **Storage search** (always): `list_networks`, `find_item_everywhere`. One count over chests, drawers, AE2,
  Refined Storage and QIO, without counting a network's linked chests twice.
- **Crafting check** (always): `check_craft`, one recipe level, against a player, a network or everything
  around a point.
- **Energy** (always): `energy_overview`, FE plus Mekanism and AE2 energy.
- **Performance** (always): `tick_report`, with spark numbers when spark is installed.
- **Applied Energistics 2**: `ae2_network_info`, `ae2_list_items`, `ae2_get_item`, `ae2_list_craftables`,
  `ae2_crafting_jobs`.
- **Refined Storage 2**: `rs_network_info`, `rs_list_items`, `rs_get_item`, `rs_list_craftables`,
  `rs_crafting_jobs`.
- **MineColonies**: `colony_list`, `colony_info`, `colony_citizens`, `colony_buildings`, `colony_building`,
  `colony_requests`, `colony_work_orders`, `colony_research`, `colony_needs` (what a colony is missing, in
  one call).
- **FTB Teams, Chunks, Quests**: `ftb_list_teams`, `ftb_team`, `ftb_claim_at`, `ftb_team_claims`,
  `ftb_quest_progress`, `ftb_quest`.
- **Mekanism**: `mek_read_block` (including multiblocks), `mek_qio_info`, `mek_qio_items`.
- **Flux Networks**: `flux_list_networks`, `flux_network_info` (energy, input/output, connections; never
  passwords or member lists).
- **Waystones**: `list_waystones`, `nearest_waystone`.

The server sends a short decision guide (MCP `instructions`) that tells the assistant which tool answers
which question. The same guide for people is at the top of [docs/tools.md](docs/tools.md).

### Safety

- **Read-only.** No tool changes the world, an inventory, a network, a colony or save data, and no tool
  runs a command. There is no setting that turns writes on.
- **No chunk loading.** Tools read loaded chunks only. Anything else answers `loaded: false`. Capability
  lookups also need the neighbour chunks loaded. Never-opened loot chests are skipped, so no loot is rolled.
- **Nothing is created.** Missing teams, quest progress, colony request stores or backpack contents are
  reported as missing, not created.
- **Bounded.** Every list has a limit and reports `has_more` or `truncated_reason`. Work on the game thread
  has a time and size budget; a call waits at most `callTimeoutMs` (2 s by default), and at most
  `maxConcurrentCalls` (8) run at once.
- **Untrusted text.** Player-written text (custom item names, team and colony names, chat, quest titles) is
  cleaned and the answer carries `untrusted: true`, so the assistant treats it as data. `read_log` strips
  control characters and masks common secrets, IPs and home paths (best effort).
- **Access.** Bearer token, created on first start, owner-only file. Binds to `127.0.0.1` by default.
  Optional `allowedOrigins` and `allowedHosts` checks. Every call goes to `logs/stevesmcp-audit.jsonl`.
- **Fail-safe start.** If the MCP server cannot start (port taken, bad config), the game keeps running.

### Install and upgrade

See [docs/install.md](docs/install.md). Coming from aomarai/minecraft-mcp: see
[docs/steve-migration.md](docs/steve-migration.md).
