# Chapter formatting + editor tweaks Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Bold/italic/underline/alignment marks in chapter text (drawn in chapter images and export), a `⋯` menu for Reload from file + Reopen in the Vietsub editor, and a one-tap Apply button in the Check/Review popover.

**Architecture:** Formatting is plain-text markup stored in `t_chapter.text_vi` (no migration). One Java parser (`novel/ChapterMarkup`) feeds `NovelRenderer` and `ChapterExportFormat`; one TS helper (`lib/chapterMarkup.ts`) powers the toolbar. UI changes reuse `ui/ActionMenu`, `IconButton`, the sticky chapter bar slot.

**Tech Stack:** Spring Boot / Java 21 (Java2D `AttributedString`, `LineBreakMeasurer`), React + TS + Vite, vitest + Testing Library, lucide-react.

**Spec:** `docs/superpowers/specs/2026-11-29-chapter-formatting-and-editor-tweaks-design.md`

## Global Constraints

- Marks: `**bold**`, `*italic*`, `__underline__`; a line starting with `[center]` or `[right]` (left = no tag). Alignment is per line; inline marks never span lines.
- Italic keeps today's rule: no whitespace right inside the stars (`* * *` stays plain text). Bold regex as today `\*\*(.+?)\*\*`.
- An unclosed mark is plain text; never throws.
- `NovelRenderer.VERSION` 7 → 8.
- UI copy in English. Brand colours: Apply button = primary orange (`button--primary`), pressed state = existing purple pressed style. Red only for delete/errors.
- Touch targets 44px via the existing `@media (pointer: coarse)` rule; do not remove it.
- Text edits from toolbar/shortcuts go through `document.execCommand('insertText')` with `onTextChange` fallback, exactly like `useChapterCheck.apply` (keeps Ctrl+Z).
- Commit messages, PR in English. One PR at the end (Opus reviews the whole branch first).

## Review Focus

- Text containing `* * *` / `***` scene breaks or a lone `*` (e.g. "5 * 3"): must render and export unchanged — test in Task 1.
- `[center]` combined with inline marks and emoji on the same line: tag stripped, styles + emoji fallback both applied — test in Task 2.
- Bold toggle on a selection that already sits inside `**…**` (selection excludes the stars): unwrap, not double-wrap — test in Task 3.
- Alignment button with a selection spanning several lines including blank lines: blank lines get no tag — test in Task 3.
- Locked (published-and-busy / translating) chapter: toolbar buttons disabled and shortcuts do nothing — test in Task 4.

---

### Task 1: `ChapterMarkup` parser + export

**Files:**
- Create: `src/main/java/com/subtitlestudio/novel/ChapterMarkup.java`
- Modify: `src/main/java/com/subtitlestudio/novel/ChapterExportFormat.java`
- Test: `src/test/java/com/subtitlestudio/novel/ChapterMarkupTest.java`, `src/test/java/com/subtitlestudio/novel/ChapterExportFormatTest.java`

**Interfaces — Produces:**
```java
public final class ChapterMarkup {
    public enum Align { LEFT, CENTER, RIGHT }
    public record Span(int start, int end, boolean bold, boolean italic, boolean underline) {} // offsets in plain
    public record Line(Align align, String plain, List<Span> spans) {}
    /** One line of chapter text (no '\n'): tag removed, marks removed, styled spans over `plain`. */
    public static Line parse(String line);
}
```
Spans cover only styled ranges (unstyled text has no span); overlapping styles from nesting are split into non-overlapping spans with combined flags.

- [ ] **Step 1: Write failing `ChapterMarkupTest`**
  - `plainLineHasNoSpans`: `parse("Xin chào")` → `LEFT`, plain `"Xin chào"`, no spans.
  - `boldItalicUnderline`: `parse("a **b** *c* __d__")` → plain `"a b c d"`, spans `(2,3,bold)`, `(4,5,italic)`, `(6,7,underline)`.
  - `nested`: `parse("**__x__**")` → plain `"x"`, one span `(0,1,bold+underline)`.
  - `centerAndRightTags`: `parse("[center]**Thư**")` → `CENTER`, plain `"Thư"`, bold span; `parse("[right] Ký tên")` → `RIGHT`, plain `"Ký tên"` (one space after tag stripped).
  - `sceneBreakAndLoneStarStayPlain`: `"* * *"`, `"***"`, `"5 * 3 = 15"` → plain equals input, no spans.
  - `unclosedMarkIsPlain`: `"**mở mà không đóng"` → plain equals input.
  - `tagNotAtStartIsText`: `"a [center] b"` → `LEFT`, plain equals input.
