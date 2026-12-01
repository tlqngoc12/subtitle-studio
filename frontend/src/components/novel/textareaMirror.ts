/** Computed styles of a textarea that decide where its lines break and where each glyph sits. */
const COPIED = [
  'fontFamily',
  'fontSize',
  'fontWeight',
  'fontStyle',
  'fontKerning',
  'fontVariantLigatures',
  'fontFeatureSettings',
  'lineHeight',
  'letterSpacing',
  'wordSpacing',
  'textIndent',
  'textTransform',
  'tabSize',
  'paddingTop',
  'paddingRight',
  'paddingBottom',
  'paddingLeft',
  'boxSizing',
  'width',
  'whiteSpace',
  'overflowWrap',
  'wordBreak',
] as const;
const BORDERS = ['borderTopWidth', 'borderRightWidth', 'borderBottomWidth', 'borderLeftWidth'] as const;

/**
 * Makes `to` wrap its text exactly like the textarea `from` (the mirror technique of FindHighlights and LineNumbers):
 * copies the wrapping styles, keeps the borders as transparent borders of the same width, and uses the line-height as
 * a ratio (the px value read back is rounded, which drifts over 500 lines). Colour and scroll are the caller's.
 */
export function copyTextareaStyles(from: HTMLTextAreaElement, to: HTMLElement): void {
  const cs = getComputedStyle(from);
  for (const name of COPIED) to.style[name] = cs[name];
  const ratio = parseFloat(cs.lineHeight) / parseFloat(cs.fontSize);
  if (Number.isFinite(ratio)) to.style.lineHeight = String(ratio);
  to.style.borderStyle = 'solid';
  to.style.borderColor = 'transparent';
  for (const name of BORDERS) to.style[name] = cs[name];
}
