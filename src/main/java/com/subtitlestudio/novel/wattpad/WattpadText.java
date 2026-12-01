package com.subtitlestudio.novel.wattpad;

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

    /**
     * The runs as text, one segment per line: each segment is wrapped in the marks of its run (bold, then italic, then
     * underline outermost to innermost), with its leading and trailing spaces outside the marks, so a mark never spans
     * a line (ChapterMarkup is per line) and a blank segment carries no marks at all.
     */
    private static String render(List<Run> runs, boolean marks) {
        StringBuilder out = new StringBuilder();
        for (Run run : runs) {
            String[] segments = run.text().split("\\R", -1);
            for (int n = 0; n < segments.length; n++) {
                if (n > 0) {
                    out.append('\n');
                }
                String seg = segments[n];
                String core = seg.strip();
                if (!marks || core.isEmpty() || !(run.bold() || run.italic() || run.underline())) {
                    out.append(seg);
                    continue;
                }
                int from = seg.indexOf(core);
                String open = (run.bold() ? "**" : "") + (run.italic() ? "*" : "") + (run.underline() ? "__" : "");
                String close = (run.underline() ? "__" : "") + (run.italic() ? "*" : "") + (run.bold() ? "**" : "");
                out.append(seg, 0, from).append(open).append(core).append(close).append(seg.substring(from + core.length()));
            }
        }
        return out.toString();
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
        String[] marked = render(runs, true).split("\\R", -1);
        String[] plain = render(runs, false).split("\\R", -1);
        List<String> current = new ArrayList<>();
        for (int n = 0; n < plain.length; n++) {
            String cleanPlain = plain[n].strip().replaceAll("[ \\t]{2,}", " ");
            if (cleanPlain.isEmpty()) {
                continue;
            }
            if (SceneBreak.isBreak(cleanPlain) || placeholderIndex(cleanPlain) >= 0) {
                flush(out, current);
                out.add(cleanPlain);
            } else {
                current.add((tag == null ? "" : tag) + marked[n].strip().replaceAll("[ \\t]{2,}", " "));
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
