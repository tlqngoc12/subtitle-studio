import { describe, expect, it } from 'vitest';
import { css } from '../../test/css';

/** The body of the first rule whose selector line is exactly `selector {`. */
function rule(selector: string): string {
  const start = css.indexOf(`${selector} {`);
  if (start < 0) return '';
  return css.slice(start, css.indexOf('}', start));
}

describe('page and chapter bar layout', () => {
  it('the page grid never grows past its width', () => {
    expect(rule('.page')).toContain('grid-template-columns: minmax(0, 1fr)');
  });

  it('the desktop chapter bar may wrap', () => {
    const media = css.indexOf('@media (min-width: 761px)', css.indexOf('.chapter-bar {'));
    expect(media).toBeGreaterThan(-1);
    const block = css.slice(media, css.indexOf('/* Menu item wrapper', media));
    expect(block).not.toMatch(/flex-wrap:\s*nowrap/);
  });
});

/** The chapter bar rules, media queries included. */
const bar = css.slice(css.indexOf('.chapter-bar {'), css.indexOf('/* Menu item wrapper'));

describe('chapter bar on narrow screens', () => {
  it('lays the action buttons out as items of the bar, so they can wrap', () => {
    expect(rule('.chapter-bar__actions')).toContain('display: contents');
  });

  it('gives the formatting and Check controls their own row, which wraps', () => {
    const slot = rule('.chapter-bar__check');
    expect(slot).toContain('flex: 1 0 100%');
    expect(slot).toContain('flex-wrap: wrap');
  });

  it('keeps the actions one wrapping group from 521 px up', () => {
    const wide = bar.slice(bar.indexOf('@media (min-width: 521px)'), bar.indexOf('@media (min-width: 761px)'));
    expect(wide).toMatch(/\.chapter-bar__actions \{[^}]*display: inline-flex;[^}]*flex-wrap: wrap;/);
  });

  it('keeps find, Save and the menu together as one group', () => {
    expect(rule('.chapter-bar__buttons')).toContain('display: inline-flex');
    expect(rule('.chapter-bar__buttons')).not.toContain('flex-wrap');
  });

  it('never clips what does not fit', () => {
    expect(rule('.chapter-bar')).not.toContain('overflow');
    expect(rule('.chapter-bar__actions')).not.toContain('overflow');
    expect(rule('.chapter-bar__check')).not.toContain('overflow');
  });
});
