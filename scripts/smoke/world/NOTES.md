# world-build3: notes

Files:
- `world-build3.txt`: RCON commands. They build on `world-build.txt` and `world-build2.txt`, which are already applied.
- `smoke-world2.txt`: the checks for the smoke test.
- `smoke-world3.txt`: the same checks plus round-3 tools, each with value assertions (`count=100`). Values
  were seen on the live server; use this file from round 3 on.

**Nothing here has been run on the server.** All NBT and component keys come from the source at the right tag or
commit, and each was cross-checked against string constants in the shipped jars (`unzip -p … | strings`). Runtime
behaviour (tick timing, the exact counts the tools return) is what the source predicts. It has not been seen yet.

## Running it

1. Send every line of `world-build3.txt` that is not a comment (lines starting with `#` are comments).
2. **FTB phase 2:** run `ftb_list_teams {"search":"SteveTest"}` and copy the `short_name` (`SteveTest#xxxxxxxx`).
   Then send `ftbchunks admin claim_as SteveTest#xxxxxxxx 0 1000 1000 minecraft:overworld`. The line is in the file
   as `#PHASE2 …`.
3. Wait about 10 s. The RS importer and the QIO importer need a few work cycles.
4. Run `smoke-world3.txt` (`scripts/smoke/run-full.ps1 -TokenFile … -Setup smoke-world3.txt`).

Running it a second time is safe for the existing blocks, because they are set to air and then placed again. Three
things are not repeatable:
- `ftbteams server create` makes a second team called "SteveTest". After that, `ftb_team {"team":"SteveTest"}`
  answers with an "ambiguous" error.
- The new scene blocks (RS storage block, chests, importers, QIO blocks) are placed without clearing first. On a
  second run their `setblock` fails harmlessly, and the source chests are not filled again.
- For a clean reset, also run `ftbteams server delete <short>` and
  `setblock … minecraft:air` on 1004/1005/1006 (z=1005/1006) and 1014/1016/1017 (z=1005).

Pitfall: vanilla `setblock` fails ("Could not set the block") when the block state does not change. NBT is then not
applied. That is why the existing blocks are set to air first.

## Layout (y=100)

| pos | block | content |
|---|---|---|
| 1001,1005 | ae2:drive | slot0: 4k item cell (1000 cobblestone, 64 diamond). slot1: 1k fluid cell (16000 mB water). slot2: 1k item cell (36 diamond) |
| 1004,1005 | chest | source for RS: 3×64 iron_ingot, 32 gold_ingot. **Empty after the import** |
| 1005,1005 | refinedstorage:importer[direction=west] | stack upgrade + 3 speed upgrades. Pulls from 1004 |
| 1006,1006 | refinedstorage:1k_storage_block | 1024-item storage, next to the creative controller (1006,1005) |
| 1008,1000 | mekanism:basic_bin | 3000 cobblestone |
| 1010,1000 | mekanism:basic_energy_cube | 2,000,000 J |
| 1014,1005 | mekanism:qio_drive_array | qio_drive_base in slot 0, frequency `steve_qio` (public) |
| 1016,1005 | chest | source for QIO: 200 redstone (64+64+64+8), 50 lapis_lazuli. **Empty after the import** |
| 1017,1005 | mekanism:qio_importer[facing=east] | frequency `steve_qio`. Pulls from its back side (west = 1016) |
| 1006,1000 | sophisticatedstorage:chest | 40 emerald (slot 0), 20 gold_ingot (slot 1) |
| 1012,1000 | functionalstorage:oak_1 | 500 stone |
| chunk 62,62 | FTB claim | server team "SteveTest" |

## 1. AE2 19.2.17: cells filled by SNBT (deterministic, no ticking needed)

- The cell content component is `ae2:storage_cell_inv` (`AEComponents.STORAGE_CELL_INV`).
  - Type: `List<GenericStack>`, codec `GenericStack.FAULT_TOLERANT_LIST_CODEC`. Each entry is
    `{"#t":"ae2:i"|"ae2:f", id:"<registry id>", "#":<long>}`, plus optional `components`.
  - `#` comes from `GenericStack.AMOUNT_FIELD` and `#t` from `AEKey.TYPE_FIELD`. The key-type ids are
    `AppEng.makeId("i")` / `makeId("f")`. `AEItemKey`/`AEFluidKey.MAP_CODEC` use `id`.
  - `BasicCellInventory` reads it with `i.getOrDefault(STORAGE_CELL_INV, …)`.
  - Checked in the jar: `storage_cell_inv` is in `AEComponents.class`, and `#`, `#t`, `id` are in the stack/key classes.
- Drive block entity: `AEBaseInvBlockEntity.loadTag` reads `inv` → `item0`…`item9` (10 cells,
  `DriveBlockEntity.getCellCount()`). Each slot is parsed with `ItemStack.parseOptional`. `inv` and `item` were found
  in the jar strings.
