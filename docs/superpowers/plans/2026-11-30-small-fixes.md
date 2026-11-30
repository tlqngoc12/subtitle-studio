# Small fixes (review apply, review folders, published sync, ledes, sorter) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. All tasks on ONE branch, one PR; whole-branch review only at the end.

**Goal:** Six small fixes in one branch: Apply in the review popover no longer shifts the page, review files live in one folder per story, Wattpad sync works on Published chapters, the Home and Novels ledes fit one line, and the list sorter gets an orange border with a single orange two-way arrow.

**Architecture:** Independent, small changes. Backend: `ChapterReviewFiles` gains a per-profile folder plus a one-time startup move; the Wattpad sync path drops its Published guards. Frontend: a focus/scroll fix in the check popover, copy + CSS for `.masthead__lede`, CSS/icon change in `ListToolbar`.

**Tech Stack:** Spring Boot (Java, JUnit 5, `mvn test`), React + Vite + TS (Vitest, `npm test` in `frontend/`), lucide-react.

**Spec:** Approved in chat on 2026-11-30 (table of six items); the decisions are copied into Global Constraints below.

## Global Constraints

- Branch: `fix/small-ui-and-sync` from latest `main`. Do NOT stage the user's uncommitted files (`data/prompts/novels/*.md` and any other pre-existing changes): `git add` only the files each task names.
- Commit messages, PR title and description in English.
- Colors: orange `--brand` / `--brand-border`, purple `--brand-2` / `--brand-2-border` for hover/selected; red only for errors/delete. No new palette.
- Review file name stays exactly `review-<Profile>--<key>--<YYYY-MM-DD>[-vN].md`; only its folder changes to `data/reviews/<Profile>/`. Archive: `data/reviews/<Profile>/_archive/`.
- Home lede copy, exactly: `Paste a YouTube link to get clean English subtitles as .srt.`
- Novels lede copy, exactly: `Translate or write novels, then publish them chapter by chapter.`
- Sync on a Published chapter keeps it Published; no automatic site re-export is added. `reloadablePartId` (Reload original of translated Wattpad novels) keeps its Published guard.
- File errors in review handling only `log.warn`, never throw, never log contents (existing rule).

## Review Focus

1. A profile name with characters that are odd for a folder (spaces, dots, Vietnamese letters) → the folder is the profile name as-is; `Path.resolve` of a name containing `/`, `\` or `..` must not escape `reviews/` → such a profile gets no folder (treated as no files, warn once). Test in Task 2.
2. Startup move when the target file already exists in the profile folder → never overwrite; the moved file becomes the next free `-vN`. Test in Task 2.
3. Old flat `data/reviews/_archive/review-<Profile>--…` files → moved into `<Profile>/_archive/` too (same no-overwrite rule with `-1`, `-2` suffix as `archive()`). Test in Task 2.
4. Sync-all where a Published chapter has local edits → status is `LOCAL_EDITS` (same as Draft), not silently overwritten. Test in Task 3.
5. Apply with the popover near the bottom of a long chapter → the page's scroll position and layout stay where they were (same as double-click). Test in Task 1.

---

### Task 1: Apply button does not shift the page

**Files:**
- Modify: `frontend/src/components/chapter/CheckPopover.tsx` (Apply button ~line 130), and/or `frontend/src/components/chapter/useChapterCheck.ts:227-246` (`apply`)
- Test: `frontend/src/components/chapter/ChapterReview.test.tsx` (or `CheckPopover` test next to it)

- [ ] **Step 1: Reproduce in the real app.** App on `http://localhost:8080`. Playwright's Chrome is missing: run `npx playwright install chrome` (or use msedge). Open a chapter of an original story that has a review file, press **Review**, put the caret on a hit, click **Apply**; then repeat with a double-click on the chip. Record what moves (window scroll, textarea scroll, popover, horizontal offset) with `scrollX/scrollY`, `document.activeElement` and the textarea's `scrollTop` before/after each path.
- [ ] **Step 2: Find the root cause** (superpowers:systematic-debugging). The two paths call the same `onApply`; the difference is the pointer/focus sequence on the Apply `button--primary` (mousedown moves focus to the button, then `el.focus()` without `preventScroll`, `.button:active` styles, the button unmounting while focused). Confirm which one by experiment before changing code.
- [ ] **Step 3: Write the failing test** named `apply button keeps focus in the text box and does not scroll` asserting what the root cause dictates (e.g. `mousedown` on Apply is `defaultPrevented`, and/or `textarea.focus` was called with `{ preventScroll: true }`, and after Apply `document.activeElement` is the textarea).
- [ ] **Step 4: Fix minimally** so Apply follows the double-click path. Keep the popover doc comment true ("Focus stays in the text box").
- [ ] **Step 5:** `cd frontend && npm test -- src/components/chapter` → PASS. Re-check in the browser: Apply and double-click leave the frame identical.
- [ ] **Step 6: Commit** `fix: Apply in the check popover no longer shifts the page`

