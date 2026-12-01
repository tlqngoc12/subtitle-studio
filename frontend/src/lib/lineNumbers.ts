/** How many lines the text has: split on `\n`, blank lines included, so an empty text is one line. */
export function lineCount(text: string): number {
  return text.split('\n').length;
}

/** The 0-based line that holds the caret offset `pos` (clamped to the text). */
export function lineAt(text: string, pos: number): number {
  const end = Math.max(0, Math.min(pos, text.length));
  let line = 0;
  for (let i = 0; i < end; i++) if (text.charCodeAt(i) === 10) line++;
  return line;
}
