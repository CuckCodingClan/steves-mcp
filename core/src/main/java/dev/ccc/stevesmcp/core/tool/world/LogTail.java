// Adapted from aomarai/minecraft-mcp (MIT), core/.../FileLogReader.java and LogRedaction.java
package dev.ccc.stevesmcp.core.tool.world;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/** Reads the end of the log (at most {@value #MAX_BYTES} bytes) and masks IP addresses. */
public final class LogTail {

    public static final int MAX_BYTES = 256 * 1024;
    public static final int MAX_LINE = 400;
    public static final String IP = "[ip]";

    private static final Pattern IPV4 = Pattern.compile("\\b(?:[0-9]{1,3}\\.){3}[0-9]{1,3}(?::[0-9]{1,5})?\\b");
    private static final String HEX = "[0-9a-fA-F]{1,4}";
    private static final String TAIL = "(?:" + HEX + "|[0-9]{1,3}(?:\\.[0-9]{1,3}){3})";
    private static final String V6 = "(?:(?:" + HEX + ":){7}" + TAIL
            + "|(?:" + HEX + "(?::" + HEX + "){0,6})?::(?:" + HEX + "(?::" + HEX + "){0,5}:)?" + TAIL + ")";
    private static final Pattern IPV6 = Pattern.compile(
            "(?<![\\w:.])(?:\\[" + V6 + "\\](?::[0-9]{1,5})?|" + V6 + ")(?![\\w:.])");

    private final Path file;

    public LogTail(Path file) {
        this.file = file;
    }

    /** Masks IPv4 and IPv6 addresses and cuts the line at {@value #MAX_LINE} characters. */
    public static String redact(String line) {
        String masked = IPV4.matcher(IPV6.matcher(line).replaceAll(IP)).replaceAll(IP);
        return masked.length() > MAX_LINE ? masked.substring(0, MAX_LINE) + "..." : masked;
    }

    /** All whole lines in the last {@value #MAX_BYTES} bytes, oldest first, not redacted. */
    public List<String> lastLines() throws IOException {
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        try (RandomAccessFile log = new RandomAccessFile(file.toFile(), "r")) {
            long length = log.length();
            long start = Math.max(0, length - MAX_BYTES);
            byte[] bytes = new byte[(int) (length - start)];
            log.seek(start);
            log.readFully(bytes);
            List<String> all = new String(bytes, StandardCharsets.UTF_8).lines().toList();
            return start > 0 && !all.isEmpty() ? all.subList(1, all.size()) : all;
        }
    }
}
