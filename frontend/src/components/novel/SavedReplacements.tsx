import * as Popover from '@radix-ui/react-popover';
import { BookMarked, Trash2 } from 'lucide-react';
import { useId, useRef, useState } from 'react';
import { deleteSavedReplacement, listSavedReplacements, type SavedReplacement } from '../../api/savedReplacements';
import { errorMessage, type ErrorMessage } from '../../lib/errors';
import { toastError } from '../../lib/toast';
import { EmptyState } from '../EmptyState';
import { Tip } from '../Tip';
import { Alert } from '../ui/Alert';
import { IconButton } from '../ui/IconButton';
import { LoadingText } from '../ui/LoadingText';
import { PopoverPanel } from '../ui/PopoverPanel';
import './SavedReplacements.css';

/** The icon button of the find panel that opens the saved pairs; clicking a pair hands it to `onApply`. */
export function SavedReplacements({ onApply }: { onApply: (pair: SavedReplacement) => void }) {
  const titleId = useId();
  const [open, setOpen] = useState(false);
  const [pairs, setPairs] = useState<SavedReplacement[] | null>(null);
  const [error, setError] = useState<ErrorMessage | null>(null);
  const content = useRef<HTMLDivElement>(null);

  function onOpenChange(next: boolean) {
    setOpen(next);
    if (!next) return;
    setPairs(null);
    setError(null);
    listSavedReplacements()
      .then(setPairs)
      .catch((e) => {
        setPairs([]);
        setError(errorMessage(e));
      });
  }

  async function remove(pair: SavedReplacement) {
    try {
      await deleteSavedReplacement(pair.id);
      content.current?.focus(); // the focused button is about to go: keep the focus inside the popover
      setPairs((list) => (list ?? []).filter((p) => p.id !== pair.id));
    } catch (e) {
      toastError({ title: 'Replacement not deleted', hint: errorMessage(e).title });
    }
  }

  return (
    <Popover.Root open={open} onOpenChange={onOpenChange}>
      <Tip label="Saved replacements">
        <Popover.Trigger asChild>
          <button type="button" className="button button--icon button--s" aria-label="Saved replacements">
            <BookMarked className="icon" aria-hidden="true" />
          </button>
        </Popover.Trigger>
      </Tip>
      <PopoverPanel
        ref={content}
        className="saved-replacements"
        aria-labelledby={titleId}
        // Radix closes the popover on Escape; the key must not bubble on (through the portal) to the find panel.
        onKeyDown={(e) => {
          if (e.key === 'Escape') e.stopPropagation();
        }}
      >
        <p className="saved-replacements__title" id={titleId}>
          Saved replacements
        </p>
        {pairs === null ? (
          <LoadingText>Loading replacements…</LoadingText>
        ) : error ? (
          <Alert title={error.title} />
        ) : pairs.length === 0 ? (
          <EmptyState icon={BookMarked} compact>
            No saved replacements yet.
          </EmptyState>
        ) : (
          <ul className="saved-replacements__list">
            {pairs.map((p) => (
              <li key={p.id} className="saved-replacements__item">
                <button
                  type="button"
                  className="saved-replacements__apply"
                  onClick={() => {
                    setOpen(false);
                    onApply(p);
                  }}
                >
                  <span>
                    <span className="saved-replacements__text">{p.find}</span>
                    {' → '}
                    {p.replace ? (
                      <span className="saved-replacements__text">{p.replace}</span>
                    ) : (
                      <span className="muted">(delete)</span>
                    )}
                  </span>
                  {p.matchCase && <span className="badge badge--info">Aa</span>}
                </button>
                <IconButton
                  label={`Delete replacement ${p.find} → ${p.replace || '(delete)'}`}
                  icon={Trash2}
                  size="s"
                  className="button--danger"
                  onClick={() => remove(p)}
                />
              </li>
            ))}
          </ul>
        )}
      </PopoverPanel>
    </Popover.Root>
  );
}
