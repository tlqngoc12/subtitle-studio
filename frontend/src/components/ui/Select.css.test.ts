import { describe, expect, it } from 'vitest';
import { css } from '../../test/css';

describe('Select stylesheet', () => {
  it('shows a thin scrollbar on the viewport (overrides the Radix hiding)', () => {
    expect(css).toMatch(/\.select__viewport\[data-radix-select-viewport\]\s*\{[^}]*scrollbar-width:\s*thin/);
  });

  it('shows the webkit scrollbar again', () => {
    expect(css).toMatch(/\.select__viewport\[data-radix-select-viewport\]::-webkit-scrollbar\s*\{[^}]*display:\s*block/);
  });
});
