package dev.ccc.stevesmcp.core.tool.ftb;

import java.util.regex.Pattern;

/** Text helpers for FTB names and quest titles. */
public final class FtbText {

    /** Longest team name or quest title that goes into an answer. */
    public static final int MAX_NAME = 120;

    private static final Pattern COLOUR_CODE = Pattern.compile("&[0-9a-fk-orzA-FK-ORZ]");
    private static final String AMPERSAND_MARK = "\u0001AMP\u0001";

    private FtbText() {
    }

    /**
     * A quest or chapter title as plain text: legacy {@code &} colour and format codes removed, an escaped
     * ampersand (backslash, optionally doubled, then {@code &}) turned into {@code &}, a literal backslash-n
     * turned into a space. Not yet cleaned of control characters: pass the result to {@code UntrustedText.clean}.
     */
    public static String plain(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.replace("\\\\&", AMPERSAND_MARK).replace("\\&", AMPERSAND_MARK);
        text = COLOUR_CODE.matcher(text).replaceAll("");
        text = text.replace("\\\\n", " ").replace("\\n", " ");
        return text.replace(AMPERSAND_MARK, "&");
    }

    /** {@link #plain} then {@code UntrustedText.clean} with the standard limit. */
    public static String title(String raw) {
        return dev.ccc.stevesmcp.core.text.UntrustedText.clean(plain(raw), MAX_NAME);
    }
}
