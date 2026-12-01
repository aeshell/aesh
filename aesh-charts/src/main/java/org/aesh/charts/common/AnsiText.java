package org.aesh.charts.common;

/**
 * Visible-length computation for text containing ANSI SGR escape
 * sequences. A plain scanner — the first {@code java.util.regex.Pattern}
 * use in a JVM drags in the regex engine, its internal lambdas, the
 * LambdaMetafactory bootstrap and the Class-File API (~130 classes on a
 * cold render path); chart rendering must not pay that (#804).
 */
public final class AnsiText {

    private AnsiText() {
    }

    /**
     * Number of characters outside complete ANSI SGR sequences
     * ({@code ESC [ ;digits* m}) — exactly what
     * {@code replaceAll("\u001B\\[[;\\d]*m", "").length()} returns,
     * including the edge cases: an unterminated {@code ESC[} has no match,
     * so all its characters count.
     */
    public static int visibleLength(String text) {
        int length = 0;
        int n = text.length();
        for (int i = 0; i < n; i++) {
            char c = text.charAt(i);
            if (c == '\u001B' && i + 1 < n && text.charAt(i + 1) == '[') {
                int j = i + 2;
                while (j < n && (text.charAt(j) == ';' || (text.charAt(j) >= '0' && text.charAt(j) <= '9')))
                    j++;
                if (j < n && text.charAt(j) == 'm') {
                    i = j; // skip the whole SGR sequence, including the 'm'
                    continue;
                }
            }
            length++;
        }
        return length;
    }
}
