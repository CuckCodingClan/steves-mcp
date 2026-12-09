// Adapted from aomarai/minecraft-mcp (MIT), core/.../FileLogReader.java and LogRedaction.java
package dev.ccc.stevesmcp.core.tool.world;

import dev.ccc.stevesmcp.core.text.UntrustedText;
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

    // CSI (including colours), OSC/control strings, and simple ESC sequences.
    private static final Pattern ANSI = Pattern.compile(
            "(?:\\x1b\\[|\\x9b)[0-?]*+[ -/]*+[@-~]"
            + "|(?:\\x1b[\\]PX^_]|[\\x90\\x98\\x9d-\\x9f])[^\\x07\\x1b\\x9c]*+(?:\\x07|\\x1b\\\\|\\x9c|$)"
            + "|\\x1b[ -/]*+[0-~]");
    private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cf}\\u034f\\ufe00-\\ufe0f\\x{e0100}-\\x{e01ef}]");
    private static final Pattern WEBHOOK = Pattern.compile(
            "(?i)(?:https?://)?(?:(?:www|canary|ptb)\\.)?discord(?:app)?\\.com/api(?:/v[0-9]+)?/webhooks/\\S*");
    private static final Pattern JDBC = Pattern.compile("(?i)\\bjdbc:[^\\s\"']+");
    private static final Pattern USERINFO = Pattern.compile("(?i)(://)[^/@\\s\"'<>]+@", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern SECRET = Pattern.compile(
            "(?i)(?<![\\p{L}\\p{N}])((?:token|password|passwd|secret|(?:api[_-]?)?key|authorization)[\"']?)"
            + "\\s*[:=]\\s*(?:\"(?:\\\\.|[^\"\\\\])*+(?:\"|$)|'(?:\\\\.|[^'\\\\])*+(?:'|$)"
            + "|(?:(?:Bearer|Basic)\\s+)?[^\\s&;,\"'<>]*)");
    private static final Pattern HOME = Pattern.compile(
            "(?i)(?:[a-z]:[/\\\\]users[/\\\\]|(?<![\\w/])/(?:home|Users)/)[^/\\\\\\s\"'<>:]+");

    private final Path file;

    public LogTail(Path file) {
        this.file = file;
    }

    /** Masks common secrets and IPs before applying the Unicode-safe line limit. */
    public static String redact(String line) {
        String masked = INVISIBLE.matcher(ANSI.matcher(line).replaceAll("")).replaceAll("");
        masked = JDBC.matcher(masked).replaceAll("[jdbc]");
        masked = WEBHOOK.matcher(masked).replaceAll("[webhook]");
        masked = USERINFO.matcher(masked).replaceAll("$1[redacted]@");
        masked = SECRET.matcher(masked).replaceAll("$1=[redacted]");
        masked = HOME.matcher(masked).replaceAll("~");
        masked = IPV4.matcher(IPV6.matcher(masked).replaceAll(IP)).replaceAll(IP);
        String excerpt = UntrustedText.clean(masked, MAX_LINE - 3);
        // The helper adds an ellipsis only when it cuts; keep the entire 400-code-point budget.
        if (masked.codePointCount(0, masked.length()) > MAX_LINE) {
            return excerpt;
        }
        return UntrustedText.clean(masked, MAX_LINE);
    }

    record Tail(List<String> lines, boolean byteLimit) {}

    /** All whole lines in the last {@value #MAX_BYTES} bytes, oldest first, not redacted. */
    Tail lastLines() throws IOException {
        if (!Files.isRegularFile(file)) {
            return new Tail(List.of(), false);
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