- [ ] **Step 2: Run** `mvn test -Dskip.npm -Dtest=ChapterMarkupTest` → FAIL (class missing).
- [ ] **Step 3: Implement `ChapterMarkup.parse`.** Strip `^\[(center|right)\] ?` first; then a left-to-right scan that pairs `**`, `__`, `*` using the existing BOLD/ITALIC regex rules (italic: no whitespace inside the stars, not adjacent to another `*`); unmatched delimiters stay as text.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Add failing export tests** in `ChapterExportFormatTest`:
  - `htmlUnderline`: `html("H","a __b__")` contains `<p>a <u>b</u></p>`.
  - `htmlAlignment`: `html("H","[center]Thư\n[right]Ký")` contains `<p style="text-align:center">Thư</p>` and `<p style="text-align:right">Ký</p>`.
  - `htmlEscapesInsideMarks`: `"**<b>**"` → `<strong>&lt;b&gt;</strong>`.
  - `markdownUnderlineAndTags`: `markdown("H","[center]__x__ **y**")` → `"# H\n\n<u>x</u> **y**"`.
  - Existing bold/italic export tests still pass unchanged.
- [ ] **Step 6: Run** `mvn test -Dskip.npm -Dtest=ChapterExportFormatTest` → FAIL.
- [ ] **Step 7: Rewrite `ChapterExportFormat.html`/`markdown` on top of `ChapterMarkup.parse`** (HTML: escape `plain` per span, wrap `<strong>`/`<em>`/`<u>`; markdown: per line drop the tag and turn `__x__` into `<u>x</u>`, keep `*`/`**` as written). Remove the now-unused BOLD/ITALIC patterns if nothing else uses them.
- [ ] **Step 8: Run** both test classes → PASS.
- [ ] **Step 9: Commit** `feat: parse chapter formatting marks and export them`.

### Task 2: Renderer draws marks and alignment

**Files:**
- Modify: `src/main/java/com/subtitlestudio/novel/render/NovelRenderer.java` (`render` paragraph loop ~L100-136, `Line` record, `draw` ~L196-199, `layouts`/`styled` ~L225-262, `VERSION`)
- Test: `src/test/java/com/subtitlestudio/novel/render/NovelRendererTest.java`

**Interfaces — Consumes:** `ChapterMarkup.parse(String)` from Task 1.

**Key fact:** `TextAttribute.FONT` overrides `WEIGHT`/`POSTURE`, so bold/italic runs must set `TextAttribute.FONT` to `body.deriveFont(Font.BOLD | Font.ITALIC …)` for that range (cache the 3 derived fonts in fields). `TextAttribute.UNDERLINE = UNDERLINE_ON` works alongside FONT. Emoji fallback must keep the run's style (it already uses `base.getStyle()` — apply it per run).

- [ ] **Step 1: Write failing tests**
  - `versionIsEight`: `NovelRenderer.VERSION == 8`.
  - `marksAreNotDrawnAsStars`: package-private `AttributedString styledLine(ChapterMarkup.Line)`; the iterator text of `styledLine(parse("**đậm** *nghiêng* __gạch__"))` equals `"đậm nghiêng gạch"`.
  - `styledRunsUseBoldItalicFonts`: for `parse("a **b** *c*")` the FONT attribute at index 2 has `isBold()`, at index 4 `isItalic()`; UNDERLINE at a `__` span is `UNDERLINE_ON`.
  - `centerAndRightAreOffset`: render `"[center]Ngắn"` and `"[right]Ngắn"` and `"Ngắn"` on the same format; the leftmost non-transparent text pixel column of the centred image is > the plain one, and the right-aligned one > the centred one.
  - `centerWithEmojiAndBold`: `"[center]**Chào** 😀"` renders without exception and no `[center]` glyphs (styledLine plain = `"Chào 😀"`).
- [ ] **Step 2: Run** `mvn test -Dskip.npm -Dtest=NovelRendererTest` → FAIL.
- [ ] **Step 3: Implement.** In the paragraph loop parse each non-image line with `ChapterMarkup.parse`; build the `AttributedString` from `plain` + spans + emoji fallback; carry `Align` into `Line` (add a field); in `draw` compute x = `margin` / `margin + (wrap - layout.getAdvance())/2` / `margin + wrap - layout.getAdvance()`. Heading keeps today's path. Bump `VERSION` to 8.
- [ ] **Step 4: Run** `NovelRendererTest` and `RenderCacheTest` → PASS.
- [ ] **Step 5: Commit** `feat: draw bold, italic, underline and alignment in chapter images`.

### Task 3: `lib/chapterMarkup.ts` editing helpers

