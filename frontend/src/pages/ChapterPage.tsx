import { Download, EyeOff, Languages, RefreshCw, Search, Upload } from 'lucide-react';
import { useInView } from '../lib/useInView';
import { useAdminTitle } from '../lib/useAdminTitle';
import { useEffect, useId, useRef, useState, type MouseEvent } from 'react';
import { useNavigate, useParams } from 'react-router';
import { toast } from 'sonner';
import { chapterShortName } from '../components/novel/ChapterList';
import { ChapterBar, type ChapterMenuItem, type SaveState } from '../components/novel/ChapterBar';
import { FindReplace } from '../components/novel/FindReplace';
import { StatusBadges } from '../components/novel/StatusBadges';
import { ChapterDetails } from '../components/chapter/ChapterDetails';
import { ChapterLightbox } from '../components/chapter/ChapterLightbox';
import { ChapterNav } from '../components/chapter/ChapterNav';
import { ChapterPagesSection, SuspectPagesWarning } from '../components/chapter/ChapterPagesSection';
import { ChapterTextEditor } from '../components/chapter/ChapterTextEditor';
import { WattpadSyncDialog } from '../components/chapter/WattpadSyncDialog';
import { Alert } from '../components/ui/Alert';
import { IconButton } from '../components/ui/IconButton';
import { Page } from '../components/ui/Page';
import { PageHeader } from '../components/ui/PageHeader';
import { PageSkeleton } from '../components/ui/Skeleton';
import { useConfirmDialog } from '../components/useConfirmDialog';
import { exportChapter } from '../api/novels';
import { saveBlob } from '../lib/download';
import { errorMessage } from '../lib/errors';
import { readChapterFile } from '../lib/importChapter';
import { toastError } from '../lib/toast';
import { chapterBusy } from '../lib/novelBusy';
import { useChapterActions } from '../lib/useChapterActions';
import { useChapterEditor } from '../lib/useChapterEditor';
import { useChapterPages } from '../lib/useChapterPages';
import { ADMIN_NOVELS_TAB_LABELS, novelsTabCrumb } from '../components/fanfics/NovelsTabs';
import './ChapterPage.css';

export { AUTO_SAVE_MS } from '../lib/useChapterEditor';

/**
 * Novels › chapter. Draft: page screenshots (upload, order, delete), Translate, Publish, and the whole chapter's text
 * in one box. Published: only the text and title, until Unpublish.
 */
