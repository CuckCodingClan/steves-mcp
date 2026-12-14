# Architecture

## Modules

```text
MCP client (e.g. Hermes)
      |  Streamable HTTP, JSON-RPC 2.0, Authorization: Bearer <token>
core/   plain Java 21, no Minecraft classes
      |  transport, tool registry, argument checks, limits, audit log, config
      |  Reader ports (interfaces) + result records
mod/    NeoForge 1.21.1 mod
      |  entrypoint, server lifecycle, MainThread executor
      |  vanilla readers + one package per optional integration
```

- **`core/`** owns the MCP server (official MCP Java SDK, Streamable HTTP on an embedded Jetty),
  bearer authentication, configuration, the tool catalog, argument validation, result limits,
  untrusted-text marking and the JSONL audit log. It depends on no Minecraft or NeoForge class,
  so all of this is tested with plain JUnit.
- **`mod/`** is the NeoForge mod. It starts the core when the server has started, stops it when
  the server stops, and implements the reader ports by reading the game.

Gradle: one root build, `core` and `mod` subprojects, ModDevGradle for `mod`, versions in
`gradle/libs.versions.toml`. `mod` bundles `core` and its libraries into the mod jar with
jar-in-jar or shading (relocated), so the server needs only our one jar.

## Tool groups and capabilities

Tools come in groups. A group is one `ToolGroup` (`dev.ccc.stevesmcp.core.tool`) in `core`, backed by one reader
port (`dev.ccc.stevesmcp.core.port`) that the mod implements. The catalog lists the tools of the groups the mod
created, in registration order, minus `disabledTools`.

| Capability | Port | Present when |
|---|---|---|
| `SERVER` | `ServerReader` | always |
| `WORLD` | `WorldReader` | always |
| `CONTAINERS` | `ContainerReader` | always |
| `AE2` | `Ae2Reader` | `ae2` loaded |
| `RS` | `RefinedStorageReader` | `refinedstorage` loaded |
| `COLONIES` | `ColonyReader` | `minecolonies` loaded |
| `FTB_TEAMS` | `FtbTeamsReader` | `ftbteams` loaded |
| `FTB_CHUNKS` | `FtbChunksReader` | `ftbchunks` loaded |
| `FTB_QUESTS` | `FtbQuestsReader` | `ftbquests` loaded |
| `MEKANISM` | `MekanismReader` | `mekanism` loaded |
| `STORAGE` | `StorageSearchReader` | always |
| `ENERGY` | `EnergyReader` | always |
| `CRAFTING` | `CraftingReader` | always |
| `PERFORMANCE` | `PerformanceReader` | always |
| `FLUX` | `FluxReader` | `fluxnetworks` loaded |
| `WAYSTONES` | `WaystoneReader` | `waystones` loaded |

Ports take and return plain records defined in `core` (positions, item stacks as registry id +
count + optional component summary, pages with `total`, `offset`, `has_more`, `truncated`).
They never return Minecraft objects. Counts are `long` everywhere.

### Adding a tool group

A group lives in its own new files; the only shared edit is one line in `Integrations.ALL`.

1. **Port** (`core/.../port/`): a reader interface and result records. No Minecraft types.
2. **Group** (`core/.../tool/<name>/XxxTools implements ToolGroup`, constructor takes the reader): declare
   `ToolDescriptor`s (`tools()`) and answer in `call(toolName, args)`, which runs on the game thread with
   arguments already checked against the schema. Throw `ToolArgException` for bad input and
   `ToolNotAvailableException` for "nothing there" (for example no AE2 network at that position); both become an
   error result with the message. Tool names must be unique across all groups (checked at start).
3. **Helpers** (same package):
   - `Schemas`: property builders `string(maxLen, desc)`, `integer(min, max, desc)`, `bool(desc)`,
     `resourceId(desc)`, `enumOf(values, desc)`; ready-made sets `position()` (x, y, z, optional dimension; use
     `Schemas.POSITION_REQUIRED` as the required list) and `paging()` (offset, limit); `props(...)` and
     `merge(...)` to combine them.
   - `ToolArgs.position()` returns a `BlockPosition(dimension, x, y, z)`, `ToolArgs.paging()` returns
     `Paging(offset, limit)`; both validate ranges and ids.
   - `Answers.page(items, page, untrusted)`, `Answers.stack(itemId, long count)`,
     `Answers.notLoaded(BlockPosition)`. Clean player-written text with `UntrustedText.clean` and set
     `untrusted` to true.
4. **Mod** (`mod/.../integration/<name>/`): the reader implementation, plus an `Integration` class whose
   `requiredModId()` is the mod id (or null if always on) and whose `create(server)` builds the group. Register it
   with one line in `Integrations.ALL` (`XxxIntegration::new`, alphabetical).
5. **Build** (`mod/integrations/<name>.gradle.kts`): repositories and `compileOnly` / `localRuntime`
   dependencies; see `mod/integrations/README.md`. Add an optional dependency block to `neoforge.mods.toml`.

Class-loading rule: the `Integration` class must not touch the optional mod's classes outside `create()` (or
classes only reached from it). `Integrations.createAll` checks `ModList.isLoaded` before calling `create()`,
catches `Exception | LinkageError` per integration and logs it, so a broken integration never stops the others.
`server_info.integrations` lists the mod ids of the integrations that were created.

### Optional integrations

Each integration lives in its own package under `mod/.../integration/<mod>/` and is the only code
that references that mod's classes. Integration mods are `compileOnly` dependencies (from CurseMaven or the
mod's own Maven) and `optional` in `neoforge.mods.toml`.

## Threading

Tool calls arrive on Jetty threads. Every game read is submitted to the server thread through
`MainThread.call(Callable, timeout)` (a wrapper around `server.submit`), and the Jetty thread
waits with a timeout (default 2 s). A read that cannot finish in one tick must be split by the
reader into bounded work (for example scanning at most N block entities per call). At most 8 tool
calls run at once; further calls are refused with a clear error.

Readers never load chunks: they check `level.isLoaded(pos)` / `hasChunkAt` first and report
`"loaded": false` otherwise.

## Security

- Bearer token, generated on first start, stored owner-only in `config/stevesmcp/token`.
- Binds to `127.0.0.1` by default; `bind` in the config changes that.
- No write tools, no command tool. There is no setting that enables writes.
- Player-written text is cleaned (control characters removed, length cut) and the containing
  answer carries `"untrusted": true`.
- Every call is logged to `logs/stevesmcp-audit.jsonl`: time, tool, arguments, duration,
  outcome, result size.

## Configuration

`config/stevesmcp/stevesmcp.json`, created with defaults on first start:

```json
{
  "bind": "127.0.0.1",
  "port": 25599,
  "path": "/mcp",
  "allowedOrigins": [],
  "callTimeoutMs": 2000,
  "maxConcurrentCalls": 8,
  "disabledTools": []
}
```

`disabledTools` hides tools by name, for example `["get_player_inventory"]`.
