import { useEffect, useLayoutEffect, useMemo, useRef, useState, type RefObject } from 'react';
import { lineAt } from '../../lib/lineNumbers';
import { copyTextareaStyles } from '../novel/textareaMirror';
import './LineNumbers.css';

interface Measure {
  /** Top of each line's first display row, in px from the top of the textarea. */
  tops: number[];
  /** The textarea's line height in px, so a number sits on the first row of its line. */
  lineHeight: number;
}

const NONE: Measure = { tops: [], lineHeight: 0 };

function sameMeasure(a: Measure, b: Measure): boolean {
  return a.lineHeight === b.lineHeight && a.tops.length === b.tops.length && a.tops.every((t, i) => t === b.tops[i]);
}

/**
 * The number of each real line (split on `\n`, from 1, blank lines included) beside the chapter textarea. A hidden
 * mirror of the text, styled like the textarea (see `copyTextareaStyles`), tells where each line starts once long lines
 * wrap; a wrapped line gets its number on its first row only. Purely decorative: `aria-hidden`, not selectable.
 * It must be rendered after the textarea in the tree, so the ref is set when its layout effect runs.
 */
export function LineNumbers({ text, textareaRef }: { text: string; textareaRef: RefObject<HTMLTextAreaElement | null> }) {
  const lines = useMemo(() => text.split('\n'), [text]);
  const mirror = useRef<HTMLDivElement>(null);
  const [measure, setMeasure] = useState<Measure>(NONE);
  const [caret, setCaret] = useState<number | null>(null);

  useLayoutEffect(() => {
    const el = textareaRef.current;
    const box = mirror.current;
    if (!el || !box) return;
    const run = () => {
      copyTextareaStyles(el, box);
      const border = parseFloat(getComputedStyle(el).borderTopWidth) || 0;
      const tops = Array.from(box.children, (child) => (child as HTMLElement).offsetTop + border);
      const lineHeight = parseFloat(getComputedStyle(el).lineHeight) || 0;
      const next = { tops, lineHeight };
      setMeasure((prev) => (sameMeasure(prev, next) ? prev : next));
    };
    run();
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(run);
    observer?.observe(el);
    return () => observer?.disconnect();
  }, [textareaRef, lines]);

  useEffect(() => {
    const el = textareaRef.current;
    if (!el) return;
    const track = () => setCaret(lineAt(el.value, el.selectionStart ?? 0));
    const events = ['click', 'keyup', 'select', 'input'] as const;
    for (const name of events) el.addEventListener(name, track);
    return () => {
      for (const name of events) el.removeEventListener(name, track);
    };
  }, [textareaRef]);

  return (
    <div className="line-numbers" aria-hidden="true" style={{ ['--line-numbers-lh' as string]: `${measure.lineHeight}px` }}>
      <div ref={mirror} className="line-numbers__mirror">
        {lines.map((line, i) => (
          <div key={i}>{line === '' ? '​' : line}</div>
        ))}
      </div>
      {lines.map((_, i) => (
        <span
          key={i}
          className={i === caret ? 'line-numbers__n line-numbers__n--current' : 'line-numbers__n'}
          style={{ top: measure.tops[i] ?? 0 }}
        >
          {i + 1}
        </span>
      ))}
    </div>
  );
}
