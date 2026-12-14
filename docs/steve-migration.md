# Moving Steve from aomarai/minecraft-mcp to Steve's MCP

Steve is our Hermes Discord assistant. Until now it read the server through
[aomarai/minecraft-mcp](https://github.com/aomarai/minecraft-mcp). This page lists what changes in Steve's
Hermes profile and skill text when Steve's MCP replaces that mod. The server side (jar, config, proxy) is
in [install.md](install.md).

## What changes on the server

- Mod id `stevesmcp`. Config in `config/stevesmcp/stevesmcp.json` (was `config/minecraft-mcp.json`).
- New token in `config/stevesmcp/token`, created on first start. **The old token does not work.** There is no
  `mcp token rotate` command; delete the file and restart to get a new one.
- Same default port (25599) and path (`/mcp`), so the two mods cannot run on the same port at once. Remove the
  old jar, or give Steve's MCP another port and path for a trial.
- Default `bind` is `127.0.0.1`. If the proxy runs on another host, set `bind` to `0.0.0.0` or the LAN IP,
  or the proxy gets 502.
- The `Host` header is not checked unless `allowedHosts` is set. The old `proxy_set_header Host
  "<name>:25599"` workaround is no longer needed; it does no harm.
- The 401 challenge says `realm="stevesmcp"` instead of `realm="minecraft-mcp"`. That shows which mod answers.

## What changes in Steve's profile

Keep the server name `minecraft`, so the tools stay `mcp__minecraft__<tool>`.

1. Put the new token into the profile's `.env`. Reusing the old variable name keeps the header line as it is:
   `MINECRAFT_MCP_TOKEN=<new token>`.
2. Replace the `tools.include` list with the one below.
3. Restart Steve's gateway, or `/reload-mcp` in a session.

Keep a copy of the old `config.yaml` until the checks below pass.

## Tool names, old to new

| Old tool | New tool | Notes |
|---|---|---|
| `server_info` | `server_info` | Adds loaded integrations and TPS per dimension. |
| `list_players` | `list_players` | Paged. |
| `get_inventory` | `get_player_inventory` | Adds ender chest and Curios. Backpacks: `read_backpack`. Offline players: `get_offline_player`. |
| `list_permissions` | none | Steve's MCP has no permission tool, on purpose. |
| `query_blocks` | `query_blocks` | `limit` max 200 (was 4096). The box is at most 32768 positions; split larger areas. Also takes `player` + `radius`. |
| `list_registry` | `list_registry` | For item names use `resolve_item` instead. |
| `list_entities` | `list_entities` | Position or `player`, plus `radius` (1–64). |
| `get_world_state` | `get_world_state` | Game rules only with `include_rules: true`. |
| `read_log` | `read_log` | Default 20 lines; more than 50 need `level` or `search`. IPs and secrets are masked. |
| `read_events` | `read_events` | Cursor is `after` plus `run`. A cursor from an older server start answers `reset: true`. |

Things the old mod could not do and Steve's MCP can: chests and machines (`read_container`, `find_item`),
storage networks (`list_networks`, `find_item_everywhere`, `ae2_*`, `rs_*`, `mek_qio_*`), crafting checks
(`check_craft`), power (`energy_overview`), lag (`tick_report`), claims (`who_owns_here`, `ftb_*`), colony
jobs and requests (`colony_*`), quests (`ftb_quest_progress`). The full list with arguments is in
[tools.md](tools.md); the question-to-tool table is at its top.

## Recommended include list

All tools are read-only, so the recommendation is to include all of them. A tool whose mod is missing simply
does not appear. The last five are planned; listing them early is harmless and saves a config change later.

```yaml
mcp_servers:
  minecraft:
    url: https://<your-proxy-host>/mcp
    headers:
      Authorization: "Bearer ${MINECRAFT_MCP_TOKEN}"
    timeout: 60
    connect_timeout: 30
    tools:
      include:
        # server and world
        - server_info
        - list_mods
        - list_players
        - get_player
        - get_offline_player
        - get_player_inventory
        - list_registry
        - resolve_item
        - who_owns_here
        - get_world_state
        - get_block
        - query_blocks
        - list_entities
        - read_log
        - read_events
        - get_recipes
        # containers, storage, crafting, energy, performance
        - read_container
        - find_containers
        - find_item
        - read_backpack
        - list_networks
        - find_item_everywhere
        - check_craft
        - energy_overview
        - tick_report
        # Applied Energistics 2
        - ae2_network_info
        - ae2_list_items
        - ae2_get_item
        - ae2_list_craftables
        - ae2_crafting_jobs
        # Refined Storage 2
        - rs_network_info
        - rs_list_items
        - rs_get_item
        - rs_list_craftables
        - rs_crafting_jobs
        # MineColonies
        - colony_list
        - colony_info
        - colony_citizens
        - colony_buildings
        - colony_building
        - colony_requests
        - colony_work_orders
        - colony_research
        # FTB Teams, Chunks, Quests
        - ftb_list_teams
        - ftb_team
        - ftb_claim_at
        - ftb_team_claims
        - ftb_quest_progress
        - ftb_quest
        # Mekanism
        - mek_read_block
        - mek_qio_info
        - mek_qio_items
        # planned
        - list_waystones
        - nearest_waystone
        - flux_list_networks
        - flux_network_info
        - colony_needs
```

If Steve should not see some things, leave them out here instead of disabling them on the server: for example
`read_log` (mod log text) or `get_offline_player` (last position of players who are not online).

## What changes in Steve's skill text

The server now sends its own short guide (MCP `instructions`) with the question-to-tool routing, units and
the meaning of `loaded: false` and `untrusted: true`. The skill does not need to repeat that. Update it where
it says something the old mod did:

- `get_inventory` → `get_player_inventory`. For "how much X do we have", use `find_item_everywhere`, not
  player inventories.
- "Container contents are not readable", "only what players carry", "storage controllers and machines are not
  visible": no longer true.
- "Citizens have no job": `colony_citizens` gives the job.
- "Chunk claims are not visible": `who_owns_here`, `ftb_claim_at`, `ftb_team_claims`.
- `query_blocks` "limit 4096" → 200, and boxes up to 32768 positions.
- Mentions of `aomarai/minecraft-mcp`, `config/minecraft-mcp.json`, `mcp token rotate`, the `Host` header
  quirk and `realm="minecraft-mcp"`: replace or drop.
- If the persona text says Steve has no server access, change it to "read-only access through the minecraft
  tools".

## Checks after the switch

1. `curl -si https://<your-proxy-host>/mcp` without a token: 401, `realm="stevesmcp"`.
2. In Steve: "what's on the server?" uses `server_info`; the integrations list ae2, refinedstorage,
   minecolonies, ftbteams, ftbchunks, ftbquests, mekanism.
3. "What's in my inventory?" uses `get_player_inventory`.
4. "How much iron do we have?" uses `resolve_item` and `find_item_everywhere`.
5. `logs/stevesmcp-audit.jsonl` on the server has one line per call.

## Rollback

Stop the server, move the Steve's MCP jar out of `mods/` and the old jar back in. `config/minecraft-mcp.json`
was not touched, so the old token works again. Put the old token and the old include list back into Steve's
profile and restart the gateway.
