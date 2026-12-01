package com.subtitlestudio.novel.wattpad;

import com.subtitlestudio.novel.ChapterMarkup;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

/**
 * Turns the HTML fragment of {@code apiv2/storytext} into chapter text: one paragraph per block, paragraphs separated by
 * one blank line, {@code <br>} as a line break. Bold, italic and underline ({@code b/strong}, {@code i/em}, {@code u})
 * become the chapter marks {@code **x**}, {@code *x*}, {@code __x__}, and a block centred or right-aligned (style or
 * align attribute) gets {@code [center] } / {@code [right] } on each of its lines; other tags are transparent.
 * {@link #parse} keeps each image as a placeholder
 * paragraph {@code [[image-url:<index>]]} where it stands; {@link #toPlain} drops images.
 */
public final class WattpadText {

    private static final Pattern TEXT_ALIGN = Pattern.compile("text-align\\s*:\\s*(center|right)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLACEHOLDER = Pattern.compile("^\\[\\[image-url:(\\d+)]]$");

    /** The text, with a placeholder paragraph per image, and the image URLs the placeholders index. */
    public record Parsed(String text, List<String> imageUrls) {
    }

    private WattpadText() {
    }

    public static String placeholder(int index) {
        return "[[image-url:" + index + "]]";
    }

    /** The index a placeholder paragraph stands for, or -1 when the paragraph is not a placeholder. */
    public static int placeholderIndex(String paragraph) {
        if (paragraph == null) {
            return -1;
        }
        Matcher m = PLACEHOLDER.matcher(paragraph.strip());
        return m.matches() ? Integer.parseInt(m.group(1)) : -1;
    }

    /** The text without images. */
    public static String toPlain(String html) {
        return convert(html, null);
    }

    /** The text with one placeholder paragraph per image (an {@code <img>} without {@code src} is ignored). */
    public static Parsed parse(String html) {
        List<String> urls = new ArrayList<>();
        String text = convert(html, urls);
        return new Parsed(text, urls);
    }

    private static String convert(String html, List<String> imageUrls) {
        if (html == null || html.isBlank()) {
            return "";
        }
        Document doc = Jsoup.parseBodyFragment(html);
        doc.select("br").forEach(br -> br.replaceWith(new TextNode("\n")));
        if (imageUrls == null) {
            doc.select("img").remove();
        } else {
            for (Element img : doc.select("img")) {
                String src = img.attr("src").strip();
                if (src.isEmpty()) {
                    img.remove();
                    continue;
                }
                imageUrls.add(src);
                img.replaceWith(new TextNode("\n" + placeholder(imageUrls.size() - 1) + "\n"));
            }
        }
        doc.select("script, style").remove();
        List<String> paragraphs = new ArrayList<>();
        List<Run> loose = new ArrayList<>();
        for (Node node : doc.body().childNodes()) {
            if (node instanceof Element e && e.isBlock()) {
                addParagraphs(paragraphs, loose, null);
                loose.clear();
                List<Run> runs = new ArrayList<>();
                collect(e, false, false, false, runs);
                addParagraphs(paragraphs, runs, alignTag(e));
            } else {
                collect(node, false, false, false, loose);
            }
        }
        addParagraphs(paragraphs, loose, null);
        return String.join("\n\n", paragraphs).strip();
    }

    /** A stretch of text with the marks active over it. */
    private record Run(String text, boolean bold, boolean italic, boolean underline) {
        boolean sameMarks(boolean b, boolean i, boolean u) {
            return bold == b && italic == i && underline == u;
        }
    }

    /** Flattens a node into runs, merging neighbours that carry the same marks. Unknown tags are transparent. */
    private static void collect(Node node, boolean b, boolean i, boolean u, List<Run> runs) {
        if (node instanceof TextNode t) {
            String text = t.getWholeText().replace(' ', ' ');
            if (text.isEmpty()) {
                return;
            }
            int last = runs.size() - 1;
            if (last >= 0 && runs.get(last).sameMarks(b, i, u)) {
                runs.set(last, new Run(runs.get(last).text() + text, b, i, u));
            } else {
                runs.add(new Run(text, b, i, u));
            }
        } else if (node instanceof Element e) {
            String tag = e.normalName();
            boolean nb = b || tag.equals("b") || tag.equals("strong");
            boolean ni = i || tag.equals("i") || tag.equals("em");
            boolean nu = u || tag.equals("u");
            for (Node child : e.childNodes()) {
                collect(child, nb, ni, nu, runs);
            }
        }
    }

    /** One piece of a line: text (no line break) and its marks. */
    private record Seg(String text, boolean bold, boolean italic, boolean underline) {
        boolean has(int mark) {
            return mark == 0 ? bold : mark == 1 ? italic : underline;
        }

        boolean marked() {
            return bold || italic || underline;
        }

        /** Without its innermost mark (underline, else italic, else bold). */
        Seg withoutInnermost() {
            if (underline) {
                return new Seg(text, bold, italic, false);
            }
            return italic ? new Seg(text, bold, false, false) : new Seg(text, false, false, false);
        }
    }

    /** The runs split into lines (on every line break), each line a list of segments. */
    private static List<List<Seg>> toLines(List<Run> runs) {
        List<List<Seg>> lines = new ArrayList<>();
        lines.add(new ArrayList<>());
        for (Run run : runs) {
            String[] parts = run.text().split("\\R", -1);
            for (int n = 0; n < parts.length; n++) {
                if (n > 0) {
                    lines.add(new ArrayList<>());
                }
                if (!parts[n].isEmpty()) {
                    lines.get(lines.size() - 1).add(new Seg(parts[n], run.bold(), run.italic(), run.underline()));
                }
            }
        }
        return lines;
    }

    private static String plainOf(List<Seg> segs) {
        StringBuilder sb = new StringBuilder();
        segs.forEach(s -> sb.append(s.text()));
        return sb.toString();
    }

    /**
     * One line with its marks written so ChapterMarkup reads them back. The marks are nested as a tree: the mark covering most text is the
     * outermost, ties going bold, italic, underline, and a run of neighbouring pieces that share a mark is wrapped once (so
     * {@code <b>a<i>b</i></b>} is {@code **a*b***}, never {@code **a*****b***}). A group's leading and trailing
     * spaces stay outside its marks and a blank group gets none. Some neighbours cannot be written in this syntax
     * (italic touching bold with nothing shared: {@code *a***b**}); the result is checked by parsing it back and, when
     * it does not read back as the same text and styling, the innermost mark of the shortest marked piece is dropped
     * (its text stays) until it does.
     */
    private static String markedLine(List<Seg> segs) {
        List<Seg> work = new ArrayList<>(segs);
        while (true) {
            String out = nest(work, 7);
            if (readsBack(out, work)) {
                return out;
            }
            int shortest = -1;
            for (int n = 0; n < work.size(); n++) {
                Seg s = work.get(n);
                if (s.marked() && !s.text().isBlank() && (shortest < 0 || s.text().length() < work.get(shortest).text().length())) {
                    shortest = n;
                }
            }
            if (shortest < 0) {
                return plainOf(work);
            }
            work.set(shortest, work.get(shortest).withoutInnermost());
        }
    }

    /** Wraps the pieces in the marks of the bit set {@code remaining} (1 bold, 2 italic, 4 underline); the widest one is outermost. */
    private static String nest(List<Seg> segs, int remaining) {
        int mark = -1;
        int best = 0;
        for (int m = 0; m < 3; m++) {
            if ((remaining & (1 << m)) == 0) {
                continue;
            }
            int width = 0;
            for (Seg seg : segs) {
                if (seg.has(m)) {
                    width += seg.text().strip().length();
                }
            }
            if (width > best) {
                best = width;
                mark = m;
            }
        }
        if (mark < 0) {
            return plainOf(segs);
        }
        int rest = remaining & ~(1 << mark);
        String open = mark == 0 ? "**" : mark == 1 ? "*" : "__";
        StringBuilder out = new StringBuilder();
        int n = 0;
        while (n < segs.size()) {
            boolean has = segs.get(n).has(mark);
            int end = n;
            while (end < segs.size() && segs.get(end).has(mark) == has) {
                end++;
            }
            List<Seg> group = new ArrayList<>(segs.subList(n, end));
            n = end;
            if (!has) {
                out.append(nest(group, rest));
                continue;
            }
            StringBuilder lead = new StringBuilder();
            StringBuilder trail = new StringBuilder();
            while (!group.isEmpty() && group.get(0).text().isBlank()) {
                lead.append(group.remove(0).text());
            }
            while (!group.isEmpty() && group.get(group.size() - 1).text().isBlank()) {
                trail.insert(0, group.remove(group.size() - 1).text());
            }
            if (!group.isEmpty()) {
                Seg first = group.get(0);
                String t = first.text();
                int k = 0;
                while (k < t.length() && Character.isWhitespace(t.charAt(k))) {
                    k++;
                }
                lead.append(t, 0, k);
                group.set(0, new Seg(t.substring(k), first.bold(), first.italic(), first.underline()));
                Seg last = group.get(group.size() - 1);
                String u = last.text();
                int m = u.length();
                while (m > 0 && Character.isWhitespace(u.charAt(m - 1))) {
                    m--;
                }
                trail.insert(0, u.substring(m));
                group.set(group.size() - 1, new Seg(u.substring(0, m), last.bold(), last.italic(), last.underline()));
            }
            out.append(lead);
            if (!group.isEmpty()) {
                out.append(open).append(nest(group, rest)).append(open);
            }
            out.append(trail);
        }
        return out.toString();
    }

    /** True when {@code line} parses back to the pieces' text with the same marks on every non-space character. */
    private static boolean readsBack(String line, List<Seg> segs) {
        ChapterMarkup.Line parsed = ChapterMarkup.parse(line);
        String expected = plainOf(segs);
        if (!parsed.plain().equals(expected)) {
            return false;
        }
        int pos = 0;
        for (Seg s : segs) {
            for (int k = 0; k < s.text().length(); k++, pos++) {
                if (Character.isWhitespace(s.text().charAt(k))) {
                    continue;
                }
                final int at = pos;
                boolean b = false;
                boolean i = false;
                boolean u = false;
                for (ChapterMarkup.Span span : parsed.spans()) {
                    if (span.start() <= at && at < span.end()) {
                        b |= span.bold();
                        i |= span.italic();
                        u |= span.underline();
                    }
                }
                if (b != s.bold() || i != s.italic() || u != s.underline()) {
                    return false;
                }
            }
        }
        return true;
    }

    /** {@code [center] } or {@code [right] } for a block aligned that way by its style or align attribute, else "". */
    private static String alignTag(Element block) {
        String align = block.attr("align").strip().toLowerCase(Locale.ROOT);
        Matcher m = TEXT_ALIGN.matcher(block.attr("style"));
        if (m.find()) {
            align = m.group(1).toLowerCase(Locale.ROOT);
        }
        return align.equals("center") || align.equals("right") ? "[" + align + "] " : "";
    }

    /**
     * Adds one paragraph, splitting scene-break and image lines out so each is a paragraph of its own. The marked and
     * the plain rendering have the same lines; scene-break and image lines are judged and emitted from the plain one,
     * so they never carry marks or an alignment tag.
     */
    private static void addParagraphs(List<String> out, List<Run> runs, String tag) {
        if (runs.isEmpty()) {
            return;
        }
        List<String> current = new ArrayList<>();
        for (List<Seg> segs : toLines(runs)) {
            String cleanPlain = plainOf(segs).strip().replaceAll("[ \\t]{2,}", " ");
            if (cleanPlain.isEmpty()) {
                continue;
            }
            if (SceneBreak.isBreak(cleanPlain) || placeholderIndex(cleanPlain) >= 0) {
                flush(out, current);
                out.add(cleanPlain);
            } else {
                current.add((tag == null ? "" : tag) + markedLine(segs).strip().replaceAll("[ \\t]{2,}", " "));
            }
        }
        flush(out, current);
    }

    private static void flush(List<String> out, List<String> current) {
        if (!current.isEmpty()) {
            out.add(String.join("\n", current));
            current.clear();
        }
    }
}
