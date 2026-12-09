package dev.ccc.stevesmcp.core.port.ftb;

/**
 * An FTB team as the tools name it. {@code name} is the display name, which a player chose: untrusted text.
 *
 * @param id        team uuid
 * @param shortName {@code Sanitized_Display#xxxxxxxx}, unique
 * @param type      {@code player}, {@code party} or {@code server}
 */
public record TeamRef(String id, String name, String shortName, String type) {
}
