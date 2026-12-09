package dev.ccc.stevesmcp.core.port;

/** Reads the server itself. Called on the game thread only. */
public interface ServerReader {

    ServerInfo serverInfo();

    /**
     * Loaded mods whose id or name contains {@code search} (case-insensitive; null or empty means all),
     * ordered by id.
     */
    Page<ModInfo> listMods(String search, int offset, int limit);
}
