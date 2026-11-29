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

/**
 * The part of the piece `[ps, pe)` (inside one line) that the marks go around: without an alignment tag at the start
 * of the line and without leading/trailing whitespace (a double-click selects the word and the space after it).
 */
function innerBounds(text: string, lineStart: number, ps: number, pe: number): [number, number] {
  let a = ps;
  let b = pe;
  if (ps === lineStart) a += TAG.exec(text.slice(ps, pe))?.[0].length ?? 0;
  while (a < b && /\s/.test(text[a])) a++;
  while (b > a && /\s/.test(text[b - 1])) b--;
  return [a, b];
}

/** Wraps or unwraps `[selStart, selEnd)` with the mark; returns the single replacement to apply. */
export function toggleInline(text: string, selStart: number, selEnd: number, mark: InlineMark): Edit {
  const d = DELIMITER[mark];
  const n = d.length;

  // Marks never span lines: a selection over several lines wraps each non-empty piece.
  if (text.slice(selStart, selEnd).includes('\n')) {
    const parts: string[] = [];
    let pos = selStart;
    while (pos <= selEnd) {
      const nl = text.indexOf('\n', pos);
      const pe = nl < 0 || nl > selEnd ? selEnd : nl;
      const lineStart = text.lastIndexOf('\n', pos - 1) + 1;
      const [a, b] = innerBounds(text, lineStart, pos, pe);
      parts.push(a < b ? text.slice(pos, a) + d + text.slice(a, b) + d + text.slice(b, pe) : text.slice(pos, pe));
      if (pe >= selEnd) break;
      pos = pe + 1;
    }
    const insert = parts.join('\n');
    return { start: selStart, end: selEnd, insert, selStart, selEnd: selStart + insert.length };
  }

  if (selStart === selEnd) {
    return { start: selStart, end: selEnd, insert: d + d, selStart: selStart + n, selEnd: selStart + n };
  }

  const lineStart = text.lastIndexOf('\n', selStart - 1) + 1;
  const [s, e] = innerBounds(text, lineStart, selStart, selEnd);
  if (s >= e) return { start: selStart, end: selStart, insert: '', selStart, selEnd };
  const selected = text.slice(s, e);

  // The selection itself includes the marks: unwrap.
  if (selected.length >= 2 * n + 1 && selected.startsWith(d) && selected.endsWith(d) && !(mark === 'italic' && selected.startsWith('**'))) {
    const inner = selected.slice(n, selected.length - n);
    return { start: s, end: e, insert: inner, selStart: s, selEnd: s + inner.length };
  }

  // The marks sit right outside the selection: unwrap. A lone star is not part of a bold pair.
  if (s >= n && text.slice(s - n, s) === d && text.slice(e, e + n) === d) {
    const partOfBold = mark === 'italic' && (text[s - 2] === '*' || text[e + 1] === '*');
    if (!partOfBold) {
      return { start: s - n, end: e + n, insert: selected, selStart: s - n, selEnd: e - n };
    }
  }

  return { start: s, end: e, insert: `${d}${selected}${d}`, selStart: s + n, selEnd: e + n };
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