**Files:**
- Create: `frontend/src/lib/chapterMarkup.ts`
- Test: `frontend/src/lib/chapterMarkup.test.ts`

**Interfaces — Produces:**
```ts
export type InlineMark = 'bold' | 'italic' | 'underline';   // '**' | '*' | '__'
export type Align = 'left' | 'center' | 'right';
export interface Edit { start: number; end: number; insert: string; selStart: number; selEnd: number }
/** Wrap or unwrap [selStart, selEnd) of text with the mark; returns the single replacement to apply. */
export function toggleInline(text: string, selStart: number, selEnd: number, mark: InlineMark): Edit;
/** Set the alignment tag of every non-empty line touched by the selection. */
export function setAlign(text: string, selStart: number, selEnd: number, align: Align): Edit;
/** Alignment of the line holding `pos`. */
export function alignAt(text: string, pos: number): Align;
```
`Edit` replaces `text.slice(start,end)` with `insert`, then the selection becomes `[selStart, selEnd)` in the new text.

- [ ] **Step 1: Write failing tests** (apply an `Edit` with a small local helper and assert the resulting text + selection):
  - `wrapsSelectionBold`: `"a bc d"`, sel 2..4 → `"a **bc** d"`, sel 4..6.
  - `unwrapsWhenStarsAroundSelection`: `"a **bc** d"`, sel 4..6, bold → `"a bc d"`, sel 2..4.
  - `unwrapsWhenSelectionIncludesStars`: same text, sel 2..8 → `"a bc d"`.
  - `emptySelectionInsertsPair`: `"ab"`, sel 1..1, italic → `"a**b"`, caret 2..2.
  - `underlineUsesDoubleUnderscore`: sel wraps with `__`.
  - `italicDoesNotUnwrapBold`: `"**b**"`, sel 2..3, italic → `"***b***"`.
  - `centerTagsTouchedLines`: `"x\n\ny\nz"`, sel 0..4 (x..y), center → `"[center]x\n\n[center]y\nz"`.
  - `rightReplacesCenter`, `leftRemovesTag`.
  - `alignAtReadsTag`: `alignAt("[right]a\nb", 1) === 'right'`, `alignAt(..., 9) === 'left'`.
- [ ] **Step 2: Run** `cd frontend && npx vitest run src/lib/chapterMarkup.test.ts` → FAIL.
- [ ] **Step 3: Implement** (pure functions, no DOM). Bold unwrap checks `**` immediately outside or as the selection's own ends; italic must check a single `*` not part of `**`.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat: chapter text markup editing helpers`.

### Task 4: Formatting toolbar + shortcuts

**Files:**
- Create: `frontend/src/components/chapter/FormatToolbar.tsx` (+ `FormatToolbar.css` if needed)
- Modify: `frontend/src/components/chapter/ChapterTextEditor.tsx` (portal into `barSlot` like `CheckNavigator`; fallback into `.chapter-text__tools`; textarea `onKeyDown` shortcuts)
- Test: `frontend/src/components/chapter/FormatToolbar.test.tsx`

**Interfaces — Consumes:** Task 3 helpers. **Produces:**
```ts
export function FormatToolbar(props: {
  textRef: RefObject<HTMLTextAreaElement | null>;
  text: string;
  disabled: boolean;
  onTextChange: (text: string) => void;
}): JSX.Element;
/** Shared by toolbar buttons and shortcuts. */
export function applyEdit(el: HTMLTextAreaElement, edit: Edit, onTextChange: (t: string) => void): void;
```
Buttons (IconButton, size `s`, labels exactly): `Bold (Ctrl+B)`, `Italic (Ctrl+I)`, `Underline (Ctrl+U)`, `Align left`, `Align center`, `Align right`; group `role="toolbar" aria-label="Formatting"`. The align button matching `alignAt(text, caret)` has `aria-pressed="true"`. Buttons use `onMouseDown={e => e.preventDefault()}` so the textarea keeps its selection.

- [ ] **Step 1: Write failing tests** (render `ChapterTextEditor` via the existing test setup in `ChapterCheck.test.tsx` as a model, or a minimal harness around `FormatToolbar` + textarea):
  - `boldButtonWrapsSelection`: select "bc" in `"a bc d"`, click "Bold (Ctrl+B)" → onTextChange called with `"a **bc** d"`.
  - `ctrlBShortcut`, `ctrlIShortcut`, `ctrlUShortcut` (also `metaKey`) in the textarea → same results; default prevented.
  - `alignCenterTagsLine` + `alignButtonShowsPressed` (caret on a `[center]` line → "Align center" pressed).
  - `disabledWhenLocked`: `locked` → all 6 buttons disabled; Ctrl+B in textarea leaves text unchanged.
  - `renderedInBarSlotWhenGiven`: with `barSlot` element, toolbar is inside it.
