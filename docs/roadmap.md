# Roadmap

Each milestone ends with its unit tests and GameTests passing.

| # | Milestone | Contents |
|---|---|---|
| M1 | Skeleton | Gradle build (`core`, `mod`), MCP server over Streamable HTTP with token auth, config, audit log, tool catalog, `server_info`, `list_mods`; GameTest that calls the server over HTTP |
| M2 | Server and world | `list_players`, `get_player`, `get_player_inventory`, `list_registry`, `get_world_state`, `get_block`, `query_blocks`, `list_entities`, `read_log`, `read_events`, `get_recipes` |
| M3 | Containers | `read_container`, `find_containers`, `find_item`, `read_backpack` (vanilla, Sophisticated, Functional Storage, Mekanism bins via capabilities) |
| M4 | AE2 | `ae2_*` tools |
| M5 | Refined Storage | `rs_*` tools |
| M6 | MineColonies | `colony_*` tools |
| M7 | FTB | `ftb_*` tools |
| M8 | Mekanism | `mek_*` tools |
| M9 | Release | full-pack check on ATM10 8.1, first release `YYMM.1`, switch Steve over |

M4 to M8 are independent of each other and can be built in parallel once M3 is done.
