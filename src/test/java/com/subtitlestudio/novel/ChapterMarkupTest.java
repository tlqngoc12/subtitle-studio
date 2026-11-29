package com.subtitlestudio.novel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.subtitlestudio.novel.ChapterMarkup.Align;
import com.subtitlestudio.novel.ChapterMarkup.Line;
import com.subtitlestudio.novel.ChapterMarkup.Span;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChapterMarkupTest {

    @Test
    void plainLineHasNoSpans() {
        Line l = ChapterMarkup.parse("Xin chào");
        assertEquals(Align.LEFT, l.align());
        assertEquals("Xin chào", l.plain());
        assertTrue(l.spans().isEmpty());
    }

    @Test
    void boldItalicUnderline() {
        Line l = ChapterMarkup.parse("a **b** *c* __d__");
        assertEquals("a b c d", l.plain());
        assertEquals(List.of(new Span(2, 3, true, false, false), new Span(4, 5, false, true, false),
                new Span(6, 7, false, false, true)), l.spans());
    }

    @Test
    void nested() {
        Line l = ChapterMarkup.parse("**__x__**");
        assertEquals("x", l.plain());
        assertEquals(List.of(new Span(0, 1, true, false, true)), l.spans());
    }

    @Test
    void boldItalicWithTripleStars() {
        Line l = ChapterMarkup.parse("***b***");
        assertEquals("b", l.plain());
        assertEquals(List.of(new Span(0, 1, true, true, false)), l.spans());
    }

    @Test
    void centerAndRightTags() {
        Line c = ChapterMarkup.parse("[center]**Thư**");
        assertEquals(Align.CENTER, c.align());
        assertEquals("Thư", c.plain());
        assertEquals(List.of(new Span(0, 3, true, false, false)), c.spans());
        Line r = ChapterMarkup.parse("[right] Ký tên");
        assertEquals(Align.RIGHT, r.align());
        assertEquals("Ký tên", r.plain());
    }

    @Test
    void sceneBreakAndLoneStarStayPlain() {
        for (String s : new String[] {"* * *", "***", "5 * 3 = 15", "5 * 3 *mở"}) {
            Line l = ChapterMarkup.parse(s);
            assertEquals(s, l.plain());
            assertTrue(l.spans().isEmpty(), s);
        }
    }

    @Test
    void unclosedMarkIsPlain() {
        Line l = ChapterMarkup.parse("**mở mà không đóng");
        assertEquals("**mở mà không đóng", l.plain());
        assertTrue(l.spans().isEmpty());
    }

    @Test
    void tagNotAtStartIsText() {
        Line l = ChapterMarkup.parse("a [center] b");
        assertEquals(Align.LEFT, l.align());
        assertEquals("a [center] b", l.plain());
    }
}
