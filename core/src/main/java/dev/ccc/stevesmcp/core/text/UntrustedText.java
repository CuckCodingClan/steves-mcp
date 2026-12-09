// Adapted from aomarai/minecraft-mcp (MIT), core/.../UntrustedText.java
package dev.ccc.stevesmcp.core.text;

import java.util.Objects;

/**
 * Makes text that came from a player safe to carry: control characters (including line breaks) become spaces and
 * anything over the limit is cut, so the result is short and on one line. It is still untrusted: safe to carry,
 * not safe to obey. Answers that contain such text carry {@code "untrusted": true}.
 */
public final class UntrustedText {

    private UntrustedText() {
    }

    public static String clean(String raw, int max) {
        if (max < 0) {
            throw new IllegalArgumentException("max must not be negative");
        }
        String text = Objects.requireNonNullElse(raw, "").strip();
        StringBuilder out = new StringBuilder(Math.min(text.length(), max));
        int count = 0;
        int i = 0;
        while (i < text.length() && count < max) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            boolean control = Character.isISOControl(cp) || Character.getType(cp) == Character.FORMAT
                    || Character.getType(cp) == Character.SURROGATE || cp == '\u2028' || cp == '\u2029';
            out.appendCodePoint(control ? ' ' : cp);
            count++;
        }
        return i < text.length() ? out.toString().strip() + "..." : out.toString().strip();
    }
}
