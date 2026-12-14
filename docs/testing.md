# Testing

Three levels, from cheap to expensive. Most work only ever needs the first two.

## 1. Unit tests (`core/`)

Plain JUnit 5, no Minecraft. Covers the protocol handshake, `tools/list`, argument validation
(bad types, out-of-range numbers, unknown arguments), limits and truncation, untrusted-text
cleaning, auth (missing, wrong and correct token), the audit log and config loading. Readers are
replaced by in-memory fakes.

```sh
./gradlew :core:test
```

## 2. GameTests (`mod/`)

NeoForge GameTests run on a headless dev server that loads only our mod and the mods we read
(AE2, Refined Storage, MineColonies with its dependencies, FTB Library/Teams/Chunks/Quests,
Mekanism, Sophisticated Storage and Backpacks, Functional Storage). Those jars come from
CurseMaven at the exact versions ATM10 8.1 ships; nothing from the pack itself is needed.

Each GameTest builds a small scene (a chest with items, an AE2 controller, drive and cell, a
colony with a town hall), calls the tool through the same code path the MCP server uses, and
checks the JSON answer. One test also checks the full path: it starts the MCP server on a free
port, calls `tools/list` and one tool over HTTP with the token, and stops it.

```sh
./gradlew :mod:runGameTestServer
```

These need a few GB of memory and run on a developer workstation or in CI.

## 3. Full-pack check

Before a release, the jar goes into a copy of the ATM10 8.1 server with every mod of the pack, and the
server is started once. A script then asks the server real questions over MCP and compares the answers with
what the test world is known to contain. This catches what the first two levels cannot: a mod version in the
pack that differs from the one we built against, a missing class, or another mod getting in the way. It runs
by hand on a large machine; it is not part of CI.

The script is [`scripts/smoke/Smoke.java`](../scripts/smoke/README.md): one Java file that needs only
Java 21, so it runs on a Windows server machine without Python or Gradle.

### The test world

The test world is an ordinary ATM10 world with a small, force-loaded area around x 1000..1022, z 998..1012
at height 100. It holds one example of everything the tools read, filled with known amounts:

- an AE2 drive with three cells: 100 diamonds (split over two cells), 1000 cobblestone and 16 buckets of water,
- a Refined Storage network that imported 192 iron ingots and 32 gold ingots from a chest,
- a Mekanism bin with 3000 cobblestone and a basic energy cube holding 2,000,000 J,
- a QIO system on the frequency `steve_qio` that imported 200 redstone and 50 lapis lazuli,
- a Sophisticated Storage chest (40 emeralds, 20 gold ingots) and a Functional Storage drawer (500 stone),
- a server team "SteveTest" that claims one chunk, with the chunk next to it left unclaimed.

The area is built with console commands, so it can be rebuilt on a fresh world. The command list and the
checks are in `scripts/smoke/world/`:

- `world-build3.txt`: the commands. Most run in one go; the chunk claim needs the team's short name, which
  is only known after the team exists, so it is a second step.
- `smoke-world3.txt`: the checks, one per line, each with the values the answer must contain.
- `colony-checks.txt`: extra checks for MineColonies, for when a player has founded a colony in the test area.
- `NOTES.md`: why each block is filled the way it is and where every expected number comes from.

### What a check looks like

Each line names a tool, its arguments, whether it must succeed or fail, and what the answer must say:

```
tool ae2_get_item {"x":1001,"y":100,"z":1005,"item":"minecraft:diamond"} expect-ok count=100
tool who_owns_here {"x":1020,"y":100,"z":1000} expect-ok claim=null
```

So the test does not only ask "did the tool answer without an error?" but "did it count 100 diamonds?". When
a value is wrong, the report shows the value the server gave. The format is explained in the script's README.

### Running it

1. Set up a test server once with `scripts\smoke\atm-setup.ps1` (unpacks the ATM10 server pack, installs
   NeoForge), then start it with `scripts\smoke\atm-start.ps1 -Jar <steves-mcp jar>` (stops a running one first,
   copies the jar into `mods`).
2. On a fresh world, send the commands from `world-build3.txt` (RCON or the server console), read the team's
   short name with `ftb_list_teams`, send the claim command, and wait about ten seconds so the importers can
   move the items. An existing test world needs nothing.
3. Run `scripts\smoke\run-full.ps1 -TokenFile <server>\config\stevesmcp\token -Setup scripts\smoke\world\smoke-world3.txt`. It
   finds Java 21 by itself, waits for the server if it is still starting, and writes the report next to the
   checks file.

The run passes (exit code 0) when every tool registered, every fixed call works on the world, and every check
in the file holds. Anything else is listed in the report with the reason. Two things are normal and do not
fail the run: the first `check_craft` after a start may be slow while the recipe index is built (it is marked
as a warm-up and later checks retry), and lines starting with `#R3 ` are skipped and counted.