- Item ids: `ae2:item_storage_cell_1k`, `ae2:item_storage_cell_4k`, `ae2:fluid_storage_cell_1k` (`AEItemIds`;
  their models are in the jar).
- `onReady()` → `updateState()` mounts the cells once the node is online. The creative energy cell is adjacent, so
  no ticking or importing is needed.

Expected values. Bytes are computed with the source formula
`types*bytesPerType + ceil(count/amountPerByte)`. Item: 8 per byte. Fluid: 8000 mB per byte.
1k item cell: 1024 B and 8 B/type. 4k item cell: 4096 B and 32 B/type. 1k fluid cell: 1024 B and 8 B/type.
- `ae2_get_item diamond`: **count 100** (64 + 36, two cells). Cobblestone: **1000**. Water (kind fluid):
  **16000** (unit mB).
- `ae2_list_items`: 3 entries (cobblestone, diamond, water). This assumes no `kind` filter means all kinds; if the
  tool defaults to items only, it shows 2. With `kind:"fluid"`: 1 entry.
- `ae2_network_info`: `drives` 1, `cells` 3, `online` true, `stored_key_types` 3 (unverified how the tool counts
  this).
  - `item_storage`: cells 2, total_bytes 5120, used_bytes **210** (4k: 2*32+1064/8=197; 1k: 8+ceil(36/8)=13).
  - `fluid_storage`: cells 1, total_bytes 1024, used_bytes **10** (8 + 16000/8000).
  - Cell constructor arguments are (kilobytes, bytesPerType, totalTypes): 4k item = (4, 32, 63), 1k item = (1, 8, 63),
    1k fluid = (1, 8, 18). These are taken from `AEItems`; the byte values are a source calculation and have not
    been seen in game.

## 2. Refined Storage 2.0.9: disks cannot be pre-filled. A storage block plus an importer is used instead.

Why a disk cannot be pre-filled by command (source v2.0.9):
- A disk item holds only a UUID, in component `refinedstorage:storage_reference` (UUID codec). The contents live in
  saved data `refinedstorage_storages` (`StorageRepositoryImpl.NAME`).
- `StorageContainerItemHelperImpl.loadStorageIfNecessary` creates the storage only when
  `entity instanceof Player` (from `inventoryTick`).
- Giving a disk a made-up UUID through SNBT resolves to `Optional.empty()` (`storageRepository.get(id)`), so the
  disk stays inert. No command writes storage contents.

What is used instead (deterministic as long as the area stays force-loaded):
- `refinedstorage:1k_storage_block`: `StorageBlockBlockEntity.setLevel` creates a new storage with a random UUID and
  registers it, **without a player**. Capacity is 1024 (`ItemStorageVariant.ONE_K`).
- `refinedstorage:importer` (gray is the default colour; coloured variants are `<color>_importer`).
  - Blockstate property `direction` (`DefaultDirectionType`, values down/up/north/south/east/west, default north).
    It pulls from `worldPosition.relative(direction)`, so `direction=west` pulls from the chest at 1004.
    `ColoredConnectionStrategy` does not connect through the facing side, so the importer connects east to the
    controller.
  - Upgrades go under tag `upgr` with slot keys `i0..i3` (`ContainerUtil`). Strings `upgr`, `fim` and `i` were found
    in the jar.
  - Stack upgrade: 64 per operation. Speed: workTickRate 9 − 2×3 = every 3 ticks. Filter mode defaults to BLOCK
    with an empty list, which allows everything. 224 items take about 4 operations, under 1 s.
- Registry ids checked in the jar (blockstates and loot tables): `importer`, `1k_storage_block`, `stack_upgrade`,
  `speed_upgrade`. Disk drive and creative controller are already in the world.

Expected:
- `rs_get_item iron_ingot`: **192**. `gold_ingot`: **32**.
- `rs_list_items`: 2 rows.
- `rs_network_info`:
  - `storage_nodes` 2 (disk drive + storage block). `resource_types_stored` 2.
  - `item_storage`: used 224, total **1024**. The empty disk drive adds 0.
- `read_container 1004 100 1005`: no stacks.
- Unverified: whether RS2's storage block exposes a NeoForge item handler. If it does, `find_item` would also count
  its content. The gold total there is 20 if it does not, 52 if it does.

## 3. Mekanism 10.7.19.85

Source: `Mekanism-1.21.1-10.7.19.85-sources.jar`, matching the server jar. The `SerializationConstants.class`
strings were checked: `items`, `slot`, `item`, `id`, `count`, `energy_containers`, `container`, `stored`,
`component_frequency`, `name`, `security_mode`.

