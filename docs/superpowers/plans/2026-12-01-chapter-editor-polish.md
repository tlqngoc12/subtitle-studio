# Chapter Editor Polish Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Scrollable dropdowns, line numbers beside Chapter text, no page overflow when Review is on, and Wattpad bold/italic/underline/alignment kept as chapter markup.

**Architecture:** Frontend CSS/React changes in the shared `ui/Select`, `ui/Page.css`, `ChapterBar.css` and the chapter text editor (a new mirror-measured line-number gutter). Backend: `WattpadText` emits `ChapterMarkup` syntax instead of dropping tags; the Gemini text-chapter rules ask to keep the marks.

**Tech Stack:** React 18 + TS + Vite + Vitest/Testing Library, Radix Select, lucide-react; Java 21 + Spring Boot, Jsoup, JUnit 5 + AssertJ.

**Spec:** `docs/superpowers/specs/2026-12-01-chapter-editor-polish-design.md`

## Global Constraints

- Branch `fix/chapter-editor-polish` from latest `main` (`git fetch origin main:main` first). One PR to `main`, title/description/commits in English. Do not merge.
- Do not `git add` anything under `data/` (main has the user's uncommitted profile/subtitle edits) nor `frontend/tsconfig.tsbuildinfo`. Add files by explicit path.
- Colors: only tokens. Brand orange `#F39A42` (`--brand`), purple `#D9A1D9` (`--brand-2`); text on them `#1B2430`; red only for errors/delete.
- Chapter markup syntax is exactly: `**bold**`, `*italic*`, `__underline__`, line prefix `[center] ` / `[right] ` (parser: `novel/ChapterMarkup.java`, `lib/chapterMarkup.ts`). `***x***` = bold + italic (already parsed).
- Line numbers count `text.split('\n')` from 1, blank lines included (matches `story_scan.py` and the review files' "Dòng" column).
- Use lucide-react icons; no hand-drawn SVG.
- No migration.

## Review Focus

1. A programmatic text change (Apply review, Replace all, format buttons) must move the line numbers as well as typing does → Task 3 test "updates numbers when the text prop changes".
2. A published (locked/disabled) chapter still shows numbers → Task 3 test "renders numbers for a disabled textarea".
3. Bold that spans a `<br>` must not leave a mark open across lines (ChapterMarkup is per line) → Task 4 test `boldAcrossBrIsClosedOnEachLine`.
4. A scene break inside `<b>` (`<p><b>***</b></p>`) must stay a plain `***` paragraph → Task 4 test `sceneBreakInsideBoldStaysPlain`.
5. Chapter bar between 761px and ~1000px with Review on must wrap, not overflow → Task 2 CSS test + screenshot at 900px.

---

### Task 1: Dropdown scrollbar and scroll buttons

**Files:**
- Modify: `frontend/src/components/ui/Select.tsx`, `frontend/src/components/ui/Select.css`
- Test: `frontend/src/components/ui/Select.test.tsx`, a CSS assertion using `src/test/css.ts`

**Interfaces:** Produces nothing new; `Select` props unchanged.

- [ ] **Step 1: Write failing tests**
  - `Select.test.tsx` › `'renders scroll buttons inside the list'`: open a Select with 30 options; `document.querySelector('.select__scroll')` exists in the content (Radix renders scroll buttons only when overflowing; in jsdom assert the component passes them: render and check `container`/portal contains elements with class `select__scroll` OR, if Radix does not mount them in jsdom, assert via a snapshot of the Content children by mocking — pick whichever passes reliably and note it in the commit).
  - CSS test (new `frontend/src/components/ui/Select.css.test.ts`): `css` contains a rule for `.select__viewport` with `scrollbar-width: thin` and a `.select__viewport::-webkit-scrollbar` rule with `display: block`.
- [ ] **Step 2: Run** `cd frontend && npx vitest run src/components/ui/Select` → FAIL.
- [ ] **Step 3: Implement**
  - In `Select.tsx` inside `RadixSelect.Content`, before/after `Viewport`: `<RadixSelect.ScrollUpButton className="select__scroll"><ChevronUp className="icon icon--sm" aria-hidden="true" /></RadixSelect.ScrollUpButton>` and the matching `ScrollDownButton` with `ChevronDown`.
  - `Select.css`: `.select__scroll { display:flex; align-items:center; justify-content:center; height:24px; cursor:default; color: var(--ink-muted); }`; `.select__content--frame .select__scroll { color: var(--on-frame); }`.
  - Override Radix's injected hiding (it sets `scrollbar-width:none` and `::-webkit-scrollbar{display:none}` on `[data-radix-select-viewport]`): `.select__content .select__viewport[data-radix-select-viewport] { scrollbar-width: thin; }` and `.select__content .select__viewport[data-radix-select-viewport]::-webkit-scrollbar { display: block; width: 8px; }` plus a thumb `::-webkit-scrollbar-thumb { background: var(--rule); border-radius: 4px; }`. Selector specificity must beat Radix's `[data-radix-select-viewport]`.
- [ ] **Step 4: Run** the same vitest → PASS.
- [ ] **Step 5: Commit** `fix: show a scrollbar and scroll buttons in long dropdowns`

### Task 2: Chapter bar no longer widens the page

**Files:**
- Modify: `frontend/src/components/ui/Page.css:2-9`, `frontend/src/components/novel/ChapterBar.css:92-95`
- Test: new `frontend/src/components/novel/ChapterBar.css.test.ts`

**Interfaces:** none.

- [ ] **Step 1: Failing CSS tests** (read `css` from `src/test/css.ts`):
  - `'the page grid never grows past its width'`: the `.page {…}` rule contains `grid-template-columns: minmax(0, 1fr)`.
  - `'the desktop chapter bar may wrap'`: inside `@media (min-width: 761px)` the `.chapter-bar` rule does not contain `flex-wrap: nowrap`.
- [ ] **Step 2: Run** → FAIL.
- [ ] **Step 3: Implement**
  - `.page` gets `grid-template-columns: minmax(0, 1fr);`.
  - Desktop `.chapter-bar`: `flex-wrap: wrap;` (remove `nowrap`). Keep `.chapter-bar__actions` as one block with `margin-left: auto` so it stays right-aligned when it drops to a second row. If `--chapter-bar-h` (ChapterPage.css:189, 3.75rem) is used for sticky offsets, measure the bar's real height with the existing ResizeObserver pattern only if a two-row bar visibly overlaps content in the screenshot check; otherwise leave it.
- [ ] **Step 4: Run** → PASS. Then screenshot check with Edge headless CDP (`MSYS_NO_PATHCONV=1`, Windows paths via `cygpath -m`) of `http://localhost:5173/novels/<id>/chapters/<id>` from a dev server of the worktree (or the H2 dev app), Review toggled on, at 1905px, 1280px and 900px: `document.documentElement.scrollWidth === clientWidth`, and `getComputedStyle(main).gridTemplateColumns` ≤ main width. Grep other pages for anything relying on the auto column (`page--wide` lists, tables) and look at a screenshot of `/vietsub`, `/novels`, `/works`.
- [ ] **Step 5: Commit** `fix: keep the chapter bar from widening the page when Review is on`

### Task 3: Line-number gutter for Chapter text

**Files:**
- Create: `frontend/src/lib/lineNumbers.ts`, `frontend/src/lib/lineNumbers.test.ts`
- Create: `frontend/src/components/novel/textareaMirror.ts` (moved from `FindHighlights.tsx`: `COPIED`, `BORDERS` and the style-copy code)
- Create: `frontend/src/components/chapter/LineNumbers.tsx`, `LineNumbers.css`, `LineNumbers.test.tsx`
- Modify: `frontend/src/components/novel/FindHighlights.tsx` (use `textareaMirror`), `frontend/src/components/chapter/ChapterTextEditor.tsx:167-171`, `frontend/src/pages/ChapterPage.css:72-104`

**Interfaces:**
- Produces: `lineCount(text: string): number` (= `text.split('\n').length`); `lineAt(text: string, pos: number): number` (0-based line index of caret offset `pos`, clamped).
- Produces: `copyTextareaStyles(from: HTMLTextAreaElement, to: HTMLElement): void` in `textareaMirror.ts` (exact behaviour FindHighlights has today, including border widths turned into padding/offset as it does now).
- Produces: `<LineNumbers text={string} textareaRef={RefObject<HTMLTextAreaElement|null>} />`.

- [ ] **Step 1: Failing unit tests** `lineNumbers.test.ts`: `lineCount('')===1`, `lineCount('a\n\nb')===3`, `lineCount('a\n')===2`; `lineAt('a\nbc\nd', 0)===0`, `lineAt('a\nbc\nd', 2)===1`, `lineAt('a\nbc\nd', 4)===1`, `lineAt('a\nbc\nd', 5)===2`, `lineAt('ab', 99)===0`.
- [ ] **Step 2: Failing component tests** `LineNumbers.test.tsx`: renders `lineCount` numbers `1..n` for `'a\n\nb'` (3 items, texts "1","2","3"); root has `aria-hidden="true"`; `'updates numbers when the text prop changes'` (rerender with `'a\nb\nc\nd'` → 4); `'renders numbers for a disabled textarea'`; `'marks the caret line'`: set textarea `selectionStart` to the start of line 3, fire `select`/`keyup` → item "3" has class `line-numbers__n--current`.
- [ ] **Step 3: Run** `npx vitest run src/lib/lineNumbers src/components/chapter/LineNumbers` → FAIL.
- [ ] **Step 4: Implement**
  - `textareaMirror.ts`: move the copy code out of `FindHighlights.tsx`; FindHighlights imports it (no behaviour change; its tests stay green).
  - `LineNumbers.tsx`: renders a hidden mirror div (absolutely positioned, `visibility:hidden`, styled by `copyTextareaStyles`) containing one `<div>` per line (empty line → `'​'`), and a visible column of `<span className="line-numbers__n">` each absolutely placed at the matching mirror line's `offsetTop`. Measure in `useLayoutEffect` on `text` change and on a `ResizeObserver` of the textarea (width changes rewrap). Caret line: listen to `click`, `keyup`, `select`, `input` on the textarea and use `lineAt`. In jsdom (no layout) every `offsetTop` is 0 — tests only check count/classes.
  - Layout in `ChapterTextEditor.tsx`: `.chapter-text__box` becomes a 2-column grid `auto minmax(0, 1fr)`: `<LineNumbers/>` in column 1, the existing textarea + `FindHighlights` + `CheckHighlights` + copy button in column 2 (wrap them in `<div className="chapter-text__pane">` with `position: relative` so the mirrors and `.copy-corner` keep their current anchoring; move `position: relative` / `--finding` background rules from `.chapter-text__box` to `.chapter-text__pane` where they apply).
  - `LineNumbers.css`: gutter `min-width: 3ch` (phone) / `4ch` (≥521px), `padding-right: var(--space-2)`, text right-aligned, `font-size: var(--step--1)`, `color: var(--ink-muted)`, `font-variant-numeric: tabular-nums`, `user-select: none`; `.line-numbers__n--current { color: var(--brand-2-ink); font-weight: 700; }`. Number baseline aligned with the line: `line-height` equal to the textarea's computed line-height (set inline from the textarea).
  - The `.chapter-text` max-width stays `72ch` for the text: widen `.chapter-text` max-width by the gutter (`calc(72ch + 4ch + var(--space-2))`) so the writing line keeps its width.
- [ ] **Step 5: Run** the two test files + `npx vitest run src/components/novel src/components/chapter src/pages/ChapterPage` → PASS (FindHighlights / ChapterCheck / ChapterReview unchanged).
- [ ] **Step 6: Screenshot check** (same CDP method as Task 2) of a long chapter: numbers sit on the first row of their line, wrapped lines have no number on continuation rows, find highlights and Check underlines still sit on their words, Copy button still in the corner; at 390px width too.
- [ ] **Step 7: Commit** `feat: line numbers beside the chapter text`

### Task 4: Keep Wattpad formatting as chapter markup

**Files:**
- Modify: `src/main/java/com/subtitlestudio/novel/wattpad/WattpadText.java`
- Test: `src/test/java/com/subtitlestudio/novel/wattpad/WattpadTextTest.java`

**Interfaces:** `WattpadText.parse` / `toPlain` signatures unchanged; their text now carries markup.

- [ ] **Step 1: Failing tests** in `WattpadTextTest` (assert on `toPlain` unless images are involved):
  - Change the existing tag test (line ~37): `<p>A <b>bold</b> and <i>soft</i> <a href="u">word</a></p>` → `A **bold** and *soft* word`.
  - `strongAndEmAreBoldAndItalic`: `<p><strong>x</strong> <em>y</em></p>` → `**x** *y*`.
  - `underline`: `<p><u>z</u></p>` → `__z__`.
  - `nestedBoldItalic`: `<p><b><i>both</i></b></p>` → `***both***`; and `ChapterMarkup.parse("***both***").spans()` has one span bold+italic.
  - `spacesMoveOutsideMarks`: `<p>a<b> bold </b>b</p>` → `a **bold** b`.
  - `emptyOrBlankTagsAreDropped`: `<p>a<b></b><i> </i>b</p>` → `a b` (one space).
  - `boldAcrossBrIsClosedOnEachLine`: `<p><b>one<br>two</b></p>` → `**one**\n**two**`.
  - `sceneBreakInsideBoldStaysPlain`: `<p><b>***</b></p><p>x</p>` → `***\n\nx`.
  - `centerAndRightParagraphs`: `<p style="text-align:center">Title</p><p style="text-align: right;">Sign</p><p style="text-align:left">L</p>` → `[center] Title\n\n[right] Sign\n\nL`; `<p align="center">a<br>b</p>` → `[center] a\n[center] b`.
  - `imagePlaceholderNeverWrapped`: `parse("<p><b>x<img src=\"u\">y</b></p>").text()` → `**x**\n\n[[image-url:0]]\n\n**y**`.
- [ ] **Step 2: Run** `mvn -q -Dskip.npm -Dtest=WattpadTextTest test` → FAIL (read the `Tests run:` line).
- [ ] **Step 3: Implement** in `WattpadText.convert`: replace the `wholeText()` collection with a recursive serializer `private static String inline(Node node, boolean b, boolean i, boolean u)` that walks child nodes and wraps each maximal run of text with the active marks, closing all marks at every `\n` (from `<br>` / placeholders) and reopening after it; marks are emitted outermost-first in the order bold, italic, underline (`**` + `*` + `__`), closing in reverse. Leading/trailing whitespace of a run is emitted outside the marks; a run that is blank after stripping emits only its whitespace. Tags: `b,strong` → bold; `i,em` → italic; `u` → underline; everything else transparent. Block alignment: read `style` (`text-align:\s*(center|right)`, case-insensitive) or `align` attribute on the block element; after `addParagraphs` splits lines, prefix each non-placeholder, non-scene-break line with `[center] ` / `[right] `. `SceneBreak.isBreak` and `placeholderIndex` must be checked on the line with marks stripped (`ChapterMarkup.parse(line).plain()`), and such lines are emitted plain (no marks, no tag). Update the class Javadoc (no longer "other tags dropped").
- [ ] **Step 4: Run** `WattpadTextTest`, then `-Dtest='Wattpad*Test,ChapterMarkupTest'` → PASS. Fix `WattpadNovelServiceTest` expectations only if they contain formatting tags (they currently use plain `<p>`; expect no change).
- [ ] **Step 5: Commit** `feat: keep Wattpad bold, italic, underline and alignment as chapter markup`

### Task 5: Gemini keeps the marks when translating

**Files:**
- Modify: `src/main/java/com/subtitlestudio/novel/GeminiTextChapterTranslator.java:37-49` (`SYSTEM_RULES`; the spec said TextChapterPrompt but the rules live here)
- Test: `src/test/java/com/subtitlestudio/novel/GeminiTextChapterTranslatorTest.java`

- [ ] **Step 1: Failing test** `systemRulesAskToKeepFormattingMarks`: `SYSTEM_RULES` contains `**`, `__`, `[center]`, `[right]` and the phrase `giữ nguyên`.
- [ ] **Step 2: Run** → FAIL.
- [ ] **Step 3: Add the rule line** after the dialogue line, exact copy:
  `- Giữ nguyên dấu định dạng của bản gốc quanh phần dịch tương ứng: **đậm**, *nghiêng*, __gạch chân__, và [center] / [right] ở đầu dòng. Không thêm dấu định dạng mới.`
- [ ] **Step 4: Run** `-Dtest='GeminiTextChapterTranslatorTest'` → PASS.
- [ ] **Step 5: Commit** `feat: ask Gemini to keep chapter formatting marks`

### Task 6: Docs, full verification, PR

**Files:** `PROGRESS.md`, `CLAUDE.md` (only if a convention changed: mention `textareaMirror.ts` next to FindHighlights and that `.page` columns are `minmax(0,1fr)`).

- [ ] **Step 1:** Add a PROGRESS.md entry (date 2026-12-01, the 4 items, "existing Wattpad chapters keep plain text until re-fetched").
- [ ] **Step 2:** Full backend `mvn test -Dskip.npm` → read `Tests run: N, Failures: 0, Errors: 0`. Full frontend `cd frontend && npx vitest run` → all files pass; compare file count with `find src -name "*.test.ts*" | wc -l`; known flaky when the machine is busy: `VietsubPage`, `HomePage`, `WorkEditPage` — rerun alone before calling it a failure. `npx tsc -b` clean (then do not add `tsconfig.tsbuildinfo`).
- [ ] **Step 3:** `git diff --numstat main -- '*Test.java' '*.test.ts*'` — no test file lost lines it shouldn't have.
- [ ] **Step 4:** Commit docs, `git push -u origin fix/chapter-editor-polish`, `gh pr create --base main` with summary, test commands + results, screenshots from Tasks 2/3, links to spec and plan. End the body with `🤖 Generated with [Claude Code](https://claude.com/claude-code)`. Do not merge or deploy.
