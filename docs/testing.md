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

Before a release, the jar is dropped into a copy of the ATM10 8.1 server (all mods) and the server
is started once. A script connects over MCP, runs a fixed list of read-only calls against a
prepared test world and stops the server. This catches conflicts with the other mods in the pack.
It is run by hand on a large machine; it is not part of CI.

The script is [`scripts/smoke/Smoke.java`](../scripts/smoke/README.md): one Java file that only needs
Java 21 (`java Smoke.java ...`), so it runs on a Windows server machine without Python or Gradle. It waits
for the server to come up, checks that every integration registered its tools, runs a fixed set of calls
that must work on a fresh world, and can run extra calls against structures you built in the test world.
It writes a JSON report and exits with 0 only when nothing failed. Its README explains how to run it.
