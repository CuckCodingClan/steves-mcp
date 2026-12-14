package dev.ccc.stevesmcp.core.port.world;

import dev.ccc.stevesmcp.core.tool.BlockPosition;

import java.util.Map;
import java.util.Optional;

/**
 * Who owns a position, as far as one optional mod knows. Called on the server thread. Read-only: must not load
 * chunks or create data. Implementations return an empty optional when nothing owns the position (or the mod cannot
 * tell without loading the chunk).
 *
 * <p>The map holds one entry per kind of owner, each a nested map of plain values:
 * <ul>
 *   <li>{@code claim}: {@code team} (name, untrusted), {@code team_id}, {@code force_loaded};</li>
 *   <li>{@code colony}: {@code id}, {@code name} (untrusted), {@code owner} (untrusted).</li>
 * </ul>
 */
public interface OwnershipProvider {

    Optional<Map<String, Object>> at(BlockPosition pos);
}
