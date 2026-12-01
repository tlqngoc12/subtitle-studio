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
