# Full-pack smoke test

`Smoke.java` checks Steve's MCP inside a real ATM10 8.1 server with every mod of the pack loaded. It catches
what the GameTests cannot: a mod version in the pack that differs from the one we built against, a missing
class, or another mod getting in the way.

It is a single Java file that needs nothing but Java 21. No Gradle, no Python, no extra libraries.

## Running it

1. Copy the mod jar into the `mods` folder of an ATM10 8.1 server and start the server. A fresh world is
   fine; no player needs to join.
2. In a second PowerShell window, from the repository folder:

```powershell
& "C:\Program Files\Java\jdk-21.0.10\bin\java.exe" scripts\smoke\Smoke.java `
    --url http://127.0.0.1:25599/mcp `
    --token-file C:\atm10-server\config\stevesmcp\token `
    --out smoke-report.json
```

Use the port from `config/stevesmcp/stevesmcp.json` and the path of your server folder. You can start the
script before the server: it waits up to 10 minutes for the endpoint and tries again every 5 seconds.

The exit code is 0 when everything passed and 1 when anything failed (2 for wrong arguments), so it can be
used from another script.

## What it checks

- **Tool list.** At least 40 tools, and at least one tool of each integration: server, containers, AE2,
  Refined Storage, MineColonies, FTB Teams, FTB Chunks, FTB Quests, Mekanism and Sophisticated Backpacks.
  A missing one usually means that integration failed to load; the server log says why.
- **Calls that must work on an empty world.** `server_info` (Minecraft 1.21.1 and all eight integrations
  active), `list_mods`, `list_players`, `get_world_state`, `list_registry` (AE2 items exist), `get_recipes`
  for the AE2 controller and the Mekanism bin, `query_blocks`, `get_block`, `list_entities` and
  `find_containers` around 0,64,0, `read_log`, `read_events`, `colony_list`, `ftb_list_teams` and
  `ftb_claim_at`.
- **Calls where an error is fine.** `ftb_quest_progress` for a team that does not exist, `ftb_quest` with the
  search word "welcome", and `ae2_network_info` at spawn, where no network exists. These must give a clean
  error message, not a crash.

A call **fails** when:

- the HTTP request fails or takes longer than 10 seconds,
- the server answers with a protocol (JSON-RPC) error,
- a call that must work answers with an error, or a call that should give an error suddenly succeeds,
- the answer mentions `Exception`, `NoSuchMethodError` or `NoClassDefFoundError`, or is the generic
  "tool failed:" message. These almost always mean an integration does not match the mod version in the pack.

`read_log` and `read_events` are not checked for those words: a big pack prints exceptions into its own log
all the time, and that is not our problem. The report still notes it.

## Testing prepared structures

With `--world-setup setup.txt` the script also runs calls you write yourself, for example against a chest,
an AE2 or RS network, a Mekanism bin or a colony you built in the test world. One call per line:

```
# tool <name> <json arguments> expect-ok|expect-error|expect-any [options] [checks]
tool read_container {"x":10,"y":64,"z":-3} expect-ok stacks[0].item=minecraft:diamond stacks[0].count>=64
tool ae2_get_item {"x":20,"y":64,"z":0,"item":"minecraft:diamond"} expect-ok count=100
tool who_owns_here {"x":1020,"y":100,"z":1000} expect-ok claim=null
tool ftb_team {"team":"NoSuchTeam"} expect-error $text~ftb_list_teams
tool read_container {"x":0,"y":-60,"z":0} expect-error
```

Empty lines and lines starting with `#` are skipped. Arguments must be one line of JSON. The chunks of those
positions must be loaded, for example with `/forceload add`, since no player is online.

`expect-any` accepts a success or a clean error result; only breakage fails it.

### Value checks

After the expectation, any number of checks `path op value`, separated by spaces. A call passes only when
every check holds; the failure note names each failed check with the value the server actually answered, for
example `count=100 failed: actual 64` or `claim.team=SteveTest failed: not in the answer`.

- **Path:** keys joined with dots, `[n]` for a list element (from 0), `[key=value]` for the first list
  element whose `key` has that value, and `length` for the size of a list. Examples: `total`,
  `matches[0].id`, `energy[0].stored_fe`, `sources[source=ae2].count`, `stacks.length`. `$text` is the
  whole answer as text, useful for error messages.
- **Operator:** `=`, `!=`, `>=`, `<=`, `>`, `<`, and `~` (contains: part of a text, or an element of a list).
  Numbers compare by value, so `2000000` matches `2000000` and `2.0E6`.
- **Value:** a number, `true`, `false`, `null`, a plain word (`minecraft:diamond`, `SteveTest`), or a JSON
  string in double quotes when it contains spaces: `$text~"no AE2 network"`.

A path that is not in the answer fails the check; `x=null` only passes when the field is present and null.

### Options

- `retry:N` repeats a call up to N more times (5 s apart) when it timed out, whether over HTTP or because the
  game thread did not answer. The report records the number of attempts.
- `warmup` marks a call whose only job is to warm something up, such as the first `check_craft` after a
  server start, which builds the recipe index. Its failure is listed as `WARMUP-FAIL` and does not fail the run.

Lines starting with `#R3 ` hold checks for tools that are not finished yet. They are skipped like comments;
the summary counts them so they are not forgotten.

## The report

The JSON report has `passed`, the full tool list, `problems` (missing tools, setup file mistakes, a server
that never answered), `pending_lines` (skipped `#R3 ` lines) and one entry per call: tool, arguments,
`status` (`OK`, `EXPECTED-ERROR`, `WARMUP-FAIL` or `FAIL`), `note`, `duration_ms`, `is_error`, `checks`
(number of value checks), `attempts` and the start of the answer (300 characters, 2000 when a value check
failed). The same table is printed at the end of the run.

## Runner for Windows

`run-full.ps1` picks the newest `jdk-21*` under `C:\Program Files\Java`, runs the script and writes the
report next to the setup file (`report-<setup name>-<time>.json`), or next to the script without one. Its
exit code is the smoke test's (3 when no JDK 21 is installed).

```powershell
.\scripts\smoke\run-full.ps1 -Url http://127.0.0.1:25599/mcp `
    -TokenFile C:\atm10-server\config\stevesmcp\token `
    -Setup C:\smoke\smoke-world3.txt
```