Tile NBT (`TileEntityMekanism.loadAdditional` → `ContainerType.readFrom`):
- Items: `items:[{slot:<byte>, item:{id, count, components?}}]`. `BasicInventorySlot` uses
  `SerializerHelper.OVERSIZED_ITEM_CODEC` (count can exceed 99). `BinInventorySlot` adds the optional `lock_stack`.
- Energy: `energy_containers:[{container:<byte>, stored:<long joules>}]` (`BasicEnergyContainer`).
- Bin: **3000 cobblestone**, capacity 4096 (`BinTier.BASIC`). Expected:
  - `mek_read_block`: items[0] count 3000, bin locked false, capacity 4096.
  - `read_container`: count 3000.
- Energy cube: **stored_joules 2,000,000** of 4,000,000 (`EnergyCubeTier.BASIC`). Expected FE is **800,000** of
  1,600,000 with the default 2.5 J/FE, the same ratio as the capacity the tool reported earlier.

QIO:
- Drive contents are component `mekanism:drive_contents` (`DriveContents`).
  - Format: a long stream of (uuidMost, uuidLeast, count) triples.
  - The UUIDs are per-world item ids from saved data `qio_type_cache` (`QIOGlobalItemLookup`). An unknown UUID is
    dropped on load. **Not expressible by command.**
- So: drive array (empty `mekanism:qio_drive_base`) + `mekanism:qio_importer` on the same frequency, plus a filled
  chest.
- Frequency by NBT: tile key `component_frequency` → `{QIO:{name:"steve_qio", security_mode:"public"}}`.
  - Source: `TileComponentFrequency.deserialize` and the `IdentitySerializer.NAME` codec. `SecurityMode` serializes
    as lowercase. `owner` is optional and omitted (public).
  - The loaded frequency is `valid=false`. On the first `tickServer` (every 5 ticks), `updateFrequency` →
    `manager.validateAndUpdate()` registers it in the public manager. `QIOFrequency.update()` then adds the drive
    array's drives.
  - No player and no owner are needed for a public frequency.
  - Not tested in game; this is the one most likely to need a follow-up.
- Importer: blockstate `facing` (all 6 directions). It pulls from `relative(direction.getOpposite())`, so
  `facing=east` pulls from the west, i.e. 1016.
  - Redstone mode defaults to DISABLED, which means always on.
  - Rate: 64 items and 1 type per 10 ticks (`TileEntityQIOFilterHandler`, `MAX_DELAY` = half a second). 250 items
    take about 5 cycles, roughly 3 s.
- Drive capacity: 16,000 items and 128 types (`QIODriveTier.BASE`).

Expected:
- `mek_qio_info` (either block): frequency `steve_qio`, **items_used 250 / 16000**, **types_used 2 / 128**,
  1 drive (`mekanism:qio_drive_base`, array at 1014,100,1005, slot 0).
- `mek_qio_items`: redstone **200**, lapis_lazuli **50** (sorted by count).
- `read_container 1016 100 1005`: empty.

## 4. Sophisticated Storage 1.5.91 / Sophisticated Core 1.4.90; Functional Storage 1.5.8

Source commits:
- SophisticatedStorage commit `7e8c0b9`, the last commit with `mod_version=1.5.91`.
- SophisticatedCore commit `c5b61e4`, the last with `1.4.90`. Neither repo has release tags.
- FunctionalStorage tag `1.21-1.5.8`.

Sophisticated chest:
- Path: `storageWrapper` → `contents` → `inventory` → `Items:[{Slot:<int>, id, count, components?}]`.
  - `StorageBlockEntity.loadStorageWrapper` → `StorageWrapper.load` → `loadContents`.
  - `InventoryHandler.deserializeNBT` reads `Items` with `CodecHelper.OVERSIZED_ITEM_STACK_CODEC`.
  - `Size` is optional and defaults to the 27 slots.
- Jar strings checked: `storageWrapper`, `contents`, `inventory`, `Items`, `Slot`, `Size`, `count`, `id`.
- Expected `read_container 1006 100 1000`: slot 0 emerald **40**, slot 1 gold_ingot **20**.

Functional Storage drawer:
- `DrawerTile` has the Titanium `@Save` field `handler`. Titanium's `NBTManager` uses the field name when `@Save`
  has no value.
- Format: `handler.BigItems."0".{Stack:<ItemStack>, Amount:<int>}` (`BigInventoryHandler`). `Stack` is parsed with
  `ItemStack.OPTIONAL_CODEC`, so its count must be ≤ max stack size; 64 is used.
- Jar strings checked: `handler`, `BigItems`, `Stack`, `Amount`.
- oak_1 capacity is 32 stacks = 2048, so 500 fits.
- Expected `read_container 1012 100 1000`: 1 slot, stone **500**.

