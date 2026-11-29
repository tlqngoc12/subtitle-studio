import { describe, expect, it } from 'vitest';
import { alignAt, setAlign, toggleInline, type Edit } from './chapterMarkup';

function apply(text: string, e: Edit) {
  return { text: text.slice(0, e.start) + e.insert + text.slice(e.end), sel: [e.selStart, e.selEnd] };
}

describe('toggleInline', () => {
  it('wraps the selection in bold', () => {
    expect(apply('a bc d', toggleInline('a bc d', 2, 4, 'bold'))).toEqual({ text: 'a **bc** d', sel: [4, 6] });
  });

  it('unwraps when the stars are around the selection', () => {
    expect(apply('a **bc** d', toggleInline('a **bc** d', 4, 6, 'bold'))).toEqual({ text: 'a bc d', sel: [2, 4] });
  });

  it('unwraps when the selection includes the stars', () => {
    expect(apply('a **bc** d', toggleInline('a **bc** d', 2, 8, 'bold'))).toEqual({ text: 'a bc d', sel: [2, 4] });
  });

  it('inserts an empty pair with the caret between', () => {
    expect(apply('ab', toggleInline('ab', 1, 1, 'italic'))).toEqual({ text: 'a**b', sel: [2, 2] });
    expect(apply('ab', toggleInline('ab', 1, 1, 'bold'))).toEqual({ text: 'a****b', sel: [3, 3] });
  });

  it('uses a double underscore for underline', () => {
    expect(apply('a bc d', toggleInline('a bc d', 2, 4, 'underline')).text).toBe('a __bc__ d');
    expect(apply('a __bc__ d', toggleInline('a __bc__ d', 4, 6, 'underline')).text).toBe('a bc d');
  });

  it('italic does not unwrap bold', () => {
    expect(apply('**b**', toggleInline('**b**', 2, 3, 'italic')).text).toBe('***b***');
  });

  it('italic unwraps its own single stars', () => {
    expect(apply('a *b* c', toggleInline('a *b* c', 3, 4, 'italic')).text).toBe('a b c');
  });

  it('trailingSpaceStaysOutside', () => {
    expect(apply('a word d', toggleInline('a word d', 2, 7, 'italic'))).toEqual({ text: 'a *word* d', sel: [3, 7] });
  });

  it('leadingSpaceStaysOutside', () => {
    expect(apply('a word d', toggleInline('a word d', 1, 6, 'bold'))).toEqual({ text: 'a **word** d', sel: [4, 8] });
  });

  it('whitespaceOnlyUnchanged', () => {
    expect(apply('a  b', toggleInline('a  b', 1, 3, 'bold')).text).toBe('a  b');
  });

  it('tagStaysOutsideOnWholeLine', () => {
    expect(apply('[center]abc', toggleInline('[center]abc', 0, 11, 'bold')).text).toBe('[center]**abc**');
    expect(apply('[right] abc', toggleInline('[right] abc', 0, 11, 'bold')).text).toBe('[right] **abc**');
  });

  it('multiLineKeepsTagsAndSpaces', () => {
    const t = '[center]a b \n\n x';
    expect(apply(t, toggleInline(t, 0, t.length, 'italic')).text).toBe('[center]*a b* \n\n *x*');
  });

  it('unwrapWithTrailingSpace', () => {
    expect(apply('**bc** d', toggleInline('**bc** d', 0, 6, 'bold')).text).toBe('bc d');
  });

  it('unwrapWholeTaggedLine', () => {
    expect(apply('[center]**abc**', toggleInline('[center]**abc**', 0, 15, 'bold')).text).toBe('[center]abc');
  });

  it('wraps each non-empty line of a multi-line selection', () => {
    expect(apply('a\n\nb', toggleInline('a\n\nb', 0, 4, 'bold')).text).toBe('**a**\n\n**b**');
  });
});

describe('setAlign', () => {
  it('tags the touched lines and leaves blank lines alone', () => {
    const r = apply('x\n\ny\nz', setAlign('x\n\ny\nz', 0, 4, 'center'));
    expect(r.text).toBe('[center]x\n\n[center]y\nz');
  });

  it('right replaces center', () => {
    expect(apply('[center]x', setAlign('[center]x', 9, 9, 'right')).text).toBe('[right]x');
  });

  it('left removes the tag', () => {
    expect(apply('[right] x', setAlign('[right] x', 3, 3, 'left')).text).toBe('x');
  });

  it('keeps the caret on the same character', () => {
    const r = apply('ab', setAlign('ab', 1, 1, 'center'));
    expect(r.text).toBe('[center]ab');
    expect(r.sel).toEqual([9, 9]);
  });
});

describe('alignAt', () => {
  it('reads the tag of the line', () => {
    expect(alignAt('[right]a\nb', 1)).toBe('right');
    expect(alignAt('[right]a\nb', 9)).toBe('left');
    expect(alignAt('[center]a', 0)).toBe('center');
  });
});