export default function ChapterPage() {
  const params = useParams();
  const chapterId = Number(params.chapterId);
  const navigate = useNavigate();
  const ids = useId();
  const { confirm, dialog: confirmDialog } = useConfirmDialog();
  const textRef = useRef<HTMLTextAreaElement>(null);
  const [checkSlot, setCheckSlot] = useState<HTMLElement | null>(null);
  // Saving waits while the Sync from Wattpad dialog is open: a save landing after the sync would restore the old text.
  const [syncOpen, setSyncOpen] = useState(false);
  const editor = useChapterEditor(chapterId, syncOpen);
  const {
    chapter, text, setText, title, setTitle, error, busy, starting,
    finding, setFinding, hits, setHits, counts, originalParagraphs, translating, dirty, canSave,
  } = editor;
  const [h1Ref, h1InView] = useInView<HTMLSpanElement>();
  // A published text chapter shows its original only on request (Show original); a draft always shows it.
  const [originalOpen, setOriginalOpen] = useState(false);
  useAdminTitle(chapter ? `${chapter.title} · ${chapter.novelTitle}` : null, dirty);
  const pages = useChapterPages({
    chapterId, chapter, setChapter: editor.setChapter, setError: editor.setError, run: editor.run, confirm,
  });
  const actions = useChapterActions({
    chapterId, chapter, dirty, load: editor.load, setChapter: editor.setChapter, setStarting: editor.setStarting,
    run: editor.run, confirm, openChapter: (id) => navigate(`/novels/${chapter?.novelId}/chapters/${id}`),
  });

  const importInput = useRef<HTMLInputElement>(null);
  // What an import reads once the file is read, and what its Undo reads later: the page as it is then, not as it was at
  // the click. The page is reused between chapters, so the chapter is checked too; null once the page is gone.
  const latest = useRef<{ chapterId: number; loadedId: number | undefined; text: string; blocked: boolean } | null>(null);
  latest.current = { chapterId, loadedId: chapter?.id, text, blocked: translating || busy || syncOpen };
  useEffect(() => () => {
    latest.current = null;
  }, []);

  // /novels/<A>/chapters/<x> for a chapter of novel B: go to the right URL (replace, so Back does not return here).
  const ownNovelId = chapter?.novelId;
  useEffect(() => {
    if (ownNovelId !== undefined && String(ownNovelId) !== params.id) {
      navigate(`/novels/${ownNovelId}/chapters/${chapterId}`, { replace: true });
    }
  }, [ownNovelId, params.id, chapterId, navigate]);

  /** In-app links ask first when there are unsaved edits. */
  async function leave(e: MouseEvent<HTMLAnchorElement>, to: string) {
    if (!dirty) return;
    e.preventDefault();
    const ok = await confirm({
      title: 'Leave without saving?',
      description: 'Your changes to this chapter are not saved yet.',
      confirmLabel: 'Leave',
      destructive: true,
    });
    if (ok) navigate(to);
  }

  /** Downloads the saved chapter as a zip (.md + .html). */
  async function exportThisChapter() {
    try {
      const { blob, fileName } = await exportChapter(chapterId);
      saveBlob(blob, fileName);
    } catch (e) {
      toastError(errorMessage(e));
    }
  }

  /** Replaces the whole Chapter text with a .md file's content. Nothing is saved; the toast offers Undo. */
  async function importThisChapter(file: File) {
    const result = await readChapterFile(file);
    const now = latest.current;
    // Moved to another chapter, or the chapter got locked, while the file was read: leave the text alone.
    if (!now || now.chapterId !== chapterId || now.loadedId !== chapterId || now.blocked) return;
    if ('error' in result) {
      toastError({ title: result.error });
      return;
    }
    const previousText = now.text;
    setText(result.text);
    // The file name stays in the title ("Imported x.md"), as the spec words it.
    toast.success('Imported ' + file.name, {
      action: {
        label: 'Undo',
        onClick: () => {
          if (latest.current?.chapterId === chapterId) setText(previousText);
        },
      },
    });
  }

  if (!chapter) {
    return (
      <Page width="narrow">
        {error ? <Alert title={error.title} hint={error.hint} /> : <PageSkeleton rows={3} />}
      </Page>
    );
  }

  const novelPath = `/novels/${chapter.novelId}`;
  const chapterPath = (id: number) => `${novelPath}/chapters/${id}`;
  const locked = translating || busy;
  // Published: only its text and title change (Unpublish to do more).
  const published = chapter.publishStatus === 'PUBLISHED';
  // A Wattpad chapter: the original is text on the left, there are no page screenshots.
  const fromText = chapter.sourceText !== null;
  // An original story: the owner writes the text here. Nothing is translated, so there is no Translate, no status chip,
  // no Original panel and no page screenshots; Check and Add to check rules work as for any chapter.
  const original = chapter.sourceType === 'ORIGINAL';
  // The Original column is a draft tool: once published, a text chapter looks and behaves like a screenshot chapter.
  // A published text chapter can still show it, read-only, with Show original (hidden by default).
  const draftOriginal = fromText && !published;
  const showOriginal = draftOriginal || (fromText && originalOpen);
  const suspectNumbers = chapter.pages.flatMap((p, i) => (p.suspect ? [i + 1] : []));
  const why = chapterBusy(chapter); // why no translation can start now (null = it can)
  const saveState: SaveState = editor.saving
    ? { kind: 'saving' }
    : dirty ? { kind: 'dirty' } : (editor.lastSave ?? { kind: 'idle' });
  const exportItem: ChapterMenuItem = {
    label: 'Export chapter',
    icon: Download,
    // Export reads what is saved on the server.
    disabledReason: !text.trim() ? 'This chapter has no text yet.' : dirty ? 'Save your changes first.' : undefined,
    onSelect: () => void exportThisChapter(),
  };
  const importItem: ChapterMenuItem = {
    label: 'Import chapter',
    icon: Upload,
    disabled: locked,
    onSelect: () => importInput.current?.click(),
  };
  const menuItems: ChapterMenuItem[] = [
    ...(published
      ? [
          {
            label: 'Unpublish',
            icon: EyeOff,
            // Unpublishing reloads the chapter, so it waits until the edits are saved (like Publish).
            disabled: locked || dirty,
            onSelect: () => void actions.unpublish(),
          },
          exportItem,
          importItem,
        ]
      : original
        ? [exportItem, importItem]
        : [
          exportItem,
          importItem,
          {
            label: chapter.translationStatus === 'NONE' ? 'Translate' : 'Translate again',
            icon: Languages,
            // Translating again replaces the text, edits included.
            danger: chapter.translationStatus !== 'NONE',
            disabled: locked || (!fromText && chapter.pages.length === 0),
            onSelect: () => void actions.translate(),
          },
        ]),
    // An original story with a Wattpad link can copy a part of it into this chapter (Draft or Published; it keeps its status).
    ...(original && chapter.wattpadLinked
      ? [{
          label: 'Sync from Wattpad',
          icon: RefreshCw,
          disabled: locked,
          onSelect: () => setSyncOpen(true),
        }]
      : []),
    ...(draftOriginal ? [{ label: 'Reload original', icon: RefreshCw, disabled: locked, onSelect: () => void actions.reloadOriginal() }] : []),
  ];

  return (
    <Page width={showOriginal ? 'wide' : 'narrow'} className="chapter-page">
      {confirmDialog}
      {/* Outside the ⋯ popover, which unmounts when an item is chosen. */}
      <input
        ref={importInput}
        type="file"
        accept=".md,text/markdown"
        aria-label="Markdown file to import"
        hidden
        onChange={(e) => {
          const file = e.target.files?.[0];
          e.target.value = ''; // so the same file can be picked again
          if (file) void importThisChapter(file);
        }}
      />
      <PageHeader
        breadcrumbs={[
          { label: 'Novels', to: '/novels' },
          novelsTabCrumb(original, ADMIN_NOVELS_TAB_LABELS),
          { label: chapter.novelTitle, to: novelPath },
          { label: chapter.title },
        ]}
        onNavigate={(e, to) => void leave(e, to)}
        title={<span ref={h1Ref}>{chapter.title}</span>}
      />

      <ChapterBar
        nav={
          <ChapterNav chapter={chapter} chapterPath={chapterPath} onLeave={(e, to) => void leave(e, to)} why={why}
            locked={locked} starting={starting} onStartNext={() => void actions.startNext()}
            onAddNext={() => void actions.addNext()} />
        }
        // Short: the H1 above already shows the full title.
        title={chapterShortName(chapter.title)}
        titleHidden={h1InView === true}
        badges={<StatusBadges translation={original ? undefined : chapter.translationStatus} publish={chapter.publishStatus} />}
        saveState={saveState}
        canSave={canSave}
        onSave={() => void editor.save()}
        publish={
          published
            ? undefined
            : {
                onPublish: () => void actions.publish(),
                disabledReason: translating
                  ? 'Wait until this chapter finishes translating.'
                  : busy
                    ? 'Wait until the current action finishes.'
                    : null,
              }
        }
        menuItems={menuItems}
        checkSlotRef={setCheckSlot}
        tools={
          <IconButton label="Find and replace" icon={Search} className="button--ghost" disabled={locked} aria-pressed={finding}
            onClick={() => setFinding((f) => !f)} />
        }
        below={
          finding ? (
            <FindReplace
              text={text}
              onChange={setText}
              textareaRef={textRef}
              onClose={() => setFinding(false)}
              onMatchesChange={(matches, current) => setHits({ matches, current })}
            />
          ) : undefined
        }
      />

      {(translating || (chapter.translationStatus === 'FAILED' && chapter.translationError)) && (
        <div className="chapter-status">
          {translating && (
            <p className="muted" aria-live="polite">
              {chapter.translationModel
                ? `Translating with ${chapter.translationModel}…`
                : fromText
                  ? 'Gemini is translating the chapter…'
                  : 'Gemini is reading and translating the pages…'}
            </p>
          )}
          {chapter.translationStatus === 'FAILED' && chapter.translationError && (
            <p className="field__error">{chapter.translationError}</p>
          )}
        </div>
      )}

      {error && (
        <Alert title={error.title} hint={error.hint} />
      )}

      <ChapterDetails
        chapter={chapter} idBase={ids} published={published} fromText={fromText} original={original} locked={locked} translating={translating}
        title={title}
        onTitleChange={setTitle}
        counts={counts} originalParagraphs={originalParagraphs}
      />

      {!published && !fromText && !original && (
        <ChapterPagesSection
          pages={chapter.pages} headingId={`${ids}-pages`} translating={translating} locked={locked}
          uploading={pages.uploading} onFiles={(files) => void pages.upload(files)}
          onRotateAll={(d) => void pages.rotateAll(d)} onRotate={(p, d) => void pages.rotate(p, d)}
          onDelete={(p, n) => void pages.removePage(p, n)} onReorder={(next) => void pages.reorder(next)}
          onEnlarge={pages.setEnlarged}
        />
      )}

      <SuspectPagesWarning numbers={suspectNumbers} onShow={pages.setEnlarged} />

      <ChapterTextEditor
        chapter={chapter} idBase={ids} showOriginal={showOriginal} text={text} onTextChange={setText}
        textRef={textRef} locked={locked} hits={hits} finding={finding} barSlot={checkSlot}
        originalToggle={fromText && published ? { shown: originalOpen, onToggle: () => setOriginalOpen((v) => !v) } : undefined}
      />

      {syncOpen && (
        <WattpadSyncDialog
          open
          onOpenChange={setSyncOpen}
          novelId={chapter.novelId}
          chapterId={chapterId}
          chapterTitle={chapter.title}
          linkedPartId={chapter.originalWattpadPartId}
          onSynced={(synced) => {
            // The server's chapter becomes the saved state: unsaved edits are dropped, as the dialog warned.
            editor.load(synced);
            toast.success('Synced from Wattpad');
          }}
        />
      )}

      <ChapterLightbox pages={chapter.pages} index={pages.enlarged} onClose={() => pages.setEnlarged(null)} />
    </Page>
  );
}