- [ ] **Step 2: Run** `npx vitest run src/components/chapter/FormatToolbar.test.tsx` → FAIL.
- [ ] **Step 3: Implement** `FormatToolbar` and `applyEdit` (focus el, `setSelectionRange(edit.start, edit.end)`, `execCommand('insertText', false, edit.insert)`, fallback `onTextChange(...)`; then `setSelectionRange(edit.selStart, edit.selEnd)`). Wire into `ChapterTextEditor`; shortcuts only when not `locked`. Keep Escape/Tab handling there intact.
- [ ] **Step 4: Run** the new test + `ChapterCheck.test.tsx` + `ChapterReview.test.tsx` → PASS.
- [ ] **Step 5: Commit** `feat: formatting toolbar for chapter text`.

### Task 5: Apply button in the Check/Review popover

**Files:**
- Modify: `frontend/src/components/chapter/CheckPopover.tsx` (`RuleBody` ~L116-135), `frontend/src/components/chapter/Check.css`
- Test: `frontend/src/components/chapter/ChapterCheck.test.tsx` (and `ChapterReview.test.tsx` for review mode)

- [ ] **Step 1: Write failing tests**
  - `applyButtonAppliesOnSingleClick`: open a check suggestion, one `user.click` on the row's button named `Apply "<suggestion text as shown>"` (visible text "Apply") → text replaced.
  - `reviewApplyButton`: same in review mode, including a "Delete passage" row (`Apply "Delete passage"`).
  - Existing `singleClickDoesNotApply` (on the chip) still passes.
  - Hint text is exactly `Tap Apply, double-click or press Enter`.
- [ ] **Step 2: Run** those files → FAIL.
- [ ] **Step 3: Implement**: each suggestion becomes a row `.check-popover__row` = chip + `<button type="button" className="button button--s button--primary" aria-label={`Apply "${shown}"`}>Apply</button>` calling `onApply(issue, s)`. Long review chips (`check-chip--block`) wrap; Apply stays aligned to the row's top-right. Tab from the textarea still focuses the first chip.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat: one-tap Apply button for check and review suggestions`.

### Task 6: Vietsub editor `⋯` menu + docs

**Files:**
- Modify: `frontend/src/pages/VietsubEditPage.tsx` (~L416-457), `frontend/src/pages/VietsubEditPage.test.tsx` (Reopen tests ~L754-780, `Reload from file` describe ~L946)
- Modify: `CLAUDE.md`, `PROGRESS.md`

- [ ] **Step 1: Update tests first**: a helper `openMore()` clicks the button named `More actions`, then the tests find menu items `Reload from file` / `Reopen` there. New cases:
  - `menuHasReloadDisabledWithoutFile`: no `viManualFile` → item disabled, tooltip `No vi_manual.srt file for this video.`
  - `reopenOnlyWhenDone`: not DONE → no `Reopen` item and the `Mark as done` button is still outside the menu.
  - `noReloadButtonOutsideMenu`: no top-level button named `Reload from file` before opening the menu.
- [ ] **Step 2: Run** `npx vitest run src/pages/VietsubEditPage.test.tsx` → FAIL.
- [ ] **Step 3: Implement**: replace the Reload button and the Reopen branch with `<ActionMenu label="More actions" items={…} />` placed after Save/Mark as done. Items: Reload from file (icon `FileDown`, `disabledReason` when no file, `disabled` while translating/saving/reloading), Reopen (icon `RotateCcw`, only when DONE, `disabled` while translating/changingStatus). Mark as done renders only when not DONE (unchanged).
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Docs**: `CLAUDE.md` — chapter markup syntax + `ChapterMarkup` / `lib/chapterMarkup.ts` as the only parsers, renderer VERSION 8 (Publish again redraws all). `PROGRESS.md` — entry for this batch; Backlog: Review "not found" when a passage spans marks; Wattpad formatting import not done.
- [ ] **Step 6: Full verification**: `mvn test -Dskip.npm` (read the `Tests run:` line, BUILD SUCCESS) and `cd frontend && npm test` (compare file count with `find src -name "*.test.ts*" | wc -l`; known flaky when the whole suite runs: `VietsubPage`, `HomePage`, `WorkEditPage` — rerun alone), `npx tsc -b` (do not `git add` `tsconfig.tsbuildinfo`).
- [ ] **Step 7: Commit** `feat: move Reload from file and Reopen into a menu` + `docs: chapter formatting`.
