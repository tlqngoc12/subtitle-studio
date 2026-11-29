# Chapter text formatting + editor tweaks

Date: 2026-11-29. Status: draft, waiting for user approval.

Three small requests from the user, shipped as one PR (branch `feat/chapter-formatting`).

## 1. Vietsub editor: "Reload from file" and "Reopen" move into a `⋯` menu

**Why:** the action row of `/vietsub/:id/edit` is crowded (Save, Reload from file, Reopen / Mark as done), above all on a phone.

- `VietsubEditPage` header actions: `SourceBadge`, "Unsaved changes", **Save**, **Mark as done** (only while not DONE, unchanged), then `ui/ActionMenu` (label "More actions").
- Menu items:
  - **Reload from file**: same handler and same disabled rules as today. Without `vi_manual.srt` it stays in the menu, disabled, with the reason "No vi_manual.srt file for this video." (ActionMenu shows `disabledReason` as a tooltip).
  - **Reopen**: only when `editStatus === 'DONE'`; disabled while translating or changing status.
- The tooltip `Reload from <id>.vi_manual.srt` goes away (the menu item text is enough).
- Tests in `VietsubEditPage.test.tsx` that find these buttons by role are updated to open the menu first.

## 2. Chapter text: bold, italic, underline, alignment

**Why:** the user wants formatted chapters (emphasis, centred lines such as letters, signs, scene titles), and readers must see it in the rendered chapter images on the public site.

### Approaches

- **A. Markup in the text, keep the textarea (picked by the user).** Toolbar buttons insert marks; the renderer and the HTML export understand them. Check, Review, Find, Copy and the notebook keep working on plain text. Downside: the editor shows the marks, not real bold; a Review passage that spans a mark may be "not found".
- B. WYSIWYG editor (TipTap/Lexical). Rejected: Check/Review/Find highlights are layers behind the textarea and would all have to be rebuilt.
- C. A + a preview pane. Not now; can be added later.

### Syntax (stored as is in `t_chapter.text_vi`, no migration)

| Format | Mark | Notes |
|---|---|---|
| Bold | `**text**` | same rule as `ChapterExportFormat.BOLD` today |
| Italic | `*text*` | same rule as `ChapterExportFormat.ITALIC` (no space right inside the stars, so `* * *` scene breaks stay as they are) |
| Underline | `__text__` | new |
| Centre | line starts with `[center]` | applies to that line (the renderer and the HTML export treat each non-empty line as one paragraph) |
| Right | line starts with `[right]` | |
| Left | no tag | default; the Left button removes a tag |

Marks can nest (`**__x__**`). A mark that is not closed is drawn as plain text (no crash, no style). The parser lives in one place per side: a Java class (e.g. `novel/ChapterMarkup`) used by renderer + export, and a TS helper `lib/chapterMarkup.ts` used by the toolbar.

### Editor (frontend)

- Six icon buttons (lucide `Bold`, `Italic`, `Underline`, `AlignLeft`, `AlignCenter`, `AlignRight`), `button--s`/IconButton with tooltips, disabled when the text box is `locked`.
- **Placement (my call):** in the sticky chapter bar slot (`barSlot`, already used for the Check navigator) so they stay reachable when the selection is far down a long chapter on a phone; falls back to the `chapter-text__tools` row when there is no slot.
- B/I/U wrap the selection; if the selection is already wrapped by that mark, unwrap it (toggle). No selection: insert the empty pair and put the caret between.
- Alignment buttons act on the paragraph(s) under the caret/selection: replace an existing `[center]`/`[right]` tag or remove it.
- Shortcuts in the textarea: Ctrl/Cmd+B, Ctrl/Cmd+I, Ctrl/Cmd+U.
- Edits go through `onTextChange` so dirty state, auto-save and undo behave as for typing (use `setRangeText`/`execCommand('insertText')` so the browser undo stack keeps working; builder's call which).
- The button for the alignment of the paragraph under the caret shows pressed (`aria-pressed`).

### Renderer (`NovelRenderer`)

- Strips the marks and draws runs with `TextAttribute.WEIGHT` (bold), `POSTURE` (italic), `UNDERLINE` on the existing `AttributedString` (emoji fallback runs keep working). Literata is one TTF; synthetic bold/oblique from Java2D is acceptable.
- Each wrapped line of a `[center]`/`[right]` paragraph is placed centred/right inside the text column.
- `VERSION` 7 → 8, so the next Publish redraws every chapter (user must Publish again).

### Export (`ChapterExportFormat`)

- HTML: adds `<u>` for underline and `<p style="text-align:center|right">` for aligned paragraphs (tags stripped from the text).
- Markdown: `**`/`*` kept, `__x__` becomes `<u>x</u>` (in Markdown `__` means bold), alignment tags dropped.

### Elsewhere

- Check, Review, Find, Copy, word counts, Gemini notebook update: unchanged, they see the raw text with marks. Known limit: a Review "old" passage whose text contains a mark in the chapter is "not found"; acceptable.
- Gemini translation output has no marks; "Translate again" still replaces the edited text.

### Non-goals

- No WYSIWYG, no preview pane.
- No import of bold/italic/alignment from Wattpad (sync of original chapters stays plain text and overwrites as today).
- No justify, no font size/colour.

## 3. Review/Check popover: a small Apply button

**Why:** on a phone a double-click on a suggestion chip is hard to do.

- In `CheckPopover` `RuleBody`, each suggestion row gets a small **Apply** button (`button--s`, primary orange) next to the chip; one tap applies that suggestion via the same `onApply`.
- Chip behaviour stays: double-click or Enter applies, a single click does nothing.
- Shown on every screen size (my call: simpler, and the desktop user can use it too). Hint text becomes "Tap Apply, double-click or press Enter".
- "Delete passage" suggestions get an Apply button as well.
- Touch target 44px via the existing `@media (pointer: coarse)` rule.

## Testing

- Frontend: markup helper unit tests (wrap/unwrap, nested, alignment set/clear on several paragraphs), toolbar + shortcuts on `ChapterTextEditor`, ActionMenu items in `VietsubEditPage`, Apply button in `CheckPopover`.
- Backend: `ChapterMarkup` parse tests, renderer test that a marked text renders without marks and aligned lines are offset, export HTML/Markdown tests.
