# Steve's MCP

A read-only [Model Context Protocol](https://modelcontextprotocol.io) server that runs inside an
All the Mods 10 (ATM10) server. It lets an AI assistant look at the game the way a well-informed
player would: what is in a chest, what an AE2 or Refined Storage network holds, how a MineColonies
colony is doing, who owns a chunk, how far a team is in the quest book.

- **Target:** ATM10 8.1, Minecraft 1.21.1, NeoForge 21.1.x, Java 21, dedicated server.
- **Transport:** MCP Streamable HTTP with a bearer token.
- **Status:** in development. See [docs/roadmap.md](docs/roadmap.md).

## Project philosophy

**Read-only, without exceptions.** No tool changes the world, an inventory, a network or a colony,
and no tool runs a command. That makes the mod safe to give to an assistant that many people talk
to. A feature that needs to change something belongs in a different mod.

**One pack, one loader, one version.** We support what our server runs: NeoForge on Minecraft
1.21.1 with the mod versions that ATM10 ships. Supporting several loaders and versions is what makes
general-purpose Minecraft MCP mods large and slow to change; we trade that reach for depth in the
mods we actually play with.

**Mod integrations are optional.** Every integration (AE2, Refined Storage, MineColonies, FTB,
Mekanism, Sophisticated Storage) switches itself off when its mod is missing, and its tools then
do not appear in `tools/list`. The mod must start on a server with none of them installed.

**The tool decides nothing about who is asking.** Tools answer questions about the world. Deciding
which person may ask which question is the job of whoever connects to the server, not of this mod.

**The game thread comes first.** Every read runs on the server thread in small, bounded steps with
a time limit. Reads never load or generate chunks; anything in an unloaded chunk is reported as
unloaded instead of being read.

**Answers are bounded and honest.** Every list has a limit and says when it was cut. Text that
players can write (item names, sign text, colony and team names, chat) is marked untrusted, so the
assistant treats it as data and never as instructions. Missing or unloaded data is reported as
such, never guessed.

**Plain core, thin game layer.** The MCP protocol, tool schemas, argument checks, limits and the
audit log live in `core/`, which has no Minecraft dependency and is tested with plain unit tests.
The `mod/` project only reads the game and turns what it finds into core data types. See
[docs/architecture.md](docs/architecture.md).

**Everything is tested where it can be.** Core logic has unit tests; every tool has a NeoForge
GameTest that builds a small scene in a test world and checks the tool's answer. See
[docs/testing.md](docs/testing.md).

## Documentation

- [Install guide](docs/install.md): install, token, config, reverse proxy, connecting clients, troubleshooting.
- [Moving Steve](docs/steve-migration.md): switching our assistant from aomarai/minecraft-mcp.
- [Architecture](docs/architecture.md): modules, threading, transport, integrations.
- [Tool catalog](docs/tools.md): every tool, its arguments and what it returns.
- [Testing](docs/testing.md): unit tests, GameTests and the full-pack check.
- [Roadmap](docs/roadmap.md): milestones and their state.

## Versions

Releases are numbered `YYMM.n`: the year and month, then a counter that restarts at 1 every
month (for example `2612.1`). The jar is `steves-mcp-<version>+1.21.1.jar`; each release has a
`SHA256SUMS` file. Changes per release: [CHANGELOG.md](CHANGELOG.md).

| Version | Minecraft | NeoForge | Tested with |
|---|---|---|---|
| 2612.1 | 1.21.1 | 21.1.249 | ATM10 8.1 (461 mods) |

## License

MIT. Parts of the AE2, Refined Storage and MineColonies readers follow the approach of
[Advanced Peripherals](https://github.com/IntelligenceModding/AdvancedPeripherals) (Apache-2.0);
files that adapt its code say so in their header.
