// Editing helpers for the formatting marks of chapter text: **bold**, *italic*, __underline__ and a line starting with
// [center] or [right]. The only TS place that knows the syntax (the Java side is novel/ChapterMarkup). Pure, no DOM.

export type InlineMark = 'bold' | 'italic' | 'underline';
export type Align = 'left' | 'center' | 'right';

/** Replaces `text.slice(start, end)` with `insert`, then selects `[selStart, selEnd)` of the new text. */
export interface Edit {
  start: number;
  end: number;
  insert: string;
  selStart: number;
  selEnd: number;
}

const DELIMITER: Record<InlineMark, string> = { bold: '**', italic: '*', underline: '__' };
const TAG = /^\[(center|right)\] ?/;

/** Wraps or unwraps `[selStart, selEnd)` with the mark; returns the single replacement to apply. */
export function toggleInline(text: string, selStart: number, selEnd: number, mark: InlineMark): Edit {
  const d = DELIMITER[mark];
  const n = d.length;
  const selected = text.slice(selStart, selEnd);

  // The selection itself includes the marks: unwrap.
  if (selected.length >= 2 * n + 1 && selected.startsWith(d) && selected.endsWith(d) && !(mark === 'italic' && selected.startsWith('**'))) {
    const inner = selected.slice(n, selected.length - n);
    return { start: selStart, end: selEnd, insert: inner, selStart, selEnd: selStart + inner.length };
  }

  // The marks sit right outside the selection: unwrap. A lone star is not part of a bold pair.
  if (selStart >= n && text.slice(selStart - n, selStart) === d && text.slice(selEnd, selEnd + n) === d) {
    const partOfBold = mark === 'italic' && (text[selStart - 2] === '*' || text[selEnd + 1] === '*');
    if (!partOfBold) {
      return { start: selStart - n, end: selEnd + n, insert: selected, selStart: selStart - n, selEnd: selEnd - n };
    }
  }

  // Marks never span lines: a selection over several lines wraps each non-empty piece.
  if (selected.includes('\n')) {
    const insert = selected
      .split('\n')
      .map((line) => (line.trim() === '' ? line : `${d}${line}${d}`))
      .join('\n');
    return { start: selStart, end: selEnd, insert, selStart, selEnd: selStart + insert.length };
  }

  return { start: selStart, end: selEnd, insert: `${d}${selected}${d}`, selStart: selStart + n, selEnd: selEnd + n };
}

/** Sets the alignment tag of every non-empty line touched by the selection. */
export function setAlign(text: string, selStart: number, selEnd: number, align: Align): Edit {
  const start = text.lastIndexOf('\n', selStart - 1) + 1;
  // A selection that ends right after a line break does not touch the next line.
  const last = selEnd > selStart && text[selEnd - 1] === '\n' ? selEnd - 1 : selEnd;
  const nl = text.indexOf('\n', last);
  const end = nl < 0 ? text.length : nl;
  const tag = align === 'left' ? '' : `[${align}]`;

  const lines = text.slice(start, end).split('\n');
  const out: string[] = [];
  const map = (pos: number): number => {
    // New position of an old position inside the replaced region.
    let oldOffset = 0;
    let newOffset = 0;
    for (let i = 0; i < lines.length; i++) {
      const line = lines[i];
      const lineEnd = oldOffset + line.length;
      if (pos - start <= lineEnd || i === lines.length - 1) {
        const rel = Math.max(0, pos - start - oldOffset);
        const oldTag = line.trim() === '' ? 0 : (TAG.exec(line)?.[0].length ?? 0);
        const newTag = line.trim() === '' ? 0 : tag.length;
        return start + newOffset + Math.max(0, rel - oldTag) + newTag;
      }
      oldOffset = lineEnd + 1;
      newOffset += out[i].length + 1;
    }
    return pos;
  };
  for (const line of lines) {
    out.push(line.trim() === '' ? line : tag + line.replace(TAG, ''));
  }
  return { start, end, insert: out.join('\n'), selStart: map(selStart), selEnd: map(selEnd) };
}

/** Alignment of the line holding `pos`. */
export function alignAt(text: string, pos: number): Align {
  const start = text.lastIndexOf('\n', pos - 1) + 1;
  const m = TAG.exec(text.slice(start));
  return m ? (m[1] as Align) : 'left';
}
