package com.subtitlestudio.novel;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Formatting marks in chapter text (spec docs/superpowers/specs/2026-11-29-chapter-formatting-and-editor-tweaks-design.md):
 * {@code **bold**}, {@code *italic*}, {@code __underline__}, and a line starting with {@code [center]} or
 * {@code [right]}. The only Java parser of these marks; the renderer and the export both use it. Pure, never throws:
 * a mark that is not closed stays plain text.
 */
public final class ChapterMarkup {

    public enum Align { LEFT, CENTER, RIGHT }

    /** A styled range, offsets in {@link Line#plain()}. Unstyled text has no span. */
    public record Span(int start, int end, boolean bold, boolean italic, boolean underline) {}

    public record Line(Align align, String plain, List<Span> spans) {}

    private static final Pattern TAG = Pattern.compile("^\\[(center|right)\\] ?");

    private ChapterMarkup() {
    }

    /** One line of chapter text (no newline): tag removed, marks removed, styled spans over {@code plain}. */
    public static Line parse(String line) {
        String s = line == null ? "" : line;
        Align align = Align.LEFT;
        Matcher m = TAG.matcher(s);
        if (m.find()) {
            align = "center".equals(m.group(1)) ? Align.CENTER : Align.RIGHT;
            s = s.substring(m.end());
        }
        StringBuilder plain = new StringBuilder();
        List<Span> runs = new ArrayList<>();
        walk(s, false, false, false, plain, runs);
        return new Line(align, plain.toString(), merge(runs));
    }

    /** The line without its alignment tag (and nothing else changed). */
    public static String stripTag(String line) {
        return TAG.matcher(line).replaceFirst("");
    }

    private static List<Span> merge(List<Span> runs) {
        List<Span> out = new ArrayList<>();
        for (Span r : runs) {
            if (!r.bold() && !r.italic() && !r.underline()) {
                continue;
            }
            int last = out.size() - 1;
            if (last >= 0) {
                Span p = out.get(last);
                if (p.end() == r.start() && p.bold() == r.bold() && p.italic() == r.italic()
                        && p.underline() == r.underline()) {
                    out.set(last, new Span(p.start(), r.end(), p.bold(), p.italic(), p.underline()));
                    continue;
                }
            }
            out.add(r);
        }
        return out;
    }

    private static void emit(String text, boolean b, boolean i, boolean u, StringBuilder plain, List<Span> runs) {
        if (text.isEmpty()) {
            return;
        }
        int start = plain.length();
        plain.append(text);
        runs.add(new Span(start, plain.length(), b, i, u));
    }

    private static void walk(String s, boolean b, boolean i, boolean u, StringBuilder plain, List<Span> runs) {
        StringBuilder text = new StringBuilder();
        int n = s.length();
        int k = 0;
        while (k < n) {
            int end = -1;
            int open = 0;
            char kind = 0;
            if (s.startsWith("**", k)) {
                end = closePair(s, k + 2, '*');
                open = 2;
                kind = 'b';
            } else if (s.startsWith("__", k)) {
                end = closePair(s, k + 2, '_');
                open = 2;
                kind = 'u';
            } else if (s.charAt(k) == '*' && (k == 0 || s.charAt(k - 1) != '*')) {
                end = closeItalic(s, k);
                open = 1;
                kind = 'i';
            }
            if (end < 0) {
                text.append(s.charAt(k));
                k++;
                continue;
            }
            emit(text.toString(), b, i, u, plain, runs);
            text.setLength(0);
            String inner = s.substring(k + open, end);
            walk(inner, b || kind == 'b', i || kind == 'i', u || kind == 'u', plain, runs);
            k = end + open;
        }
        emit(text.toString(), b, i, u, plain, runs);
    }

    /** Index of the closing doubled delimiter (the last two of a run of them), or -1; the content must not be empty. */
    private static int closePair(String s, int from, char c) {
        String d = "" + c + c;
        int j = s.indexOf(d, from + 1);
        if (j < 0) {
            return -1;
        }
        while (j + 2 < s.length() && s.charAt(j + 2) == c) {
            j++;
        }
        return j;
    }

    /** Index of the star closing the italic opened at {@code open}, or -1 (no whitespace right inside, no stars next to it). */
    private static int closeItalic(String s, int open) {
        int n = s.length();
        if (open + 1 >= n || Character.isWhitespace(s.charAt(open + 1)) || s.charAt(open + 1) == '*') {
            return -1;
        }
        for (int j = open + 2; j < n; j++) {
            if (s.charAt(j) == '*' && !Character.isWhitespace(s.charAt(j - 1)) && s.charAt(j - 1) != '*'
                    && (j + 1 >= n || s.charAt(j + 1) != '*')) {
                return j;
            }
        }
        return -1;
    }
}