`find_item` totals (radius 16 around 1004,100,1002):
- stone **500**, emerald **40**, cobblestone **3064** (barrel 64 + bin 3000).
- gold_ingot: **20** after the RS import has finished. It is 52 before the import, and also 52 if RS2 blocks expose
  an item handler.

## 5. FTB Teams 2101.1.11 / FTB Chunks 2101.1.21 (tags v2101.1.11 / v2101.1.21)

- `ftbteams server create <name>` (greedy string, needs op level 2) works from the console.
  - `TeamManagerImpl.createServerTeam` uses `source.getPlayer()`, which can be null; the owner is then the nil
    UUID.
  - The team id is `UUID.randomUUID()`. No command sets it.
- `ftbchunks admin claim_as <team> [radius_in_blocks [anchor(x z) [dimension]]]`.
  - `forEachChunk`: radius 0 means one chunk. Anchor 1000 1000 gives chunk 62,62.
  - Server teams skip the claim limit (`!team.isServerTeam()` check).
  - Command nodes checked in both jars: `claim_as`, `radius_in_blocks`, `anchor`, `server`, `create`.
- The `TeamArgument` text form accepts a **short name** (`getTeamByName` → `getShortName()` =
  `<display with \W→_>#<first 8 hex of id>`) or a known player name. It does not accept a UUID or a display name.
  That is why the claim must be phase 2, after reading the short name.

Expected:
- `ftb_list_teams {"search":"SteveTest"}`: 1 team, type `server`, owner null, member_count 0.
- `ftb_team {"team":"SteveTest"}`: matches the display name exactly; members empty.
- `ftb_claim_at 1000 100 1000`: chunk 62,62, **claimed true**, owner SteveTest, force_loaded false.
- `ftb_claim_at 1020 100 1000`: chunk 63,62, claimed false.
- `ftb_team_claims`: overworld [62,62], total claimed 1, force-loaded 0. Limits: exempt true (server team); the other
  limit values may be null.

## 6. MineColonies 1.1.1374: no colony without a player

Source: tag `v1.21.1-1.1.1374-snapshot`, `com.minecolonies.core.commands`. The classes were compared with the
jar's `colonycommands` list.
- Command roots are `minecolonies` and `mc`, subtree `colony`. None of the commands creates a colony.
- Commands that exist:
  - Delete, info, list, teleport.
  - Raid, abandoned, deletable, rank, officer, change owner.
  - Claim/reclaim/show chunks, export, the RS reset commands.
  - `loadBackup`, `loadAllColoniesFromBackup`.
- A colony is only created by `CreateColonyMessage`, a client → server packet. It is sent when a player places a
  town hall (`minecolonies:blockhuttownhall`) and confirms in its GUI. It also checks the min/max distance to world
  spawn and the distance to other colonies.
- The only route without a player is `minecolonies colony loadBackup <id>`.
  - It reads `world/minecolonies/minecraft/overworld/colony<id>.dat` (or `.dat.deleted`) via
    `BackUpHelper.loadColonyBackup`, then `Colony.loadColony` + `addColonyDirect`.
  - It needs a real colony save file from some other world, with the town hall coordinates of that world. Not
    recommended; untested.
  - It is also unverified whether `ColonyIdArgument` accepts an id that does not exist yet. The argument only parses
    an integer; existence is checked later in `tryGetColony`, which `loadBackup` does not call.
- **Smallest manual step:** a human joins once in creative mode and runs `give @s minecolonies:blockhuttownhall`
  (or uses a supply camp). They place it at the far end of the test area (for example x≈1100, z≈1000), right-click
  it and confirm "Create colony", then log out. The colony persists in saved data. The `colony_*` tools can read it
  without a player, but citizens only tick while the chunk is loaded (force-load it).

## What was verified, and how

- Clones at the right tag or commit:
  - AE2 `neoforge/v19.2.17`, RS2 `v2.0.9`, FTB Teams `v2101.1.11`, FTB Chunks `v2101.1.21`, MineColonies
    `v1.21.1-1.1.1374-snapshot`.
  - SophisticatedStorage `7e8c0b9`, SophisticatedCore `c5b61e4`, FunctionalStorage `1.21-1.5.8`.
  - Titanium branch `1.21`, used only for the `@Save` naming rule; the jar is titanium-1.21-4.0.50, and the rule was
    confirmed by the `NBTManager` strings.
  - Mekanism `-sources.jar` 10.7.19.85.
- Every NBT key and component id in `world-build3.txt` was grepped in the matching server jar class.
- Not verified: everything at runtime.
  - Whether each `setblock` succeeds and the counts the tools actually return.
  - The QIO frequency registration from NBT.
  - Whether the RS storage block exposes an item capability.
  - The MineColonies backup route.
