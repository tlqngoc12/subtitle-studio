import { AlignCenter, AlignLeft, AlignRight, Bold, Italic, Underline } from 'lucide-react';
import type { KeyboardEvent, MouseEvent, RefObject } from 'react';
import { alignAt, setAlign, toggleInline, type Align, type Edit, type InlineMark } from '../../lib/chapterMarkup';
import { IconButton } from '../ui/IconButton';
import './FormatToolbar.css';

/**
 * Applies one replacement to the text box. insertText keeps the browser's own undo (Ctrl+Z); without it the value is
 * replaced and the page's state follows, as in Check's Apply.
 */
export function applyEdit(el: HTMLTextAreaElement, edit: Edit, onTextChange: (text: string) => void) {
  el.focus();
  el.setSelectionRange(edit.start, edit.end);
  const done = typeof document.execCommand === 'function' && document.execCommand('insertText', false, edit.insert);
  if (!done) {
    const next = el.value.slice(0, edit.start) + edit.insert + el.value.slice(edit.end);
    el.value = next;
    onTextChange(next);
  }
  el.setSelectionRange(edit.selStart, edit.selEnd);
}

const SHORTCUTS: Record<string, InlineMark> = { b: 'bold', i: 'italic', u: 'underline' };

/** Ctrl/Cmd+B, I and U in the text box. Does nothing (and lets the key through) while the text is locked. */
export function formatShortcut(e: KeyboardEvent<HTMLTextAreaElement>, locked: boolean, onTextChange: (text: string) => void): boolean {
  if (locked || !(e.ctrlKey || e.metaKey) || e.altKey || e.shiftKey) return false;
  const mark = SHORTCUTS[e.key.toLowerCase()];
  if (!mark) return false;
  e.preventDefault();
  const el = e.currentTarget;
  applyEdit(el, toggleInline(el.value, el.selectionStart, el.selectionEnd, mark), onTextChange);
  return true;
}

interface Props {
  textRef: RefObject<HTMLTextAreaElement | null>;
  text: string;
  /** Where the caret is, so the button of the line's alignment shows pressed. */
  caret: number;
  disabled: boolean;
  onTextChange: (text: string) => void;
}

/** Bold, italic, underline and alignment buttons for the chapter text (they write the marks of lib/chapterMarkup). */
export function FormatToolbar({ textRef, text, caret, disabled, onTextChange }: Props) {
  const current = alignAt(text, caret);
  // The mousedown default would move focus out of the text box and lose the selection.
  const keepSelection = { onMouseDown: (e: MouseEvent) => e.preventDefault() };

  function mark(m: InlineMark) {
    const el = textRef.current;
    if (el) applyEdit(el, toggleInline(el.value, el.selectionStart, el.selectionEnd, m), onTextChange);
  }
  function align(a: Align) {
    const el = textRef.current;
    if (el) applyEdit(el, setAlign(el.value, el.selectionStart, el.selectionEnd, a), onTextChange);
  }
  const alignButton = (a: Align, label: string, icon: typeof AlignLeft) => (
    <IconButton size="s" icon={icon} label={label} className="button--ghost" disabled={disabled}
      aria-pressed={current === a} onClick={() => align(a)} {...keepSelection} />
  );

  return (
    <div className="format-bar" role="toolbar" aria-label="Formatting">
      <IconButton size="s" icon={Bold} label="Bold (Ctrl+B)" className="button--ghost" disabled={disabled} onClick={() => mark('bold')} {...keepSelection} />
      <IconButton size="s" icon={Italic} label="Italic (Ctrl+I)" className="button--ghost" disabled={disabled} onClick={() => mark('italic')} {...keepSelection} />
      <IconButton size="s" icon={Underline} label="Underline (Ctrl+U)" className="button--ghost" disabled={disabled} onClick={() => mark('underline')} {...keepSelection} />
      <span className="format-bar__sep" aria-hidden="true" />
      {alignButton('left', 'Align left', AlignLeft)}
      {alignButton('center', 'Align center', AlignCenter)}
      {alignButton('right', 'Align right', AlignRight)}
    </div>
  );
}