### Task 2: One review folder per story

**Files:**
- Modify: `src/main/java/com/subtitlestudio/novel/ChapterReviewFiles.java`
- Modify: `src/main/java/com/subtitlestudio/novel/LegacyReviewFileMigrator.java` (also run the new flat→folder move at startup, after the legacy rename)
- Modify: `src/main/java/com/subtitlestudio/novel/ChapterService.java:344-348` only if the 404 pattern text needs the folder
- Test: `src/test/java/com/subtitlestudio/novel/ChapterReviewFilesTest.java`, `LegacyReviewFileMigratorTest.java`, existing `ChapterServiceTest`/`NovelServiceTest` review tests (update paths)

**Interfaces:**
- Produces: `ChapterReviewFiles.pattern(profile, key)` returns `"<profile>/review-<profile>--<key>--*.md"` (shown in the REVIEW_NOT_FOUND message). New `public void moveFlatFiles()` — moves every `reviews/review-<P>--…md` and `reviews/_archive/review-<P>--…md` whose `<P>` is a valid profile folder name into `reviews/<P>/` and `reviews/<P>/_archive/`. Profile is parsed from the file name (text between `review-` and the first `--`).
- Private `Path folder(String profile)` = `dir.resolve(profile)`; returns empty/no-op when the profile is blank or contains `/`, `\`, or equals `.`/`..`.

- [ ] **Step 1: Write failing tests** in `ChapterReviewFilesTest`:
  - `newestReadsFromTheProfileFolder`: files in `reviews/P/` → `newest("P","ch-2")` returns the newest one there; a same-named file left flat in `reviews/` is ignored.
  - `renameKeepsFilesInTheProfileFolder`, `archiveMovesToProfileArchive` (target `reviews/P/_archive/…`, clash → `-1.md`).
  - `renameProfileMovesFolderAndFileNames`: `reviews/Old/review-Old--ch-1--2026-11-23.md` → `reviews/New/review-New--ch-1--2026-11-23.md`; when `reviews/New/` already exists, files are merged with the no-overwrite `-vN` rule.
  - `moveFlatFilesSortsIntoFolders`: flat `review-A--ch-1--2026-11-23.md`, `review-B--ch-2--2026-11-24-v2.md`, `_archive/review-A--ch-3--2026-11-20.md` → in `A/`, `B/`, `A/_archive/`; a target that exists → moved file becomes next `-vN`; non-matching files (`notes.md`) untouched; second run does nothing.
  - `profileWithPathCharactersHasNoFolder`: profile `a/b` or `..` → `newest` empty, nothing created outside `reviews/`.
- [ ] **Step 2:** `mvn test -Dtest=ChapterReviewFilesTest` → FAIL.
- [ ] **Step 3: Implement**: all list/rename/archive/migrateLegacy operations work in `folder(profile)` (create it with `Files.createDirectories` only when writing); `renameProfile` moves into `folder(to)`; `moveFlatFiles` as in Interfaces; `migrateLegacy` keeps reading old `-ch-<pos>-` names from the flat dir and writes into the profile folder. Update the class Javadoc.
- [ ] **Step 4:** Call `moveFlatFiles()` from `LegacyReviewFileMigrator.run` (before the per-novel legacy pass, inside the same try/log). Add `LegacyReviewFileMigratorTest.startupMovesFlatFilesIntoFolders`.
- [ ] **Step 5:** Fix existing review tests in `ChapterServiceTest`/`NovelServiceTest` to the folder layout. `mvn test` → all PASS.
- [ ] **Step 6: Docs/agents** (agents are outside the repo, not committed): `C:\Users\Zen\.claude\agents\story-reviewer.md` (description + line ~118: write to `data\reviews\<Hồ sơ>\review-<Hồ sơ>--<mã>--<YYYY-MM-DD>.md`, create the folder if missing), `C:\Users\Zen\.claude\agents\chapter-prompt-writer.md` line ~37 (read from `data\reviews\<Hồ sơ>\`); grep for `data\reviews`/`data/reviews` in `story_scan.py` and other agent helper scripts and update. In the repo: CLAUDE.md review section (folder, `<Hồ sơ>/_archive/`, startup move).
- [ ] **Step 7: Commit** `feat: keep review files in one folder per story`

### Task 3: Wattpad sync on Published chapters

**Files:**
- Modify: `src/main/java/com/subtitlestudio/novel/wattpad/OriginalSyncPlanner.java:80-82` (drop the `PUBLISHED` branch)
- Modify: `src/main/java/com/subtitlestudio/novel/wattpad/SyncStatus.java` (remove `PUBLISHED`)
- Modify: `src/main/java/com/subtitlestudio/novel/ChapterService.java:170-186` (`syncable` no longer throws `ChapterPublishedException`; update both Javadocs)
- Modify: `src/main/java/com/subtitlestudio/novel/wattpad/WattpadNovelService.java:66, 354-355, 389-391` (remove the Published check and catch; drop `CHAPTER_PUBLISHED` constant if unused)
- Modify: `frontend/src/components/novel/WattpadSyncAllDialog.tsx:26,39,48`, `frontend/src/lib/errors.ts:234` (remove `PUBLISHED` status/label/hint and the `CHAPTER_PUBLISHED` sync reason), frontend API type of the status union
- Test: `OriginalSyncPlannerTest`, `WattpadNovelServiceTest`, `ChapterServiceTest`, `WattpadSyncAllDialog.test.tsx`, `errors.test.ts`

- [ ] **Step 1: Write/flip failing tests:**
  - `OriginalSyncPlannerTest.publishedChapterIsPlannedLikeADraft`: Published + changed on Wattpad → `UPDATED`; Published + local edits → `LOCAL_EDITS`; Published unchanged → counted up to date.
  - `WattpadNovelServiceTest.syncReplacesTextOfAPublishedChapter`: result `synced == 1`, no failure, chapter text replaced, `publishStatus` still `PUBLISHED`.
  - `ChapterServiceTest`: `syncablePart` / `replaceOriginalText` on a Published chapter succeed.
  - Remove/replace the tests asserting `'Unpublish to sync'` and `CHAPTER_PUBLISHED` (`WattpadSyncAllDialog.test.tsx:112,253`, `errors.test.ts:136`).
- [ ] **Step 2:** `mvn test -Dtest=OriginalSyncPlannerTest,WattpadNovelServiceTest,ChapterServiceTest` → FAIL.
- [ ] **Step 3: Implement** the removals listed under Files. Leave `reloadablePartId` and `ChapterPublishedException` (still used elsewhere) as they are.
- [ ] **Step 4:** `mvn test` and `cd frontend && npm test` → all PASS; `npm run build` passes (type union changed).
- [ ] **Step 5:** Update CLAUDE.md Wattpad sync section (Published chapters sync too; stays Published).
- [ ] **Step 6: Commit** `feat: sync Published chapters from Wattpad without unpublishing`

### Task 4: One-line ledes + orange sorter

**Files:**
- Modify: `frontend/src/pages/HomePage.tsx:203`, `frontend/src/pages/NovelsPage.tsx:89` (copy from Global Constraints)
- Modify: `frontend/src/styles/base.css:79-83` (`.masthead__lede`: `white-space: nowrap; overflow: hidden; text-overflow: ellipsis;` keep `max-width: 60ch`)
- Modify: `frontend/src/components/ui/ListToolbar.tsx:63-68`, `frontend/src/components/ui/ListToolbar.css`, and `frontend/src/components/ui/Select.tsx` (optional prop to hide the trailing chevron, e.g. `chevron?: boolean` default `true`)
- Test: `frontend/src/components/ui/PageHeader.test.tsx`, `frontend/src/components/ui/ListToolbar.test.tsx`, any page test asserting the old ledes

- [ ] **Step 1: Write failing tests:**
  - `ListToolbar.test.tsx` `sort control shows one two-way arrow and no chevron`: inside `.list-toolbar__sort` there is exactly one `.list-toolbar__sort-icon` and no `.select__chevron`.
  - Update lede assertions (grep tests for `cleaned-up English` and `from page screenshots`) to the new copy.
- [ ] **Step 2:** `cd frontend && npm test -- ListToolbar PageHeader` → FAIL.
- [ ] **Step 3: Implement:** new copy; lede CSS; sorter: pass `chevron={false}` to `Select`, `.list-toolbar__sort .select__trigger { border-color: var(--brand-border); }` (hover keeps the global `--brand-2-border`), `.list-toolbar__sort-icon { color: var(--brand-border); }` (check contrast in dark theme where `--brand-border` = `--brand`).
- [ ] **Step 4:** `npm test` → PASS, `npm run build` → PASS. Screenshot Fanfics/Novels toolbar (light + dark) and Home/Novels header at 1280px and 375px for the PR.
- [ ] **Step 5: Commit** `fix: one-line page ledes and an orange sorter`

### Task 5: Finish

- [ ] **Step 1:** `mvn test` and `cd frontend && npm test && npm run build` all green.
- [ ] **Step 2:** PROGRESS.md entry for the six fixes; commit `docs: small fixes progress`.
- [ ] **Step 3:** `git push -u origin fix/small-ui-and-sync`; `gh pr create --base main` with summary, test commands + results, screenshots, link to this plan. Report the PR link; do NOT merge (Opus reviews the whole branch first, then the user approves).
- [ ] **Step 4:** After deploy (later, on approval): the app's startup move sorts the 62 existing files in `data/reviews/` into folders; verify `data/reviews/` holds only folders afterwards.
